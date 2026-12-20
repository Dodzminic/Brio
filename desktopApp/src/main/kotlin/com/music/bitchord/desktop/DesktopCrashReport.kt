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

    /** How far startup got, so a crash file says which step failed; also logged to desktop.log. */
    @Volatile
    var stage: String = "starting"
        set(value) {
            field = value
            DesktopTrackLog.log("startup: $value")
        }

    /** Which renderer draws the window and whether it is transparent; see [DesktopGraphicsCompat]. */
    @Volatile
    var graphics: String = "not known yet"

    /** Written once: a startup error is saved by [startupFailed] and must not be saved again on the way out. */
    @Volatile
    private var lastWritten: Throwable? = null

    /**
     * Startup itself failed. Without this the launcher shows only "Failed to launch JVM"; this saves
     * the cause and says where. Returns normally only if even the message could not be shown, so the
     * caller can rethrow and the launcher's own box still appears.
     */
    fun startupFailed(error: Throwable) {
        val file = write(error, "main")
        runCatching {
            val open = "Open folder"
            val choice = javax.swing.JOptionPane.showOptionDialog(
                null,
                "Brio couldn't start.\n\n" +
                    (file?.let { "The details were saved to:\n$it\n\nPlease send this file with your report." }
                        ?: "${error::class.simpleName}: ${error.message}"),
                "Brio",
                javax.swing.JOptionPane.DEFAULT_OPTION,
                javax.swing.JOptionPane.ERROR_MESSAGE,
                null,
                arrayOf(open, "Close"),
                open,
            )
            if (choice == 0) runCatching { java.awt.Desktop.getDesktop().open(directory.toFile()) }
            kotlin.system.exitProcess(1)
        }
    }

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
        if (error === lastWritten) return null
        lastWritten = error
        Files.createDirectories(directory)
        val file = directory.resolve("crash-${LocalDateTime.now().format(stamp)}.txt")
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }
        Files.writeString(
            file,
            buildString {
                appendLine("Brio ${System.getProperty("jpackage.app-version") ?: "dev"} crashed on thread $where")
                appendLine("${System.getProperty("os.name")} ${System.getProperty("os.version")}${windowsBuild()}, Java ${System.getProperty("java.version")}")
                appendLine("CPU: ${System.getProperty("os.arch")}, Java runtime: ${System.getProperty("java.runtime.version")} (${System.getProperty("java.vendor")})")
                appendLine("Startup stage: $stage")
                appendLine("Graphics: $graphics")
                // The yes/no, not the path: the path holds the Windows user name.
                appendLine("Install folder has non-English letters: ${System.getProperty("java.home").orEmpty().any { it.code > 127 }}")
                appendLine()
                append(trace)
            },
        )
        DesktopTrackLog.log("crash: ${error::class.simpleName}: ${error.message} -> $file")
        file
    }.getOrNull()

    /** " build 26300.1234" on Windows (os.version alone says only 10.0), else nothing. */
    private fun windowsBuild(): String = runCatching {
        if (!DesktopPlatform.isWindows) return ""
        val key = "SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion"
        val root = com.sun.jna.platform.win32.WinReg.HKEY_LOCAL_MACHINE
        val build = com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(root, key, "CurrentBuild")
        val ubr = runCatching { com.sun.jna.platform.win32.Advapi32Util.registryGetIntValue(root, key, "UBR") }.getOrNull()
        " build $build" + (ubr?.let { ".$it" } ?: "")
    }.getOrDefault("")
}
