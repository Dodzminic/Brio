@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.ios

import com.music.bitchord.ui.player.AudioOutputDevice
import com.music.bitchord.ui.player.AudioOutputKind
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionPortBluetoothA2DP
import platform.AVFAudio.AVAudioSessionPortBluetoothHFP
import platform.AVFAudio.AVAudioSessionPortBluetoothLE
import platform.AVFAudio.AVAudioSessionPortBuiltInReceiver
import platform.AVFAudio.AVAudioSessionPortBuiltInSpeaker
import platform.AVFAudio.AVAudioSessionPortDescription
import platform.AVFAudio.AVAudioSessionPortHDMI
import platform.AVFAudio.AVAudioSessionPortHeadphones
import platform.AVFAudio.AVAudioSessionPortLineOut
import platform.AVFAudio.AVAudioSessionPortUSBAudio
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.currentRoute
import platform.AVFAudio.sampleRate
import platform.AVKit.AVRoutePickerView
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIButton
import platform.UIKit.UIControlEventTouchUpInside

/** Where the sound goes. iOS tells an app what is in use now and keeps the choice to its own list, which [choose] opens. */
internal object Outputs {
    private const val OTHERS = -1
    val list = MutableStateFlow(read())
    val current get() = list.value.firstOrNull { it.isActive }
    /** What the phone's own output runs at, as iOS reports it. */
    val sessionRate: Int? get() = AVAudioSession.sharedInstance().sampleRate.toInt().takeIf { it > 0 }

    fun start() { NSNotificationCenter.defaultCenter.addObserverForName(AVAudioSessionRouteChangeNotification, null, platform.Foundation.NSOperationQueue.mainQueue) { _ -> list.value = read() } }

    private fun read(): List<AudioOutputDevice> = AVAudioSession.sharedInstance().currentRoute.outputs.filterIsInstance<AVAudioSessionPortDescription>().mapIndexed { at, port ->
        AudioOutputDevice(at, port.portName, when (port.portType) {
            AVAudioSessionPortBuiltInSpeaker, AVAudioSessionPortBuiltInReceiver -> AudioOutputKind.PHONE
            AVAudioSessionPortHeadphones, AVAudioSessionPortLineOut -> AudioOutputKind.WIRED
            AVAudioSessionPortUSBAudio -> AudioOutputKind.USB
            AVAudioSessionPortBluetoothA2DP, AVAudioSessionPortBluetoothLE, AVAudioSessionPortBluetoothHFP -> AudioOutputKind.BLUETOOTH
            AVAudioSessionPortHDMI -> AudioOutputKind.HDMI
            else -> AudioOutputKind.OTHER
        }, isActive = true)
    } + AudioOutputDevice(OTHERS, "Speakers and headphones", AudioOutputKind.OTHER)

    /** Apple's list of speakers and headphones has no other way to be opened than its button. */
    fun choose() = AVRoutePickerView().subviews.filterIsInstance<UIButton>().forEach { it.sendActionsForControlEvents(UIControlEventTouchUpInside) }
}
