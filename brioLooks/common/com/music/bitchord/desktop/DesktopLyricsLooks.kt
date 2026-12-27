package com.music.bitchord.desktop

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.desktop.atmosphere.LyricStage
import com.music.bitchord.desktop.atmosphere.WordsAlign
import com.music.bitchord.desktop.atmosphere.WordsLook
import com.music.bitchord.desktop.atmosphere.WordsUnder
import com.music.bitchord.desktop.atmosphere.secondColor
import com.music.bitchord.desktop.atmosphere.wordsColor
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.player.LocalLyricPresentation
import com.music.bitchord.ui.player.LyricPlace
import com.music.bitchord.ui.player.LyricPresentation
import com.music.bitchord.ui.player.LyricStageArgs
import com.music.bitchord.ui.player.LyricUnder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where the lyrics stand between the credits and the controls. */
internal enum class LyricsHeight(val label: String, val compact: Float, val page: Float) {
    HIGHER("Higher", -0.5f, -0.36f), CENTERED("Centered", 0f, 0f), LOWER("Lower", 0.5f, 0.36f)
}

/** Adaptive letters grow with the room there is; the others keep one size in dp for a page, for beside the cover and for one line. */
internal enum class LyricsSize(val label: String, private val page: Int, private val compact: Int, private val line: Int) {
    ADAPTIVE("Adaptive", 0, 0, 0), SMALL("Small", 28, 22, 16), MEDIUM("Medium", 38, 30, 20), LARGE("Large", 52, 40, 24);

    fun at(place: LyricPlace): Dp = if (this == ADAPTIVE) Dp.Unspecified else when (place) { LyricPlace.FULL -> page; LyricPlace.COMPACT -> compact; LyricPlace.LINE -> line }.dp
}

/** How one player shows its lyrics: one of the five effects, or Lyrical with everything it can be set to. */
@Serializable
internal data class LyricsChoice(
    /** Also what shows lyrics Lyrical cannot follow, and the list you scroll. */
    val effect: LyricsStyle = LyricsStyle.DEFAULT,
    val lyrical: Boolean = false,
    val look: WordsLook = WordsLook(),
    val size: LyricsSize = LyricsSize.ADAPTIVE,
    val height: LyricsHeight = LyricsHeight.CENTERED,
    val under: WordsUnder = WordsUnder.NONE,
) {
    val label get() = if (lyrical) "Lyrical" else effect.effectLabel()
}

/** One choice for every player, and one of its own for each that was given it. */
@Serializable
internal data class LyricsLooks(val everywhere: LyricsChoice = LyricsChoice(), val own: Map<String, LyricsChoice> = emptyMap()) {
    fun of(spot: String?) = own[spot] ?: everywhere

    /** [choice] for [spot], or for all of them where it is null. */
    fun with(spot: String?, choice: LyricsChoice) = if (spot == null) copy(everywhere = choice) else copy(own = own + (spot to choice))
    fun shared(spot: String) = copy(own = own - spot)

    fun save(write: (String, String) -> Unit) {
        write(KEY, json.encodeToString(serializer(), this))
        // Read by an older Brio, and by this one should the rest ever be unreadable.
        write(KEY_EFFECT, everywhere.effect.name)
    }

    companion object {
        private const val KEY = "lyrics_looks"
        private const val KEY_EFFECT = "lyrics_effect"
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        /** Before 1.23.2 there was one effect for everything: it goes on as it was. */
        fun load(read: (String) -> String?): LyricsLooks =
            read(KEY)?.let { text -> runCatching { json.decodeFromString(serializer(), text) }.getOrNull() }?.let { all ->
                fun LyricsChoice.sound() = copy(look = look.sound())
                LyricsLooks(all.everywhere.sound(), all.own.mapValues { it.value.sound() })
            } ?: LyricsLooks(LyricsChoice(LyricsStyle.entries.firstOrNull { it.name == read(KEY_EFFECT) } ?: LyricsStyle.DEFAULT))
    }
}

internal object DesktopLyricsLooks {
    /** The column beside the page; every player goes by the name of its style. */
    const val PANEL = "PANEL"
    private val persistence by lazy { DesktopPersistence() }
    val looks = MutableStateFlow(LyricsLooks.load(persistence::saved))
    /** The effect of every player that has none of its own. */
    val effect = MutableStateFlow(looks.value.everywhere.effect)

    fun set(next: LyricsLooks) {
        if (next == looks.value) return
        next.save(persistence::saveString)
        looks.value = next
        effect.value = next.everywhere.effect
    }
}

/** Lyrics inside [content] as they were chosen for [spot]. */
@Composable
internal fun WithLyrics(spot: String, content: @Composable () -> Unit) {
    val looks by DesktopLyricsLooks.looks.collectAsState()
    val choice = looks.of(spot)
    CompositionLocalProvider(LocalLyricPresentation provides remember(choice) { choice.presentation() }, content = content)
}

internal fun LyricsChoice.presentation() = LyricPresentation(
    stage = if (lyrical) { args, modifier -> PlayerLyricStage(args, this, modifier) } else null,
    effect = effect,
    compactBias = height.compact,
    under = when (under) { WordsUnder.NONE -> LyricUnder.NONE; WordsUnder.TRANSLATION -> LyricUnder.TRANSLATION; WordsUnder.ROMANIZED -> LyricUnder.ROMANIZED },
)

/** Atmosphere's lyric stage in one of the three places of a player, on the player's own clock and in its color. */
@Composable
internal fun PlayerLyricStage(args: LyricStageArgs, choice: LyricsChoice, modifier: Modifier) {
    // The one line under the title starts where the title does.
    val look = if (args.place == LyricPlace.LINE) choice.look.copy(align = WordsAlign.LEFT) else choice.look
    val colors = remember(args.accent) { listOf(args.accent.toArgb(), args.accent.toArgb()) }
    LyricStage(
        args.lines, args.under, args.clock, args.playing, look, wordsColor(look, colors), calm = LocalReduceMotion.current,
        // The widest line keeps off the edge of the window.
        if (args.place == LyricPlace.LINE) modifier else modifier.padding(horizontal = 16.dp),
        letters = when (args.place) { LyricPlace.FULL -> 0.062f; LyricPlace.COMPACT -> 0.105f; LyricPlace.LINE -> 0.46f },
        alone = args.place == LyricPlace.LINE,
        second = secondColor(colors),
        place = when (args.place) { LyricPlace.FULL -> choice.height.page; LyricPlace.COMPACT -> choice.height.compact; LyricPlace.LINE -> 0f },
        fixed = choice.size.at(args.place),
        fits = true,
    )
}
