package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.music.bitchord.desktop.refined.BrioTokens
import com.music.bitchord.desktop.refined.accentFor

/**
 * The plain colours the panels are written in. As they come they are the white on black every look
 * but the light one uses; [of] turns them over for a look whose surfaces are light.
 */
@Immutable
internal data class DesktopInk(
    val ink: Color = Color.White,
    val paper: Color = Color.Black,
    val secondary: Color = Color(0xFF8E8E93),
    val divider: Color = Color(0xFF2C2C2E),
    val card: Color = Color(0xFA1A1A1D),
    val destructive: Color = Color(0xFFFF453A),
    val light: Boolean = false,
) {
    companion object {
        /** [tokens]' own for a Studio look, and the ones above for the two that came before it. */
        fun of(tokens: BrioTokens): DesktopInk = when {
            tokens.light -> DesktopInk(tokens.text, Color.White, tokens.textDim, tokens.edge, tokens.panel, tokens.danger, light = true)
            tokens.material != null -> DesktopInk(secondary = tokens.textDim, divider = tokens.edge, card = tokens.panel)
            else -> DesktopInk()
        }
    }
}

internal val LocalDesktopInk = staticCompositionLocalOf { DesktopInk() }

/** Words and icons, and washes made from them. */
internal val PanelInk: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.ink

/** What is written on something filled with [PanelInk]. */
internal val PanelPaper: Color @Composable @ReadOnlyComposable get() = LocalDesktopInk.current.paper

/** A meaning's own colour, such as a warning's amber, made dark enough for a light look. */
@Composable
@ReadOnlyComposable
internal fun Color.onPanel(): Color = if (LocalDesktopInk.current.light) accentFor(this, light = true) else this

