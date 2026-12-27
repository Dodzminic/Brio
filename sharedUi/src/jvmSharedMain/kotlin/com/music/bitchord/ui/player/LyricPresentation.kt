package com.music.bitchord.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.components.LocalReduceMotion
import org.jetbrains.compose.resources.stringResource

/** The three places a player keeps for lyrics. */
enum class LyricPlace {
    /** One line over the scrubber. */
    LINE,

    /** The few lines beside the artwork. */
    COMPACT,

    /** The whole lyrics page. */
    FULL,
}

/** What a platform's own lyric stage is given. [clock] is the player's one lyric clock: read it only while drawing. */
class LyricStageArgs(
    val place: LyricPlace,
    val lines: List<LyricLine>,
    val under: List<LyricLine>?,
    val clock: LongState,
    val playing: Boolean,
    val accent: Color,
)

/** Which second line comes up by itself with every song. */
enum class LyricUnder { NONE, TRANSLATION, ROMANIZED }

/** How a platform wants its lyrics shown. Not provided at all, the player shows them as it always has. */
class LyricPresentation(
    /** Draws timed lyrics in the player's stead; null for the player's own effects. */
    val stage: (@Composable (LyricStageArgs, Modifier) -> Unit)? = null,
    /** One of the player's own effects, over the one in Settings. */
    val effect: LyricsStyle? = null,
    /** Where the few lines beside the artwork stand between the credits (-1) and the controls (1). */
    val compactBias: Float = -1f,
    val under: LyricUnder = LyricUnder.NONE,
)

val LocalLyricPresentation = staticCompositionLocalOf<LyricPresentation?> { null }

internal val compactLyricsAlignment: BiasAlignment
    @Composable get() = BiasAlignment(-1f, LocalLyricPresentation.current?.compactBias ?: -1f)

internal fun List<LyricLine>.timed() = any { it.timeMs > 0L }

/** The height one staged line gets over the scrubber. */
private val STAGED_LINE: Dp = 42.dp

/**
 * [lines] on the platform's stage, for the two small places. False where there is no stage or nothing it could follow,
 * and then the caller shows them its own way. A click opens the whole page.
 */
@Composable
internal fun stagedCompactLyrics(
    place: LyricPlace,
    lines: List<LyricLine>,
    under: List<LyricLine>?,
    trackKey: String,
    playhead: LyricPlayhead,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
): Boolean {
    val stage = LocalLyricPresentation.current?.stage ?: return false
    if (!remember(lines) { lines.timed() }) return false
    val clock = rememberLyricClock(trackKey, playhead, isPlaying)
    Box(
        modifier
            .then(if (place == LyricPlace.LINE) Modifier.fillMaxWidth().height(STAGED_LINE) else Modifier.fillMaxSize())
            .openLyricsOnClick(onClick),
    ) {
        stage(LyricStageArgs(place, lines, under, clock, isPlaying, LocalPlayerAccent.current), Modifier.fillMaxSize())
    }
    return true
}

/** Pressing the lyrics opens their page. No tint: it would lie over them as a rectangle. */
@Composable
internal fun Modifier.openLyricsOnClick(onClick: () -> Unit): Modifier = clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClickLabel = stringResource(Res.string.open_lyrics),
    onClick = onClick,
).then(if (LocalPlayerLinks.current != null) Modifier.linkPointer() else Modifier)

/**
 * The whole page of lyrics on the platform's stage. Turning the wheel, dragging or pressing it brings [sheet], the
 * list that can be scrolled and pressed to seek, until the reader is done with it.
 */
@Composable
internal fun StagedLyricsPage(
    stage: @Composable (LyricStageArgs, Modifier) -> Unit,
    lines: List<LyricLine>,
    under: List<LyricLine>?,
    trackKey: String,
    playhead: LyricPlayhead,
    isPlaying: Boolean,
    active: Boolean,
    modifier: Modifier,
    sheet: @Composable (done: () -> Unit) -> Unit,
) {
    var reading by remember(trackKey) { mutableStateOf(false) }
    val read by rememberUpdatedState { reading = true }
    Crossfade(reading, modifier, if (LocalReduceMotion.current) snap() else tween(220), label = "lyricsPage") { list ->
        if (list) {
            sheet { reading = false }
        } else {
            val clock = rememberLyricClock(trackKey, playhead, isPlaying, active)
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Scroll) read()
                        }
                    }
                    .openLyricsOnClick { read() },
            ) {
                stage(LyricStageArgs(LyricPlace.FULL, lines, under, clock, isPlaying && active, LocalPlayerAccent.current), Modifier.fillMaxSize())
            }
        }
    }
}
