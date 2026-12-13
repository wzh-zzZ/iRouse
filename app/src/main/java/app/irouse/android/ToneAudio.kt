package app.irouse.android

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class ImportFailure { TOO_LARGE, UNREADABLE, UNSUPPORTED }

sealed interface ToneResult {
    data class Success(val tone: ImportedTone) : ToneResult
    data class Failed(val reason: ImportFailure) : ToneResult
}

internal const val MAX_TONE_BYTES = 64L * 1024 * 1024

private fun toneDir(context: Context) = File(context.filesDir, "tones")
private fun toneFile(context: Context, key: String) =
    File(toneDir(context), UUID.fromString(key.removePrefix("file:")).toString())

private val toneCommitLock = Mutex()

class ToneImporter(private val context: Context, private val dao: PersonalDao) {
    suspend fun import(uri: Uri): ToneResult = withContext(Dispatchers.IO) {
        val directory = toneDir(context)
        if (!directory.mkdirs() && !directory.isDirectory) return@withContext ToneResult.Failed(ImportFailure.UNREADABLE)
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.trim()?.take(160) else null
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: context.getString(R.string.imported_tone)
        val key = UUID.randomUUID().toString()
        var temp: File? = null
        val saved = File(directory, key)
        var committed = false
        try {
            val staged = File.createTempFile("upload", ".tmp", directory)
            temp = staged
            context.contentResolver.openInputStream(uri)?.use { stream ->
                staged.outputStream().buffered().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val size = stream.read(buffer)
                        if (size < 0) break
                        total += size
                        if (total > MAX_TONE_BYTES) return@withContext ToneResult.Failed(ImportFailure.TOO_LARGE)
                        output.write(buffer, 0, size)
                    }
                }
            } ?: return@withContext ToneResult.Failed(ImportFailure.UNREADABLE)
            if (!decodesAudio(staged)) return@withContext ToneResult.Failed(ImportFailure.UNSUPPORTED)
            // Serialize only the duplicate check and commit, not picker I/O or decoding.
            toneCommitLock.withLock {
                val match = dao.tones().first().firstOrNull { sameAudio(staged, toneFile(context, it.key)) }
                if (match != null) return@withLock ToneResult.Success(match)
                if (!staged.renameTo(saved)) return@withLock ToneResult.Failed(ImportFailure.UNREADABLE)
                val tone = ImportedTone("file:$key", name)
                withContext(kotlinx.coroutines.NonCancellable) {
                    dao.addTone(tone)
                    committed = true
                }
                ToneResult.Success(tone)
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            ToneResult.Failed(ImportFailure.UNREADABLE)
        } finally {
            temp?.delete()
            if (!committed) saved.delete()
        }
    }

    private fun sameAudio(source: File, stored: File): Boolean {
        if (!stored.isFile || stored.length() != source.length()) return false
        return try {
            source.inputStream().use { a ->
                DataInputStream(stored.inputStream()).use { b ->
                    val left = ByteArray(32 * 1024)
                    val right = ByteArray(left.size)
                    while (true) {
                        val size = a.read(left)
                        if (size < 0) break
                        b.readFully(right, 0, size)
                        if (!left.contentEquals(right)) return false
                    }
                    true
                }
            }
        } catch (_: IOException) {
            false
        }
    }

    private fun decodesAudio(file: File): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
            extractor.selectTrack(track)
            if (extractor.sampleTime < 0) return false
            if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
                return extractor.readSampleData(java.nio.ByteBuffer.allocate(256 * 1024), 0) > 0
            }
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            val deadline = SystemClock.elapsedRealtime() + 2_400L
            var ended = false
            while (SystemClock.elapsedRealtime() < deadline) {
                if (!ended) {
                    val input = decoder.dequeueInputBuffer(15_000)
                    if (input >= 0) {
                        val data = decoder.getInputBuffer(input) ?: return false
                        data.clear()
                        val read = extractor.readSampleData(data, 0)
                        if (read < 0) {
                            decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            ended = true
                        } else {
                            decoder.queueInputBuffer(input, 0, read, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, 15_000)
                if (output >= 0) {
                    decoder.releaseOutputBuffer(output, false)
                    if (info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) return true
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return false
                }
            }
        } catch (_: Exception) {
            return false
        } finally {
            runCatching { codec?.release() }
            extractor.release()
        }
        return false
    }
}

/** A single player can switch sources without leaving a stale callback playing the previous tone. */
class TonePlayer(private val context: Context, private val scope: CoroutineScope) {
    private var player: MediaPlayer? = null
    private var ramp: Job? = null
    private var preparationTimeout: Job? = null

    fun start(
        key: String, alarm: Boolean, gradual: Boolean = false,
        started: () -> Unit = {}, ended: () -> Unit = {},
    ) {
        stop()
        prepare(if (context.userUnlocked) key else "dawn", alarm, gradual, started, ended)
    }

    private fun prepare(key: String, alarm: Boolean, gradual: Boolean, started: () -> Unit, ended: () -> Unit) {
        val current = MediaPlayer()
        player = current
        fun fail() {
            if (player !== current) return
            stop()
            if (key != "dawn") prepare("dawn", alarm, gradual, started, ended)
            else ended()
        }
        try {
            current.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build())
            if (alarm) current.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            when {
                key == "system" -> {
                    if (RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM) == null) {
                        throw IOException("No default alarm tone")
                    }
                    current.setDataSource(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                }
                key.startsWith("file:") -> {
                    FileInputStream(toneFile(context, key)).use { current.setDataSource(it.fd) }
                }
                else -> {
                    val res = if (key == "orbit") R.raw.orbit else R.raw.dawn
                    context.resources.openRawResourceFd(res).use {
                        current.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                    }
                }
            }
            current.setOnErrorListener { _, _, _ ->
                fail()
                true
            }
            current.setOnCompletionListener {
                if (alarm) {
                    // A looping alarm should never complete, even with a truncated source.
                    fail()
                } else if (player === current) {
                    stop()
                    ended()
                }
            }
            current.setOnPreparedListener {
                if (player !== current) return@setOnPreparedListener
                preparationTimeout?.cancel()
                preparationTimeout = null
                try {
                    it.isLooping = alarm
                    val initial = if (gradual) 0.18f else 1f
                    it.setVolume(initial, initial)
                    it.start()
                    started()
                    Log.i("iRouse", "${if (alarm) "Alarm" else "Preview"} audio started: ${key.substringBefore(':')}")
                    if (gradual) ramp = scope.launch {
                        repeat(20) { step ->
                            delay(1_000)
                            if (player !== current) return@launch
                            val volume = 0.18f + (step + 1) * 0.041f
                            runCatching { it.setVolume(volume, volume) }
                        }
                    }
                } catch (_: IllegalStateException) {
                    fail()
                }
            }
            current.prepareAsync()
            if (alarm) preparationTimeout = scope.launch {
                delay(4_000)
                fail()
            }
        } catch (_: Exception) {
            fail()
        }
    }

    fun stop() {
        preparationTimeout?.cancel()
        preparationTimeout = null
        ramp?.cancel()
        ramp = null
        val obsolete = player
        player = null
        obsolete?.release()
    }
}
