@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioEngineConfigurationChangeNotification
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionMediaServicesWereResetNotification
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.AVFAudio.setActive
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber

/**
 * The app's place among the phone's other sounds. That the session has to be active before the engine starts, off the main
 * thread, and what to do at each interruption was learned from the BitChord Apple app (GPL-3.0, see NOTICE).
 */
internal class SoundSession(
    /** A call or an alarm took the speaker; the second is true when the phone says to go on afterwards. */
    val interrupted: (began: Boolean, goOn: Boolean) -> Unit,
    /** Headphones were pulled out: music must not go on through the speaker. */
    val unplugged: () -> Unit,
    /** The engine stopped by itself, because the output changed or iOS started its sound service again. */
    val stopped: (rebuild: Boolean) -> Unit,
) {
    private val session = AVAudioSession.sharedInstance()

    init {
        on(AVAudioSessionInterruptionNotification) {
            val began = it.number(AVAudioSessionInterruptionTypeKey) == AVAudioSessionInterruptionTypeBegan
            interrupted(began, !began && (it.number(AVAudioSessionInterruptionOptionKey) ?: 0u) and AVAudioSessionInterruptionOptionShouldResume != 0uL)
        }
        on(AVAudioSessionRouteChangeNotification) { if (it.number(AVAudioSessionRouteChangeReasonKey) == AVAudioSessionRouteChangeReasonOldDeviceUnavailable) unplugged() }
        on(AVAudioEngineConfigurationChangeNotification) { stopped(false) }
        on(AVAudioSessionMediaServicesWereResetNotification) { stopped(true) }
    }

    fun ready() {
        asked("The sound session was refused") { session.setCategory(AVAudioSessionCategoryPlayback, it) }
        asked("The sound session did not start") { session.setActive(true, it) }
    }

    private fun on(name: String?, act: (NSNotification) -> Unit) {
        NSNotificationCenter.defaultCenter.addObserverForName(name, null, null) { it?.let(act) }
    }
    private fun NSNotification.number(key: String?) = (userInfo?.get(key) as? NSNumber)?.unsignedLongLongValue
}
