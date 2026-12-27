package com.music.bitchord.desktop.refined

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopArtwork
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.DesktopSettingsPageFrame
import com.music.bitchord.desktop.DesktopStrings
import com.music.bitchord.desktop.LocalDesktopHaze
import com.music.bitchord.ui.components.brioVerticalScroll
import com.music.bitchord.ui.icons.BitChordIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.roundToInt
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the Studio page is showing, which is nobody's business but its own until Apply. */
@Stable
internal class StudioDraft(look: DesktopLook, private val saved: (DesktopLook) -> StudioStyle) {
    var look by mutableStateOf(look)
    private val styles = mutableStateMapOf<DesktopLook, StudioStyle>()

    var style: StudioStyle
        get() = styles[look] ?: saved(look)
        set(value) { styles[look] = value }

    /** Changes [look]'s settings, whichever is showing by now. */
    fun put(look: DesktopLook, change: (StudioStyle) -> StudioStyle) { styles[look] = change(styles[look] ?: saved(look)) }

    /** Whether Apply would change anything. */
    fun differs(applied: DesktopLook): Boolean = look != applied || style != saved(look)

    fun restoreDefaults() { style = StudioStyle.of(look) }

    fun cancel(applied: DesktopLook) {
        styles.clear()
        look = applied
    }

    /** [look] is saved; what was tried on the others still waits. */
    fun applied(look: DesktopLook) { styles.remove(look) }
}

/** What [look] can stand on. The two older looks have a ground of their own and nothing to choose. */
internal fun studioSources(look: DesktopLook): List<StudioSource> = when (look) {
    DesktopLook.LIQUID_GLASS -> listOf(StudioSource.ARTWORK, StudioSource.WALLPAPER, StudioSource.IMAGE, StudioSource.SOLID, StudioSource.DEFAULT)
    DesktopLook.WALLPAPER -> listOf(StudioSource.WALLPAPER, StudioSource.IMAGE, StudioSource.ARTWORK, StudioSource.SOLID)
    DesktopLook.ATMOSPHERE -> listOf(StudioSource.ARTWORK)
    DesktopLook.GRAPHITE -> listOf(StudioSource.DEFAULT, StudioSource.SOLID)
    DesktopLook.PORCELAIN -> listOf(StudioSource.DEFAULT, StudioSource.ARTWORK, StudioSource.WALLPAPER, StudioSource.IMAGE, StudioSource.SOLID)
    else -> emptyList()
}

