package com.music.bitchord.desktop

import com.music.bitchord.desktop.DesktopVolumeLeveling.Mode
import com.music.bitchord.desktop.DesktopVolumeLeveling.Tags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The phone's ReplayGainTest cases that apply to the desktop's Off / Track / Album. */
class DesktopVolumeLevelingTest {
    private fun gain(tags: Tags, mode: Mode, clip: Boolean = true) =
        DesktopVolumeLeveling.replayGainDb(tags, mode, clip)

    @Test
    fun offLeavesTheTrackAlone() {
        assertNull(gain(Tags(trackGainDb = -6.5f, albumGainDb = -4f), Mode.OFF))
    }

    @Test
    fun picksTheChosenTagAndFallsBackToTheOther() {
        val both = Tags(trackGainDb = -6.5f, albumGainDb = -4f)
        assertEquals(-6.5f, gain(both, Mode.TRACK)!!, 0.001f)
        assertEquals(-4f, gain(both, Mode.ALBUM)!!, 0.001f)
        assertEquals(-5f, gain(Tags(trackGainDb = -5f), Mode.ALBUM)!!, 0.001f)
        assertEquals(-2.5f, gain(Tags(albumGainDb = -2.5f), Mode.TRACK)!!, 0.001f)
    }

    @Test
    fun preventClippingHoldsBoostUnderThePeak() {
        // Peak 0.5 leaves +6.02 dB of headroom.
        val tags = Tags(trackGainDb = 9f, trackPeak = 0.5f)
        assertEquals(6.0206f, gain(tags, Mode.TRACK)!!, 0.01f)
        assertEquals(9f, gain(tags, Mode.TRACK, clip = false)!!, 0.001f)
        // A hot master peaking at 1.25 is pulled down to about -1.94 dB.
        assertEquals(-1.938f, gain(Tags(trackGainDb = 0f, trackPeak = 1.25f), Mode.TRACK)!!, 0.01f)
    }

    @Test
    fun totalGainIsClamped() {
        assertEquals(-20f, gain(Tags(trackGainDb = -30f), Mode.TRACK, clip = false)!!, 0.001f)
        assertEquals(12f, gain(Tags(trackGainDb = 20f), Mode.TRACK, clip = false)!!, 0.001f)
    }

    @Test
    fun readsTagsTheWayFilesWriteThem() {
        val raw = mapOf(
            "REPLAYGAIN_TRACK_GAIN" to "-7.12 dB",
            "REPLAYGAIN_TRACK_PEAK" to "0.988525",
            "REPLAYGAIN_ALBUM_GAIN" to "garbage",
        )
        val tags = Tags.read(raw::get)!!
        assertEquals(-7.12f, tags.trackGainDb!!, 0.001f)
        assertEquals(0.988525f, tags.trackPeak!!, 0.0001f)
        assertNull(tags.albumGainDb)
        assertNull(Tags.read { null })
        assertNull(DesktopVolumeLeveling.parseDb("99 dB"))
        assertNull(DesktopVolumeLeveling.parsePeak("0"))
    }

    @Test
    fun linearMatchesDecibels() {
        assertEquals(1f, DesktopVolumeLeveling.linear(null))
        assertEquals(0.5012f, DesktopVolumeLeveling.linear(-6f), 0.001f)
    }
}
