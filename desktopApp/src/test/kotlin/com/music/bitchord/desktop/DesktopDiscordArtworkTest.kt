package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopDiscordArtworkTest {
    @Test
    fun sameSongMatchesAcrossTailsAndAccents() {
        assertTrue(DesktopDiscordArtwork.matches("Iris (Remastered 2023)", "The Goo Goo Dolls", "Iris", "Goo Goo Dolls"))
        assertTrue(DesktopDiscordArtwork.matches("Beyoncé - Halo", "Beyoncé", "Beyoncé", "Beyonce"))
    }

    @Test
    fun differentSongOrArtistIsRejected() {
        assertFalse(DesktopDiscordArtwork.matches("Iris", "Live", "Iris", "Goo Goo Dolls"))
        assertFalse(DesktopDiscordArtwork.matches("Slide", "Goo Goo Dolls", "Iris", "Goo Goo Dolls"))
    }
}
