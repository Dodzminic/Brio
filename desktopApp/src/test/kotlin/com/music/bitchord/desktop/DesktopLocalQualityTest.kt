package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

/** A local file is labelled by the codec its header states, never by its extension alone. */
class DesktopLocalQualityTest {

    private fun quality(ext: String, codec: String?, rate: Int? = null, bits: Int? = null) =
        DesktopLocalMusic.localQuality(ext, DesktopLocalTagSet(codec = codec, sampleRate = rate, bitDepth = bits))

    @Test
    fun `an m4a holding ALAC is ALAC, and one holding AAC stays AAC`() {
        assertEquals("ALAC" to false, quality("m4a", "alac", 44_100, 16))
        assertEquals("ALAC" to true, quality("m4a", "alac", 96_000, 24))
        assertEquals("AAC" to false, quality("m4a", "aac", 96_000, 0))
    }

    @Test
    fun `an mka is named by what it holds`() {
        assertEquals("FLAC" to true, quality("mka", "flac", 48_000, 24))
        assertEquals("OPUS" to false, quality("mka", "opus", 48_000))
    }

    @Test
    fun `pcm in an AIFF container is AIFF, and 16-bit 44k is not Hi-Res`() {
        assertEquals("AIFF" to false, quality("aifc", "pcm_s16be", 44_100, 16))
        assertEquals("WAV" to true, quality("wav", "pcm_s24le", 44_100, 24))
    }

    @Test
    fun `DSD is Hi-Res, and an unreadable file falls back to its extension`() {
        assertEquals("DSD" to true, quality("dsf", "dsd_lsbf_planar", 352_800, 1))
        assertEquals("FLAC" to false, quality("flac", null))
        assertEquals("AAC" to false, quality("m4a", null))
    }
}
