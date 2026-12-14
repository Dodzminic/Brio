package com.music.bitchord.desktop

import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path

/**
 * One ReChord at a time: launching it again brings the running one forward (out of the tray too)
 * instead of starting a second player over the first.
 *
 * The first instance holds a lock file and listens on a loopback port it writes beside it; a later
 * launch finds the lock taken, sends that port a "show", and exits. The lock is per runtime, so a
 * development build and the installed app do not stand in for each other.
 */
internal object DesktopSingleInstance {

    private var lock: FileLock? = null

    /**
     * True when this is the only instance and should carry on starting; false when another one was
     * found and asked to come forward, and this one should exit.
     */
    fun claim(directory: Path = defaultDirectory()): Boolean {
        val name = "instance-" + Integer.toHexString(System.getProperty("java.home").orEmpty().lowercase().hashCode())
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
                return@runCatching !signal(portFile)
            }
            lock = held
            listen(portFile)
            true
        }.getOrElse {
            DesktopTrackLog.log("single instance: ${it.message}; starting regardless")
            true
        }
    }

    private fun signal(portFile: Path): Boolean = runCatching {
        val port = Files.readString(portFile).trim().toInt()
        Socket(InetAddress.getLoopbackAddress(), port).use { socket ->
            socket.soTimeout = SIGNAL_TIMEOUT_MS
            socket.getOutputStream().write("$SHOW\n".toByteArray())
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

    private const val SHOW = "show"
    private const val SIGNAL_TIMEOUT_MS = 2_000
}
