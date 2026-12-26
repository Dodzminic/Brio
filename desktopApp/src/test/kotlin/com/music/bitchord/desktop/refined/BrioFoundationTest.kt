package com.music.bitchord.desktop.refined

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import com.music.bitchord.ui.components.LocalReduceMotion
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopPersistence
import java.io.File
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

class BrioFoundationTest {

    // A node of its own, so the listener's settings are never read or written.
    private val node = Preferences.userRoot().node("brio-refined-test-${System.nanoTime()}")

    @AfterTest
    fun cleanUp() = node.removeNode()

    @Test
    fun `Refined is the look until Original is chosen, and the choice is kept`() {
        val store = DesktopPersistence(node)
        assertEquals(DesktopLook.REFINED, DesktopLook.saved(store))
        store.saveString(DesktopAppearanceSettings.KEY_LOOK, DesktopLook.ORIGINAL.name)
        assertEquals(DesktopLook.ORIGINAL, DesktopLook.saved(DesktopPersistence(node)))
        store.saveString(DesktopAppearanceSettings.KEY_LOOK, "SOMETHING_NEWER")
        assertEquals(DesktopLook.REFINED, DesktopLook.saved(store))
    }

    @Test
    fun `text stays readable on every surface`() {
        val t = BrioTokens()
        for (ground in listOf(t.ground, t.panel, t.raised)) for (ink in listOf(t.text, t.textSoft, t.textDim)) {
            assertTrue(contrast(ink, ground) >= 4.5f, "$ink on $ground is ${contrast(ink, ground)}")
        }
        assertTrue(contrast(t.onAccent, t.accent) >= 7f)
    }

    @Test
    fun `reduced motion changes at once`() {
        assertIs<SnapSpec<Float>>(BrioMotion.spec<Float>(BrioMotion.PAGE, still = true))
        assertEquals(BrioMotion.PAGE, assertIs<TweenSpec<Float>>(BrioMotion.spec<Float>(BrioMotion.PAGE, still = false)).durationMillis)
    }

    private val menu = listOf(
        BrioMenuEntry.Header("Sort"),
        BrioMenuEntry.Item("Album"),
        BrioMenuEntry.Item("Artist", enabled = false),
        BrioMenuEntry.Divider,
        BrioMenuEntry.Item("Added"),
        BrioMenuEntry.Item("Title"),
    )

    @Test
    fun `arrow keys skip what cannot be chosen, and wrap`() {
        assertEquals(1, menu.step(-1, 1))
        assertEquals(4, menu.step(1, 1))
        assertEquals(1, menu.step(5, 1))
        assertEquals(5, menu.step(-1, -1))
        assertEquals(5, menu.step(1, -1))
        assertEquals(-1, listOf(BrioMenuEntry.Divider).step(-1, 1))
        assertEquals(-1, emptyList<BrioMenuEntry>().step(-1, 1))
    }

    @Test
    fun `typing a name finds it`() {
        assertEquals(1, menu.jump("a", -1))
        assertEquals(4, menu.jump("a", 1))
        assertEquals(1, menu.jump("a", 4))
        assertEquals(4, menu.jump("ad", 4))
        assertEquals(-1, menu.jump("z", 1))
        assertEquals(-1, menu.jump("art", -1), "a row that is off is not landed on")
    }

    @Test
    fun `a menu never leaves the window`() {
        val window = IntSize(900, 600)
        val size = IntSize(220, 300)
        assertEquals(IntOffset(100, 146), menuPlace(IntRect(100, 100, 140, 140), window, size, 12, false).at)
        for (x in listOf(0, 400, 880)) for (y in listOf(0, 300, 580)) for (end in listOf(true, false)) {
            val at = menuPlace(IntRect(x, y, x + 20, y + 20), window, size, 12, end).at
            assertTrue(at.x >= 12 && at.y >= 12 && at.x + 220 <= 888 && at.y + 300 <= 588, "$x,$y gave $at")
        }
        // A short list with a long one behind it opens on the side the long one needs.
        val low = IntRect(100, 400, 140, 440)
        assertEquals(1f, menuPlace(low, window, IntSize(220, 100), 12, false, grows = 300).origin.pivotFractionY)
        assertEquals(menuPlace(low, window, IntSize(220, 100), 12, false, 300).at.y + 100, menuPlace(low, window, size, 12, false, 300).at.y + 300)
        // Low on the window it opens upward, and grows from its foot.
        assertEquals(1f, menuPlace(IntRect(100, 550, 140, 590), window, size, 12, false).origin.pivotFractionY)
    }

