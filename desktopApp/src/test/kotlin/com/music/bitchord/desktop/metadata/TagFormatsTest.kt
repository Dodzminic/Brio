package com.music.bitchord.desktop.metadata

import com.music.bitchord.desktop.DesktopLocalArtwork
import com.music.bitchord.desktop.DesktopLocalTags
import com.music.bitchord.desktop.TestAudio
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A picture with some life in it, so it does not squeeze down to nothing. */
internal fun testPicture(px: Int, kind: String = "jpg", seed: Int = 1): ByteArray {
    val image = BufferedImage(px, px, BufferedImage.TYPE_INT_RGB)
    val random = Random(seed)
    val pen = image.createGraphics()
    repeat(400) { pen.color = Color(random.nextInt(0xFFFFFF)); pen.fillOval(random.nextInt(px), random.nextInt(px), 1 + px / 9, 1 + px / 9) }
    return ByteArrayOutputStream().also { ImageIO.write(image, kind, it) }.toByteArray()
}

/** Every kind of file: tags in, tags changed, tags out, and the sound the same to the last byte. */
class TagFormatsTest {
    private val folder = Files.createTempDirectory("brio-formats")
    private val cover = testPicture(300)
    private val all = mapOf(
        TagField.TITLE to "Tahanan \u2014 \u00D1ame \u65E5\u672C", TagField.ARTIST to "El Manu", TagField.ALBUM to "Bahay", TagField.ALBUM_ARTIST to "El Manu & Friends",
        TagField.DATE to "2008-05-19", TagField.GENRE to "Rock", TagField.TRACK to "3", TagField.TRACK_TOTAL to "12", TagField.DISC to "1", TagField.DISC_TOTAL to "2",
        TagField.COMPOSER to "J. Cruz", TagField.ISRC to "PHAB12300001",
        TagField.LYRICS to "[00:01.00]Unang linya \u2014 \u00F1\n[00:02.50]\u65E5\u672C",
    )

    @AfterTest
    fun clean() { folder.toFile().deleteRecursively() }

    private fun tags(file: Path) = java.io.RandomAccessFile(file.toFile(), "r").use { assertNotNull(TagFormat.of(AudioContainer.of(file))).read(it) }

    private fun check(file: Path, kind: AudioContainer) {
        assertEquals(kind, AudioContainer.of(file))
        val sound = AudioIdentity.of(file)
        val decoded = decoded(file)
        val writer = SafeTagWriter()
        assertDone(writer.write(file, TagChange(all, CoverChange.Put(cover))))
        assertEquals(all, tags(file).fields)
        assertContentEquals(cover, tags(file).cover)
        // FFmpeg, which every scan goes by, reads the same.
        val seen = DesktopLocalTags.forFile(file, Files.size(file), 1, fresh = true)
        assertEquals(listOf(all[TagField.TITLE], all[TagField.ARTIST], all[TagField.ALBUM], all[TagField.ALBUM_ARTIST], "3", "1"), listOf(seen.title, seen.artist, seen.album, seen.albumArtist, seen.track.toString(), seen.disc.toString()))
        assertContentEquals(cover, assertNotNull(DesktopLocalArtwork.embedded(file)))

        // One field changes, the rest stays; a second picture replaces the first.
        val second = testPicture(200, seed = 2)
        assertDone(writer.write(file, TagChange(mapOf(TagField.TITLE to "Iba", TagField.TRACK to "4"), CoverChange.Put(second))))
        assertEquals(all + mapOf(TagField.TITLE to "Iba", TagField.TRACK to "4"), tags(file).fields)
        assertContentEquals(second, tags(file).cover)
        assertEquals(1, tags(file).pictures)
        assertIs<WriteResult.Same>(writer.write(file, TagChange(mapOf(TagField.TITLE to "Iba"))))

        // Taken out again.
        assertDone(writer.write(file, TagChange(mapOf(TagField.COMPOSER to null, TagField.DATE to null), CoverChange.Remove)))
        assertNull(tags(file).cover)
        assertEquals(all - TagField.COMPOSER - TagField.DATE + mapOf(TagField.TITLE to "Iba", TagField.TRACK to "4"), tags(file).fields)

        assertEquals(sound, AudioIdentity.of(file))
        assertContentEquals(decoded, decoded(file))
        assertEquals(1, Files.list(folder).use { it.count() }, "nothing is left beside it")

        // Undone, change by change, to the very bytes it had, with nothing lost that Brio does not know.
        val states = mutableListOf(Files.readAllBytes(file))
        val kept = mutableListOf<KeptTags>()
        val keeping = SafeTagWriter(keep = { _, old -> kept += old })
        listOf(TagChange(all, CoverChange.Put(testPicture(700, seed = 3))), TagChange(mapOf(TagField.TITLE to "x".repeat(300), TagField.LYRICS to null)), TagChange(all.keys.associateWith { null }, CoverChange.Remove)).forEach {
            assertDone(keeping.write(file, it))
            states += Files.readAllBytes(file)
        }
        assertTrue("later change" in assertIs<WriteResult.Failed>(writer.restore(file, kept[0])).reason)
        for (at in kept.indices.reversed()) { assertDone(writer.restore(file, kept[at])); assertContentEquals(states[at], Files.readAllBytes(file), "undo $at") }
        assertIs<WriteResult.Same>(writer.restore(file, kept[0]))
        assertContentEquals(decoded, decoded(file))
    }

