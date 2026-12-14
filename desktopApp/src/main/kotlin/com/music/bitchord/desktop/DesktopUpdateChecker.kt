package com.music.bitchord.desktop

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Looks at the repo's "latest release" on GitHub once per launch and says whether it is newer
 * than the running build. The installer is not run from here: the dialog opens the asset in the
 * browser, so the user installs it the way they installed the first one.
 *
 * Reads the release list rather than GitHub's "latest", which skips pre-releases: the PC builds
 * ship as betas, and a tester should hear about the next one.
 */
internal object DesktopUpdateChecker {

    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        /** The installer for this platform, or null when the release has none. */
        val downloadUrl: String?,
        val notes: String?,
    )

    // The PC version's own repo, published with the ReChord author's permission.
    private const val RELEASES_URL =
        "https://api.github.com/repos/Dodzminic/ReChord-PC/releases?per_page=10"

    val currentVersion: String = System.getProperty("bitchord.version") ?: "1.21.1"

    private val json = Json { ignoreUnknownKeys = true }

    private val http = HttpClient(CIO) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
        }
    }

    suspend fun check(): UpdateInfo? = runCatching {
        val response = http.get(RELEASES_URL) {
            header("Accept", "application/vnd.github+json")
        }
        if (!response.status.isSuccess()) return@runCatching null
        val releases = json.parseToJsonElement(response.bodyAsText()) as? JsonArray
            ?: return@runCatching null
        newestInstallable(releases, currentVersion)
    }.getOrNull()

    /** The newest published release that ships an installer for this platform and beats [current]. */
    internal fun newestInstallable(releases: JsonArray, current: String): UpdateInfo? {
        val candidates = releases.mapNotNull { it as? JsonObject }
            .filter { it["draft"]?.jsonPrimitive?.booleanOrNull != true }
            .mapNotNull { release ->
                val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val download = installerUrl(release) ?: return@mapNotNull null
                Triple(tag.removePrefix("v"), release, download)
            }
        val (latest, release, download) = candidates.reduceOrNull { best, next ->
            if (isNewer(next.first, best.first)) next else best
        } ?: return null
        if (!isNewer(latest, current)) return null
        val url = release["html_url"]?.jsonPrimitive?.contentOrNull ?: return null
        return UpdateInfo(
            version = latest,
            releaseUrl = url,
            downloadUrl = download,
            notes = release["body"]?.jsonPrimitive?.contentOrNull,
        )
    }

    /**
     * The release names its files `BitChord-<version>-windows-x64-setup.exe` and
     * `BitChord-<version>-linux-x86_64.AppImage` (see .github/workflows/release.yml); match on the
     * platform part so a version change does not matter.
     */
    private fun installerUrl(release: JsonObject): String? {
        val suffixes = when {
            DesktopPlatform.isWindows -> listOf("-windows-x64-setup.exe", ".exe")
            DesktopPlatform.isLinux -> listOf(".AppImage", "-linux-amd64.deb")
            else -> return null
        }
        val assets = release["assets"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
        for (suffix in suffixes) {
            val hit = assets.firstOrNull { asset ->
                asset["name"]?.jsonPrimitive?.contentOrNull?.endsWith(suffix, ignoreCase = true) == true &&
                    asset["state"]?.jsonPrimitive?.contentOrNull == "uploaded"
            }
            hit?.get("browser_download_url")?.jsonPrimitive?.contentOrNull?.let { return it }
        }
        return null
    }

    /** Whether [url] is a release file on GitHub: the only place "Update now" downloads from. */
    internal fun isTrustedInstaller(url: String): Boolean = runCatching {
        val uri = java.net.URI(url)
        uri.scheme == "https" && uri.host == "github.com" &&
            uri.path.contains("/releases/download/") && uri.path.endsWith(".exe", ignoreCase = true)
    }.getOrDefault(false)

    /**
     * Downloads the installer at [url] into a fresh temp folder, reporting 0..1 (or null when the
     * size is unknown), and returns the file. GitHub redirects to its file host; that is followed.
     */
    fun downloadInstaller(url: String, onProgress: (Float?) -> Unit): java.io.File {
        require(isTrustedInstaller(url)) { "Not a ReChord release file: $url" }
        val name = url.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = java.nio.file.Files.createTempDirectory("rechord-update-").resolve(name).toFile()
        val client = java.net.http.HttpClient.newBuilder()
            .followRedirects(java.net.http.HttpClient.Redirect.NORMAL)
            .connectTimeout(java.time.Duration.ofSeconds(15))
            .build()
        val response = client.send(
            java.net.http.HttpRequest.newBuilder(java.net.URI(url)).GET().build(),
            java.net.http.HttpResponse.BodyHandlers.ofInputStream(),
        )
        check(response.statusCode() == 200) { "The download answered ${response.statusCode()}." }
        val total = response.headers().firstValueAsLong("content-length").orElse(-1L)
        var written = 0L
        response.body().use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException("download cancelled")
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    written += read
                    onProgress(if (total > 0) written.toFloat() / total else null)
                }
            }
        }
        // A cut-off download would start a broken installer.
        check(total <= 0 || written == total) { "The download stopped early ($written of $total bytes)." }
        return target
    }

    /** Starts the downloaded installer; the app quits right after, so no file of it is in use. */
    fun launchInstaller(file: java.io.File) {
        ProcessBuilder(file.absolutePath).directory(file.parentFile).start()
    }

    /**
     * GitHub's release text is Markdown; the popup shows it as plain lines: headings as they are,
     * list items as bullets, links as their words, and no `**` or backticks.
     */
    internal fun readableNotes(markdown: String): String = markdown.lines()
        .map { it.trimEnd() }
        .map { line ->
            val trimmed = line.trimStart()
            val text = when {
                trimmed.startsWith("#") -> trimmed.trimStart('#').trim()
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> "• " + trimmed.drop(2).trim()
                else -> line
            }
            text.replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
        }
        .joinToString("\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    private class Parsed(val parts: List<Int>, val preRelease: Boolean)

    private fun parse(raw: String): Parsed {
        val dash = raw.indexOf('-')
        val base = if (dash >= 0) raw.substring(0, dash) else raw
        return Parsed(base.split('.').map { it.toIntOrNull() ?: 0 }, dash >= 0)
    }

    /** Numeric comparison, with a `-betaN` build counted as older than the plain release it leads up to. */
    internal fun isNewer(latest: String, current: String): Boolean {
        val l = parse(latest)
        val c = parse(current)
        for (i in 0 until maxOf(l.parts.size, c.parts.size)) {
            val a = l.parts.getOrElse(i) { 0 }
            val b = c.parts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return c.preRelease && !l.preRelease
    }
}