    @Test
    fun `a long menu keeps to the side of its button, at every scaling`() {
        for (scale in listOf(1f, 1.25f, 1.5f, 2f)) for (window in listOf(IntSize(720, 500), IntSize(1_280, 800), IntSize(2_560, 1_440))) {
            val margin = (12 * scale).toInt()
            for (y in listOf(margin, window.height / 2, window.height - margin - 30)) {
                val button = IntRect(100, y, 200, y + 30)
                val room = menuRoom(button, window, margin, (180 * scale).toInt())
                assertTrue(room in 1..window.height - 2 * margin, "$window at $scale: $room")
                val place = menuPlace(button, window, IntSize(220, room), margin, false).at
                assertTrue(place.y >= margin && place.y + room <= window.height - margin, "$window at $scale: $place")
                // Where a side holds more than the least, the button stays in sight.
                if (room > (180 * scale).toInt()) assertTrue(place.y >= button.bottom || place.y + room <= button.top, "$window at $scale covers its button")
            }
        }
    }

    @Test
    fun `the arrows land on a slider only while it is there`() {
        fun with(visible: Boolean) = listOf(BrioMenuEntry.Item("Wave"), BrioMenuEntry.Slider("Speed", "Speed", 0.5f, visible, {}) {}, BrioMenuEntry.Note("About"))
        assertEquals(1, with(true).step(0, 1))
        assertEquals(0, with(false).step(0, 1))
        assertEquals(0, with(true).step(1, 1), "a note is passed over")
    }

    @Test
    fun `a menu eases in and out, can be asked for again halfway, and stands at once without animations`() {
        for (still in listOf(false, true)) for (hardware in listOf(false, true)) {
            var open by mutableStateOf(false)
            val scene = ImageComposeScene(400, 400, Density(1f)) {
                CompositionLocalProvider(LocalReduceMotion provides still) {
                    Box(Modifier.padding(40.dp).size(80.dp, 30.dp)) { BrioMenu(open, { open = false }, hardware = hardware) { menu } }
                }
            }
            try {
                var now = 0L
                fun after(ms: Int): List<Byte> { repeat(ms / 10) { now += 10_000_000L; scene.render(now) }; return scene.render(now).toComposeImageBitmap().toPixelMap().buffer.map { it.toByte() } }
                fun toggle(to: Boolean) { open = to; Snapshot.sendApplyNotifications() }
                val empty = after(50)
                toggle(true)
                val halfway = after(60)
                val up = after(400)
                assertEquals(still, halfway == up, "halfway in")
                assertEquals(up, after(500), "nothing moves once it is up")
                toggle(false)
                assertEquals(still, after(60) == empty, "halfway out")
                toggle(true)
                assertEquals(up, after(400), "asked for again before it had gone")
                toggle(false); after(20); toggle(true); after(20); toggle(false)
                assertEquals(empty, after(400), "gone after hurried clicks")
            } finally { scene.close() }
        }
    }

    @Test
    fun `the menu draws`() {
        val scene = ImageComposeScene(320, 330, Density(1f)) {
            Box(Modifier.fillMaxSize().background(BrioTokens().ground).padding(24.dp)) {
                BrioMenuPanel(
                    listOf(
                        BrioMenuEntry.Header("Playlist"),
                        BrioMenuEntry.Item("Title (A–Z)", selected = true),
                        BrioMenuEntry.Item("Recently added"),
                        BrioMenuEntry.Divider,
                        BrioMenuEntry.Item("Download all", Icons.Rounded.Download, value = "48"),
                        BrioMenuEntry.Item("Sleep timer", submenu = menu),
                        BrioMenuEntry.Item("Delete", Icons.Rounded.Delete, destructive = true),
                    ),
                    onDismiss = {},
                )
            }
        }
        try {
            repeat(20) { scene.render(it * 32_000_000L) }
            val png = scene.render(700_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
            File("build/refined").mkdirs()
            File("build/refined/menu.png").writeBytes(png)
            assertTrue(png.size > 3_000, "something was drawn")
        } finally {
            scene.close()
        }
    }
}