/** Settings > Appearance > BRIO Studio: the looks, a live preview of one, and that one's settings. */
@Composable
internal fun StudioGallery(song: Song?, onDismiss: () -> Unit) {
    val applied by DesktopAppearanceSettings.look.collectAsState()
    val draft = remember { StudioDraft(applied) { StudioAppearance.style(it).value } }
    val fade = LocalAppearanceFade.current
    DisposableEffect(Unit) {
        // Only once nothing here can still ask for one.
        onDispose { thread(isDaemon = true, name = "studio-tidy") { StudioWallpaper.tidy(StudioAppearance.keptWallpapers()) } }
    }
    DesktopSettingsPageFrame(maxWidth = 1240.dp, onBack = onDismiss) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 820.dp
            // A small window's player floats a little higher than the page leaves room for.
            val foot = if (maxWidth < 900.dp) 36.dp else 14.dp
            Column(Modifier.fillMaxSize()) {
                if (wide) Row(Modifier.fillMaxWidth().weight(1f)) {
                    Column(Modifier.weight(1.45f).fillMaxHeight().brioVerticalScroll().padding(end = 22.dp)) {
                        StudioTitle()
                        LivePreview(draft, song, applied)
                        Spacer(Modifier.height(16.dp))
                        LookCards(draft, applied)
                        Spacer(Modifier.height(20.dp))
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().brioVerticalScroll().padding(top = 18.dp, bottom = 20.dp, end = 14.dp)) { StudioControls(draft) }
                } else Column(Modifier.fillMaxWidth().weight(1f).brioVerticalScroll()) {
                    StudioTitle()
                    LivePreview(draft, song, applied)
                    Spacer(Modifier.height(16.dp))
                    LookCards(draft, applied)
                    Spacer(Modifier.height(20.dp))
                    StudioControls(draft)
                    Spacer(Modifier.height(20.dp))
                }
                val changed = draft.differs(applied)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), reverseScrolling = true).padding(top = 14.dp, bottom = foot),
                    Arrangement.spacedBy(10.dp, Alignment.End),
                    Alignment.CenterVertically,
                ) {
                    if (draft.look.studio) BrioButton("Restore defaults", draft::restoreDefaults, enabled = draft.style != StudioStyle.of(draft.look))
                    BrioButton("Cancel preview", { draft.cancel(applied) }, enabled = changed)
                    BrioButton(
                        "Apply appearance",
                        {
                            val look = draft.look
                            val style = draft.style
                            val save = {
                                if (look.studio) StudioAppearance.set(look, style)
                                draft.applied(look)
                            }
                            if (fade == null) { save(); DesktopAppearanceSettings.setLook(look) } else fade.change(look, save)
                        },
                        primary = true,
                        enabled = changed,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTitle() {
    val tokens = LocalBrioTokens.current
    Column(Modifier.padding(top = 14.dp, bottom = 14.dp)) {
        Text("Brio Studio", color = tokens.text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("Your music. Your atmosphere.", color = tokens.textDim, style = MaterialTheme.typography.bodyMedium)
    }
}

// ── The looks ───────────────────────────────────────────────────────────────

@Composable
private fun LookCards(draft: StudioDraft, applied: DesktopLook) {
    BoxWithConstraints {
        val across = when { maxWidth >= 620.dp -> 4; maxWidth >= 480.dp -> 3; else -> 2 }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DesktopLook.entries.chunked(across).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { look -> LookCard(look, draft.look == look, applied == look, Modifier.weight(1f)) { draft.look = look } }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun LookCard(look: DesktopLook, shown: Boolean, applied: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    Column(
        modifier
            .semantics { selected = shown; contentDescription = look.label + if (applied) ", applied" else "" }
            .brioClick(tokens.shapeLarge, pressScale = 0.98f, onClick = onClick)
            .brioCard(tokens.shapeLarge)
            .then(if (shown) Modifier.border(2.dp, tokens.accent, tokens.shapeLarge) else Modifier)
            .padding(8.dp),
    ) {
        Miniature(look, Modifier.fillMaxWidth().aspectRatio(1.7f).clip(RoundedCornerShape(7.dp)))
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(look.label, Modifier.weight(1f), color = tokens.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (applied) Icon(Icons.Rounded.Check, "Applied", tint = tokens.accent, modifier = Modifier.size(17.dp))
        }
        Text(look.about, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A drawing of a window in [look]: one small finished picture and a few shapes, never a live copy. */
@Composable
private fun Miniature(look: DesktopLook, modifier: Modifier) {
    val style = remember(look) { StudioStyle.of(look) }
    val tokens = remember(look) { studioTokens(look, style) }
    val ground by produceState<StudioPicture?>(null, look) { if (look.studio) value = StudioImages.of(look, style, StudioInput.BuiltIn) }
    Canvas(modifier) {
        val original = look == DesktopLook.ORIGINAL
        drawRect(if (original) Color.Black else tokens.ground)
        ground?.let { drawImage(it.image, dstSize = IntSize(size.width.toInt() + 1, size.height.toInt() + 1)) }
        val unit = size.width / 100f
        val pane = tokens.material?.pane ?: 1f
        val panel = if (original) Color(0xFF1C1C1E) else tokens.panel
        val ink = if (original) Color.White else tokens.text
        fun box(x: Float, y: Float, w: Float, h: Float, color: Color, r: Float = 1.5f) = drawRoundRect(color, Offset(x * unit, y * unit), Size(w * unit, h * unit), CornerRadius(r * unit))
        val tall = size.height / unit
        val rim = tokens.material
        fun panel(x: Float, y: Float, w: Float, h: Float, alpha: Float) {
            box(x, y, w, h, panel.copy(alpha = alpha), 2.2f)
            if (rim != null) drawRoundRect(Brush.verticalGradient(listOf(rim.rimTop, rim.rimBottom), y * unit, (y + h) * unit), Offset(x * unit, y * unit), Size(w * unit, h * unit), CornerRadius(2.2f * unit), style = Stroke(1f))
        }
        panel(2.5f, 2.5f, 19f, tall - 5f, pane)
        box(5f, 6f, 9f, 2.2f, ink)
        repeat(5) { box(5f, 13f + it * 5f, if (it == 0) 13f else 10f, 1.7f, if (it == 0) (if (original) Color.White else tokens.accent) else ink.copy(alpha = 0.45f), 0.8f) }
        box(26f, 6f, 16f, 2.6f, ink)
        TILES.take(4).forEachIndexed { index, colors ->
            val x = 26f + index * 18f
            drawRoundRect(Brush.linearGradient(colors, Offset(x * unit, 12 * unit), Offset((x + 15) * unit, 27 * unit)), Offset(x * unit, 12 * unit), Size(15 * unit, 15 * unit), CornerRadius(1.6f * unit))
            box(x, 29f, 10f, 1.6f, ink.copy(alpha = 0.75f), 0.8f)
        }
        panel(26f, tall - 13f, 71f, 9.5f, tokens.material?.sheet ?: 1f)
        box(28.5f, tall - 11f, 5.5f, 5.5f, TILES[1][0], 1f)
        drawCircle(if (original) Color.White else tokens.accent, 2.6f * unit, Offset(61f * unit, (tall - 9.2f) * unit))
        box(45f, tall - 5.6f, 32f, 0.9f, ink.copy(alpha = 0.35f), 0.4f)
    }
}

/** Stand-in covers, so the preview needs nothing from the library or the network. */
private val TILES = listOf(
    listOf(Color(0xFFE08A5B), Color(0xFF6A2F4B)),
    listOf(Color(0xFF5BA3B8), Color(0xFF1F3B57)),
    listOf(Color(0xFFD9B45F), Color(0xFF7A4A24)),
    listOf(Color(0xFF9C7BC4), Color(0xFF33265A)),
    listOf(Color(0xFF7DB38A), Color(0xFF1E4A43)),
)

// ── The live preview ────────────────────────────────────────────────────────

/** The one live copy: the real colours, background and glass of the draft, around a small set piece. */
@Composable
private fun LivePreview(draft: StudioDraft, song: Song?, applied: DesktopLook) {
    val tokens = LocalBrioTokens.current
    val look = draft.look
    val style = draft.style
    val solid by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    Box(Modifier.fillMaxWidth().aspectRatio(1.95f).clip(tokens.shapeLarge).border(1.dp, tokens.edge, tokens.shapeLarge)) {
        key(look) {
            val stage = remember { StudioStage() }
            val haze = remember { HazeState() }
            BrioDress(look, style, solid, rememberStudioAccent(look, style, song?.thumbnailUrl)) {
                CompositionLocalProvider(LocalStudioStage provides stage, LocalDesktopHaze provides haze) {
                    val own = LocalBrioTokens.current
                    if (look.studio) StudioDirector(stage, look, style, StudioArt(playing = song?.thumbnailUrl))
                    Box(Modifier.fillMaxSize().background(if (look == DesktopLook.ORIGINAL) Color.Black else own.ground)) {
                        if (look.studio) Box(Modifier.fillMaxSize().hazeSource(haze)) { StudioScene(stage, style) }
                        PreviewWindow(song)
                    }
                }
            }
        }
        val waiting = draft.differs(applied)
        Text(
            if (waiting) "Preview, not applied" else "Applied",
            Modifier.align(Alignment.TopEnd).padding(12.dp).clip(CircleShape).background(if (waiting) Color(0xFFE8BE7C) else Color(0xE6202328)).padding(horizontal = 11.dp, vertical = 5.dp),
            color = if (waiting) Color(0xFF2A1D08) else Color(0xFFE8ECF1),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun PreviewWindow(song: Song?) {
    val tokens = LocalBrioTokens.current
    Row(Modifier.fillMaxSize().padding(10.dp)) {
        Column(Modifier.width(122.dp).fillMaxHeight().studioPane(tokens.shapeLarge).clip(tokens.shapeLarge).padding(9.dp)) {
            Text("Brio", Modifier.padding(start = 7.dp, top = 3.dp, bottom = 9.dp), color = tokens.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            listOf(BitChordIcons.Home to "Home", BitChordIcons.Explore to "Explore", BitChordIcons.Library to "Library", BitChordIcons.Clock to "History").forEachIndexed { index, (icon, label) ->
                Row(
                    Modifier.fillMaxWidth().height(30.dp).clip(tokens.shape).then(if (index == 0) Modifier.background(tokens.selected) else Modifier).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, tint = if (index == 0) tokens.accent else tokens.textSoft, modifier = Modifier.size(14.dp))
                    Text(label, Modifier.padding(start = 9.dp), color = if (index == 0) tokens.text else tokens.textSoft, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Text("Home", Modifier.padding(top = 4.dp, bottom = 9.dp), color = tokens.text, style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TILES.take(4).forEachIndexed { index, colors ->
                    Column(Modifier.weight(1f)) {
                        val cover = Modifier.fillMaxWidth().aspectRatio(1f).clip(tokens.shape)
                        if (index == 0 && song?.thumbnailUrl != null) DesktopArtwork(song.thumbnailUrl, cover, px = 256)
                        else Box(cover.background(Brush.linearGradient(colors)))
                        Text(listOf("Late drive", "Blue hour", "Golden", "Afterglow")[index], Modifier.padding(top = 6.dp), color = tokens.text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Album", color = tokens.textDim, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().height(58.dp).brioSurface(tokens.shapeLarge, 14.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val cover = Modifier.size(38.dp).clip(tokens.shape)
                if (song?.thumbnailUrl != null) DesktopArtwork(song.thumbnailUrl, cover, px = 96) else Box(cover.background(Brush.linearGradient(TILES[1])))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(song?.title ?: "Nothing playing", color = tokens.text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song?.artist ?: "Your music", color = tokens.textDim, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(32.dp).background(tokens.accent, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(BitChordIcons.Play, null, tint = tokens.onAccent, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(0.8f).height(4.dp).clip(CircleShape).background(tokens.text.copy(alpha = 0.2f))) { Box(Modifier.fillMaxWidth(0.4f).fillMaxHeight().background(tokens.accent)) }
            }
        }
    }
}

// ── One look's settings ─────────────────────────────────────────────────────

@Composable
internal fun StudioGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalBrioTokens.current
    Text(title, Modifier.padding(start = 4.dp, bottom = 9.dp), color = tokens.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Column(Modifier.fillMaxWidth().brioCard(tokens.shapeLarge).padding(horizontal = 16.dp, vertical = 10.dp), content = content)
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun StudioControls(draft: StudioDraft) {
    val scope = rememberCoroutineScope()
    val look = draft.look
    val style = draft.style
    val tokens = LocalBrioTokens.current
    val change: (StudioStyle) -> Unit = { draft.style = it }
    val simple by DesktopAppearanceSettings.performanceMode.collectAsState()
    val solid by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    if (!look.studio) StudioGroup(look.label) {
        Text("This look has no settings of its own here. Its options are under Settings, Appearance.", Modifier.padding(vertical = 6.dp), color = tokens.textSoft, style = MaterialTheme.typography.bodyMedium)
    } else {
        val picture = style.source != StudioSource.SOLID && !(style.source == StudioSource.DEFAULT && look == DesktopLook.GRAPHITE)
        StudioGroup(if (look == DesktopLook.ATMOSPHERE) "Color" else "Background") {
            val sources = studioSources(look)
            if (sources.size > 1) StudioChoices(sources, style.source, { it.label }) { change(style.copy(source = it)) }
            when (style.source) {
                StudioSource.ARTWORK -> {
                    if (sources.size > 1) StudioCaption("Colors from")
                    StudioChoices(StudioFollow.entries, style.follow, { it.label }) { change(style.copy(follow = it)) }
                    if (style.follow == StudioFollow.HYBRID) StudioNote("The cover under the mouse, then the open album, then the song playing.")
                    if (style.follow == StudioFollow.FIXED) {
                        Palettes(style, change)
                        style.palette.forEachIndexed { index, color ->
                            StudioHue("Color ${index + 1}", color, 0.55f, 0.55f) { new -> change(style.copy(palette = style.palette.mapIndexed { at, old -> if (at == index) new else old })) }
                        }
                    }
                }
                StudioSource.WALLPAPER -> {
                    StudioSwitch("Follow my wallpaper", "Changes when the Windows wallpaper does", style.followWallpaper) { on ->
                        if (on) change(style.copy(followWallpaper = true, kept = ""))
                        else scope.launch {
                            val kept = withContext(Dispatchers.IO) { StudioWallpaper.keep() }
                            draft.put(look) { it.copy(followWallpaper = false, kept = kept) }
                        }
                    }
                    val found by produceState(true) { value = withContext(Dispatchers.IO) { StudioWallpaper.current() } != null }
                    if (!found) StudioNote("Windows gave no wallpaper. You can choose Your picture above instead.")
                }
                StudioSource.IMAGE -> PictureChoice(style, change)
                StudioSource.SOLID -> {
                    val light = look == DesktopLook.PORCELAIN
                    Swatches(if (light) LIGHT_SOLIDS else DARK_SOLIDS, style.solid) { change(style.copy(solid = it)) }
                    StudioHue("Any color", style.solid, if (light) 0.10f else 0.45f, if (light) 0.95f else 0.18f) { change(style.copy(solid = it)) }
                }
                StudioSource.DEFAULT -> Unit
            }
            if (picture) {
                StudioLevel("Dimming", 1f - style.presence) { change(style.copy(presence = 1f - it)) }
                StudioLevel("Brightness", style.brightness) { change(style.copy(brightness = it)) }
                StudioLevel("Saturation", style.saturation) { change(style.copy(saturation = it)) }
            }
            if (simple) StudioNote("Grain is off in the Efficiency profile.") else StudioLevel("Grain", style.grain) { change(style.copy(grain = it)) }
        }
        StudioGroup("Surfaces") {
            if (look != DesktopLook.GRAPHITE) {
                if (solid) StudioNote("Panels are solid while Efficiency or Reduce dynamic blur is on.") else StudioLevel("Transparency", style.transparency) { change(style.copy(transparency = it)) }
                StudioLevel("Frost", style.frost) { change(style.copy(frost = it)) }
            }
            StudioLevel("Color in the panels", style.tint) { change(style.copy(tint = it)) }
            StudioLevel(if (look == DesktopLook.PORCELAIN) "Shadows" else if (look == DesktopLook.GRAPHITE) "Satin highlights" else "Edge light", style.highlight) { change(style.copy(highlight = it)) }
        }
        StudioGroup("Accent color") { Accents(look, style, change) }
    }
    StudioGroup("Layout and motion") {
        StudioNote("These change right away, for every look.")
        val floating by DesktopAppearanceSettings.liquidGlass.collectAsState()
        val panels by DesktopAppearanceSettings.panels.collectAsState()
        val smooth by StudioAppearance.transitions.collectAsState()
        if (simple) StudioNote("The player bar stays docked in the Efficiency profile.")
        else if (look.studio) StudioSwitch("Floating player bar", "Over the page instead of under it", floating, DesktopAppearanceSettings::setLiquidGlass)
        StudioSwitch("Separate panels", "The sidebar stands apart from the window's edge", panels, DesktopAppearanceSettings::setPanels)
        if (look.refined) {
            val sidebar = SidebarSize.shared
            StudioSwitch("Sidebar as icons", "Folds the sidebar to a narrow strip", sidebar.folded) { sidebar.toggle() }
            if (!sidebar.folded) StudioLevel("Sidebar width", (sidebar.width - SidebarSize.MIN) / (SidebarSize.MAX - SidebarSize.MIN), "${sidebar.width.roundToInt()}", sidebar::save) { sidebar.drag(SidebarSize.MIN + it * (SidebarSize.MAX - SidebarSize.MIN)) }
        }
        val calm by DesktopAppearanceSettings.reduceAnimation.collectAsState()
        if (!simple) StudioSwitch("Reduce animation", "Things change at once instead of moving", calm, DesktopAppearanceSettings::setReduceAnimation)
        StudioSwitch("Smooth appearance changes", "One look melts into the next", smooth, StudioAppearance::setTransitions)
    }
}

@Composable
internal fun StudioCaption(text: String) = Text(text, Modifier.padding(top = 10.dp, bottom = 2.dp), color = LocalBrioTokens.current.textDim, style = MaterialTheme.typography.labelMedium)

@Composable
internal fun StudioNote(text: String) = Text(text, Modifier.padding(vertical = 5.dp), color = LocalBrioTokens.current.textDim, style = MaterialTheme.typography.bodySmall)

@Composable
internal fun StudioLevel(title: String, value: Float, shown: String = "${(value * 100).roundToInt()}%", onDone: (() -> Unit)? = null, onChange: (Float) -> Unit) {
    val tokens = LocalBrioTokens.current
    Row(Modifier.fillMaxWidth().height(42.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.width(138.dp), color = tokens.text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RefinedSlider(value, onChange, Modifier.weight(1f), 0f..1f, 0, onDone)
        Text(shown, Modifier.width(46.dp).padding(start = 8.dp), color = tokens.textDim, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

@Composable
internal fun StudioSwitch(title: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val tokens = LocalBrioTokens.current
    // One thing to a screen reader: the name, what it does, and whether it is on.
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) { toggleableState = ToggleableState(on) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = tokens.text, style = MaterialTheme.typography.bodyMedium)
            Text(about, color = tokens.textDim, style = MaterialTheme.typography.bodySmall)
        }
        BrioSwitch(on, onChange)
    }
}

/** Choices with names of any length: they wrap, where tabs would run off the side. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> StudioChoices(options: List<T>, chosen: T, label: (T) -> String, onChoose: (T) -> Unit) {
    val tokens = LocalBrioTokens.current
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val on = option == chosen
            Text(
                label(option),
                Modifier.semantics { selected = on }.brioClick(CircleShape) { onChoose(option) }
                    .background(if (on) tokens.accent else Color.Transparent, CircleShape)
                    .border(1.dp, if (on) Color.Transparent else tokens.edge, CircleShape)
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                color = if (on) tokens.onAccent else tokens.textSoft,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

private val DARK_SOLIDS = listOf(0xFF111214, 0xFF15181E, 0xFF1A2230, 0xFF14282B, 0xFF1D2A1F, 0xFF2B2118, 0xFF2E191C, 0xFF271C2E).map { it.toInt() }.zip(listOf("Black", "Ink", "Navy", "Teal", "Green", "Brown", "Wine", "Plum"))
private val LIGHT_SOLIDS = listOf(0xFFF5F3EF, 0xFFFFFFFF, 0xFFECE5D8, 0xFFE4EAEC, 0xFFE6ECE2, 0xFFF1E3DE).map { it.toInt() }.zip(listOf("Ivory", "White", "Sand", "Mist", "Sage", "Rose"))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(colors: List<Pair<Int, String>>, chosen: Int?, onChoose: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
        colors.forEach { (color, name) -> Swatch(Brush.linearGradient(listOf(Color(color), Color(color))), color == chosen, name) { onChoose(color) } }
    }
}

@Composable
private fun Swatch(fill: Brush, on: Boolean, name: String, onClick: () -> Unit) {
    val tokens = LocalBrioTokens.current
    BrioTooltip(name) {
        Box(
            Modifier.size(34.dp).semantics { selected = on; contentDescription = name }.brioClick(CircleShape, onClick = onClick)
                .border(if (on) 2.dp else 1.dp, if (on) tokens.accent else tokens.edge, CircleShape).padding(4.dp).background(fill, CircleShape),
        )
    }
}

private val PALETTES = listOf(
    "Ember" to StudioStyle.DEFAULT_PALETTE,
    "Ocean" to listOf(0xFF1F5A78, 0xFF2F8C8C, 0xFF263A66).map { it.toInt() },
    "Forest" to listOf(0xFF3E6B4A, 0xFF7A7A3A, 0xFF1F4A4A).map { it.toInt() },
    "Dusk" to listOf(0xFF6A4A8C, 0xFFB0566A, 0xFF2F3A6E).map { it.toInt() },
    "Desert" to listOf(0xFFB07A45, 0xFF8C4A3A, 0xFF5E5A4A).map { it.toInt() },
    "Slate" to listOf(0xFF4A5666, 0xFF6A7078, 0xFF30404C).map { it.toInt() },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Palettes(style: StudioStyle, change: (StudioStyle) -> Unit) =
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
        PALETTES.forEach { (name, colors) -> Swatch(Brush.linearGradient(colors.map(::Color)), style.palette == colors, name) { change(style.copy(palette = colors)) } }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Accents(look: DesktopLook, style: StudioStyle, change: (StudioStyle) -> Unit) {
    val light = look == DesktopLook.PORCELAIN
    val own = remember(look) { studioTokens(look, StudioStyle.of(look).copy(accent = StudioAccentFrom.LOOK)).ownAccent }
    StudioChoices(listOf(StudioAccentFrom.LOOK, StudioAccentFrom.ALBUM), style.accent, { it.label }) { change(style.copy(accent = it)) }
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
        StudioAccentFrom.entries.filter { it.color != null }.forEach { from ->
            val color = from.color?.let { accentFor(Color(it), light) } ?: own
            Swatch(Brush.linearGradient(listOf(color, color)), style.accent == from, from.label) { change(style.copy(accent = from)) }
        }
    }
}

@Composable
private fun PictureChoice(style: StudioStyle, change: (StudioStyle) -> Unit) {
    val tokens = LocalBrioTokens.current
    val scope = rememberCoroutineScope()
    val missing by produceState(false, style.image) {
        value = style.image.isNotBlank() && withContext(Dispatchers.IO) { !runCatching { Files.isRegularFile(Path.of(style.image)) }.getOrDefault(false) }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BrioButton(if (style.image.isBlank()) "Choose picture" else "Change picture", {
            scope.launch { DesktopFolderPicker.picture("Choose a background picture")?.let { change(style.copy(image = it.toString())) } }
        }, icon = Icons.Rounded.Image)
        Text(
            when {
                style.image.isBlank() -> "None chosen yet"
                missing -> "This picture can't be found. Choose it again, or another one."
                else -> style.image.substringAfterLast('\\').substringAfterLast('/')
            },
            Modifier.padding(start = 12.dp),
            color = if (missing) tokens.danger else tokens.textDim,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A colour by its hue alone; how deep and how bright it may be is the look's business. */
@Composable
internal fun StudioHue(title: String, color: Int, saturation: Float, value: Float, onChange: (Int) -> Unit) {
    val hue = java.awt.Color.RGBtoHSB(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF, null)[0]
    // Kept as it was moved: rounding to a colour and back would make the handle tremble.
    var at by remember { mutableStateOf(hue) }
    val shown = if (Color.hsv(at.coerceIn(0f, 0.999f) * 360f, saturation, value).toArgb() == color) at else hue
    StudioLevel(title, shown, "${(shown * 360).roundToInt()}°") {
        at = it
        onChange(Color.hsv(it.coerceIn(0f, 0.999f) * 360f, saturation, value).toArgb())
    }
}
