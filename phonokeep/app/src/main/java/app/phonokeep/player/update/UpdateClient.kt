package app.phonokeep.player.update

import app.phonokeep.player.Brand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Where the updater looks for new versions: the public GitHub repository's
 * releases. A test build can point [baseUrl] at a local server that speaks the
 * same release JSON.
 */
object UpdateFeed {
    var baseUrl: String = "https://api.github.com/repos/Moh23rd/${Brand.NAME}"
}

/** A server answer that is not a success status. */
internal class HttpStatusException(val code: Int) : IOException("HTTP $code")

/**
 * The network side of the updater: reads the latest release and its update.json,
 * and streams the APK to a file with progress. All calls run on the IO dispatcher
 * and throw [IOException] (or [CancellationException]) on failure.
 */
internal object UpdateClient {
    /** Name of the small JSON asset that describes the update inside a release. */
    const val MANIFEST_ASSET = "update.json"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_TEXT_BYTES = 512 * 1024

    /** The largest update file the app will download. */
    const val MAX_APK_BYTES: Long = 150L * 1024L * 1024L

    /**
     * Asks the feed for the latest release and decides whether it is newer than
     * [installedVersionCode], picking the APK built for one of the phone's CPU
     * types ([deviceAbis], most preferred first) and the release notes for
     * [languageTag] when update.json carries translated notes. Never throws:
     * every failure comes back as [UpdateCheck.Failed] with a short reason.
     */
    suspend fun check(installedVersionCode: Int, deviceAbis: List<String>, languageTag: String = ""): UpdateCheck = withContext(Dispatchers.IO) {
        try {
            val base = UpdateFeed.baseUrl.trimEnd('/')
            val release = parseRelease(getText("$base/releases/latest", "application/vnd.github+json"))
                ?: return@withContext UpdateCheck.Failed("The update server sent an unexpected answer.")
            val manifestAsset = release.assets.firstOrNull { it.name == MANIFEST_ASSET } ?: return@withContext UpdateCheck.UpToDate
            if (!isAllowedDownloadUrl(manifestAsset.url, UpdateFeed.baseUrl)) {
                return@withContext UpdateCheck.Failed("The update server sent an unexpected answer.")
            }
            val manifest = parseManifest(getText(manifestAsset.url, "application/octet-stream"))
                ?: return@withContext UpdateCheck.Failed("The update details from the server are not valid.")
            when (val decision = decideUpdate(installedVersionCode, manifest, release.assets, deviceAbis, languageTag)) {
                is UpdateCheck.Available ->
                    if (isAllowedDownloadUrl(decision.apkUrl, UpdateFeed.baseUrl)) decision
                    else UpdateCheck.Failed("The update server sent an unexpected answer.")
                else -> decision
            }
        } catch (e: HttpStatusException) {
            if (e.code == 404) UpdateCheck.NoReleases else UpdateCheck.Failed("The update server answered with error ${e.code}.")
        } catch (e: IOException) {
            UpdateCheck.Failed("Could not reach the update server. Check your connection and try again.")
        } catch (e: IllegalArgumentException) {
            UpdateCheck.Failed("The update server sent an unexpected answer.")
        }
    }

    /**
     * Downloads [url] into [target], reporting bytes read and total bytes (0 when
     * unknown) after every block. Cancelling the calling coroutine stops the
     * download and leaves the partial file for the caller to delete.
     */
    suspend fun download(url: String, target: File, onProgress: (done: Long, total: Long) -> Unit) = withContext(Dispatchers.IO) {
        val connection = open(url, "application/octet-stream")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw HttpStatusException(code)
            val reported = connection.contentLengthLong
            if (reported > MAX_APK_BYTES) throw IOException("The update file is too large.")
            target.parentFile?.mkdirs()
            var done = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        done += read
                        if (done > MAX_APK_BYTES) throw IOException("The update file is too large.")
                        output.write(buffer, 0, read)
                        onProgress(done, if (reported > 0L) reported else 0L)
                    }
                }
            }
            onProgress(done, if (reported > 0L) reported else done)
        } finally {
            connection.disconnect()
        }
    }

    private fun getText(url: String, accept: String): String {
        val connection = open(url, accept)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw HttpStatusException(code)
            val bytes = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    if (out.size() > MAX_TEXT_BYTES) throw IOException("Answer too large")
                }
                out.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String, accept: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.useCaches = false
        connection.setRequestProperty("Accept", accept)
        connection.setRequestProperty("User-Agent", Brand.NAME)
        return connection
    }
}
