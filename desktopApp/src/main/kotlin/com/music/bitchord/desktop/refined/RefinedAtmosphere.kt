package com.music.bitchord.desktop.refined

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopGrain
import com.music.bitchord.desktop.DesktopMesh
import kotlinx.coroutines.delay

/**
 * The Refined page background: a quiet cool gradient under the sandy grain, taking on the colours of
 * the cover the pointer rests on. A cover only passed over never starts a change, and a newer one
 * replaces a change still waiting.
 */
@Composable
internal fun RefinedAtmosphere(artworkUrl: String?, transparentBase: Boolean) {
    val tokens = LocalBrioTokens.current
    val simple by DesktopAppearanceSettings.performanceMode.collectAsState()
    var settled by remember { mutableStateOf<String?>(null) }
    // The last cover stays through the fade out, so the colour leaves instead of cutting.
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(artworkUrl) {
        delay(BrioMotion.AMBIENT_DWELL)
        settled = artworkUrl
        if (artworkUrl != null) shown = artworkUrl
    }
    Box(Modifier.fillMaxSize().background(tokens.ground.copy(alpha = if (transparentBase) 0.86f else 1f))) {
        if (simple) return@Box
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.radialGradient(listOf(tokens.textDim.copy(alpha = 0.13f), Color.Transparent), Offset(size.width * 0.12f, 0f), size.maxDimension * 0.62f))
            drawRect(Brush.radialGradient(listOf(tokens.raised.copy(alpha = 0.75f), Color.Transparent), Offset(size.width, size.height * 0.1f), size.maxDimension * 0.7f))
        }
        val presence by animateFloatAsState(if (settled != null) 1f else 0f, brioSpec(BrioMotion.AMBIENT, arriving = false), label = "ambient")
        val cover = shown
        if (cover != null && presence > 0f) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = presence }) {
                DesktopMesh(cover)
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.verticalGradient(listOf(tokens.ground.copy(alpha = 0.34f), tokens.ground.copy(alpha = 0.74f), tokens.ground.copy(alpha = 0.92f))))
                }
            }
        }
        val grain by DesktopAppearanceSettings.grain.collectAsState()
        if (grain) DesktopGrain()
    }
}