    private fun assertDone(result: WriteResult) = assertTrue(result is WriteResult.Done, (result as? WriteResult.Failed)?.reason ?: result.toString())

    @Test fun flac() = check(TestAudio.write(folder.resolve("a.flac"), "flac", "flac"), AudioContainer.FLAC)
    @Test fun mp3() = check(TestAudio.write(folder.resolve("a.mp3"), "mp3", "mp3"), AudioContainer.MP3)
    @Test fun `mp3 with a 2_4 tag`() = check(TestAudio.write(folder.resolve("a.mp3"), "mp3", "mp3", "id3v2_version" to "4"), AudioContainer.MP3)
    @Test fun `m4a, index last`() = check(TestAudio.write(folder.resolve("a.m4a"), "ipod", "aac"), AudioContainer.MP4)
    @Test fun `m4a, index first`() = check(TestAudio.write(folder.resolve("a.m4a"), "ipod", "aac", "movflags" to "faststart"), AudioContainer.MP4)
    @Test fun `alac`() = check(TestAudio.write(folder.resolve("a.m4a"), "ipod", "alac"), AudioContainer.MP4)
    @Test fun `m4a in fragments`() =
        check(TestAudio.write(folder.resolve("a.m4a"), "mp4", "aac", "movflags" to "frag_keyframe+empty_moov+default_base_moof+skip_trailer", "frag_duration" to "300000"), AudioContainer.MP4)
    @Test fun opus() = check(TestAudio.write(folder.resolve("a.opus"), "opus", "libopus"), AudioContainer.OGG)
    @Test fun vorbis() = check(TestAudio.write(folder.resolve("a.ogg"), "ogg", "vorbis"), AudioContainer.OGG)
    @Test fun wav() = check(TestAudio.write(folder.resolve("a.wav"), "wav", "pcm_s16le"), AudioContainer.WAV)
    @Test fun aiff() = check(TestAudio.write(folder.resolve("a.aiff"), "aiff", "pcm_s16be"), AudioContainer.AIFF)
    @Test fun wavpack() = check(TestAudio.write(folder.resolve("a.wv"), "wv", "wavpack"), AudioContainer.WAVPACK)
    @Test fun dsf() = check(dsf(folder.resolve("a.dsf")), AudioContainer.DSF)

    @Test
    fun `a WebM's sound moves into an Ogg file as it is`() {
        val webm = TestAudio.write(folder.resolve("a.webm"), "webm", "libopus")
        assertEquals(AudioContainer.WEBM, AudioContainer.of(webm))
        assertIs<WriteResult.Failed>(SafeTagWriter().write(webm, TagChange(all)))
        val ogg = folder.resolve("a.ogg")
        assertTrue(opusToOgg(webm, ogg))
        assertTrue(AudioIdentity.of(webm).sameSound(AudioIdentity.of(ogg)))
        val before = decoded(webm).size
        assertTrue(kotlin.math.abs(before - decoded(ogg).size) <= 48_000 * 4 / 50, "the length is the same: $before and ${decoded(ogg).size}")
        assertDone(SafeTagWriter().write(ogg, TagChange(all, CoverChange.Put(cover))))
        assertContentEquals(cover, DesktopLocalArtwork.embedded(ogg))
        assertTrue(Files.exists(webm))
    }

