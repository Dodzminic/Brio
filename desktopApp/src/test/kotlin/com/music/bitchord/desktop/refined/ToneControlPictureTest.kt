package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.ToneKnobs
import kotlin.test.Test

class ToneControlPictureTest {
    @Test
    fun `the knobs, wide and narrow`() {
        for (w in listOf(560, 300)) refinedPicture("tone-$w", w, 430) { Box(Modifier.fillMaxSize().background(BrioTokens().panel).padding(20.dp)) { ToneKnobs(Modifier.fillMaxWidth()) } }
    }
}
