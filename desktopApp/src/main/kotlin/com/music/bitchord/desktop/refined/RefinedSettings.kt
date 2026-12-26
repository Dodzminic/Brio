package com.music.bitchord.desktop.refined

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopSettingsSection
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.desktopChipColors
import com.music.bitchord.desktop.desktopSwitchColors
import com.music.bitchord.ui.components.LocalReduceMotion

@Composable
internal fun refinedLook(): Boolean = DesktopAppearanceSettings.look.collectAsState().value.refined

/** The rail beside Settings. Each names the groups it shows; every group belongs to exactly one. */
internal enum class SettingsTab(private val key: String, private val fallback: String, val icon: ImageVector, vararg val sections: DesktopSettingsSection) {
    GENERAL("d_general", "General", Icons.Rounded.Tune, DesktopSettingsSection.ACCOUNT, DesktopSettingsSection.LANGUAGE, DesktopSettingsSection.LISTEN_TOGETHER, DesktopSettingsSection.MISCELLANEOUS),
    APPEARANCE("appearance", "Appearance", Icons.Rounded.Palette, DesktopSettingsSection.APPEARANCE),
    AUDIO("d_audio", "Audio", Icons.Rounded.HighQuality, DesktopSettingsSection.CONNECT_LINK, DesktopSettingsSection.AUDIO_OUTPUT, DesktopSettingsSection.PURE_MODE, DesktopSettingsSection.SOUND, DesktopSettingsSection.LOUDNESS, DesktopSettingsSection.PROFILES, DesktopSettingsSection.OUTPUT_PRECISION),
    CONNECT("bc_title", "Brio Connect", Icons.Rounded.Hub, DesktopSettingsSection.SOURCES, DesktopSettingsSection.AUDIO_QUALITY, DesktopSettingsSection.DATA_USE, DesktopSettingsSection.CONNECTIONS),
    PLAYBACK("playback", "Playback", Icons.Rounded.PlayCircle, DesktopSettingsSection.PLAYBACK, DesktopSettingsSection.DESKTOP_PLAYBACK),
    DOWNLOADS("download_channel_name", "Downloads", Icons.Rounded.Download, DesktopSettingsSection.DOWNLOADS, DesktopSettingsSection.STORAGE),
    LOCAL("local_music", "Local Music", Icons.Rounded.LibraryMusic, DesktopSettingsSection.LOCAL_MUSIC),
    LYRICS("open_lyrics", "Lyrics", Icons.Rounded.Lyrics, DesktopSettingsSection.LYRICS),
    ABOUT("d_about_updates", "About & updates", Icons.Rounded.Info, DesktopSettingsSection.ADVANCED),
    ;

    val label: String get() = DesktopStrings[key, fallback]
}

/** The tab last looked at, so a page opened from Settings comes back to it. */
internal object SettingsPlace {
    var tab by mutableStateOf(SettingsTab.GENERAL)
}

/** The tab's own name, so a group called the same does not say it twice. */
internal val LocalSettingsHeading = compositionLocalOf { "" }

/** How far the settings list reaches past its cards, so the scrollbar stands beside them rather than on their edge. */
internal val SETTINGS_BAR = 14.dp

/** Lets a list be [by] wider than its place, into the page's empty gutter. */
internal fun Modifier.reachIntoGutter(by: Dp) = layout { measurable, limits ->
    val more = by.roundToPx()
    val placed = measurable.measure(limits.copy(minWidth = limits.minWidth + more, maxWidth = limits.maxWidth + more))
    layout(placed.width - more, placed.height) { placed.placeRelative(0, 0) }
}

/** The rail and the rows beside it; tabs across the top where there is no width for a rail. */
@Composable
internal fun SettingsBody(rail: Boolean, searching: Boolean, onTab: (SettingsTab) -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    if (!rail) return Box(modifier) { content() }
    val chosen = SettingsPlace.tab.takeIf { !searching }
    BoxWithConstraints(modifier) {
        if (maxWidth >= 720.dp) Row(Modifier.fillMaxSize()) {
            SettingsRail(chosen, onTab)
            Spacer(Modifier.width(28.dp))
            Box(Modifier.weight(1f).settle(chosen ?: "search")) { content() }
        } else Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
                BrioTabs(SettingsTab.entries.map { it.label }, chosen?.ordinal ?: -1, { onTab(SettingsTab.entries[it]) })
            }
            Box(Modifier.weight(1f).settle(chosen ?: "search")) { content() }
        }
    }
}

