package com.music.bitchord.desktop.refined

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopInk
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.LocalDesktopInk
import com.music.bitchord.desktop.desktopColorScheme
import com.music.bitchord.desktop.desktopTypography
import com.music.bitchord.ui.components.LocalLightSurface

/** The chosen look's colours, type and inks around [content]. */
@Composable
internal fun BrioTheme(
    /** The song whose cover the accent may follow. */
    playing: String? = null,
    content: @Composable () -> Unit,
) {
    val look by DesktopAppearanceSettings.look.collectAsState()
    val style by StudioAppearance.style(look).collectAsState()
    val solid by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    BrioDress(look, style, solid, rememberStudioAccent(look, style, playing), content)
}

/** [content] in [look] whatever the window wears: the gallery's preview, and the window itself. */
@Composable
internal fun BrioDress(look: DesktopLook, style: StudioStyle, solid: Boolean, accent: StudioAccent?, content: @Composable () -> Unit) {
    // The accent is left out of what this is remembered by: it changes on its own, inside.
    val tokens = remember(look, style.copy(source = StudioSource.DEFAULT, image = "", frost = style.frost), solid, accent) { studioTokens(look, style, solid, accent) }
    val ink = remember(tokens) { DesktopInk.of(tokens) }
    MaterialTheme(remember(look, tokens) { desktopColorScheme(look, tokens) }, typography = desktopTypography()) {
        // The two older looks keep the colour that was there.
        val words = if (look.studio) tokens.text else LocalContentColor.current
        CompositionLocalProvider(LocalBrioTokens provides tokens, LocalDesktopInk provides ink, LocalContentColor provides words, LocalLightSurface provides tokens.light, content = content)
    }
}

/**
 * The player's own dress, whatever the window around it wears: a record deck or a cassette was
 * painted for the dark, and choosing a look must not repaint it.
 */
@Composable
internal fun PlayerDress(content: @Composable () -> Unit) {
    // Always the same shape of composition, so changing the look with a player open leaves it open.
    val studio = LocalBrioTokens.current.material != null
    val scheme = if (studio) remember { desktopColorScheme(DesktopLook.REFINED) } else MaterialTheme.colorScheme
    MaterialTheme(scheme, typography = desktopTypography()) {
        CompositionLocalProvider(
            LocalBrioTokens provides if (studio) BrioTokens() else LocalBrioTokens.current,
            LocalDesktopInk provides DesktopInk(),
            LocalLightSurface provides false,
            LocalContentColor provides if (studio) Color.White else LocalContentColor.current,
            content = content,
        )
    }
}

/**
 * The window's background under a Studio look, and the stage panes borrow it from. [art] is asked for
 * inside, so a cover under the pointer redraws nothing but the background.
 */
@Composable
internal fun StudioWindow(look: DesktopLook, art: () -> StudioArt, content: @Composable (scene: @Composable () -> Unit) -> Unit) {
    val style by StudioAppearance.style(look).collectAsState()
    val stage = remember(look) { StudioStage() }
    CompositionLocalProvider(LocalStudioStage provides stage) {
        key(look) { Box { StudioDirector(stage, look, style, art()) } }
        content { StudioScene(stage, style) }
    }
}
