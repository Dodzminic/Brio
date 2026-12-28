package com.music.bitchord.looks

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.BrioTokens as Look
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.ui.components.LocalBrioStyle

/** Brio's room at night: near black with warmth in it, and lettering the color of old paper. */
internal val NIGHT = Look(
    ground = Color(BrioTokens.COLOR_ROOM), panel = Color(BrioTokens.COLOR_PANEL), raised = Color(0xFF2A241D),
    text = Color(BrioTokens.COLOR_INK), textSoft = Color(0xFFD0C5B6), textDim = Color(BrioTokens.COLOR_INK_QUIET),
    ownAccent = Color(BrioTokens.COLOR_INK), ownOnAccent = Color(BrioTokens.COLOR_ROOM), danger = Color(BrioTokens.COLOR_ALERT),
    edge = Color(BrioTokens.COLOR_INK).copy(alpha = 0.13f), hover = Color(BrioTokens.COLOR_INK).copy(alpha = 0.08f), ownSelected = Color(BrioTokens.COLOR_INK).copy(alpha = 0.12f),
    radius = 10.dp, radiusLarge = 16.dp,
)

/** The same room by day. */
internal val DAY = Look(
    ground = Color(0xFFF6F2EA), panel = Color(0xFFFFFDF8), raised = Color(0xFFEBE4D8),
    text = Color(0xFF26211A), textSoft = Color(0xFF4F473B), textDim = Color(0xFF635A4C),
    ownAccent = Color(0xFF2B251D), ownOnAccent = Color(0xFFFFFDF8), danger = Color(0xFFA6361F),
    edge = Color(0x2426211A), hover = Color(0x0F26211A), ownSelected = Color(0x1A26211A),
    radius = 10.dp, radiusLarge = 16.dp, light = true,
)

internal fun Look.scheme() = (if (light) lightColorScheme() else darkColorScheme()).copy(
    primary = accent, onPrimary = onAccent, primaryContainer = raised, onPrimaryContainer = text,
    secondary = textSoft, onSecondary = ground, secondaryContainer = raised, onSecondaryContainer = text,
    tertiary = textSoft, onTertiary = ground, tertiaryContainer = panel, onTertiaryContainer = text, background = ground, onBackground = text,
    surface = lerp(ground, panel, 0.5f), onSurface = text, surfaceVariant = raised, onSurfaceVariant = textDim, surfaceTint = Color.Transparent,
    surfaceContainerLowest = ground, surfaceContainerLow = lerp(ground, panel, 0.5f), surfaceContainer = panel, surfaceContainerHigh = lerp(panel, raised, 0.6f), surfaceContainerHighest = raised,
    outline = lerp(ground, text, 0.18f), outlineVariant = edge, error = danger,
)

/** The colors that are worn around [content], for Brio's own controls and for the system's alike. */
@Composable
internal fun BrioDress(light: Boolean, content: @Composable () -> Unit) {
    val look = wornTokens(dark = !light)
    MaterialTheme(remember(look) { look.scheme() }, MaterialTheme.shapes, MaterialTheme.typography) {
        CompositionLocalProvider(LocalBrioTokens provides look, LocalContentColor provides look.text, LocalBrioStyle provides true, content = content)
    }
}