@Composable
private fun SettingsRail(chosen: SettingsTab?, onTab: (SettingsTab) -> Unit) {
    val tokens = LocalBrioTokens.current
    val at by animateFloatAsState((chosen?.ordinal ?: 0).toFloat(), brioSpec(BrioMotion.SELECTION, arriving = false), label = "rail")
    val lit by animateFloatAsState(if (chosen != null) 1f else 0f, brioSpec(BrioMotion.HOVER), label = "railLit")
    Column(
        Modifier.width(204.dp).drawBehind {
            // One highlight that travels, rather than one row going dark as another lights.
            val step = 44.dp.toPx()
            val radius = 10.dp.toPx()
            drawRoundRect(tokens.selected.copy(alpha = tokens.selected.alpha * lit), Offset(0f, step * at), Size(size.width, 40.dp.toPx()), CornerRadius(radius, radius))
            drawRoundRect(tokens.accent.copy(alpha = lit), Offset(0f, step * at + 12.dp.toPx()), Size(3.dp.toPx(), 16.dp.toPx()), CornerRadius(2.dp.toPx()))
        },
        Arrangement.spacedBy(4.dp),
    ) {
        SettingsTab.entries.forEach { tab ->
            val on by animateFloatAsState(if (tab == chosen) 1f else 0f, brioSpec(BrioMotion.SELECTION), label = "railRow")
            val ink = lerp(tokens.textSoft, tokens.text, on)
            Row(
                Modifier.fillMaxWidth().height(40.dp).brioClick(tokens.shape, pressScale = 0.98f) { onTab(tab) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(tab.icon, null, tint = ink, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(12.dp))
                Text(tab.label, color = ink, style = MaterialTheme.typography.bodyMedium, fontWeight = if (tab == chosen) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/** Lets what is inside rise into place each time [key] becomes something else, and not the first time. */
@Composable
internal fun Modifier.settle(key: Any, sideways: Boolean = false): Modifier {
    val still = LocalReduceMotion.current
    val first = remember { key }
    val shown = remember(key) { Animatable(if (key == first) 1f else 0f) }
    var left by remember { mutableStateOf(false) }
    if (key != first) left = true
    LaunchedEffect(key) {
        if (left && key == first) shown.snapTo(0f)
        shown.animateTo(1f, BrioMotion.spec(BrioMotion.TAB, still))
    }
    return graphicsLayer {
        alpha = shown.value
        val away = (1f - shown.value) * 14.dp.toPx()
        if (sideways) translationX = away else translationY = away
    }
}

/** A titled card of rows. */
@Composable
internal fun RefinedSettingsGroup(title: String, visible: Boolean, content: @Composable () -> Unit) {
    val tokens = LocalBrioTokens.current
    Column(if (visible) Modifier.padding(bottom = 22.dp) else Modifier) {
        if (visible && title != LocalSettingsHeading.current) {
            Text(title, Modifier.padding(start = 4.dp, bottom = 10.dp), color = tokens.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        Column(
            if (visible) Modifier.fillMaxWidth().brioCard(tokens.shapeLarge).padding(horizontal = 18.dp, vertical = 6.dp)
            else Modifier,
        ) { content() }
    }
}

/** Splits a long card where its subject changes. Nothing in the Original look, or in search results. */
@Composable
internal fun SettingsPart(title: String, searching: Boolean) {
    if (searching || !refinedLook()) return
    val tokens = LocalBrioTokens.current
    Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(1.dp).background(tokens.edge))
    Text(title, Modifier.padding(top = 14.dp, bottom = 2.dp), color = tokens.textDim, style = MaterialTheme.typography.labelLarge)
}

/** A few choices of which one is on: Brio's sliding tabs, or the Original look's chips. */
@Composable
internal fun <T> SettingsChoice(options: List<T>, chosen: T, onChoose: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> String) {
    if (refinedLook()) {
        val names = options.map { label(it) }
        Box(modifier.horizontalScroll(rememberScrollState())) { BrioTabs(names, options.indexOf(chosen), { onChoose(options[it]) }) }
    } else Row(modifier, Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(option == chosen, { onChoose(option) }, { Text(label(option)) }, colors = desktopChipColors())
        }
    }
}

/** As above, for choices that come with their names. */
@Composable
internal fun <T> SettingsChoice(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit, modifier: Modifier = Modifier) =
    SettingsChoice(options, options.firstOrNull { it.first == chosen }, { it?.let { (value, _) -> onChoose(value) } }, modifier) { it?.second.orEmpty() }

@Composable
internal fun BrioSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    if (!refinedLook()) return Switch(checked, onCheckedChange, enabled = enabled, colors = desktopSwitchColors())
    val tokens = LocalBrioTokens.current
    val on by animateFloatAsState(if (checked) 1f else 0f, brioSpec(BrioMotion.SELECTION), label = "switch")
    val track by animateColorAsState(if (checked) tokens.accent else tokens.raised, brioSpec(BrioMotion.SELECTION), label = "switchTrack")
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(42.dp, 24.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(CircleShape)
            .background(track)
            .border(1.dp, tokens.edge, CircleShape)
            .hoverable(source)
            .then(if (onCheckedChange != null) Modifier.clickable(source, null, enabled, role = Role.Switch) { onCheckedChange(!checked) } else Modifier)
            .drawBehind {
                val radius = (7.5f + on).dp.toPx()
                val from = 12.dp.toPx()
                drawCircle(lerp(tokens.textSoft, tokens.onAccent, on), radius, Offset(from + (size.width - from * 2) * on, size.height / 2))
            },
    )
}

/** Material's slider, keys and all, drawn as the player's bars are. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefinedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onFinished: (() -> Unit)?,
) {
    val tokens = LocalBrioTokens.current
    val source = remember { MutableInteractionSource() }
    val scale = hoverScale(source, 1.2f)
    Slider(
        value, onValueChange, modifier, onValueChangeFinished = onFinished, valueRange = range, steps = steps, interactionSource = source,
        thumb = { Box(Modifier.size(16.dp).graphicsLayer { scaleX = scale; scaleY = scale }.background(tokens.accent, CircleShape)) },
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val done = if (span > 0f) ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f) else 0f
            Box(
                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(tokens.text.copy(alpha = 0.18f))
                    .drawBehind { drawRect(tokens.accent, size = Size(size.width * done, size.height)) },
            )
        },
    )
}
