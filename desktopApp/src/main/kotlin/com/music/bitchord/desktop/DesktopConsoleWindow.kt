package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.lifecycle.compose.LocalLifecycleOwner
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.logo
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.desktop.refined.SettingsChoice
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.LocalMotionPace
import kotlinx.coroutines.flow.debounce
import org.jetbrains.compose.resources.painterResource
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Rectangle
import kotlin.math.roundToInt

/** Brio Reference's equalizer page: the same settings, in the look the listener chose. */
@Composable
internal fun EqualizerFacePage(onPipeline: () -> Unit) {
    val face by DesktopConsole.face.collectAsState()
    val place by DesktopConsole.place.collectAsState()
    SideEffect { DesktopConsole.openPipeline = onPipeline }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, top = 14.dp, end = 22.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            SettingsChoice(EqualizerFace.entries, face, DesktopConsole::setFace) { it.label }
            // The one face without a key for it.
            if (face == EqualizerFace.ANALOG) PresetAndProfileRow(Modifier, presets = false)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                face == EqualizerFace.MODERN -> DesktopEqualizerDialog(onDismiss = {})
                face == EqualizerFace.ANALOG -> FittedFace(AnalogEqualizer, 640.dp)
                place != ConsolePlace.PAGE -> Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    Text("The console is open in its own window.", color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
                    DialogAction("Put it back here", { DesktopConsole.place.value = ConsolePlace.PAGE })
                }
                else -> FittedFace(SignatureConsole, 860.dp)
            }
        }
    }
}

/** As large as there is room for; below [least] it is moved about rather than made too small to read. */
@Composable
private fun FittedFace(machine: ConsoleMachine, least: Dp, inset: Dp = 16.dp) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val width = minOf(maxWidth - inset * 2, (maxHeight - inset * 2) * (machine.viewWidth / machine.viewHeight)).coerceAtLeast(least)
    Box(Modifier.horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState()).padding(inset)) { ConsoleFace(machine, width) }
}

/** The console in a window of its own, which can stand on another monitor or fill it. Brio's one engine plays on. */
@Composable
internal fun DesktopConsoleWindow() {
    val place by DesktopConsole.place.collectAsState()
    if (place == ConsolePlace.PAGE) return
    // A frame cannot be taken off a window that is shown, so filling the screen is a window without one.
    key(place) { ConsoleWindow(place == ConsolePlace.FULL_SCREEN) }
}

private const val KEY_WINDOW = "console_window"

/** The remembered window, if some of a screen still shows it. */
internal fun consoleBounds(saved: String, screens: List<Rectangle>, pointer: Rectangle): Rectangle {
    val at = saved.split(',').mapNotNull { it.trim().toIntOrNull() }.takeIf { it.size == 4 && it[2] >= 400 && it[3] >= 300 }?.let { Rectangle(it[0], it[1], it[2], it[3]) }
    if (at != null && screens.any { it.contains(at.centerX, at.centerY) }) return at
    val width = minOf(1_240, pointer.width * 9 / 10)
    val height = minOf(820, pointer.height * 85 / 100)
    return Rectangle(pointer.x + (pointer.width - width) / 2, pointer.y + (pointer.height - height) / 2, width, height)
}

@Composable
private fun ConsoleWindow(full: Boolean) {
    val persistence = remember { DesktopPersistence() }
    val state = remember {
        val screens = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
        // Where the key was pressed.
        val here = MouseInfo.getPointerInfo()?.device?.defaultConfiguration?.bounds ?: screens.first()
        val bounds = if (full) here else consoleBounds(persistence.string(KEY_WINDOW), screens, here)
        WindowState(position = WindowPosition(bounds.x.dp, bounds.y.dp), size = DpSize(bounds.width.dp, bounds.height.dp))
    }
    val back = { DesktopConsole.place.value = ConsolePlace.PAGE }
    Window(
        onCloseRequest = back, state = state, title = "Brio Signature Console", icon = painterResource(Res.drawable.logo), undecorated = full, resizable = !full,
        onPreviewKeyEvent = { event -> DesktopKeys.spaceFirst(event) { DesktopMiniPlayer.link.value?.controls?.playPause?.invoke() } },
        onKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown || DesktopKeys.repeating) return@Window false
            when (event.key) {
                Key.Escape -> if (full) { DesktopConsole.place.value = ConsolePlace.WINDOW; true } else false
                Key.F11 -> { DesktopConsole.place.value = if (full) ConsolePlace.WINDOW else ConsolePlace.FULL_SCREEN; true }
                Key.Spacebar -> { DesktopMiniPlayer.link.value?.controls?.playPause?.invoke(); true }
                else -> false
            }
        },
    ) {
        LaunchedEffect(window) {
            window.background = java.awt.Color.BLACK
            window.contentPane.background = java.awt.Color.BLACK
            if (!full) window.minimumSize = java.awt.Dimension(720, 500)
            DesktopGpuCache.keepLimited(window)
        }
        if (!full) LaunchedEffect(state) {
            @OptIn(kotlinx.coroutines.FlowPreview::class)
            snapshotFlow { state.position to state.size }.debounce(600).collect { (at, size) ->
                if (at is WindowPosition.Absolute && !state.isMinimized) {
                    persistence.saveString(KEY_WINDOW, listOf(at.x.value, at.y.value, size.width.value, size.height.value).joinToString(",") { it.roundToInt().toString() })
                }
            }
        }
        val animations by DesktopAppearanceSettings.animations.collectAsState()
        CompositionLocalProvider(
            LocalLifecycleOwner provides rememberDesktopLifecycle(onScreen = !state.isMinimized),
            LocalReduceMotion provides (!animations || DesktopWindowsFrame.animationsOff()),
            LocalMotionPace provides rememberMotionPace(window),
        ) {
            MaterialTheme(colorScheme = desktopColorScheme(), typography = desktopTypography()) {
                Box(Modifier.fillMaxSize().watchPointer().background(Color(0xFF0B0B0C))) { FittedFace(SignatureConsole, 860.dp, inset = 8.dp) }
                // Asked where it was pressed.
                DesktopLouderQuestion()
            }
        }
    }
}
