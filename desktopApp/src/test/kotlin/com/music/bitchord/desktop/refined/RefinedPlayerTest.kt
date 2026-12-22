package com.music.bitchord.desktop.refined

import kotlin.test.assertEquals
import com.music.bitchord.desktop.desktopTypography
import com.music.bitchord.desktop.desktopColorScheme
import com.music.bitchord.desktop.DesktopQueue
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.data.model.QueueTier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAppUiHost
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.desktop.DesktopRepeatMode
import com.music.bitchord.desktop.DesktopSidePanel
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.player.PlayerPlatform
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class RefinedPlayerTest {
    @BeforeTest
    fun host() {
        PlayerPlatform.install(DesktopPlayerHost)
        AppUi.install(DesktopAppUiHost)
    }

    @AfterTest
    fun quiet() {
        NerdStats.current.value = null
    }

    private fun song(i: Int, title: String = "Song $i") = Song("id$i", title, "Artist $i", null, durationText = "3:%02d".format(i % 60))

    private fun args(title: String, loading: Boolean = false, on: Boolean = true) = RefinedPlayerBarArgs(
        song(1, title), false, true, loading, true, true, { 83_000L }, 245_000, 0.6f, on, if (on) DesktopRepeatMode.ONE else DesktopRepeatMode.OFF,
        DesktopSidePanel.QUEUE.takeIf { on }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
    )

    @Composable
    private fun Bar(args: RefinedPlayerBarArgs) = Box(Modifier.fillMaxSize().background(BrioTokens().panel)) { RefinedPlayerBar(args) }

    private val flac = NerdStats.Snapshot("audio/flac", 980, 44_100, 2, 16, mediaId = "id1")

    @Test
    fun `the bar fits from the narrowest wide window up`() {
        NerdStats.current.value = flac
        for (width in listOf(980, 1280, 1920)) {
            assertTrue(refinedPicture("bar-$width", width, 84) { Bar(args("Sa Dulo ng Mundo na may napakahabang pamagat na hindi kasya")) }.isNotEmpty())
        }
        refinedPicture("bar-short", 1280, 84) { Bar(args("Ulap", loading = true, on = false)) }
    }

    private fun queue() = List(24) { song(it).copy(queueTier = if (it in 3..4) QueueTier.USER_QUEUE else if (it > 9) QueueTier.AUTOPLAY else QueueTier.CONTEXT, albumName = "Rises") }

    private fun queueArgs(songs: List<Song>, index: Int, autoplay: Boolean = true, onMove: (Int, Int) -> Unit = { _, _ -> }) =
        RefinedQueueArgs(songs, index, true, autoplay, false, {}, {}, onMove, {}, {})

    @Composable
    private fun Drawer(content: @Composable () -> Unit) = Row(Modifier.fillMaxSize().background(BrioTokens().ground)) {
        Spacer(Modifier.weight(1f))
        RefinedDrawer(true, DesktopSidePanel.QUEUE, {}, {}) { content() }
    }

    @Test
    fun `the queue drawer`() {
        refinedPicture("drawer-queue", 700, 900) { Drawer { RefinedQueue(queueArgs(queue(), 2)) } }
        refinedPicture("drawer-queue-end", 700, 500) { Drawer { RefinedQueue(queueArgs(queue().take(1), 0, autoplay = false)) } }
    }

    @Test
    fun `a carried row lands where it is let go, once, and stays in its section`() {
        val moves = mutableListOf<Pair<Int, Int>>()
        var songs by mutableStateOf(queue())
        val scene = ImageComposeScene(360, 900, Density(1f)) {
            MaterialTheme(desktopColorScheme(DesktopLook.REFINED), typography = desktopTypography()) {
                RefinedQueue(queueArgs(songs, 2, onMove = { from, to ->
                    moves += from to to
                    songs = DesktopQueue(songs, 2).move(from, to).songs
                }))
            }
        }
        try {
            var t = 0L
            fun frames(n: Int) = repeat(n) { t += 16_000_000; scene.render(t) }
            /** Carries the row whose handle is at [y] by [by] pixels. */
            fun carry(y: Float, by: Float) {
                scene.sendPointerEvent(PointerEventType.Move, Offset(330f, y))
                scene.sendPointerEvent(PointerEventType.Press, Offset(330f, y), button = PointerButton.Primary, buttons = PointerButtons(isPrimaryPressed = true))
                repeat(10) {
                    scene.sendPointerEvent(PointerEventType.Move, Offset(330f, y + by * (it + 1) / 10), buttons = PointerButtons(isPrimaryPressed = true))
                    frames(1)
                }
                scene.sendPointerEvent(PointerEventType.Release, Offset(330f, y + by), button = PointerButton.Primary)
                frames(30)
            }
            frames(5)
            // Handles are found by carrying from every height: exactly the two hand-queued rows swap here.
            val y = (0..900 step 8).first { at -> carry(at.toFloat(), 70f); moves.isNotEmpty() }
            assertEquals(3 to 4, moves.single())
            assertEquals(listOf("id4", "id3"), songs.subList(3, 5).map { it.videoId })
            moves.clear()
            // Far past the end of the section: it stops at the last row of its own.
            carry(y.toFloat(), 400f)
            assertEquals(3 to 4, moves.single())
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a row that leaves while it is held lets go`() {
        val list = androidx.compose.foundation.lazy.LazyListState()
        val drag = QueueDragging(list)
        var songs by mutableStateOf(queue())
        val held = ImageComposeScene(360, 900, Density(1f)) {
            MaterialTheme(desktopColorScheme(DesktopLook.REFINED), typography = desktopTypography()) { RefinedQueue(queueArgs(songs, 2), list, drag) }
        }
        try {
            var t = 0L
            fun frames(n: Int) = repeat(n) { t += 16_000_000; held.render(t) }
            frames(5)
            val y = (0..900 step 8).first { at ->
                held.sendPointerEvent(PointerEventType.Move, Offset(330f, at.toFloat()))
                held.sendPointerEvent(PointerEventType.Press, Offset(330f, at.toFloat()), button = PointerButton.Primary, buttons = PointerButtons(isPrimaryPressed = true))
                held.sendPointerEvent(PointerEventType.Move, Offset(330f, at + 40f), buttons = PointerButtons(isPrimaryPressed = true))
                frames(2)
                (drag.key != null).also { if (!it) held.sendPointerEvent(PointerEventType.Release, Offset(330f, at + 40f), button = PointerButton.Primary) }
            }
            kotlin.test.assertNotNull(drag.key, "nothing held at $y")
            songs = queue().take(3)
            frames(30)
            kotlin.test.assertNull(drag.key)
        } finally {
            held.close()
        }
    }
}
