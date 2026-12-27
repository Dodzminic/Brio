package com.music.bitchord.desktop

import androidx.compose.ui.unit.Dp
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.desktop.atmosphere.WordsLook
import com.music.bitchord.ui.player.LyricPlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the listener chose for lyrics, across an update and per player. Nothing here touches the listener's own. */
class DesktopLyricsLooksTest {
    private val lyrical = LyricsChoice(LyricsStyle.PLAIN, lyrical = true, look = WordsLook(size = 0.8f, gaps = 0.9f), size = LyricsSize.LARGE, height = LyricsHeight.LOWER)

    private fun LyricsLooks.kept(): LyricsLooks {
        val store = HashMap<String, String>()
        save(store::put)
        return LyricsLooks.load(store::get)
    }

    @Test
    fun `the effect chosen before the update stays, in every player`() {
        for (style in LyricsStyle.entries) {
            val looks = LyricsLooks.load(mapOf("lyrics_effect" to style.name)::get)
            assertEquals(LyricsChoice(style), looks.of(null))
            for (player in DesktopPlayerStyle.entries) assertEquals(looks.everywhere, looks.of(player.name))
        }
        assertEquals(LyricsLooks(), LyricsLooks.load(emptyMap<String, String>()::get))
        assertEquals(LyricsLooks(), LyricsLooks.load(mapOf("lyrics_effect" to "GONE")::get))
    }

    @Test
    fun `a player's own choice stands beside everybody's and can be given up again`() {
        val looks = LyricsLooks(LyricsChoice(LyricsStyle.WAVE)).with("MODERN", lyrical).kept()
        assertEquals(lyrical, looks.of("MODERN"))
        assertEquals(LyricsStyle.WAVE, looks.of("POSTER").effect)
        val moved = looks.with(null, LyricsChoice(LyricsStyle.LIFT))
        assertEquals(lyrical, moved.of("MODERN"), "a change for all leaves a player's own alone")
        assertEquals(LyricsStyle.LIFT, moved.shared("MODERN").of("MODERN").effect)
    }

    @Test
    fun `an older Brio still finds the effect, and a damaged setting falls back to it`() {
        val store = HashMap<String, String>()
        LyricsLooks(lyrical).save(store::put)
        assertEquals("PLAIN", store["lyrics_effect"])
        store["lyrics_looks"] = "{not json"
        assertEquals(LyricsChoice(LyricsStyle.PLAIN), LyricsLooks.load(store::get).everywhere)
        store["lyrics_looks"] = """{"everywhere":{"effect":"FROM_LATER","lyrical":true,"size":"HUGE","new":1,"look":{"size":9.0}}}"""
        val read = LyricsLooks.load(store::get).everywhere
        assertTrue(read.lyrical)
        assertEquals(LyricsSize.ADAPTIVE, read.size)
        assertEquals(1f, read.look.size, "out of range")
    }

    @Test
    fun `sizes grow from small to large and only Adaptive follows the window`() {
        for (place in LyricPlace.entries) {
            assertEquals(Dp.Unspecified, LyricsSize.ADAPTIVE.at(place))
            val fixed = listOf(LyricsSize.SMALL, LyricsSize.MEDIUM, LyricsSize.LARGE).map { it.at(place).value }
            assertEquals(fixed.sorted().distinct(), fixed)
        }
    }
}
