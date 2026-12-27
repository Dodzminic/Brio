package com.music.bitchord.looks

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.BrioTokens as Look
import com.music.bitchord.desktop.refined.LocalBrioTokens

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

/** Brio's own colors around [content], for its own controls and for the system's alike. */
@Composable
internal fun BrioDress(light: Boolean, content: @Composable () -> Unit) {
    val look = if (light) DAY else NIGHT
    val scheme = remember(light) {
        (if (light) lightColorScheme() else darkColorScheme()).copy(
            primary = look.accent, onPrimary = look.onAccent, primaryContainer = look.raised, onPrimaryContainer = look.text,
            secondary = look.textSoft, onSecondary = look.ground, secondaryContainer = look.raised, onSecondaryContainer = look.text,
            tertiary = look.textSoft, onTertiary = look.ground, background = look.ground, onBackground = look.text,
            surface = look.ground, onSurface = look.text, surfaceVariant = look.raised, onSurfaceVariant = look.textDim, surfaceTint = Color.Transparent,
            surfaceContainerLowest = look.ground, surfaceContainerLow = look.panel, surfaceContainer = look.panel, surfaceContainerHigh = look.raised, surfaceContainerHighest = look.raised,
            outline = look.textDim, outlineVariant = look.edge, error = look.danger,
        )
    }
    MaterialTheme(scheme, MaterialTheme.shapes, MaterialTheme.typography) {
        CompositionLocalProvider(LocalBrioTokens provides look, LocalContentColor provides look.text, content = content)
    }
}
