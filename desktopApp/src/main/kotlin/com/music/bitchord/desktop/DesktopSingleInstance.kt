package com.music.bitchord.desktop

import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * One ReChord at a time: launching it again brings the running one forward (out of the tray too)
 * instead of starting a second player over the first.
 *
 * The first instance holds a lock file and listens on a loopback port it writes beside it; a later
 * launch finds the lock taken, sends that port a "show", and exits. `Brio.exe --quit` sends a "quit". The lock is per runtime, so a
 * development build and the installed app do not stand in for each other.
 */
internal object DesktopSingleInstance {

    private var lock: FileLock? = null
    private val name = "instance-" + Integer.toHexString(System.getProperty("java.home").orEmpty().lowercase().hashCode())

    /**
     * True when this is the only instance and should carry on starting; false when another one was
     * found and asked to come forward, and this one should exit.
     */
    fun claim(directory: Path = defaultDirectory()): Boolean {
        val lockFile = directory.resolve("$name.lock")
        val portFile = directory.resolve("$name.port")
        return runCatching {
            Files.createDirectories(directory)
            val channel = RandomAccessFile(lockFile.toFile(), "rw").channel
            val held = try { channel.tryLock() } catch (_: OverlappingFileLockException) { null }
            if (held == null) {
                channel.close()
                // Another instance owns the lock; if it cannot be reached, start anyway rather than
                // leave the user with nothing.
                return@runCatching !signal(portFile, SHOW)
            }
            lock = held
            listen(portFile)
            true
        }.getOrElse {
            DesktopTrackLog.log("single instance: ${it.message}; starting regardless")
            true
        }
    }

    /**
     * Asks the running copy of this installation to quit the way the tray's Quit does, and returns
     * once it is gone. One that has not gone after [waitMs] is ended, or its files would stay locked.
     */
    fun quitRunning(directory: Path = defaultDirectory(), waitMs: Long = 10_000) {
        // Only the installed app: a development run is java.exe, and so is every other Java program.
        val exe = ProcessHandle.current().info().command().orElse(null)?.takeIf { it.endsWith("\\Brio.exe", ignoreCase = true) } ?: return
        val own = setOf(ProcessHandle.current().pid(), ProcessHandle.current().parent().map { it.pid() }.orElse(-1))
        // The launcher and the app are two processes of the same file; other installations are left alone.
        fun running() = ProcessHandle.allProcesses().filter {
            it.pid() !in own && it.info().command().orElse("").equals(exe, ignoreCase = true)
        }.toList()
        if (running().isEmpty()) return
        val asked = askToQuit(directory)
        val end = System.nanoTime() + waitMs * 1_000_000
        while (asked && running().isNotEmpty() && System.nanoTime() < end) Thread.sleep(100)
        running().onEach { it.destroyForcibly() }.forEach { runCatching { it.onExit().get(3, TimeUnit.SECONDS) } }
    }

    internal fun askToQuit(directory: Path): Boolean = signal(directory.resolve("$name.port"), QUIT)

    private fun signal(portFile: Path, message: String): Boolean = runCatching {
        val port = Files.readString(portFile).trim().toInt()
        Socket(InetAddress.getLoopbackAddress(), port).use { socket ->
            socket.soTimeout = SIGNAL_TIMEOUT_MS
            socket.getOutputStream().write("$message\n".toByteArray())
            socket.getOutputStream().flush()
        }
        true
    }.getOrDefault(false)

    private fun listen(portFile: Path) {
        val server = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
        Files.writeString(portFile, server.localPort.toString())
        Thread({
            while (true) {
                val client = runCatching { server.accept() }.getOrNull() ?: continue
                runCatching {
                    client.use {
                        it.soTimeout = SIGNAL_TIMEOUT_MS
                        val line = it.getInputStream().bufferedReader().readLine()
                        if (line == SHOW) {
                            DesktopTrackLog.log("single instance: launched again; bringing the window forward")
                            DesktopWindowVisibility.show()
                        } else if (line == QUIT) {
                            DesktopTrackLog.log("single instance: asked to quit")
                            onQuit()
                        }
                    }
                }
            }
        }, "single-instance").apply { isDaemon = true }.start()
    }

    private fun defaultDirectory(): Path {
        val state = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
            ?: "${System.getProperty("user.home")}/.local/state"
        return Path.of(state, DesktopDataHome.FOLDER)
    }

    /** Not on the listening thread: quitting waits for the audio, and the asker for this answer. */
    internal var onQuit: () -> Unit = { Thread({ DesktopWindowVisibility.quit() }, "quit-asked").start() }

    private const val SHOW = "show"
    private const val QUIT = "quit"
    private const val SIGNAL_TIMEOUT_MS = 2_000
}