    @Test
    fun `what Brio does not know in a tag is kept`() {
        val file = TestAudio.write(folder.resolve("a.mp3"), "mp3", "mp3")
        val bytes = Files.readAllBytes(file)
        val from = java.io.RandomAccessFile(file.toFile(), "r").use { Id3.length(it) }.toInt()
        fun frame(id: String, body: ByteArray) = id.toByteArray() + be32(body.size) + ByteArray(2) + body
        val body = frame("TIT2", byteArrayOf(0) + "Old".toByteArray()) + frame("PRIV", "brio-secret-words".toByteArray()) + frame("TXXX", byteArrayOf(0) + "replaygain_track_gain\u0000-7.1 dB".toByteArray())
        Files.write(file, "ID3".toByteArray() + byteArrayOf(3, 0, 0, 0, 0, (body.size shr 7).toByte(), (body.size and 127).toByte()) + body + bytes.copyOfRange(from, bytes.size))
        assertDone(SafeTagWriter().write(file, TagChange(mapOf(TagField.TITLE to "New"), CoverChange.Put(cover))))
        val now = String(Files.readAllBytes(file).copyOf(60_000), Charsets.ISO_8859_1)
        assertTrue("brio-secret-words" in now && "replaygain_track_gain\u0000-7.1 dB" in now)
        assertEquals("New", tags(file).fields[TagField.TITLE])
    }

    @Test
    fun `what Brio does not know in FLAC comments is kept, and a joined number loses nothing`() {
        val comments = VorbisComments.parse(
            VorbisComments("someone".toByteArray(), listOf("REPLAYGAIN_TRACK_GAIN=-6 dB", "Mood=calm", "TRACKNUMBER=3/12", "ARTIST=A", "ARTIST=B").map { it.toByteArray() }).bytes(),
        )
        assertEquals("A, B", comments.fields()[TagField.ARTIST])
        val then = VorbisComments.parse(comments.with(TagChange(mapOf(TagField.TRACK to "5")), false).bytes())
        assertEquals("5" to "12", then.fields()[TagField.TRACK] to then.fields()[TagField.TRACK_TOTAL])
        val words = String(then.bytes())
        assertTrue(listOf("someone", "REPLAYGAIN_TRACK_GAIN=-6 dB", "Mood=calm", "ARTIST=A", "ARTIST=B").all { it in words })
    }

    @Test
    fun `the real kind counts, not the name`() {
        val file = TestAudio.write(folder.resolve("song.mp3"), "flac", "flac")
        assertEquals(AudioContainer.FLAC, AudioContainer.of(file))
        assertFalse(AudioContainer.of(file).fits(file))
        assertDone(SafeTagWriter().write(file, TagChange(mapOf(TagField.TITLE to "x"))))
        assertEquals("x", tags(file).fields[TagField.TITLE])
        val junk = Files.write(folder.resolve("x.flac"), ByteArray(500) { it.toByte() })
        assertIs<WriteResult.Failed>(SafeTagWriter().write(junk, TagChange(mapOf(TagField.TITLE to "x"))))
        assertEquals(500, Files.size(junk))
    }

    @Test
    fun `pictures are told apart and made ready for each kind of player`() {
        val large = testPicture(1400)
        val made = assertNotNull(ArtworkProfile.COMPATIBLE.prepare(large))
        val about = CoverInfo.of(made)
        assertEquals(listOf("image/jpeg", 600, 600, 3, false, false), listOf(about.mime, about.width, about.height, about.channels, about.progressive, about.cut))
        assertTrue(made.size <= ArtworkProfile.COMPATIBLE_BYTES)
        assertNotNull(ImageIO.read(made.inputStream()))
        assertEquals(1200, CoverInfo.of(ArtworkProfile.HIGH_QUALITY.prepare(large)!!).width)
        assertContentEquals(large, ArtworkProfile.ORIGINAL.prepare(large))
        val small = testPicture(300)
        assertContentEquals(small, ArtworkProfile.COMPATIBLE.prepare(small), "one that fits is not squeezed again")
        assertEquals("image/jpeg", CoverInfo.of(ArtworkProfile.COMPATIBLE.prepare(testPicture(200, "png"))!!).mime)
        assertNull(ArtworkProfile.COMPATIBLE.prepare(ByteArray(300) { 7 }))
        assertTrue(readable(small))
        assertFalse(readable(small.copyOf(small.size / 2)))
        assertFalse(readable(ByteArray(300) { 7 }))
        val passes = ByteArrayOutputStream().also { out ->
            val writer = ImageIO.getImageWritersByFormatName("jpg").next()
            writer.output = ImageIO.createImageOutputStream(out)
            writer.write(null, javax.imageio.IIOImage(ImageIO.read(small.inputStream()), null, null), writer.defaultWriteParam.apply { progressiveMode = javax.imageio.ImageWriteParam.MODE_DEFAULT })
            (writer.output as javax.imageio.stream.ImageOutputStream).flush()
        }.toByteArray()
        assertTrue(CoverInfo.of(passes).progressive)
        assertEquals("a progressive JPEG", CoverInfo.of(passes).troubleForOldPlayers())
        assertFalse(CoverInfo.of(ArtworkProfile.COMPATIBLE.prepare(passes)!!).progressive)
    }

