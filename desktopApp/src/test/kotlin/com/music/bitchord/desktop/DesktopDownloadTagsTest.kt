package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.metadata.ArtworkProfile
import com.music.bitchord.desktop.metadata.AudioContainer
import com.music.bitchord.desktop.metadata.AudioIdentity
import com.music.bitchord.desktop.metadata.CoverInfo
import com.music.bitchord.desktop.metadata.Fetch
import com.music.bitchord.desktop.metadata.MetadataSettings
import com.music.bitchord.desktop.metadata.MusicCatalogue
import com.music.bitchord.desktop.metadata.RepairNetwork
import com.music.bitchord.desktop.metadata.testPicture
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** A download carries its own name and cover, and its sound stays what it was, packet for packet. Nothing goes online here. */
class DesktopDownloadTagsTest {
    private val folder = Files.createTempDirectory("brio-tags")
    private val picture = testPicture(1000, seed = 9)
    private val song = Song("v1", "Tahanan \u2014 \u00D1ame", "El Manu", "https://covers.test/${folder.fileName}.jpg", albumName = "Bahay", trackNumber = 4)
    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    private var answer: (String) -> Pair<Int, ByteArray> = { if ("covers.test" in it) 200 to picture else 200 to """{"results":[]}""".toByteArray() }
    private val catalogue get() = MusicCatalogue(RepairNetwork.DATA_SAVER, Fetch { asked += it; answer(it) }, memory = null, pause = 0)

    @AfterTest
    fun clean() { folder.toFile().deleteRecursively() }

    private fun finish(file: Path, extension: String) = runBlocking { DesktopDownloadTags.finish(file, extension, song, catalogue = catalogue) }

    private fun check(file: Path, extension: String) {
        val before = AudioIdentity.of(file)
        val finished = finish(file, extension)
        assertEquals(extension to true, finished.extension to finished.whole)
        assertEquals(before, AudioIdentity.of(file))
        val tags = DesktopLocalTags.forFile(file, Files.size(file), 1, fresh = true)
        assertEquals(listOf(song.title, song.artist, song.albumName, "4"), listOf(tags.title, tags.artist, tags.album, tags.track.toString()))
        val cover = CoverInfo.of(assertNotNull(DesktopLocalArtwork.embedded(file)))
        assertEquals(listOf("image/jpeg", 600, 600, false), listOf(cover.mime, cover.width, cover.height, cover.progressive))
        assertTrue(cover.size <= ArtworkProfile.COMPATIBLE_BYTES)
        assertEquals(1, Files.list(folder).use { it.count() })
        // It is complete now, so its bytes are not written a second time.
        val whole = Files.readAllBytes(file)
        finish(file, extension)
        assertContentEquals(whole, Files.readAllBytes(file))
    }

    @Test fun `flac`() = check(TestAudio.write(folder.resolve("a.flac"), "flac", "flac"), "flac")
    @Test fun `mp3`() = check(TestAudio.write(folder.resolve("a.mp3"), "mp3", "mp3"), "mp3")
    @Test fun `m4a`() = check(TestAudio.write(folder.resolve("a.m4a"), "ipod", "aac"), "m4a")
    @Test fun `m4a in fragments`() =
        check(TestAudio.write(folder.resolve("a.m4a"), "mp4", "aac", "movflags" to "frag_keyframe+empty_moov+default_base_moof+skip_trailer", "frag_duration" to "300000"), "m4a")

    @Test
    fun `a WebM ends up as an Ogg file with its cover and the same sound`() {
        val file = TestAudio.write(folder.resolve(".x.webm.part"), "webm", "libopus")
        val before = AudioIdentity.of(file)
        val finished = finish(file, "webm")
        assertEquals("ogg" to true, finished.extension to finished.whole)
        assertEquals(AudioContainer.OGG, AudioContainer.of(file))
        assertTrue(before.sameSound(AudioIdentity.of(file)))
        assertNotNull(DesktopLocalArtwork.embedded(file))
        assertEquals(1, Files.list(folder).use { it.count() })
    }

    @Test
    fun `the ending is what the file is, not what the source called it`() {
        assertEquals("flac", finish(TestAudio.write(folder.resolve("a.part"), "flac", "flac"), "m4a").extension)
    }

    @Test
    fun `with no connection the song is kept, named, and marked to try again`() {
        answer = { throw java.io.IOException("offline") }
        val file = TestAudio.write(folder.resolve("a.flac"), "flac", "flac")
        assertFalse(finish(file, "flac").whole)
        assertEquals(song.title, DesktopLocalTags.forFile(file, Files.size(file), 1, fresh = true).title)
        assertNull(DesktopLocalArtwork.embedded(file))
    }

    @Test
    fun `a file that is not what it says is left alone`() {
        val file = Files.write(folder.resolve("x.flac"), ByteArray(500) { it.toByte() })
        finish(file, "flac")
        assertEquals(500, Files.size(file))
    }

    @Test
    fun `the settings start as they should`() {
        val settings = MetadataSettings()
        assertEquals(listOf(true, true, true, false), listOf(settings.embedTags, settings.embedCover, settings.preserve, settings.folderArt))
        assertEquals(ArtworkProfile.COMPATIBLE to RepairNetwork.DATA_SAVER, settings.profile to settings.network)
    }
}
