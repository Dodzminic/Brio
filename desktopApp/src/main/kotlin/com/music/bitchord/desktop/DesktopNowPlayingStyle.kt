package com.music.bitchord.desktop

import com.music.bitchord.ui.components.brioVerticalScroll
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.VinylAppearance
import com.music.bitchord.data.settings.VinylColorMode
import com.music.bitchord.data.settings.VinylFinish
import com.music.bitchord.ui.player.NowPlayingStylePreview
import com.music.bitchord.ui.player.PlayerLookOverride
import com.music.bitchord.playback.PlaybackPosition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The PC's player styles. Three are the phone's layouts as they are; Turntable and Pulse are the
 * same engines dressed differently — the whole record with the cover pressed into it, and the
 * poster with its rim moving to the music — so they need no player of their own.
 */
/** Pulse's rim bars at about 40 dp rather than the phone's 15: read from across a desk. */
private const val PULSE_BOOST = 2.6f

internal enum class DesktopPlayerStyle(
    val label: String,
    val blurb: String,
    val layout: NowPlayingLayout,
    val vinyl: VinylAppearance = VinylAppearance(),
    val fullDisc: Boolean = false,
    val visualizer: Boolean = false,
    val heroArt: Boolean = false,
) {
    CLASSIC("Classic", "Cover and controls side by side", NowPlayingLayout.DEFAULT),
    VINYL("Vinyl", "A black record on the platter", NowPlayingLayout.VINYL),
    POSTER("Poster", "The cover as a poster, lyrics beside it", NowPlayingLayout.POSTER),
    MODERN("Modern", "The cover fills the left side and fades into the controls", NowPlayingLayout.DEFAULT, heroArt = true),
    TURNTABLE(
        "Turntable", "The whole record turning, the cover pressed into it",
        NowPlayingLayout.VINYL,
        vinyl = VinylAppearance(colorMode = VinylColorMode.ALBUM, finish = VinylFinish.PICTURE_DISC),
        fullDisc = true,
    ),
    PULSE("Pulse", "The poster's edge moves to the music", NowPlayingLayout.POSTER, visualizer = true),
    CASSETTE("Cassette", "A transparent cassette with moving tape", NowPlayingLayout.POSTER),
    REEL_TO_REEL("Reel-to-Reel", "Two clear reels passing tape through an open transport", NowPlayingLayout.POSTER),
    ;

    val look get() = lookFor(null)

    fun lookFor(position: PlaybackPosition?, cassetteSkin: CassetteSkin? = null, reelSkin: ReelSkin? = null) = PlayerLookOverride(
        vinylAppearance = vinyl,
        vinylFullDisc = fullDisc,
        posterVisualizer = visualizer,
        visualizerBoost = if (visualizer) PULSE_BOOST else null,
        landscapeHeroArt = heroArt,
        artworkContent = when (this) {
            CASSETTE -> { frame, modifier -> DesktopCassetteArtwork(frame, modifier, position, cassetteSkin) }
            REEL_TO_REEL -> { frame, modifier -> DesktopReelToReelArtwork(frame, modifier, position, reelSkin) }
            else -> null
        },
    )
}

/**
 * The player's style and lyric effect, and whether the picker is up. One place, so the player's
 * long-press, its menu and the Settings row open the same picker and read the same choice.
 */
internal object DesktopNowPlayingStyle {
    private const val KEY_STYLE = "now_playing_style"
    private const val KEY_LAYOUT = "now_playing_layout"
    private const val KEY_LYRICS_EFFECT = "lyrics_effect"
    private val persistence by lazy { DesktopPersistence() }

    // Before there were five styles the choice was saved as a layout; that carries over.
    private val _style = MutableStateFlow(
        DesktopPlayerStyle.entries.firstOrNull { it.name == persistence.string(KEY_STYLE) }
            ?: when (persistence.string(KEY_LAYOUT)) {
                NowPlayingLayout.VINYL.name -> DesktopPlayerStyle.VINYL
                NowPlayingLayout.POSTER.name -> DesktopPlayerStyle.POSTER
                else -> DesktopPlayerStyle.CLASSIC
            },
    )
    val style: StateFlow<DesktopPlayerStyle> = _style

    private val _layout = MutableStateFlow(_style.value.layout)
    val layout: StateFlow<NowPlayingLayout> = _layout
    val vinylAppearance = MutableStateFlow(_style.value.vinyl)
    val vinylFullDisc = MutableStateFlow(_style.value.fullDisc)
    val posterVisualizer = MutableStateFlow(_style.value.visualizer)

    val lyricsEffect = MutableStateFlow(
        LyricsStyle.entries.firstOrNull { it.name == persistence.string(KEY_LYRICS_EFFECT) } ?: LyricsStyle.DEFAULT,
    )

    val pickerOpen = MutableStateFlow(false)

    fun set(style: DesktopPlayerStyle) {
        persistence.saveString(KEY_STYLE, style.name)
        _style.value = style
        _layout.value = style.layout
        vinylAppearance.value = style.vinyl
        vinylFullDisc.value = style.fullDisc
        posterVisualizer.value = style.visualizer
    }

    fun setLyricsEffect(effect: LyricsStyle) {
        persistence.saveString(KEY_LYRICS_EFFECT, effect.name)
        lyricsEffect.value = effect
    }
}

internal fun LyricsStyle.effectLabel(): String = when (this) {
    LyricsStyle.DEFAULT -> "Glow"
    LyricsStyle.MOTION -> "Motion"
    LyricsStyle.WAVE -> "Wave"
    LyricsStyle.LIFT -> "Lift"
    LyricsStyle.PLAIN -> "Plain"
}

internal fun LyricsStyle.effectBlurb(): String = when (this) {
    LyricsStyle.DEFAULT -> "Each word lifts and glows as it is sung"
    LyricsStyle.MOTION -> "Lines glide in with a soft, tight glow"
    LyricsStyle.WAVE -> "A shimmer runs through the words, no lift"
    LyricsStyle.LIFT -> "Words rise as they are sung, without glow"
    LyricsStyle.PLAIN -> "Just the highlight, no motion"
}