    @Test
    fun `a WAV with notes of its own and an odd piece comes back byte for byte`() {
        val file = TestAudio.write(folder.resolve("a.wav"), "wav", "pcm_s16le")
        val extra = "LIST".toByteArray() + le32(4 + 8 + 4) + "INFOINAM".toByteArray() + le32(4) + "Old\u0000".toByteArray() + "junk".toByteArray() + le32(3) + byteArrayOf(1, 2, 3, 0)
        val whole = Files.readAllBytes(file) + extra
        le32(whole.size - 8).copyInto(whole, 4)
        Files.write(file, whole)
        assertEquals("Old", tags(file).fields[TagField.TITLE])
        var kept: KeptTags? = null
        assertDone(SafeTagWriter(keep = { _, old -> kept = old }).write(file, TagChange(all, CoverChange.Put(cover))))
        assertDone(SafeTagWriter().restore(file, kept!!))
        assertContentEquals(whole, Files.readAllBytes(file))
    }

    @Test
    fun `the album is the album, whichever way round the tags stand`() {
        val file = TestAudio.write(folder.resolve("a.flac"), "flac", "flac")
        val comments = VorbisComments("x".toByteArray(), listOf("album_artist=The Band", "album=The Record", "albumartistsort=Band").map { it.toByteArray() })
        val bytes = Files.readAllBytes(file)
        fun block(type: Int, body: ByteArray) = be32(type shl 24 or body.size) + body
        // The first block, FFmpeg's own facts about the sound, is 38 bytes with its head; the last flag moves to it as it stands.
        val sound = java.io.RandomAccessFile(file.toFile(), "r").use { 4L + FlacTags.aside(it).size }.toInt()
        Files.write(file, bytes.copyOf(4) + (bytes.copyOfRange(4, 42).also { it[0] = 0 }) + block(0x84, comments.bytes()) + bytes.copyOfRange(sound, bytes.size))
        for (at in 1..2) {
            assertEquals(listOf("The Record", "The Band"), listOf(tags(file).fields[TagField.ALBUM], tags(file).fields[TagField.ALBUM_ARTIST]))
            val seen = DesktopLocalTags.forFile(file, Files.size(file), at.toLong(), fresh = true)
            assertEquals(listOf("The Record", "The Band"), listOf(seen.album, seen.albumArtist))
            if (at == 1) assertDone(SafeTagWriter().write(file, TagChange(mapOf(TagField.TITLE to "x"))))
        }
    }

    @Test
    fun `a damaged tag is refused, not guessed at`() {
        assertFailsWith<UnsupportedLayout> { Id3.parse("ID3".toByteArray() + byteArrayOf(3, 0, 0, 0, 0, 0, 20) + "TIT2".toByteArray() + be32(5000) + ByteArray(12)) }
    }

    /** One second of DSD64 silence-like pattern in Sony's container. */
    private fun dsf(file: Path): Path {
        val block = 4096
        val blocks = 88
        val data = ByteArray(block * blocks * 2) { 0x69 }
        val out = ByteBuffer.allocate(28 + 52 + 12 + data.size).order(ByteOrder.LITTLE_ENDIAN)
        out.put("DSD ".toByteArray()).putLong(28).putLong(out.capacity().toLong()).putLong(0)
        out.put("fmt ".toByteArray()).putLong(52).putInt(1).putInt(0).putInt(2).putInt(2).putInt(2_822_400).putInt(1).putLong(block * blocks * 8L).putInt(block).putInt(0)
        out.put("data".toByteArray()).putLong(12L + data.size).put(data)
        return Files.write(file, out.array())
    }
}
