package com.music.bitchord.desktop.transfer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.metadata.MusicDrive
import com.music.bitchord.desktop.refined.BrioTokens
import com.music.bitchord.desktop.refined.refinedPicture
import java.nio.file.Files
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel

class TransferDialogTest {
    private val node = Preferences.userRoot().node("brio-transfer-test-${System.nanoTime()}")
    private val top = Files.createTempDirectory("brio-send")
    private val scope = CoroutineScope(Dispatchers.Default)

    @AfterTest
    fun clean() { scope.cancel(); node.removeNode(); top.toFile().deleteRecursively() }

    private fun until(what: () -> Boolean) { val end = System.currentTimeMillis() + 10_000; while (!what()) { check(System.currentTimeMillis() < end) { "waited too long" }; Thread.sleep(10) } }

    @Test
    fun `pictures of the window, before, and after`() {
        val music = Files.createDirectories(top.resolve("Music"))
        val card = Files.createDirectories(top.resolve("Card"))
        val songs = List(5) { i -> music.resolve("0$i Tahanan.flac").let { Files.write(it, ByteArray(300_000)); Song("id$i", "Tahanan", "El Manu", null, albumName = "Bahay", localPath = it.toString()) } } + Song("yt", "Buwan", "Juan Karlos", null)
        val desk = TransferDesk(scope, DesktopPersistence(node), DeviceTransfer({ listOf(music) }))
        val drives = listOf(MusicDrive(card, "WALKMAN", "exFAT", 128L shl 30, 61L shl 30, false), MusicDrive(top.resolve("Locked"), "OLD CARD", "FAT32", 8L shl 30, 2L shl 30, true))
        desk.send(songs)
        desk.choose(card)
        until { desk.plan != null }
        for ((name, w, h) in listOf(Triple("wide", 1100, 860), Triple("small", 640, 620)))
            refinedPicture("transfer-choose-$name", w, h) { Box(Modifier.fillMaxSize().background(BrioTokens().ground)) { TransferDialog(desk) { drives } } }
        desk.start()
        until { desk.run?.over == true }
        refinedPicture("transfer-done", 1100, 620) { Box(Modifier.fillMaxSize().background(BrioTokens().ground)) { TransferDialog(desk) { drives } } }
        assertEquals("5 songs copied", result(desk.run!!))
        desk.hide()
        // The same lot again: all there already, and the place and order are remembered.
        val again = TransferDesk(scope, DesktopPersistence(node), DeviceTransfer({ listOf(music) }))
        again.send(songs)
        until { again.plan != null }
        assertEquals(listOf(card, 5), listOf(again.to, again.plan!!.there))
        assertTrue(again.plan!!.sent(IfThere.SKIP).isEmpty())
    }
}
