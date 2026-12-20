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

private fun LyricsStyle.effectBlurb(): String = when (this) {
    LyricsStyle.DEFAULT -> "Each word lifts and glows as it is sung"
    LyricsStyle.MOTION -> "Lines glide in with a soft, tight glow"
    LyricsStyle.WAVE -> "A shimmer runs through the words, no lift"
    LyricsStyle.LIFT -> "Words rise as they are sung, without glow"
    LyricsStyle.PLAIN -> "Just the highlight, no motion"
}

/** The style picker, at a PC window's shape: the style large, the five below, the lyric effect. */
@Composable
internal fun DesktopNowPlayingStylePicker(artwork: String?) {
    val open by DesktopNowPlayingStyle.pickerOpen.collectAsState()
    if (!open) return
    val saved by DesktopNowPlayingStyle.style.collectAsState()
    val savedEffect by DesktopNowPlayingStyle.lyricsEffect.collectAsState()
    var style by remember(open) { mutableStateOf(saved) }
    var effect by remember(open) { mutableStateOf(savedEffect) }
    var cassetteSkin by remember(open) { mutableStateOf(DesktopAnalogSkins.cassette.value) }
    var reelSkin by remember(open) { mutableStateOf(DesktopAnalogSkins.reel.value) }
    var displayMode by remember(open) { mutableStateOf(DesktopHardwareMode.mode.value) }
    var hardwareSpeed by remember(open) { mutableStateOf(DesktopHardwareMode.speed.value) }
    var coverGlass by remember(open) { mutableStateOf(DesktopHardwareMode.glass.value) }
    var mechanicalSounds by remember(open) { mutableStateOf(DesktopHardwareMode.soundEffects.value) }
    var boombox by remember(open) { mutableStateOf(DesktopHardwareMode.boombox.value) }
    val dismiss = { DesktopNowPlayingStyle.pickerOpen.value = false }
    DesktopDialogPanel(onDismiss = dismiss, maxWidth = 780) {
        Column(Modifier.brioVerticalScroll().padding(horizontal = 24.dp, vertical = 20.dp)) {
            Text(
                DesktopStrings["d_player_style", "Player style"],
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(14.dp))
            // A maximized window's shape, so the preview is the player as it will look here.
            Crossfade(Triple(style, cassetteSkin, reelSkin), animationSpec = tween(220), label = "stylePreview") { (shown, shownCassette, shownReel) ->
                NowPlayingStylePreview(
                    layout = shown.layout,
                    artwork = artwork,
                    look = shown.lookFor(null, shownCassette, shownReel),
                    title = shown.label,
                    highlighted = true,
                    stageWidth = 1_120.dp,
                    stageHeight = 620.dp,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1120f / 620f),
                )
            }
            Spacer(Modifier.height(14.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth < 610.dp) 3 else 4
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopPlayerStyle.entries.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { option ->
                                StyleChoice(
                                    title = option.label,
                                    selected = option == style,
                                    onClick = { style = option },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
            Text(
                style.blurb,
                style = MaterialTheme.typography.bodyMedium,
                color = DesktopSecondary,
                modifier = Modifier.padding(top = 8.dp),
            )
            // Cassette and Reel-to-Reel each keep their own skin, chosen here beside the style.
            val skinChoices: List<Pair<String, Boolean>>? = when (style) {
                DesktopPlayerStyle.CASSETTE -> CassetteSkin.entries.map { it.label to (it == cassetteSkin) }
                DesktopPlayerStyle.REEL_TO_REEL -> ReelSkin.entries.map { it.label to (it == reelSkin) }
                else -> null
            }
            if (skinChoices != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    DesktopStrings["d_player_skin", "Skin"],
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    skinChoices.forEachIndexed { index, (label, selected) ->
                        StyleChoice(
                            title = label,
                            selected = selected,
                            onClick = {
                                if (style == DesktopPlayerStyle.CASSETTE) cassetteSkin = CassetteSkin.entries[index]
                                else reelSkin = ReelSkin.entries[index]
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    if (style == DesktopPlayerStyle.CASSETTE) cassetteSkin.blurb else reelSkin.blurb,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DesktopSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            // Hardware Mode turns the chosen player into the whole machine; Standard keeps today's player.
            if (style.hardwareDevice != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    DesktopStrings["d_display_mode", "Display"],
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DisplayMode.entries.forEach { option ->
                        StyleChoice(
                            title = option.label,
                            selected = option == displayMode,
                            onClick = { displayMode = option },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    displayMode.blurb,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DesktopSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (displayMode == DisplayMode.HARDWARE) {
                    if (style.hardwareDevice == HardwareDevice.CASSETTE) {
                        HardwareChoiceRow(
                            "Cassette machine", listOf("Deck", "Boombox"), if (boombox) 1 else 0,
                            { boombox = it == 1 },
                            if (boombox) "A portable stereo with speakers and a carrying handle" else "A hi-fi cassette deck",
                        )
                    }
                    HardwareChoiceRow(
                        "Song change", HardwareSpeed.entries.map { it.label }, hardwareSpeed.ordinal,
                        { hardwareSpeed = HardwareSpeed.entries[it] }, hardwareSpeed.blurb,
                    )
                    if (style.hardwareDevice != HardwareDevice.REEL_TO_REEL) {
                        HardwareChoiceRow(
                            "Cover glass", CoverGlass.entries.map { it.label }, coverGlass.ordinal,
                            { coverGlass = CoverGlass.entries[it] }, coverGlass.blurb,
                        )
                    }
                    HardwareChoiceRow(
                        "Mechanical sounds", listOf("Off", "On"), if (mechanicalSounds) 1 else 0,
                        { mechanicalSounds = it == 1 },
                        "Clicks and clunks at a quarter of full volume. They stay silent with WASAPI Exclusive.",
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                DesktopStrings["d_lyrics_effect", "Lyrics effect"],
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                DesktopStrings["d_lyrics_effect_subtitle", "How the sung words light up, in every style"],
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricsStyle.entries.forEach { option ->
                    StyleChoice(
                        title = option.effectLabel(),
                        selected = option == effect,
                        onClick = { effect = option },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(
                effect.effectBlurb(),
                style = MaterialTheme.typography.bodyMedium,
                color = DesktopSecondary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                TextButton(onClick = dismiss) { Text(DesktopStrings["cancel", "Cancel"]) }
                Button(onClick = {
                    DesktopNowPlayingStyle.set(style)
                    DesktopNowPlayingStyle.setLyricsEffect(effect)
                    DesktopAnalogSkins.setCassette(cassetteSkin)
                    DesktopAnalogSkins.setReel(reelSkin)
                    DesktopHardwareMode.set(displayMode)
                    DesktopHardwareMode.setSpeed(hardwareSpeed)
                    DesktopHardwareMode.setGlass(coverGlass)
                    DesktopHardwareMode.setSoundEffects(mechanicalSounds)
                    DesktopHardwareMode.setBoombox(boombox)
                    dismiss()
                }) { Text(DesktopStrings["apply", "Apply"]) }
            }
        }
    }
}

@Composable
private fun StyleChoice(title: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .clip(shape)
            .background(
                when {
                    selected -> DesktopAccent.copy(alpha = 0.22f)
                    hovered -> Color.White.copy(alpha = 0.08f)
                    else -> Color.White.copy(alpha = 0.04f)
                },
            )
            .border(BorderStroke(1.dp, if (selected) DesktopAccent else Color.White.copy(alpha = 0.08f)), shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.75f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One of Hardware Mode's options: a title, a row of choices and a line on the chosen one. */
@Composable
private fun HardwareChoiceRow(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit, blurb: String) {
    Spacer(Modifier.height(14.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, label ->
            StyleChoice(title = label, selected = index == selected, onClick = { onSelect(index) }, modifier = Modifier.weight(1f))
        }
    }
    Text(blurb, style = MaterialTheme.typography.bodyMedium, color = DesktopSecondary, modifier = Modifier.padding(top = 8.dp))
}
