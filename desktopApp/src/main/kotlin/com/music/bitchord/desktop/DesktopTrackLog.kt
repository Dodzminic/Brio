package com.music.bitchord.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The few lines a resolve has to say about itself. */
internal object DesktopTrackLog {

    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")

    /** `$XDG_STATE_HOME/rechord/desktop.log`, or the usual default under $HOME. */
    private val file: Path? by lazy {
        runCatching {
            val state = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
                ?: "${System.getProperty("user.home")}/.local/state"
            val directory = Path.of(state, DesktopDataHome.FOLDER)
            Files.createDirectories(directory)
            directory.resolve("desktop.log")
        }.getOrNull()
    }

    /** Addresses and keys are taken out before anything is written, not only before it is shared. */
    fun log(message: String) {
        val line = redact(message)
        val stamped = "${LocalTime.now().format(clock)}  $line"
        println("BitChord: $stamped")
        val target = file ?: return
        runCatching {
            Files.writeString(
                target,
                stamped + System.lineSeparator(),
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND,
            )
        }
    }

    /** Lines kept in an export: enough for a few songs and their quality changes. */
    private const val EXPORT_LINES = 1_500

    /**
     * Saves the recent log to Downloads for a bug report and returns where, or null if there is
     * no log yet. Web addresses and anything shaped like a key, token, signature or cookie are
     * replaced first, so the file can be shared as it is.
     */
    fun exportDiagnostics(): Path? = runCatching {
        val source = file?.takeIf { Files.exists(it) } ?: return null
        val lines = Files.readAllLines(source).takeLast(EXPORT_LINES).map(::redact)
        val downloads = Path.of(System.getProperty("user.home"), "Downloads").also { Files.createDirectories(it) }
        val stamp = java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val target = downloads.resolve("Brio-playback-diagnostics-$stamp.txt")
        Files.write(target, listOf("Brio playback diagnostics, ${java.time.LocalDateTime.now()}") + lines)
        target
    }.getOrNull()

    private val urlPattern = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val secretPattern = Regex(
        """\b(token|api_?key|client_?id|secret|key|sig|signature|cookie|auth|authorization|password|session|sapisid)\b\s*[=:]\s*\S+""",
        RegexOption.IGNORE_CASE,
    )

    /** One log line with web addresses and secret-looking values replaced. */
    fun redact(line: String): String =
        secretPattern.replace(urlPattern.replace(line, "<address hidden>")) { "${it.groupValues[1]}=<hidden>" }
}
