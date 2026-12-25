package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopDestination
import com.music.bitchord.desktop.DesktopKeys
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopSettingsPage
import com.music.bitchord.desktop.desktopColorScheme
import com.music.bitchord.desktop.desktopTypography
import com.music.bitchord.desktop.workspace.BrioWorkspace
import com.music.bitchord.desktop.workspace.Workspaces
import java.util.concurrent.Executors
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class WorkspaceMenuTest {
    private val node = Preferences.userRoot().node("brio-switcher-test-${System.nanoTime()}")
    private val spaces = Workspaces(DesktopPersistence(node), false)

    @AfterTest
    fun clean() = node.removeNode()

    /** The logo in a corner of a small window, with a mouse, a keyboard and a clock of its own. */
    private inner class Window(val scene: ImageComposeScene, val before: Int) {
        var clock = 0L
        suspend fun frames(count: Int) = repeat(count) { clock += 16_666_667L; yield(); scene.render(clock); yield() }
        fun click(x: Int, y: Int) {
            val at = Offset(x.toFloat(), y.toFloat())
            scene.sendPointerEvent(PointerEventType.Move, at)
            scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary, buttons = PointerButtons(isPrimaryPressed = true))
            scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
        }
        fun key(key: Key, alt: Boolean = false) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isAltPressed = alt))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isAltPressed = alt))
        }
        val up get() = DesktopKeys.menus.get() - before
    }

    private fun window(choose: (BrioWorkspace) -> Unit = spaces::open, test: suspend Window.() -> Unit) {
        Executors.newSingleThreadExecutor { Thread(it, "scene").apply { isDaemon = true } }.asCoroutineDispatcher().use { lane ->
            runBlocking(lane) {
                val before = DesktopKeys.menus.get()
                val scene = ImageComposeScene(520, 620, Density(1f), coroutineContext = lane) {
                    MaterialTheme(desktopColorScheme(DesktopLook.REFINED), typography = desktopTypography()) {
                        CompositionLocalProvider(LocalContentColor provides BrioTokens().text) {
                            Box(Modifier.fillMaxSize().background(BrioTokens().ground).padding(16.dp)) { WorkspaceSwitcher(WorkspaceSwitch(spaces.current, spaces, choose), 196.dp) }
                        }
                    }
                }
                try {
                    Window(scene, before).run { frames(3); test() }
                } finally {
                    scene.close()
                }
            }
        }
    }

    @Test
    fun `every row arrives in order and all are there within 300 ms`() {
        assertTrue(rowArrival(0.2f, 0) > rowArrival(0.2f, 2) && rowArrival(0.2f, 2) > rowArrival(0.2f, 4))
        assertEquals(0f, rowArrival(0f, 0))
        for (row in 0..BrioWorkspace.entries.size) assertEquals(1f, rowArrival(1f, row), 0.001f)
        assertTrue(BrioMotion.SWITCHER_ROWS in 180..300 && BrioMotion.SWITCHER_OUT in 180..300 && BrioMotion.WORKSPACE in 180..300)
        assertEquals(listOf(0, 5, 0, 4), listOf(stepRow(-1, 1, 6), stepRow(-1, -1, 6), stepRow(5, 1, 6), stepRow(5, -1, 6)))
    }

    @Test
    fun `arrows and enter choose, escape and a click outside only close`() = window {
        click(60, 34); frames(25)
        assertEquals(1, up)
        repeat(3) { key(Key.DirectionDown); frames(1) }
        key(Key.Enter); frames(25)
        assertEquals(BrioWorkspace.METADATA, spaces.current)
        assertEquals(0, up)
        click(60, 34); frames(25)
        key(Key.Escape); frames(25)
        assertEquals(0, up)
        click(60, 34); frames(25)
        assertEquals(1, up)
        click(480, 600); frames(25)
        assertEquals(0, up)
        assertEquals(BrioWorkspace.METADATA, spaces.current)
    }

    @Test
    fun `opened and closed in a hurry it always ends as it was last asked`() = window {
        // From one frame between two actions, long before either movement is over, to a good many.
        for (gap in listOf(1, 2, 3, 5, 9)) {
            repeat(6) { click(60, 34); frames(gap); key(Key.Escape); frames(gap) }
            frames(25)
            assertEquals(0, up, "closed, $gap frames apart")
            click(60, 34); frames(25)
            assertEquals(1, up, "opens again after $gap frames apart")
            key(Key.Escape); frames(25)
        }
        assertEquals(BrioWorkspace.BRIO, spaces.current)
    }

    @Test
    fun `workspaces are ordered and hidden from the keyboard, and hiding the open one goes to brio`() = window {
        spaces.open(BrioWorkspace.STUDIO)
        click(60, 34); frames(25)
        key(Key.MoveEnd); key(Key.Enter); frames(25)
        repeat(2) { key(Key.DirectionDown); frames(1) }
        key(Key.DirectionDown, alt = true); frames(25)
        assertEquals(listOf(BrioWorkspace.BRIO, BrioWorkspace.METADATA, BrioWorkspace.STUDIO), spaces.order.take(3))
        key(Key.Spacebar); frames(25)
        assertEquals(BrioWorkspace.BRIO, spaces.current)
        assertTrue(BrioWorkspace.STUDIO !in spaces.shown)
        // Escape goes back to the list first, and closes from there.
        key(Key.Escape); frames(25)
        assertEquals(1, up)
        key(Key.Escape); frames(25)
        assertEquals(0, up)
    }

    @Test
    fun `a row dragged by its handle lands where it is let go`() = window {
        click(60, 34); frames(25)
        key(Key.MoveEnd); key(Key.Enter); frames(25)
        // The list starts under the logo: 6 of edge, 40 of heading, 11 of line, then rows of 54.
        val top = 16 + 38 + 6 + 6 + 40 + 11
        val x = 304f + 16 - 6 - 22
        val from = top + 54 * 4 + 27f
        scene.sendPointerEvent(PointerEventType.Move, Offset(x, from))
        scene.sendPointerEvent(PointerEventType.Press, Offset(x, from), button = PointerButton.Primary, buttons = PointerButtons(isPrimaryPressed = true))
        repeat(12) { scene.sendPointerEvent(PointerEventType.Move, Offset(x, from - 54 * 3 * (it + 1) / 12f), buttons = PointerButtons(isPrimaryPressed = true)); frames(1) }
        scene.sendPointerEvent(PointerEventType.Release, Offset(x, from - 54 * 3), button = PointerButton.Primary)
        frames(25)
        assertEquals(listOf(BrioWorkspace.BRIO, BrioWorkspace.REFERENCE, BrioWorkspace.STUDIO, BrioWorkspace.METADATA, BrioWorkspace.RESOLVE), spaces.order)
    }

    @Test
    fun `of many changes in a row the last one counts`() = Executors.newSingleThreadExecutor { Thread(it, "scene").apply { isDaemon = true } }.asCoroutineDispatcher().use { lane ->
        runBlocking(lane) {
            var shown by mutableStateOf(BrioWorkspace.BRIO)
            var change: (BrioWorkspace) -> Unit = {}
            val scene = ImageComposeScene(300, 200, Density(1f), coroutineContext = lane) {
                val fade = rememberPictureFade("test")
                val scope = rememberCoroutineScope()
                change = { next -> fade.change(scope, true, BrioMotion.WORKSPACE) { shown = next } }
                Box(Modifier.fillMaxSize().then(fade.modifier)) { BrioWordmark(shown, 196.dp, BrioTokens().text) }
            }
            try {
                var clock = 0L
                suspend fun frames(count: Int) = repeat(count) { clock += 16_666_667L; yield(); scene.render(clock); delay(2) }
                frames(3)
                for (gap in listOf(0, 1, 2, 4, 10)) {
                    for (next in BrioWorkspace.entries + BrioWorkspace.entries.reversed() + BrioWorkspace.METADATA) { change(next); frames(gap) }
                    frames(30)
                    assertEquals(BrioWorkspace.METADATA, shown, "$gap frames apart")
                    change(BrioWorkspace.BRIO); frames(30)
                    assertEquals(BrioWorkspace.BRIO, shown)
                }
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun `the switcher draws in every look`() {
        for (look in listOf(DesktopLook.REFINED, DesktopLook.LIQUID_GLASS, DesktopLook.GRAPHITE, DesktopLook.PORCELAIN)) {
            val tokens = if (look == DesktopLook.REFINED) BrioTokens() else studioTokens(look, StudioStyle(), solid = true)
            val png = refinedPicture("switcher-${look.name.lowercase()}", 700, 400) {
                CompositionLocalProvider(LocalBrioTokens provides tokens) {
                    Row(Modifier.fillMaxSize().background(tokens.ground).padding(24.dp)) {
                        WorkspacePanel(WorkspaceSwitch(BrioWorkspace.REFERENCE, spaces) {}, { 1f }, {})
                        Box(Modifier.padding(start = 24.dp)) { WorkspacePanel(WorkspaceSwitch(BrioWorkspace.REFERENCE, spaces) {}, { 1f }, {}, startManaging = true) }
                    }
                }
            }
            assertTrue(png.size > 10_000)
        }
    }

    @Test
    fun `reference opens the audio pages settings opens`() {
        assertEquals(DesktopDestination.REFERENCE_ANALYSIS, referencePageOf(DesktopSettingsPage.ANALYSIS))
        assertEquals(DesktopDestination.REFERENCE_DEVICE, referencePageOf(DesktopSettingsPage.DEVICE_INFO))
        assertNull(referencePageOf(DesktopSettingsPage.LICENSES))
    }
}
