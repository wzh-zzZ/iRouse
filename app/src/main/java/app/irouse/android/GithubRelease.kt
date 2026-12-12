package app.irouse.android

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal const val RELEASE_SIGNER = "ee0560dd49ce61fefdc3f47e51a2739990aad709dd4601b2cbc8e4a8ed4d79e7"
internal const val RELEASE_PACKAGE = "app.irouse.android"
private const val REPO = "wzh-zzZ/iRouse"
private const val MAX_BYTES = 128L * 1024 * 1024

internal fun ByteArray.hexDigest() = joinToString("") { "%02x".format(it) }
internal fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this).hexDigest()

internal fun newerRelease(tag: String, local: String): String? {
    fun parts(value: String): List<Int> {
        require(value.matches(Regex("""(0|[1-9]\d{0,8})(\.(0|[1-9]\d{0,8})){2}""")))
        return value.split('.').map(String::toInt)
    }
    require(tag.startsWith("v"))
    val name = tag.drop(1)
    val candidate = parts(name)
    val installed = parts(local)
    val index = candidate.indices.firstOrNull { candidate[it] != installed[it] } ?: return null
    return name.takeIf { candidate[index] > installed[index] }
}

internal data class GithubRelease(val version: String, val size: Long, val digest: String) {
    init {
        require(size in 1..MAX_BYTES && digest.matches(Regex("sha256:[a-f0-9]{64}")))
    }

    fun matches(expected: Long, sha: String) = expected == size && digest == "sha256:$sha"

    // Construct the URL from the numeric version, never execute or follow links in release notes.
    suspend fun download(file: File, progress: (Int) -> Unit) {
        val sha = MessageDigest.getInstance("SHA-256")
        val location = "https://github.com/$REPO/releases/download/v$version/iRouse-$version.apk"
        fetch(location) { input ->
            val ctx = currentCoroutineContext()
            file.outputStream().buffered().use { output ->
                val buffer = ByteArray(65536)
                var count = 0L
                var last = -1
                while (true) {
                    ctx.ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    count += read
                    require(count <= size)
                    sha.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                    val percent = (100 * count / size).toInt()
                    if (percent != last) { progress(percent); last = percent }
                }
                require(matches(count, sha.digest().hexDigest()))
            }
        }
    }

    companion object {
        fun parse(json: JSONObject, local: String): GithubRelease? {
            require(!json.getBoolean("draft") && !json.getBoolean("prerelease"))
            val name = newerRelease(json.getString("tag_name"), local) ?: return null
            val assets = json.getJSONArray("assets")
            val asset = (0 until assets.length()).map(assets::getJSONObject).single {
                it.getString("name") == "iRouse-$name.apk" && it.getString("state") == "uploaded"
            }
            return GithubRelease(name, asset.getLong("size"), asset.getString("digest"))
        }

        suspend fun latest(local: String): GithubRelease? =
            fetch("https://api.github.com/repos/$REPO/releases/latest") { input ->
                val data = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(data.size() + n <= 512 * 1024)
                    data.write(buffer, 0, n)
                }
                parse(JSONObject(data.toString("UTF-8")), local)
            }
    }
}

internal fun allowedReleaseUrl(url: URL): Boolean =
    url.protocol == "https" && url.port in listOf(-1, 443) && url.userInfo == null &&
        url.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com",
            "objects.githubusercontent.com", "github-releases.githubusercontent.com")

private suspend fun <T> fetch(location: String, read: suspend (InputStream) -> T): T {
    var url = URL(location)
    repeat(5) {
        require(allowedReleaseUrl(url))
        val request = url.openConnection() as HttpsURLConnection
        try {
            request.instanceFollowRedirects = false
            request.useCaches = false
            request.connectTimeout = 12_000
            request.readTimeout = 25_000
            request.setRequestProperty("User-Agent", "iRouse-Android")
            request.setRequestProperty("Accept-Encoding", "identity")
            when (request.responseCode) {
                200 -> return request.inputStream.use { read(it) }
                301, 302, 303, 307, 308 -> url = URL(url, requireNotNull(request.getHeaderField("Location")))
                else -> throw IOException("GitHub HTTP ${request.responseCode}")
            }
        } finally {
            request.disconnect()
        }
    }
    throw IOException("Redirect limit")
}
