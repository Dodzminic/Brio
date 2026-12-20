package com.music.bitchord.desktop

import androidx.compose.ui.awt.ComposeWindow
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.jetbrains.skiko.GraphicsApi

/**
 * Keeps Brio visible on PCs where Skia cannot draw with Direct3D.
 *
 * On Windows 11 the window is created transparent so Mica and Acrylic show through. Skia falls back
 * to OpenGL or software drawing where Direct3D fails (older GPUs and drivers, virtual machines,
 * Remote Desktop), and neither draws into a transparent window: all that shows is the material, a
 * blank dark gradient. When that happens Brio remembers it and starts again once with an ordinary
 * window, which every renderer draws.
 */
internal object DesktopGraphicsCompat {

    /** Set when a renderer other than Direct3D was seen; the window is then created opaque. */
    internal const val KEY_NO_TRANSPARENCY = "window_no_transparency"

    /** The pid of the Brio that restarted this one, which has to be gone before this one starts. */
    private const val RESTART_ENV = "BRIO_RESTARTED_FROM"

    private val restarting = AtomicBoolean(false)

    /** Whether an earlier start found this PC's renderer cannot draw a transparent window. */
    fun transparencyFailed(): Boolean = DesktopPersistence().boolean(KEY_NO_TRANSPARENCY, false)

    /** Called first thing at start: a restart waits for the old process to let go of the single-instance lock. */
    fun awaitPreviousInstance() {
        val pid = System.getenv(RESTART_ENV)?.toLongOrNull() ?: return
        ProcessHandle.of(pid).ifPresent { runCatching { it.onExit().get(15, TimeUnit.SECONDS) } }
    }

    /** Logs which renderer draws [window], and restarts without transparency when it cannot draw it. */
    fun watch(window: ComposeWindow) {
        val check = {
            val api = window.renderApi
            DesktopCrashReport.graphics = "$api, ${if (DesktopWindowBackdrop.available) "transparent" else "opaque"} window"
            DesktopTrackLog.log("graphics: drawing with ${DesktopCrashReport.graphics}")
            if (DesktopPlatform.isWindows && DesktopWindowBackdrop.available && api != GraphicsApi.DIRECT3D) restartOpaque(api)
        }
        window.onRenderApiChanged { check() }
        check()
    }

    private fun restartOpaque(api: GraphicsApi) {
        if (!restarting.compareAndSet(false, true)) return
        DesktopPersistence().saveBoolean(KEY_NO_TRANSPARENCY, true)
        DesktopTrackLog.log("graphics: $api cannot draw a transparent window; starting again without Mica/Acrylic")
        // Only the installed app restarts itself; a development run is started again by hand.
        val command = ProcessHandle.current().info().command().orElse(null)
        if (command == null || !command.endsWith("Brio.exe", ignoreCase = true)) return
        runCatching {
            ProcessBuilder(command).apply {
                environment()[RESTART_ENV] = ProcessHandle.current().pid().toString()
            }.start()
        }.onSuccess { DesktopWindowVisibility.quit() }
            .onFailure { DesktopTrackLog.log("graphics: could not restart (${it.message}); the next start opens without transparency") }
    }
}
