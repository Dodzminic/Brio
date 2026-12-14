package com.music.bitchord.desktop

import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Writes down why Brio fell over, so a report from a listener ("it crashed when…") comes with a
 * cause instead of a guess. Each crash is its own file beside desktop.log; nothing leaves the PC.
 */
internal object DesktopCrashReport {
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

    /** Where crash files go: the same folder as desktop.log. */
    val directory: Path
        get() = Path.of(
            System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
                ?: "${System.getProperty("user.home")}/.local/state",
            DesktopDataHome.FOLDER,
        )

    /** Any thread's uncaught error is written down; background threads keep the app running. */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(error, thread.name)
            previous?.uncaughtException(thread, error)
        }
    }

    /** Saves [error] with its full stack and returns the file, or null if it couldn't be saved. */
    fun write(error: Throwable, where: String): Path? = runCatching {
        Files.createDirectories(directory)
        val file = directory.resolve("crash-${LocalDateTime.now().format(stamp)}.txt")
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }
        Files.writeString(
            file,
            buildString {
                appendLine("Brio ${System.getProperty("jpackage.app-version") ?: "dev"} crashed on thread $where")
                appendLine("${System.getProperty("os.name")} ${System.getProperty("os.version")}, Java ${System.getProperty("java.version")}")
                appendLine()
                append(trace)
            },
        )
        DesktopTrackLog.log("crash: ${error::class.simpleName}: ${error.message} -> $file")
        file
    }.getOrNull()
}
