package com.music.bitchord.desktop.refined

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopLook

/** What a Studio look's surfaces are made of. */
@Immutable
internal data class StudioMaterial(
    /** How solid a pane standing on the background is: the sidebar, a drawer. */
    val pane: Float,
    /** The same for what floats over moving content: the player bar, menus, dialogs. */
    val sheet: Float,
    /** Blurs what is behind a sheet, live. */
    val live: Boolean,
    val blurDp: Float,
    /** The light along a surface's edge, top and bottom. */
    val rimTop: Color,
    val rimBottom: Color,
    /** A sheen down from the top edge. */
    val sheen: Color,
    val shadow: Color,
    /** How a control answers the pointer. */
    val answer: StudioAnswer,
)

internal enum class StudioAnswer { EDGE, SATIN, LIFT, WASH }

/** The accent, on its own because it may change with every song while nothing else does. */
@Stable
internal class StudioAccent(color: Color, on: Color) {
    var color by mutableStateOf(color)
    var on by mutableStateOf(on)
}

/** [look]'s colours and measures. [solid] is the fallback without transparency or blur. */
internal fun studioTokens(look: DesktopLook, style: StudioStyle, solid: Boolean = false, live: StudioAccent? = null): BrioTokens {
    val base = when (look) {
        DesktopLook.LIQUID_GLASS -> dark(0xFF0D1119, 0xFF1D2330, 0xFF2D3545, 0xFFF1F4F9, 0xFFC9D0DC, 0xFFA9B3C3, 0xFFDCE6F2).copy(radius = 10.dp, radiusLarge = 16.dp)
        DesktopLook.WALLPAPER -> dark(0xFF11141A, 0xFF1E222A, 0xFF2F353F, 0xFFF2F4F7, 0xFFCBD0D8, 0xFFAEB5C0, 0xFFE8ECF1).copy(radius = 9.dp, radiusLarge = 14.dp)
        DesktopLook.ATMOSPHERE -> dark(0xFF100E0F, 0xFF1D1A1B, 0xFF302B2B, 0xFFF4F0EB, 0xFFCFC7BE, 0xFFB3A99F, 0xFFF0E4D3)
        DesktopLook.GRAPHITE -> dark(0xFF111214, 0xFF1C1E22, 0xFF292C31, 0xFFE8ECF1, 0xFFA6AFBC, 0xFF929BA8, 0xFFD5DAE1).copy(radius = 6.dp, radiusLarge = 10.dp)
        DesktopLook.PORCELAIN -> BrioTokens(
            ground = Color(0xFFF5F3EF), panel = Color(0xFFFFFFFF), raised = Color(0xFFEAE7E0),
            text = Color(0xFF25282C), textSoft = Color(0xFF4C5056), textDim = Color(0xFF5B5F65),
            ownAccent = Color(0xFF75553A), ownOnAccent = Color(0xFFFFFFFF), danger = Color(0xFFB3261E),
            edge = Color(0x2425282C), hover = Color(0x0F25282C), ownSelected = Color(0x1A5C4630),
            radius = 10.dp, radiusLarge = 14.dp, light = true,
        )
        else -> return BrioTokens()
    }
    val accent = style.accent.color?.let { accentFor(Color(it), base.light) } ?: base.ownAccent
    // Some of the accent goes into the panels, never enough to move them far from grey.
    val own = if (style.accent == StudioAccentFrom.LOOK || style.accent == StudioAccentFrom.ALBUM) base.ownAccent else accent
    val stain = (if (base.light || look == DesktopLook.GRAPHITE) 0.05f else 0.10f) * style.tint
    val white = Color.White
    val glow = style.highlight
    val clear = if (solid) 0f else style.transparency
    val material = when (look) {
        DesktopLook.LIQUID_GLASS -> StudioMaterial(0.78f - 0.56f * clear, 0.90f - 0.34f * clear, !solid, 14f + 34f * style.frost, white.copy(alpha = 0.10f + 0.42f * glow), white.copy(alpha = 0.04f + 0.12f * glow), white.copy(alpha = 0.10f * glow), Color.Black.copy(alpha = 0.55f), StudioAnswer.EDGE)
        DesktopLook.WALLPAPER -> StudioMaterial(0.84f - 0.52f * clear, 0.92f - 0.30f * clear, !solid, 14f + 34f * style.frost, white.copy(alpha = 0.08f + 0.26f * glow), white.copy(alpha = 0.04f + 0.08f * glow), white.copy(alpha = 0.05f * glow), Color.Black.copy(alpha = 0.5f), StudioAnswer.WASH)
        DesktopLook.ATMOSPHERE -> StudioMaterial(0.70f - 0.56f * clear, 0.92f - 0.30f * clear, !solid, 14f + 34f * style.frost, white.copy(alpha = 0.06f + 0.20f * glow), white.copy(alpha = 0.03f + 0.06f * glow), white.copy(alpha = 0.04f * glow), Color.Black.copy(alpha = 0.55f), StudioAnswer.WASH)
        DesktopLook.PORCELAIN -> StudioMaterial(0.92f - 0.40f * clear, 1f - 0.24f * clear, !solid && clear > 0.02f, 14f + 34f * style.frost, white.copy(alpha = 0.85f), Color(0xFF4A4034).copy(alpha = 0.10f + 0.08f * glow), white.copy(alpha = 0.35f * glow), Color(0xFF4A4034).copy(alpha = 0.10f + 0.20f * glow), StudioAnswer.LIFT)
        // Graphite is matte: nothing shows through it, so nothing is ever blurred for it.
        else -> StudioMaterial(1f, 1f, false, 0f, white.copy(alpha = 0.05f + 0.20f * glow), white.copy(alpha = 0.03f + 0.05f * glow), white.copy(alpha = 0.05f * glow), Color.Black.copy(alpha = 0.6f), StudioAnswer.SATIN)
    }
    return base.copy(
        panel = lerp(base.panel, own, stain), raised = lerp(base.raised, own, stain),
        ownAccent = accent, ownOnAccent = inkOn(accent), live = live.takeIf { style.accent == StudioAccentFrom.ALBUM },
        // Without transparency everything is simply solid.
        material = if (solid) material.copy(pane = 1f, sheet = 1f) else material,
    )
}

