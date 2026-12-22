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
    class Question(val title: String, val reasons: List<DesktopPureMode.Louder>, val act: () -> Unit)

    val question = MutableStateFlow<Question?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** [reasons] may ask Windows about the device, so it never runs on the UI thread. */
    fun ask(title: String, reasons: () -> List<DesktopPureMode.Louder>, act: () -> Unit) {
        scope.launch {
            val found = runCatching(reasons).getOrDefault(emptyList())
            if (found.isEmpty()) act() else question.value = Question(title, found, act)
        }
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
                Text("The music may get louder:")
                asked.reasons.forEach { Text("• ${it.reason}${it.db?.let { db -> ", about ${"%.0f".format(db)} dB" } ?: ""}.") }
                Text("Turn Brio's own volume down first if you are listening on headphones.")
            }
        },
        confirmButton = { DialogAction("Continue", { close(); asked.act() }, primary = true) },
        dismissButton = { DialogAction(DesktopStrings["cancel", "Cancel"], ::close) },
    )
}
