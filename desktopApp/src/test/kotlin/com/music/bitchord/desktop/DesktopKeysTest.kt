package com.music.bitchord.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.InternalComposeUiApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class DesktopKeysTest {
    private fun down(key: Key, at: Long) = DesktopKeys.watch(KeyEvent(key, KeyEventType.KeyDown), at)
    private fun up(key: Key, at: Long) = DesktopKeys.watch(KeyEvent(key, KeyEventType.KeyUp), at)

    @Test
    fun `a key held down counts once`() {
        val start = 1_000_000L
        val presses = (0..20).count { down(Key.Spacebar, start + if (it == 0) 0 else 500L + it * 33); !DesktopKeys.repeating }
        assertEquals(1, presses)
        up(Key.Spacebar, start + 1_300)
        down(Key.Spacebar, start + 1_350)
        assertFalse(DesktopKeys.repeating, "let go of and pressed again is a new press, however quick")
        down(Key.A, start + 1_400)
        down(Key.Spacebar, start + 1_450)
        assertFalse(DesktopKeys.repeating, "another key came between")
        down(Key.Spacebar, start + 9_000)
        assertFalse(DesktopKeys.repeating, "its release was never heard, over another program")
        up(Key.Spacebar, start + 9_050)
    }

    @Test
    fun `Space in a window of its own pauses once and leaves the ring, menus and typing alone`() {
        var presses = 0
        fun space(type: KeyEventType) = DesktopKeys.spaceFirst(KeyEvent(Key.Spacebar, type)) { presses++ }
        DesktopKeys.tabbing = false
        assertTrue(space(KeyEventType.KeyDown), "the button last clicked must not hear it")
        assertTrue(space(KeyEventType.KeyDown) && space(KeyEventType.KeyUp))
        assertEquals(1, presses, "held down is one press")
        listOf(DesktopKeys.menus, DesktopKeys.typing).forEach { busy ->
            busy.incrementAndGet()
            try { assertFalse(space(KeyEventType.KeyDown)) } finally { busy.decrementAndGet() }
            space(KeyEventType.KeyUp)
        }
        DesktopKeys.tabbing = true
        try { assertFalse(space(KeyEventType.KeyDown)) } finally { DesktopKeys.tabbing = false }
        space(KeyEventType.KeyUp)
        assertEquals(1, presses)
    }

    @Test
    fun `Tab says the keyboard is moving focus`() {
        DesktopKeys.tabbing = false
        down(Key.Spacebar, 5_000)
        assertFalse(DesktopKeys.tabbing)
        down(Key.Tab, 6_000)
        assertTrue(DesktopKeys.tabbing)
        DesktopKeys.tabbing = false
    }
}
