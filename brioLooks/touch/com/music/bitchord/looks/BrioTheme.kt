package com.music.bitchord.looks

import com.music.bitchord.desktop.atmosphere.hsbOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.music.bitchord.desktop.DesktopAppearanceSettings
import com.music.bitchord.desktop.DesktopLook
import com.music.bitchord.desktop.atmosphere.AtmosphereColors
import com.music.bitchord.desktop.refined.StudioAccentFrom
import com.music.bitchord.desktop.refined.StudioAppearance
import com.music.bitchord.desktop.refined.StudioFollow
import com.music.bitchord.desktop.refined.StudioSource
import com.music.bitchord.desktop.refined.StudioStyle
import com.music.bitchord.desktop.refined.accentFor
import com.music.bitchord.desktop.refined.contrast
import com.music.bitchord.desktop.refined.inkOn
import com.music.bitchord.desktop.refined.studioTokens
import com.music.bitchord.desktop.refined.veilFor
import com.music.bitchord.desktop.smallCover
import com.music.bitchord.ui.components.LocalReduceMotion
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import com.music.bitchord.desktop.refined.BrioTokens as Look

/** The three colors of the cover that is playing; null until there is one. */
internal val playingColors = MutableStateFlow<List<Int>?>(null)

/** Whether pages are dark. A Studio look brings its own light along; the others go by the [theme]. */
@Composable
fun brioDark(theme: Boolean): Boolean {
    val look by DesktopAppearanceSettings.look.collectAsState()
    return if (look.studio) look != DesktopLook.PORCELAIN else theme
}

/** The colors every page wears; null for the Original look, which keeps the app's own. */
@Composable
fun brioColors(dark: Boolean, black: Boolean): ColorScheme? {
    val look by DesktopAppearanceSettings.look.collectAsState()
    val worn = wornTokens(dark, black)
    return if (look == DesktopLook.ORIGINAL) null else remember(worn) { worn.scheme() }
}

@Composable
internal fun wornTokens(dark: Boolean, black: Boolean = false): Look {
    val look by DesktopAppearanceSettings.look.collectAsState()
    val style by StudioAppearance.style(look).collectAsState()
    val playing by playingColors.collectAsState()
    val album = playing?.firstOrNull()?.takeIf { style.accent == StudioAccentFrom.ALBUM }
    return remember(look, style, dark, black, album) { worn(look, style, dark, black, album) }
}

/** [look] as [style] has it. Where a dark page is wanted and the look is light, or the other way round, Brio's own room steps in. */
internal fun worn(look: DesktopLook, style: StudioStyle, dark: Boolean, black: Boolean = false, album: Int? = null): Look {
    val room = if (dark) NIGHT else DAY
    if (look == DesktopLook.ORIGINAL) return room
    val base = if (look.studio) studioTokens(look, style).copy(material = null, live = null).takeIf { it.light != dark } ?: room else room
    val accent = (album ?: style.accent.color)?.let { accentFor(Color(it), base.light) }
    var out = if (accent == null) base else base.copy(ownAccent = accent, ownOnAccent = inkOn(accent))
    if (style.source == StudioSource.SOLID) out = out.copy(ground = under(Color(style.solid), out))
    if (black && dark) out = out.copy(ground = Color.Black, panel = Color(0xFF0B0A09))
    return out
}

/** [color] made dark, or light, enough for the quietest words on it to be read. */
private fun under(color: Color, look: Look): Color {
    var out = color.copy(alpha = 1f)
    var step = 0
    while (contrast(out, look.textDim) < READ && step++ < 40) out = lerp(out, if (look.light) Color.White else Color.Black, 0.1f)
    return out
}

/** The lights behind the pages, from three colors; empty for a plain ground. */
internal fun lights(look: DesktopLook, style: StudioStyle, playing: List<Int>?): List<Color> {
    val from = when {
        look == DesktopLook.ORIGINAL || style.source == StudioSource.SOLID || style.source == StudioSource.IMAGE -> null
        style.source == StudioSource.ARTWORK && style.follow == StudioFollow.FIXED -> style.palette
        style.source == StudioSource.ARTWORK || look == DesktopLook.PORCELAIN -> playing ?: LAMP.takeIf { look == DesktopLook.REFINED }
        look == DesktopLook.REFINED -> LAMP
        else -> null
    } ?: return emptyList()
    val hsv = FloatArray(3)
    return from.map { color ->
        hsbOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF, hsv)
        Color.hsv((hsv[0] * 360f).coerceIn(0f, 360f), (hsv[1] * (0.4f + 1.2f * style.saturation)).coerceIn(0f, 1f), (hsv[2] * (0.5f + style.brightness)).coerceIn(0f, 1f))
    }
}

