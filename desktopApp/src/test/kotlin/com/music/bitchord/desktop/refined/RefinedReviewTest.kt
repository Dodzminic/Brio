package com.music.bitchord.desktop.refined

import com.music.bitchord.desktop.isUnderWay
import com.music.bitchord.desktop.DesktopDownloadState
import com.music.bitchord.desktop.DesktopDownloadItem
import com.music.bitchord.desktop.DesktopDownloadManager
import java.nio.file.Files
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAppUiHost
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.desktop.DesktopPointerMenuHost
import com.music.bitchord.desktop.watchPointer
import com.music.bitchord.desktop.desktopColorScheme
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.desktop.desktopTypography
import java.nio.file.Path
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
/** Faults the review of the Refined look found, each kept from coming back. */
class RefinedReviewTest {
    private val node = Preferences.userRoot().node("brio-refined-test-review-${System.nanoTime()}")
    private val store = DesktopPersistence(node)

    @BeforeTest
    fun host() {
        PlayerPlatform.install(DesktopPlayerHost)
        AppUi.install(DesktopAppUiHost)
    }

    @AfterTest
    fun clean() = node.removeNode()

    private fun song(i: Int) = Song("id$i", "Song %04d".format(i), "Artist", null, localPath = "Z:\\none\\$i.flac", localFormat = "FLAC")

    private fun scene(content: @Composable () -> Unit) = ImageComposeScene(1000, 700, Density(1f)) {
        MaterialTheme(desktopColorScheme(DesktopLook.REFINED), typography = desktopTypography()) {
            CompositionLocalProvider(LocalContentColor provides BrioTokens().text) { Box(Modifier.fillMaxSize().background(BrioTokens().ground)) { content() } }
        }
    }

    private class Clock(val scene: ImageComposeScene) {
        var at = 0L
        fun run(frames: Int = 40) = repeat(frames) { at += 16_000_000; scene.render(at); Thread.sleep(4) }
        fun pixels(): ByteArray = scene.render(at).peekPixelsBytes()
        private fun org.jetbrains.skia.Image.peekPixelsBytes() = encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes
    }

    /** Esc and the system take the same way out as this click, which is the one a scene without a window can make. */
    private fun clickOutside(scene: ImageComposeScene) {
        val at = Offset(12f, 12f)
        scene.sendPointerEvent(PointerEventType.Move, at)
        scene.sendPointerEvent(PointerEventType.Press, at, button = PointerButton.Primary, buttons = PointerButtons(isPrimaryPressed = true))
        scene.sendPointerEvent(PointerEventType.Release, at, button = PointerButton.Primary)
    }