private fun dark(ground: Long, panel: Long, raised: Long, text: Long, soft: Long, dim: Long, accent: Long): BrioTokens {
    val ink = Color(text)
    return BrioTokens(
        ground = Color(ground), panel = Color(panel), raised = Color(raised), text = ink, textSoft = Color(soft), textDim = Color(dim),
        ownAccent = Color(accent), ownOnAccent = Color(ground), edge = ink.copy(alpha = 0.14f), hover = ink.copy(alpha = 0.08f), ownSelected = ink.copy(alpha = 0.14f),
    )
}

/** What can be read on [accent]. */
internal fun inkOn(accent: Color): Color {
    val dark = Color(0xFF111419)
    return if (contrast(dark, accent) >= contrast(Color.White, accent)) dark else Color.White
}

/** [color] made light enough to stand on a dark look, or dark enough for a light one, its hue kept. */
internal fun accentFor(color: Color, light: Boolean): Color {
    val (against, toward) = if (light) Color(0xFFEAE7E0) to Color.Black else Color(0xFF2F353F) to Color.White
    val wanted = if (light) 5f else 6f
    var out = color.copy(alpha = 1f)
    var step = 0
    while (contrast(out, against) < wanted && step++ < 24) out = lerp(out, toward, 0.08f)
    return out
}

/** How much of [ground] must lie over [picture] before [ink] reads on it at [ratio]. */
internal fun veilFor(picture: Color, ground: Color, ink: Color, ratio: Float = 4.6f): Float {
    var veil = 0f
    while (veil < 1f && contrast(ground.copy(alpha = veil).compositeOver(picture), ink) < ratio) veil += 0.02f
    return veil.coerceAtMost(1f)
}