/** How strongly [light] may shine on the ground of [look], so that the quietest words over it still read. */
internal fun shine(light: Color, look: Look, presence: Float): Float =
    (presence * 0.72f).coerceAtMost(1f - veilFor(light, look.ground, look.textDim, READ))

/** Keeps the colors of the cover that plays, for whatever is lit by them. */
fun Modifier.brioPages(cover: () -> String?): Modifier = composed {
    val url = cover()
    LaunchedEffect(url) {
        // Songs that are only skipped past light nothing.
        delay(350)
        playingColors.value = AtmosphereColors.of(url)
    }
    Modifier
}

/** What a page stands on: the album's light from above, a picture of the listener's own, or nothing but the ground. */
fun Modifier.brioLight(): Modifier = composed {
    val ground = MaterialTheme.colorScheme.background
    val look by DesktopAppearanceSettings.look.collectAsState()
    val style by StudioAppearance.style(look).collectAsState()
    if (look == DesktopLook.ORIGINAL) Modifier else pageLight(look, style, wornTokens(dark = contrast(ground, Color.White) > contrast(ground, Color.Black)).copy(ground = ground))
}

@Composable
internal fun Modifier.pageLight(look: DesktopLook, style: StudioStyle, tokens: Look): Modifier {
    val playing by playingColors.collectAsState()
    val still = LocalReduceMotion.current
    val wanted = remember(look, style, playing) { lights(look, style, playing) }
    var from by remember { mutableStateOf(wanted) }
    var to by remember { mutableStateOf(wanted) }
    val going = remember { Animatable(1f) }
    LaunchedEffect(wanted) {
        if (wanted == to) return@LaunchedEffect
        from = mixed(from, to, going.value, tokens.ground); to = wanted
        going.snapTo(0f)
        if (still) going.snapTo(1f) else going.animateTo(1f, tween(900))
    }
    val picture by produceState<ImageBitmap?>(null, look, style.source, style.image) {
        value = if (style.source == StudioSource.IMAGE && look != DesktopLook.ORIGINAL) storedPicture(style.image) else null
    }
    return drawWithCache {
        // Read here, so a change of song draws this one layer again and composes nothing.
        val now = mixed(from, to, going.value, tokens.ground)
        val wide = size.width; val reach = max(size.width, size.height * 0.62f)
        val brushes = now.zip(PLACES).map { (color, at) ->
            val strong = shine(color, tokens, style.presence)
            Brush.radialGradient(0f to color.copy(alpha = strong), 0.45f to color.copy(alpha = strong * 0.42f), 1f to color.copy(alpha = 0f), center = Offset(wide * at.x, reach * at.y), radius = reach * 0.8f)
        }
        val shown = picture
        val veil = if (shown == null) 1f else 1f - style.presence * 0.5f
        onDrawBehind {
            if (shown != null) {
                // The picture was made very small when it was chosen: drawn this large it is as soft as frosted glass, at no cost.
                val scale = max(size.width / shown.width, size.height / shown.height)
                val part = IntSize((size.width / scale).toInt().coerceIn(1, shown.width), (size.height / scale).toInt().coerceIn(1, shown.height))
                drawImage(shown, IntOffset((shown.width - part.width) / 2, (shown.height - part.height) / 2), part, dstSize = IntSize(size.width.toInt() + 1, size.height.toInt() + 1), filterQuality = FilterQuality.High)
                drawRect(tokens.ground.copy(alpha = veil))
                // The foot fades to the plain ground, which the bars there stand on.
                drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to tokens.ground))
            }
            brushes.forEach { drawRect(it) }
        }
    }
}

private fun mixed(from: List<Color>, to: List<Color>, at: Float, ground: Color): List<Color> =
    if (at >= 1f) to else List(3) { lerp(from.getOrElse(it) { ground }, to.getOrElse(it) { ground }, at) }

/** Pictures behind the pages are kept this small, in points along the longer side. */
internal const val BACKDROP_PX = 72
/** The pictures some look still stands on. */
internal fun picturesInUse() = DesktopLook.entries.map { StudioAppearance.style(it).value.image }.toSet()
private const val READ = 4.6f
private val PLACES = listOf(Offset(0.12f, -0.04f), Offset(0.98f, 0.10f), Offset(0.45f, 0.42f))

/** The lamp of Brio's room: brass, and the brown of a wall it falls on. */
private val LAMP = listOf(BrioTokens.COLOR_BRASS.toInt(), 0xFF6B4A2E.toInt(), 0xFF3A2C20.toInt())
