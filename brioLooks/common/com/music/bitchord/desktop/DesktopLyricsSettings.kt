package com.music.bitchord.desktop

import com.music.bitchord.ui.player.PlayerPlatform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.desktop.atmosphere.AtmospherePresets
import com.music.bitchord.desktop.atmosphere.FactoryScene
import com.music.bitchord.desktop.atmosphere.HAS_POINTER
import com.music.bitchord.desktop.atmosphere.Letters
import com.music.bitchord.desktop.atmosphere.LyricSample
import com.music.bitchord.desktop.atmosphere.Movement
import com.music.bitchord.desktop.atmosphere.Shine
import com.music.bitchord.desktop.atmosphere.WordsLook
import com.music.bitchord.desktop.atmosphere.WordsUnder
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.BrioDropdown
import com.music.bitchord.desktop.refined.BrioMenuEntry
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.desktop.refined.brioClick
import com.music.bitchord.ui.player.LyricsStyleSample

/** Whose lyrics are being set. */
internal enum class LyricsScope { ALL, STYLE, PANEL;
    fun spot(style: DesktopPlayerStyle) = when (this) { ALL -> null; STYLE -> style.name; PANEL -> DesktopLyricsLooks.PANEL }
    fun label(style: DesktopPlayerStyle) = when (this) { ALL -> "All players"; STYLE -> style.label; PANEL -> "Side panel" }
}

/** Five effects and Lyrical, as one row of choices. */
private val EFFECTS: List<LyricsStyle?> = LyricsStyle.entries.filter { it != LyricsStyle.DEFAULT || HAS_POINTER } + null

/** Everything about the lyrics of the regular players. Nothing holds until Apply. */
@Composable
internal fun ColumnScope.LyricsSettings(looks: LyricsLooks, scope: LyricsScope, style: DesktopPlayerStyle, machine: Boolean, onScope: (LyricsScope) -> Unit, onChange: (LyricsLooks) -> Unit) {
    val spot = scope.spot(style)
    val now = looks.of(spot)
    fun change(to: LyricsChoice) = onChange(looks.with(spot, to))
    SettingRow("Use for", blurb = when {
        spot == null && looks.own.isNotEmpty() -> "Players with lyrics of their own keep them"
        spot == null -> if (HAS_POINTER) "Every player and the side panel" else "Every player"
        spot in looks.own -> null
        else -> "The same as all players, until you change something here"
    }) {
        Choice(LyricsScope.entries.filter { it != LyricsScope.PANEL || HAS_POINTER }, scope, { it.label(style) }) { onScope(it) }
    }
    if (spot != null && spot in looks.own) BrioButton("Use the same as all players", { onChange(looks.shared(spot)) }, Modifier.padding(vertical = 4.dp))
    if (machine && scope == LyricsScope.STYLE) SmallNote("In Hardware Mode the machine keeps its own display. This is for the standard player.")
    SettingRow("Effect", blurb = if (now.lyrical) "Lyrics that move with the song, set up below" else now.effect.effectBlurb()) {
        Choice(EFFECTS, now.effect.takeUnless { now.lyrical }, { it?.effectLabel() ?: "Lyrical" }) { change(if (it == null) now.copy(lyrical = true) else now.copy(effect = it, lyrical = false)) }
    }
    SettingRow("Position", blurb = "Between the title and the controls") {
        Choice(LyricsHeight.entries, now.height, { it.label }) { change(now.copy(height = it)) }
    }
    SettingRow("Under each line", blurb = when (now.under) {
        WordsUnder.NONE -> null
        WordsUnder.TRANSLATION -> "Asks for a translation of every song, in the language set under Settings"
        WordsUnder.ROMANIZED -> "Comes up by itself for lyrics in another script"
    }) {
        Choice(WordsUnder.entries.filter { it != WordsUnder.TRANSLATION || PlayerPlatform.host.lyricsTranslationSupported }, now.under, { it.label }) { change(now.copy(under = it)) }
    }
    if (!now.lyrical) return
    val own by AtmospherePresets.own.collectAsState()
    val presets = remember(own) { listOf("Brio" to WordsLook()) + FactoryScene.entries.map { it.label to it.scene.wordsLook } + own.map { it.name to it.scene.sound().wordsLook } }
    // Told by what it holds, not by what was clicked, so a changed preset never keeps its name.
    val preset = presets.firstOrNull { it.second.forPlayers() == now.look.forPlayers() }
    val first = preset?.second ?: WordsLook()
    fun words(edit: (WordsLook) -> WordsLook) = change(now.copy(look = edit(now.look)))
    SettingRow("Preset") {
        BrioDropdown(preset?.first ?: "Your own", presets.mapIndexed { i, (name, look) ->
            BrioMenuEntry.Item(name, value = if (i > FactoryScene.entries.size) "Yours" else "", selected = name == preset?.first) { change(now.copy(look = look.forPlayers())) }
        }, alignEnd = false)
    }
    SettingRow("Text size", blurb = if (now.size == LyricsSize.ADAPTIVE) "Grows and shrinks with the window" else null) {
        Choice(LyricsSize.entries, now.size, { it.label }) { change(now.copy(size = it)) }
    }
    Spacer(Modifier.height(8.dp))
    More("Presentation and motion", now.look.mode.label) { Movement(now.look, first, ::words, scene = false) }
    More("Font and letters", if (now.look.face.isEmpty()) "Automatic" else "") { Letters(now.look, first, ::words) }
    More("Colors and light", if (now.look.highlight == 0) "From the cover" else "Your color") { Shine(now.look, first, ::words, "Otherwise a touch of the cover's") }
    Spacer(Modifier.height(10.dp))
    BrioButton("Restore lyric defaults", { change(LyricsChoice(effect = now.effect, lyrical = true)) }, icon = Icons.Rounded.Refresh, enabled = now != LyricsChoice(effect = now.effect, lyrical = true))
}

/** A look without what only a scene can give it: the camera and the measured beat. */
private fun WordsLook.forPlayers() = copy(camera = false, beat = 0f)

@Composable
private fun SmallNote(text: String) = Text(text, Modifier.padding(vertical = 6.dp), color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)

/** A group that opens in place, saying what is chosen in it while it is shut. */
@Composable
private fun More(title: String, value: String, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val tokens = LocalBrioTokens.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().semantics { stateDescription = if (open) "Open" else "Closed" }.brioClick(tokens.shape) { open = !open }.height(46.dp).padding(horizontal = 6.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (!open) Text(value, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(20.dp).rotate(if (open) 180f else 0f), tint = DesktopSecondary)
        }
        AnimatedVisibility(open) { Column(Modifier.fillMaxWidth().padding(top = 6.dp), content = content) }
    }
}

/** What the lyrics will look like, on words written for Brio: no song, no sound and no network. */
@Composable
internal fun LyricsPreview(choice: LyricsChoice, artwork: String?, accent: Color) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Color(0xFF0B0A0A)).border(BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)), shape)) {
        DesktopArtwork(artwork, Modifier.fillMaxSize().alpha(0.20f), px = 200)
        val place = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 14.dp)
        if (choice.lyrical) LyricSample(choice, accent, place)
        else Box(place, contentAlignment = BiasAlignment(-1f, choice.height.compact)) { key(choice.effect) { LyricsStyleSample(choice.effect, boxed = false) } }
    }
}
