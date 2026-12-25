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
import kotlin.math.pow

/** The poster's edge: still, or moving to the music. Until 1.22.17 the moving one was a style of its own, Pulse. */
internal data class PosterEdge(val pulse: Boolean = false, val intensity: Int = 65, val smoothing: Int = 50) {
    /** 65 is the length Pulse always had, about 40 dp rather than the phone's 15: read from across a desk. */
    val boost get() = intensity / 25f

    /** 50 is the pace it always had; each quarter up halves it. */
    val pace get() = 2f.pow((50 - smoothing) / 25f)

    fun save(write: (String, String) -> Unit) {
        write("poster_edge", if (pulse) "PULSE" else "STATIC")
        write("poster_pulse_intensity", intensity.toString())
        write("poster_pulse_smoothing", smoothing.toString())
    }

    companion object {
        fun load(read: (String) -> String?) = PosterEdge(
            pulse = (read("poster_edge") ?: read("now_playing_style")) == "PULSE",
            intensity = read("poster_pulse_intensity")?.toIntOrNull()?.coerceIn(0, 100) ?: 65,
            smoothing = read("poster_pulse_smoothing")?.toIntOrNull()?.coerceIn(0, 100) ?: 50,
        )
    }
}

/** The style saved under [KEY_STYLE], or before there were five styles, as a layout. Pulse is Poster with its edge moving. */
internal fun savedPlayerStyle(read: (String) -> String?): DesktopPlayerStyle = when (val name = read("now_playing_style")) {
    "PULSE" -> DesktopPlayerStyle.POSTER
    else -> DesktopPlayerStyle.entries.firstOrNull { it.name == name } ?: when (read("now_playing_layout")) {
        NowPlayingLayout.VINYL.name -> DesktopPlayerStyle.VINYL
        NowPlayingLayout.POSTER.name -> DesktopPlayerStyle.POSTER
        else -> DesktopPlayerStyle.CLASSIC
    }
}

/**
 * The PC's player styles. Three are the phone's layouts as they are; Turntable is the same engine
 * dressed differently, the whole record with the cover pressed into it, so it needs no player of its own.
 */

internal enum class DesktopPlayerStyle(
    val label: String,
    val blurb: String,
    val layout: NowPlayingLayout,
    val vinyl: VinylAppearance = VinylAppearance(),
    val fullDisc: Boolean = false,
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
    CASSETTE("Cassette", "A transparent cassette with moving tape", NowPlayingLayout.POSTER),
    REEL_TO_REEL("Reel-to-Reel", "Two clear reels passing tape through an open transport", NowPlayingLayout.POSTER),
    ;

    val look get() = lookFor(null)

    /** The Signature turntable is a machine beside the controls, as the cassette and the reels are. */
    fun rendered(record: RecordSkin) = this == TURNTABLE && record == RecordSkin.SIGNATURE
    fun layoutWith(record: RecordSkin) = if (rendered(record)) NowPlayingLayout.POSTER else layout

    fun lookFor(position: PlaybackPosition?, cassetteSkin: CassetteSkin? = null, reelSkin: ReelSkin? = null, record: RecordSkin = DesktopAnalogSkins.record.value, edge: PosterEdge = PosterEdge(), preview: Boolean = false) = PlayerLookOverride(
        vinylAppearance = vinyl,
        vinylFullDisc = fullDisc,
        posterVisualizer = this == POSTER && edge.pulse,
        visualizerBoost = edge.boost,
        visualizerPace = edge.pace,
        visualizerPreview = preview,
        landscapeHeroArt = heroArt,
        artworkContent = when (this) {
            CASSETTE -> { frame, modifier -> DesktopCassetteArtwork(frame, modifier, position, cassetteSkin) }
            REEL_TO_REEL -> { frame, modifier -> DesktopReelToReelArtwork(frame, modifier, position, reelSkin) }
            TURNTABLE -> if (rendered(record)) { frame, modifier -> SignatureTurntableArtwork(frame, modifier) } else null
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
    private const val KEY_LYRICS_EFFECT = "lyrics_effect"
    private val persistence by lazy { DesktopPersistence() }

    private val _style = MutableStateFlow(savedPlayerStyle(persistence::saved))
    val style: StateFlow<DesktopPlayerStyle> = _style

    private val _layout = MutableStateFlow(_style.value.layoutWith(DesktopAnalogSkins.record.value))
    val layout: StateFlow<NowPlayingLayout> = _layout
    val vinylAppearance = MutableStateFlow(_style.value.vinyl)
    val vinylFullDisc = MutableStateFlow(_style.value.fullDisc)
    val posterEdge = MutableStateFlow(PosterEdge.load(persistence::saved))
    val posterVisualizer = MutableStateFlow(_style.value == DesktopPlayerStyle.POSTER && posterEdge.value.pulse)

    val lyricsEffect = MutableStateFlow(
        LyricsStyle.entries.firstOrNull { it.name == persistence.string(KEY_LYRICS_EFFECT) } ?: LyricsStyle.DEFAULT,
    )

    val pickerOpen = MutableStateFlow(false)

    fun set(style: DesktopPlayerStyle, edge: PosterEdge) {
        edge.save(persistence::saveString)
        posterEdge.value = edge
        persistence.saveString(KEY_STYLE, style.name)
        _style.value = style
        _layout.value = style.layoutWith(DesktopAnalogSkins.record.value)
        vinylAppearance.value = style.vinyl
        vinylFullDisc.value = style.fullDisc
        posterVisualizer.value = style == DesktopPlayerStyle.POSTER && edge.pulse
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

