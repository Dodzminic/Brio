package com.music.bitchord.desktop

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Keeps Windows awake while music plays, and the screen on while the player fills it.
 *
 * Without this, a laptop that turns its screen off goes on to sleep (on Modern Standby machines a
 * few minutes later, and desktop apps are suspended with it), and the music stops. Brio asks only
 * through `SetThreadExecutionState`, the documented request a media player makes: no simulated
 * input, no registry or power-plan change. The request lapses the moment playback pauses or stops,
 * when the setting is turned off, or when Brio exits (Windows drops it with the thread). It does
 * not stop a sleep the user asks for, a closed lid, or a battery-saver policy.
 */
internal object DesktopPower {
    private const val KEY_SCREEN = "power_keep_screen_fullscreen"
    private const val KEY_SYSTEM = "power_prevent_sleep_playing"

    private val persistence = DesktopPersistence()
    private val _keepScreen = MutableStateFlow(persistence.string(KEY_SCREEN) != "off")
    private val _preventSleep = MutableStateFlow(persistence.string(KEY_SYSTEM) != "off")

    /** Keep the screen on while playing in full screen. On by default. */
    val keepScreenInFullScreen: StateFlow<Boolean> = _keepScreen

    /** Keep Windows from sleeping by itself while music plays. On by default. */
    val preventSleepWhilePlaying: StateFlow<Boolean> = _preventSleep

    fun setKeepScreen(on: Boolean) {
        persistence.saveString(KEY_SCREEN, if (on) "on" else "off")
        _keepScreen.value = on
    }

    fun setPreventSleep(on: Boolean) {
        persistence.saveString(KEY_SYSTEM, if (on) "on" else "off")
        _preventSleep.value = on
    }

    /** What Windows is asked for. */
    data class Request(val system: Boolean, val display: Boolean) {
        companion object {
            val NONE = Request(system = false, display = false)
        }
    }

    /**
     * The request for a moment of playback. Paused or stopped asks for nothing, so a paused
     * player in full screen does not hold the machine awake. Loading or buffering a song the
     * listener asked to play counts as playing; a stuck load ends in an error, which releases it.
     */
    fun requestFor(playing: Boolean, fullScreen: Boolean, keepScreen: Boolean, preventSleep: Boolean): Request =
        if (!playing) {
            Request.NONE
        } else {
            Request(system = preventSleep, display = keepScreen && fullScreen)
        }

    // An execution state belongs to the thread that set it: one long-lived thread owns it, so it
    // is never lost to a pool thread retiring, and it ends with the process.
    private val owner = Executors.newSingleThreadExecutor { task ->
        Thread(task, "brio-power").apply { isDaemon = true }
    }

    @Volatile
    private var applied = Request.NONE

    private fun apply(request: Request) {
        if (!DesktopPlatform.isWindows || request == applied) return
        applied = request
        owner.execute {
            var flags = WinBase.ES_CONTINUOUS
            if (request.system) flags = flags or WinBase.ES_SYSTEM_REQUIRED
            if (request.display) flags = flags or WinBase.ES_DISPLAY_REQUIRED
            val previous = runCatching { Kernel32.INSTANCE.SetThreadExecutionState(flags) }.getOrDefault(0)
            DesktopTrackLog.log(
                "power request: " + when {
                    request.display -> "screen and system kept on"
                    request.system -> "system kept awake, screen may turn off"
                    else -> "released"
                } + if (previous == 0) " (Windows refused)" else "",
            )
        }
    }

    /** Follows playback for as long as the caller's scope lives; releases on the way out. */
    suspend fun follow(playing: kotlinx.coroutines.flow.Flow<Boolean>) {
        try {
            combine(playing, DesktopWindowMode.fullScreen, _keepScreen, _preventSleep) { play, full, screen, sleep ->
                requestFor(play, full, screen, sleep)
            }.distinctUntilChanged().collect(::apply)
        } finally {
            apply(Request.NONE)
        }
    }
}
