package com.music.bitchord.desktop.atmosphere

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.lifecycle.compose.LocalLifecycleOwner
import bitchord.desktopapp.generated.resources.Res
import bitchord.desktopapp.generated.resources.logo
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopGpuCache
import com.music.bitchord.desktop.DesktopKeys
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopWindowsFrame
import com.music.bitchord.desktop.consoleBounds
import com.music.bitchord.desktop.rememberDesktopLifecycle
import com.music.bitchord.desktop.rememberMotionPace
import com.music.bitchord.desktop.watchPointer
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Rectangle
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import org.jetbrains.compose.resources.painterResource

private const val KEY_WINDOW = "atmosphere_window"
private const val STEP_MS = 5_000L

internal class Screen(val id: String, val bounds: Rectangle)

internal fun screensNow(): List<Screen> = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { Screen(it.iDstring, it.defaultConfiguration.bounds) }

/** Where a window is to go when the screen it stood on is gone; null while some screen still shows its middle. */
internal fun rescued(window: Rectangle, screens: List<Rectangle>): Rectangle? {
    if (screens.isEmpty() || screens.any { it.contains(window.centerX, window.centerY) }) return null
    return consoleBounds("", screens, screens.first())
}

/** Keys that mean the same in the scene wherever it is. */
internal fun atmosphereKey(event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    atmosphereTouched.value++
    val args = Atmosphere.feed?.invoke()
    return when {
        event.key == Key.Escape && Atmosphere.customizing.value -> { Atmosphere.customizing.value = false; true }
        event.key == Key.Escape -> { Atmosphere.place.value = if (Atmosphere.place.value == AtmospherePlace.FULL) AtmospherePlace.WINDOW else AtmospherePlace.OFF; true }
        DesktopKeys.repeating && event.key != Key.DirectionLeft && event.key != Key.DirectionRight -> false
        event.key == Key.Spacebar -> { args?.onPlayPause?.invoke(); true }
        event.key == Key.F11 -> { Atmosphere.place.value = if (Atmosphere.place.value == AtmospherePlace.FULL) AtmospherePlace.WINDOW else AtmospherePlace.FULL; true }
        args == null -> false
        event.key == Key.DirectionRight && event.isCtrlPressed -> { args.onNext(); true }
        event.key == Key.DirectionLeft && event.isCtrlPressed -> { args.onPrevious(); true }
        event.key == Key.DirectionRight || event.key == Key.DirectionLeft -> {
            args.onSeek((args.position.positionMs + if (event.key == Key.DirectionRight) STEP_MS else -STEP_MS).coerceIn(0L, args.durationMs.coerceAtLeast(0L)))
            true
        }
        else -> false
    }
}

/** Atmosphere apart from Brio's window: on its own, or filling the screen it was asked for on. */
@Composable
internal fun AtmosphereWindow() {
    val place by Atmosphere.place.collectAsState()
    val screen by Atmosphere.screen.collectAsState()
    if (place != AtmospherePlace.WINDOW && place != AtmospherePlace.FULL) return
    // A frame cannot be taken off a window that is shown, so filling the screen is a window without one.
    key(place, screen) { Own(place == AtmospherePlace.FULL, screen) }
}

@Composable
private fun Own(full: Boolean, screen: String) {
    val persistence = remember { DesktopPersistence() }
    val state = remember {
        val screens = screensNow()
        val here = screens.firstOrNull { full && it.id == screen }?.bounds ?: MouseInfo.getPointerInfo()?.device?.defaultConfiguration?.bounds ?: screens.first().bounds
        val bounds = if (full) here else consoleBounds(persistence.string(KEY_WINDOW), screens.map { it.bounds }, here)
        WindowState(position = WindowPosition(bounds.x.dp, bounds.y.dp), size = DpSize(bounds.width.dp, bounds.height.dp))
    }
    Window(
        onCloseRequest = { Atmosphere.place.value = AtmospherePlace.OFF }, state = state, title = "Brio Atmosphere", icon = painterResource(Res.drawable.logo), undecorated = full, resizable = !full,
        onPreviewKeyEvent = { event -> DesktopKeys.spaceFirst(event) { atmosphereTouched.value++; Atmosphere.feed?.invoke()?.onPlayPause?.invoke() } },
        onKeyEvent = ::atmosphereKey,
    ) {
        LaunchedEffect(window) {
            window.background = java.awt.Color.BLACK
            window.contentPane.background = java.awt.Color.BLACK
            if (!full) window.minimumSize = java.awt.Dimension(720, 480)
            DesktopGpuCache.keepLimited(window)
        }
        // shortcut: asked every other second, as nothing tells when a screen is unplugged.
        LaunchedEffect(window) {
            while (true) {
                delay(2_000)
                if (state.isMinimized) continue
                val to = rescued(window.bounds, screensNow().map { it.bounds }) ?: continue
                if (full) { Atmosphere.screen.value = ""; Atmosphere.place.value = AtmospherePlace.WINDOW; return@LaunchedEffect }
                state.position = WindowPosition(to.x.dp, to.y.dp); state.size = DpSize(to.width.dp, to.height.dp)
            }
        }
        if (!full) LaunchedEffect(state) {
            @OptIn(FlowPreview::class)
            snapshotFlow { state.position to state.size }.debounce(600).collect { (at, size) ->
                if (at is WindowPosition.Absolute && !state.isMinimized) persistence.saveString(KEY_WINDOW, listOf(at.x.value, at.y.value, size.width.value, size.height.value).joinToString(",") { it.roundToInt().toString() })
            }
        }
        val animations by DesktopAppearanceSettings.animations.collectAsState()
        CompositionLocalProvider(
            LocalLifecycleOwner provides rememberDesktopLifecycle(onScreen = !state.isMinimized),
            LocalReduceMotion provides (!animations || DesktopWindowsFrame.animationsOff()),
            LocalMotionPace provides rememberMotionPace(window),
        ) { AtmosphereStage(Modifier.watchPointer()) }
    }
}
