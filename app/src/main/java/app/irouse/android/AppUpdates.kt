package app.irouse.android

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.os.SystemClock
import android.os.storage.StorageManager
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Progress(val version: String, val percent: Int) : UpdateState
    data class Ready(val request: Bundle) : UpdateState
    data object Access : UpdateState
    data object Installing : UpdateState
    data class Confirm(val intent: Intent) : UpdateState
    data class Result(val message: Int) : UpdateState
}

internal fun canReplaceApp(now: Long, alarms: List<WakeAlarm>, busy: Boolean): Boolean =
    !busy && alarms.none { it.enabled && it.nextAt > 0 && it.nextAt <= now + 5 * 60_000L }

@Suppress("DEPRECATION")
private val signingFlags: Int
    get() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

@Suppress("DEPRECATION")
private fun PackageInfo.releaseSigned(): Boolean {
    if (packageName != RELEASE_PACKAGE) return false
    val signers = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures
    return signers?.singleOrNull()?.toByteArray()?.sha256() == RELEASE_SIGNER
}

@Suppress("DEPRECATION")
internal class AppUpdates(private val app: Context, private val graph: RouseGraph) {
    private val pm = app.packageManager
    private val installed by lazy { pm.getPackageInfo(app.packageName, signingFlags) }
    val version: String by lazy { requireNotNull(installed.versionName) }
    val state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    private var job: Job? = null
    private var access: CompletableDeferred<Boolean>? = null
    private var sessionId = -1
    var targetVersion: String? = null
        private set

    // Main-thread entry points. The application owns the transfer across rotation.
    fun check() = start(null)

    private fun start(resume: Bundle?) {
        if (state.value != UpdateState.Idle) return
        targetVersion = null
        val previous = job
        state.value = UpdateState.Checking
        job = graph.scope.launch(Dispatchers.Main.immediate) {
            previous?.join()
            state.value = UpdateState.Checking
            var temp: File? = null
            var errorMessage = R.string.update_network
            try {
                val directory = File(app.cacheDir, "releases")
                val file = File(directory, "update.apk")
                temp = file
                val release = if (resume == null) {
                    withTimeout(45_000) { withContext(Dispatchers.IO) { GithubRelease.latest(version) } }
                        ?: return@launch finish(R.string.update_current)
                } else {
                    // Some devices kill our process when install access changes. The activity
                    // result carries only a saved descriptor for this one initiated transfer.
                    require(SystemClock.elapsedRealtime() - resume.getLong("started") in 0..900_000L)
                    require(pm.canRequestPackageInstalls())
                    GithubRelease(requireNotNull(newerRelease("v" + resume.getString("version"), version)),
                        resume.getLong("size"), requireNotNull(resume.getString("hash")))
                }
                if (!installed.releaseSigned()) return@launch finish(R.string.update_other_signer)
                if (!safeTime()) return@launch finish(R.string.update_wait)
                if (resume == null) {
                    val enough = withContext(Dispatchers.IO) {
                        directory.mkdirs()
                        file.delete()
                        val storage = app.getSystemService(StorageManager::class.java)
                        storage.getAllocatableBytes(storage.getUuidForPath(directory)) >= release.size * 2 + 8_388_608
                    }
                    if (!enough) return@launch finish(R.string.update_storage)
                }
                withTimeout(300_000) {
                    withContext(Dispatchers.IO) {
                        if (resume == null) {
                            val transfer = currentCoroutineContext()
                            release.download(file) {
                                transfer.ensureActive()
                                state.value = UpdateState.Progress(release.version, it)
                            }
                        } else {
                            require(file.isFile && file.length() == release.size)
                            state.value = UpdateState.Progress(release.version, 100)
                        }
                        val parsed = requireNotNull(pm.getPackageArchiveInfo(file.path, signingFlags))
                        require(parsed.releaseSigned() && parsed.versionName == release.version &&
                            PackageInfoCompat.getLongVersionCode(parsed) > PackageInfoCompat.getLongVersionCode(installed) &&
                            requireNotNull(parsed.applicationInfo).minSdkVersion <= Build.VERSION.SDK_INT)
                    }
                }
                targetVersion = release.version
                errorMessage = R.string.update_install_failed
                // Only continue to the installer while our activity is visible.
                val gate = CompletableDeferred<Boolean>()
                access = gate
                state.value = UpdateState.Ready(Bundle().apply {
                    putLong("started", SystemClock.elapsedRealtime())
                    putString("version", release.version)
                    putLong("size", release.size)
                    putString("hash", release.digest)
                })
                if (!gate.await()) return@launch finish(R.string.update_permission)
                state.value = UpdateState.Installing
                if (!safeTime()) return@launch finish(R.string.update_wait)
                val id = withContext(Dispatchers.IO) { prepareSession(file, release) }
                sessionId = id
                try {
                    if (!safeTime()) {
                        abandon()
                        return@launch finish(R.string.update_wait)
                    }
                    val callback = Intent(app, UpdateReceiver::class.java).setAction("${app.packageName}.INSTALL.$id")
                    val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    val result = PendingIntent.getBroadcast(app, id, callback, flags)
                    pm.packageInstaller.openSession(id).use { it.commit(result.intentSender) }
                } catch (e: Exception) {
                    abandon()
                    throw e
                }
            } catch (e: TimeoutCancellationException) {
                finish(R.string.update_network)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("iRouse", "Update stopped: ${e.javaClass.simpleName}")
                finish(if (e is IOException || errorMessage == R.string.update_install_failed) errorMessage
                       else R.string.update_invalid)
            } finally {
                access = null
                temp?.delete()
                if (!isActive && job == coroutineContext[Job]) state.value = UpdateState.Idle
            }
        }
    }

