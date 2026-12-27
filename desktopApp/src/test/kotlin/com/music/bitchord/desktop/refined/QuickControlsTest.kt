package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.music.bitchord.desktop.DesktopEqualizerMode
import com.music.bitchord.desktop.DesktopEqualizerSettings
import com.music.bitchord.desktop.DesktopEqualizerSettings.Shaper
import com.music.bitchord.desktop.DesktopQuickControls
import com.music.bitchord.desktop.QuickPanel
import com.music.bitchord.desktop.DesktopPlayerHost
import com.music.bitchord.ui.player.PlayerPlatform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Only looks: these settings are the ones of whoever runs the tests, so nothing here changes any. */
class QuickControlsTest {
    init { PlayerPlatform.install(DesktopPlayerHost) }

    @Test
    fun `every tab, in a wide window and in a small one`() {
        for (tab in 0..3) for ((w, h) in listOf(460 to 860, 460 to 560)) refinedPicture("quick-$tab-$h", w, h) {
            Box(Modifier.fillMaxSize().background(Color(0xFF2A2430)), Alignment.CenterEnd) { QuickPanel(null, {}, {}, tab) }
        }
    }

    @Test
    fun `one thing shapes the sound at a time`() {
        for (mode in DesktopEqualizerMode.entries) {
            assertEquals(Shaper.OFF, DesktopEqualizerSettings.shaper(false, mode))
            assertEquals(if (mode == DesktopEqualizerMode.TONE) Shaper.TONE else Shaper.EQUALIZER, DesktopEqualizerSettings.shaper(true, mode))
        }
    }

    @Test
    fun `Escape closes the panel once and then goes on`() {
        DesktopQuickControls.open.value = true
        assertTrue(DesktopQuickControls.close())
        assertFalse(DesktopQuickControls.close())
    }
}
