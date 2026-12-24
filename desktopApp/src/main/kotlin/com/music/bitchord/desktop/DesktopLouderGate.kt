package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.DesktopAlert
import com.music.bitchord.desktop.refined.DialogAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Asks before anything that would make the music suddenly louder. Every way of turning on exclusive
 * output or Pure Mode goes through here; what is not louder happens at once.
 */
internal object DesktopLouderGate {
    class Question(val title: String, val lines: List<String>, val confirm: String = "Continue", val act: () -> Unit)

    val question = MutableStateFlow<Question?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** [reasons] may ask Windows about the device, so it never runs on the UI thread. */
    fun ask(title: String, reasons: () -> List<DesktopPureMode.Louder>, act: () -> Unit) {
        scope.launch {
            val found = runCatching(reasons).getOrDefault(emptyList())
            if (found.isEmpty()) act() else question.value = Question(
                title,
                listOf("The music may get louder:") +
                    found.map { "• ${it.reason}${it.db?.let { db -> ", about ${"%.0f".format(db)} dB" } ?: ""}." } +
                    "Turn Brio's own volume down first if you are listening on headphones.",
                act = act,
            )
        }
    }

    /** DoP is only ever turned on by someone who says their DAC reads it: nothing here can check. */
    fun setDopUpTo(times: Int) {
        if (times <= DesktopAudioDevices.dopUpTo.value) return DesktopAudioDevices.setDopUpTo(times)
        val device = DesktopAudioDevices.selected.value
        question.value = Question(
            "Does this DAC take DSD$times over DoP?",
            listOf(
                "${DesktopAudioDevices.label()} must say so in its manual. Windows cannot tell Brio, and Brio has not been tested with a real DAC yet.",
                "A device that does not read DoP plays it as hiss. Turn your amplifier or headphones down before the first song.",
                "DSD leaves at full level: Brio's volume must stay at 100%, and volume leveling, the equalizer and other effects do not apply. Moving Brio's volume goes back to PCM.",
            ),
            "Yes, turn on DoP",
        ) { if (DesktopAudioDevices.selected.value == device) DesktopAudioDevices.setDopUpTo(times) }
    }

    fun setPureMode(on: Boolean) {
        if (!on) return DesktopPureMode.set(false)
        ask("Turn on Pure Mode?", { pureReasons(DesktopAudioDevices.selected.value) }) { DesktopPureMode.set(true) }
    }

    fun pureReasons(device: String): List<DesktopPureMode.Louder> {
        val now = DesktopPlayerHost.readPipeline()
        return DesktopPureMode.louder(
            now.levelingDb, now.equalizerPreampDb ?: 0f,
            if (DesktopPlatform.isWindows) DesktopWindowsAudio.details(device) else null,
            now.device?.exclusive == true && device == DesktopAudioDevices.selected.value,
        )
    }

    fun setExclusive(on: Boolean) {
        if (!on) return DesktopAudioDevices.setExclusive(false)
        ask("Turn on WASAPI Exclusive?", { lost(DesktopAudioDevices.selected.value) }) { DesktopAudioDevices.setExclusive(true) }
    }

    fun select(id: String) {
        if (!DesktopAudioDevices.opensExclusive(id) || id == DesktopAudioDevices.selected.value) return DesktopAudioDevices.select(id)
        ask("Play through this device?", { lost(id) }) { DesktopAudioDevices.select(id) }
    }

    private fun lost(id: String) = listOfNotNull(DesktopPureMode.windowsVolumeLost(DesktopWindowsAudio.details(id)))
}

/** The question itself, over whatever is on screen. */
@Composable
internal fun DesktopLouderQuestion() {
    val asked = DesktopLouderGate.question.collectAsState().value ?: return
    fun close() { DesktopLouderGate.question.value = null }
    DesktopAlert(
        onDismissRequest = ::close,
        title = { Text(asked.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                asked.lines.forEach { Text(it) }
            }
        },
        confirmButton = { DialogAction(asked.confirm, { close(); asked.act() }, primary = true) },
        dismissButton = { DialogAction(DesktopStrings["cancel", "Cancel"], ::close) },
    )
}