    private suspend fun safeTime(): Boolean {
        val dao = graph.wake.dao
        val busy = dao.ringing() != null || dao.queued() != null || dao.delayed().isNotEmpty()
        return canReplaceApp(System.currentTimeMillis(), dao.alarms(), busy)
    }

    private fun prepareSession(file: File, release: GithubRelease): Int {
        val size = release.size
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(RELEASE_PACKAGE)
            setSize(size)
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val installer = pm.packageInstaller
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, size).use { sink ->
                    // Re-hash exactly the bytes sent to Android, including after process death.
                    val sha = MessageDigest.getInstance("SHA-256")
                    val copied = java.security.DigestInputStream(file.inputStream(), sha).use { it.copyTo(sink) }
                    require(release.matches(copied, sha.digest().hexDigest()))
                    session.fsync(sink)
                }
            }
            return id
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    fun beginAccess(): Boolean {
        if (state.value !is UpdateState.Ready) return false
        if (pm.canRequestPackageInstalls()) {
            access?.complete(true)
            return false
        }
        state.value = UpdateState.Access
        return true
    }

    fun returnedFromSettings(saved: Bundle?) {
        val granted = pm.canRequestPackageInstalls()
        if (state.value == UpdateState.Access) access?.complete(granted)
        else if (state.value == UpdateState.Idle && saved != null) {
            if (granted) start(saved)
            else {
                File(app.cacheDir, "releases/update.apk").delete()
                finish(R.string.update_permission)
            }
        }
    }

    fun dismissed() {
        if (state.value == UpdateState.Installing || state.value is UpdateState.Confirm) return
        job?.cancel()
        state.value = UpdateState.Idle
    }

    private fun abandon() {
        if (sessionId >= 0) runCatching { pm.packageInstaller.abandonSession(sessionId) }
        sessionId = -1
    }

    fun cannotOpenInstaller() {
        abandon()
        finish(R.string.update_install_failed)
    }

    fun confirmed() { state.value = UpdateState.Installing }

    @Suppress("DEPRECATION")
    fun status(intent: Intent) {
        if (sessionId < 0 || intent.action != "${app.packageName}.INSTALL.$sessionId" ||
            intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != sessionId) return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val action = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    ?: return cannotOpenInstaller()
                state.value = UpdateState.Confirm(action)
            }
            PackageInstaller.STATUS_SUCCESS -> {
                sessionId = -1
                state.value = UpdateState.Idle
            }
            else -> {
                sessionId = -1
                finish(R.string.update_install_failed)
            }
        }
    }

    private fun finish(message: Int) { state.value = UpdateState.Result(message) }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as RouseApp).graph.updates.status(intent)
    }
}