    @Test
    fun `a dialog that is busy stays where it is`() {
        var asked = 0
        val scene = scene {
            DesktopAlert({ asked++ }, {}, title = { Text("Updating") }, text = { Text("Downloading") }, properties = DialogProperties(dismissOnClickOutside = false))
        }
        try {
            val clock = Clock(scene)
            clock.run()
            val before = clock.pixels()
            clickOutside(scene)
            clock.run()
            assertContentEquals(before, clock.pixels())
            assertEquals(0, asked)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a menu asked for from beside the page opens under the pointer`() {
        var menuAt: Offset? = null
        var open: (String) -> Unit = {}
        val scene = scene {
            Box(Modifier.fillMaxSize().watchPointer()) {
                Box(Modifier.size(600.dp, 700.dp)) {
                    DesktopPointerMenuHost<String>({ _, _ -> Box(Modifier.onGloballyPositioned { menuAt = it.positionInWindow() }) }) { open = it }
                }
                Box(Modifier.offset(600.dp).size(400.dp, 700.dp).clickable { open("a song in the queue") })
            }
        }
        try {
            val clock = Clock(scene)
            clock.run(5)
            for (at in listOf(Offset(300f, 300f), Offset(610f, 90f), Offset(800f, 500f))) scene.sendPointerEvent(PointerEventType.Move, at)
            scene.sendPointerEvent(PointerEventType.Press, Offset(800f, 500f), button = PointerButton.Primary, buttons = PointerButtons(isPrimaryPressed = true))
            scene.sendPointerEvent(PointerEventType.Release, Offset(800f, 500f), button = PointerButton.Primary)
            clock.run(5)
            assertEquals(Offset(800f, 500f), menuAt)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a dialog whose owner keeps it comes back`() {
        var asked = 0
        val scene = scene { DesktopAlert({ asked++ }, {}, title = { Text("Stay") }, text = { Text("Here") }) }
        try {
            val clock = Clock(scene)
            clock.run()
            val before = clock.pixels()
            clickOutside(scene)
            clock.run(80)
            assertEquals(1, asked, "the click never reached it")
            assertContentEquals(before, clock.pixels())
        } finally {
            scene.close()
        }
    }

    /** Shows [page], scrolls it down, leaves it and comes back: the row it was left on. */
    private fun comesBackTo(view: FilesView, page: @Composable () -> Unit): Int {
        var there by mutableStateOf(true)
        val scene = scene { if (there) page() }
        try {
            val clock = Clock(scene)
            clock.run(60)
            view.list.requestScrollToItem(200)
            clock.run(20)
            assertTrue(view.list.firstVisibleItemIndex > 150, "never scrolled")
            there = false
            clock.run(5)
            there = true
            clock.run(60)
            return view.list.firstVisibleItemIndex
        } finally {
            scene.close()
        }
    }

    @Test
    fun `Local Music and Downloads come back where they were left`() {
        val songs = List(400) { song(it) }
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val state = RefinedFilesState(store, scope)
            assertTrue(comesBackTo(state.downloads) {
                RefinedDownloadsRoute(state, songs, emptyMap(), 0.dp, emptySet(), {}, {}, { _, _ -> }, {}, {})
            } > 150, "Downloads went back to the top")
            val local = FilesView("l", store)
            assertTrue(comesBackTo(local) {
                RefinedLocalMusic(RefinedLocalArgs(songs, listOf(Path.of("Z:\\none")), emptyList(), null, null, emptyList(), local, 0.dp, { false }, { _, _ -> }, {}, emptySet(), {}, {}, {}, {}, {}, {}))
            } > 150, "Local Music went back to the top")
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `a filter with nothing left to filter lets go`() {
        val songs = List(3) { song(it) }
        fun page(state: String?) = refinedPicture("downloads-filter-${state ?: "none"}", 1000, 600) {
            RefinedDownloads(
                RefinedDownloadsArgs(
                    DownloadFiles(songs, emptySet(), null), emptyList(), Path.of("Z:\\none"), FilesView("f", store).apply { this.state = state }, 0.dp,
                    { false }, { _, _ -> }, {}, emptySet(), {}, {}, {}, {}, null, {},
                ),
            )
        }
        assertContentEquals(page(null), page("missing"))
    }

    @Test
    fun `removing many forgets only what is really gone`() {
        val folder = Files.createTempDirectory("brio-remove")
        try {
            fun at(id: String, path: String) = Song(id, id, "x", null, localPath = path)
            val here = Files.writeString(folder.resolve("here.flac"), "x")
            val away = ("QWXYZ".map { "$it:\\" }).first { !Files.exists(Path.of(it)) }
            val songs = listOf(at("here", "$here"), at("already", "${folder.resolve("already.flac")}"), at("away", "${away}Music\\away.flac"))
            assertEquals(listOf("here", "already"), DesktopDownloadManager.deleteAll(songs).map { it.videoId })
            assertTrue(!Files.exists(here))
        } finally {
            folder.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a paused or failed download is not under way`() {
        fun item(state: DesktopDownloadState) = DesktopDownloadItem(song(1), state, 1)
        assertEquals(
            listOf(true, true, false, false),
            listOf(DesktopDownloadState.Queued, DesktopDownloadState.Running(0.2f), DesktopDownloadState.Paused(0.2f, false), DesktopDownloadState.Failed("x")).map { item(it).isUnderWay },
        )
    }
}
