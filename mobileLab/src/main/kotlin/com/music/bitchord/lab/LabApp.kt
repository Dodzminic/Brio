package com.music.bitchord.lab

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.music.bitchord.desktop.CassetteSkin
import com.music.bitchord.desktop.DesktopCassetteArtwork
import com.music.bitchord.desktop.atmosphere.*
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.MotionPace
import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.player.PlayerArtworkFrame
import com.music.bitchord.ui.rememberIsForeground
import kotlinx.coroutines.delay

private val Ground = Color(0xFF0B0B0C)
private val Raised = Color(0xFF17171A)
private val Quiet = Color.White.copy(alpha = 0.62f)
private val Line = Color.White.copy(alpha = 0.08f)

private enum class Place(val label: String, val icon: ImageVector) { HOME("Home", Icons.Rounded.Home), SEARCH("Search", Icons.Rounded.Search), LIBRARY("Library", Icons.Rounded.LibraryMusic) }
/** What stands in the middle of the player. On a wide window lyrics and queue go beside it instead. */
private enum class Centre { COVER, CASSETTE, LYRICS, QUEUE }
private enum class Middle(val label: String) { LYRICS("Lyrics"), CASSETTE("Cassette"), LIGHT("Light only") }

@Composable
internal fun LabApp(order: LabOrder, meter: LabMeter) {
    val assets = LocalContext.current.assets
    val inter = remember { FontFamily(Font("fonts/inter_regular.ttf", assets, FontWeight.Normal), Font("fonts/inter_medium.ttf", assets, FontWeight.Medium), Font("fonts/inter_semibold.ttf", assets, FontWeight.SemiBold), Font("fonts/inter_bold.ttf", assets, FontWeight.Bold)) }
    val type = remember { Typography().run { copy(displaySmall = displaySmall.copy(fontFamily = inter), titleLarge = titleLarge.copy(fontFamily = inter, fontWeight = FontWeight.Bold), titleMedium = titleMedium.copy(fontFamily = inter), bodyLarge = bodyLarge.copy(fontFamily = inter), bodyMedium = bodyMedium.copy(fontFamily = inter), bodySmall = bodySmall.copy(fontFamily = inter), labelSmall = labelSmall.copy(fontFamily = inter), labelLarge = labelLarge.copy(fontFamily = inter)) } }
    val player = remember { LabPlayer() }
    var place by rememberSaveable { mutableStateOf(Place.HOME) }
    var open by rememberSaveable { mutableStateOf(false) }
    var centre by rememberSaveable { mutableStateOf(Centre.COVER) }
    var atmosphere by rememberSaveable { mutableStateOf(false) }
    var middle by rememberSaveable { mutableStateOf(Middle.LYRICS) }
    var preset by rememberSaveable { mutableStateOf("Gothic Cathedral") }
    var measured by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(order) {
        if (order.page == null) { if (player.position.longValue == 0L) player.playing = false; return@LaunchedEffect }
        player.play(order.song, if (order.at >= 0) order.at else 4_000)
        player.playing = order.at < 0
        order.preset?.let { preset = it }
        measured = order.meter
        atmosphere = order.page == "atmosphere" || order.page == "light" || order.page == "deck"
        middle = when (order.page) { "light" -> Middle.LIGHT; "deck" -> Middle.CASSETTE; else -> Middle.LYRICS }
        open = order.page in setOf("player", "lyrics", "cassette", "queue")
        centre = when (order.page) { "lyrics" -> Centre.LYRICS; "cassette" -> Centre.CASSETTE; "queue" -> Centre.QUEUE; else -> Centre.COVER }
        place = Place.entries.firstOrNull { it.name.equals(order.page, ignoreCase = true) } ?: Place.HOME
    }

    val refresh = LocalContext.current.let { remember { @Suppress("DEPRECATION") (it as Activity).windowManager.defaultDisplay.refreshRate.toInt() } }
    val pace = remember(order.fps, refresh) { if (order.fps > 0) MotionPace.of(refresh, order.fps) else MotionPace.of(refresh, 60) }
    val seen = rememberIsForeground()
    // Off the screen nothing is drawn and nothing is counted.
    LaunchedEffect(player.playing, pace, seen) { if (seen) player.run(pace.machineNanos) }
    LaunchedEffect(order, seen, measured) { if (seen && measured) { delay(3_000); meter.clear(); while (true) { delay(5_000); meter.label = "${if (atmosphere) "atmosphere $middle $preset" else if (open) "player $centre" else "$place"}${order.effect?.let { " $it" } ?: ""}"; meter.read() } } }

    MaterialTheme(darkColorScheme(primary = Color.White, onPrimary = Color.Black, surface = Raised, onSurface = Color.White, background = Ground, onBackground = Color.White, secondaryContainer = Color.White.copy(alpha = 0.12f), onSecondaryContainer = Color.White), typography = type) {
        CompositionLocalProvider(LocalMotionPace provides pace, LocalReduceMotion provides order.calm, LocalContentColor provides Color.White, LocalTextStyle provides type.bodyMedium) {
            BoxWithConstraints(Modifier.fillMaxSize().background(Ground)) {
                val form = LabForm.of(maxWidth.value, maxHeight.value)
                when {
                    atmosphere -> Atmosphere(player, preset, { preset = it }, middle, { middle = it }, order, seen) { atmosphere = false }
                    open -> Player(player, form, centre, { centre = if (centre == it) Centre.COVER else it }, order, { atmosphere = true }) { open = false }
                    else -> Shell(player, form, place, { place = it }, { atmosphere = true }) { open = true }
                }
                if (measured) Text(meter.text, Modifier.align(Alignment.TopCenter).safeDrawingPadding().background(Color.Black.copy(alpha = 0.7f)).padding(6.dp), fontSize = 10.sp, color = Color(0xFFFFE0A0))
            }
        }
    }
}

// ── Browsing ────────────────────────────────────────────────────────────────

@Composable
private fun Shell(player: LabPlayer, form: LabForm, place: Place, go: (Place) -> Unit, atmosphere: () -> Unit, open: () -> Unit) {
    val words = form == LabForm.TABLET_WIDE
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
        Row(Modifier.weight(1f)) {
            if (form.rail) Column(Modifier.width(if (words) 184.dp else 76.dp).fillMaxHeight().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Logo(Modifier.padding(horizontal = if (words) 12.dp else 4.dp, vertical = if (form == LabForm.PHONE_WIDE) 2.dp else 12.dp), short = !words)
                Place.entries.forEach { one ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(if (one == place) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                            .clickable(role = Role.Tab) { go(one) }.semantics { contentDescription = one.label }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (words) Arrangement.spacedBy(14.dp) else Arrangement.Center,
                    ) { Icon(one.icon, null, tint = if (one == place) Color.White else Quiet); if (words) Text(one.label, color = if (one == place) Color.White else Quiet, maxLines = 1, softWrap = false) }
                }
            }
            Browse(player, form, place, Modifier.weight(1f))
            // A wide tablet has room for the lyrics beside the library.
            if (words) Box(Modifier.width(340.dp).fillMaxHeight().padding(8.dp).clip(RoundedCornerShape(18.dp)).background(Raised)) { Words(player, WordsLook(size = 0.35f, align = WordsAlign.LEFT), Modifier.padding(20.dp), false) }
        }
        Bar(player, form, atmosphere, open)
        if (!form.rail) Row(Modifier.fillMaxWidth().navigationBarsPadding().height(60.dp)) {
            Place.entries.forEach { one ->
                Column(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { go(one) }, Arrangement.Center, Alignment.CenterHorizontally) {
                    Icon(one.icon, null, tint = if (one == place) Color.White else Quiet)
                    Text(one.label, fontSize = 11.sp, color = if (one == place) Color.White else Quiet, maxLines = 1, softWrap = false)
                }
            }
        } else Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun Logo(modifier: Modifier = Modifier, short: Boolean = false) = Text(if (short) "brio" else "brio lab", modifier, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)

@Composable
private fun Browse(player: LabPlayer, form: LabForm, place: Place, modifier: Modifier) {
    var asked by rememberSaveable { mutableStateOf("") }
    val found = remember(asked, place) { labSongs.withIndex().filter { place != Place.SEARCH || asked.isBlank() || "${it.value.title} ${it.value.artist} ${it.value.album}".contains(asked.trim(), ignoreCase = true) } }
    val edge = if (form == LabForm.PHONE) 16.dp else 20.dp
    LazyVerticalGrid(GridCells.Adaptive(if (form == LabForm.PHONE) 148.dp else 164.dp), modifier.fillMaxHeight(), contentPadding = PaddingValues(edge, 8.dp, edge, 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!form.rail) Logo(Modifier.padding(vertical = 8.dp))
                Text(if (place == Place.HOME) "Test songs" else place.label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                if (place == Place.SEARCH) BasicTextField(
                    asked, { asked = it }, Modifier.fillMaxWidth().widthIn(max = 520.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(Raised).padding(14.dp),
                    singleLine = true, textStyle = TextStyle(Color.White, 16.sp), cursorBrush = SolidColor(Color.White),
                    decorationBox = { inner -> Box { if (asked.isEmpty()) Text("Title, artist or album", color = Quiet); inner() } },
                ) else Text("A trial of the layout. These songs are made up and have no sound.", color = Quiet, style = MaterialTheme.typography.bodySmall)
            }
        }
        itemsIndexed(found, key = { _, it -> it.index }) { _, (index, song) ->
            Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { player.play(index) }) {
                Cover(song, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)))
                Text(song.title, Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Cover(song: LabSong, modifier: Modifier) = Image(remember(song) { song.cover.asImageBitmap() }, null, modifier)

/** The small player: one row on a phone, with a full transport where there is room. */
@Composable
private fun Bar(player: LabPlayer, form: LabForm, atmosphere: () -> Unit, open: () -> Unit) {
    val wide = form == LabForm.TABLET_WIDE || form == LabForm.TABLET
    Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(Raised).clickable(onClickLabel = "Open the player", onClick = open)) {
        Row(Modifier.fillMaxWidth().heightIn(min = if (wide) 76.dp else 60.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Cover(player.song, Modifier.size(if (wide) 56.dp else 44.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f)) {
                Text(player.song.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(player.song.artist, color = Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (wide) { Transport(player, small = true); Row(Modifier.weight(1f), Arrangement.End) { Tap(Icons.Rounded.AutoAwesome, "Atmosphere", onClick = atmosphere); Tap(Icons.Rounded.KeyboardArrowUp, "Open the player", onClick = open) } }
            else { Tap(if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.playing) "Pause" else "Play") { player.playing = !player.playing }; Tap(Icons.Rounded.SkipNext, "Next") { player.play(player.index + 1) } }
        }
        val shown = player.shown
        Spacer(Modifier.fillMaxWidth().height(2.dp).drawBehind { drawRect(Line); drawRect(Color.White, size = Size(size.width * shown(), size.height)) })
    }
}

/** At least 48 dp to touch, whatever the icon's size. */
@Composable
private fun Tap(icon: ImageVector, label: String, on: Boolean = false, size: Dp = 24.dp, onClick: () -> Unit) = IconButton(onClick, Modifier.size(maxOf(48.dp, size + 20.dp))) { Icon(icon, label, Modifier.size(size), tint = if (on) Color.White else Color.White.copy(alpha = 0.78f)) }

@Composable
private fun Transport(player: LabPlayer, small: Boolean = false) = Row(horizontalArrangement = Arrangement.spacedBy(if (small) 4.dp else 18.dp), verticalAlignment = Alignment.CenterVertically) {
    Tap(Icons.Rounded.SkipPrevious, "Previous", size = if (small) 26.dp else 36.dp) { if (player.position.longValue > 3_000) player.seek(0) else player.play(player.index - 1) }
    Tap(if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.playing) "Pause" else "Play", true, if (small) 32.dp else 52.dp) { player.playing = !player.playing }
    Tap(Icons.Rounded.SkipNext, "Next", size = if (small) 26.dp else 36.dp) { player.play(player.index + 1) }
}

// ── The player ──────────────────────────────────────────────────────────────

@Composable
private fun Player(player: LabPlayer, form: LabForm, centre: Centre, turn: (Centre) -> Unit, order: LabOrder, atmosphere: () -> Unit, close: () -> Unit) {
    BackHandler(onBack = close)
    val song = player.song
    val reading = centre == Centre.LYRICS || centre == Centre.QUEUE
    // On a wide window the machine or cover stays where it is, and what is read stands beside it.
    var machine by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(centre) { if (!reading) machine = centre == Centre.CASSETTE }
    val look = remember(order.effect) { lookOf(order.effect) }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(song.sky).copy(alpha = 0.50f), Color(song.sea).copy(alpha = 0.35f), Color.Transparent))) }.safeDrawingPadding()) {
        val object_: @Composable (Modifier) -> Unit = { m -> Box(m, Alignment.Center) { if (if (reading) machine else centre == Centre.CASSETTE) Cassette(player) else Cover(song, Modifier.fillMaxSize().wrapContentSize().aspectRatio(1f).clip(RoundedCornerShape(20.dp))) } }
        val page: @Composable (Modifier) -> Unit = { m -> if (centre == Centre.QUEUE) Queue(player, m) else Words(player, look, m, order.calm) }
        when (form) {
            LabForm.PHONE -> Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Head(close)
                if (reading) page(Modifier.weight(1f).fillMaxWidth()) else object_(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp))
                Controls(player, centre, turn, atmosphere, Modifier.fillMaxWidth())
            }
            LabForm.PHONE_WIDE -> Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), Arrangement.spacedBy(20.dp)) {
                if (reading) page(Modifier.weight(1f).fillMaxHeight()) else object_(Modifier.weight(1f).fillMaxHeight().padding(vertical = 12.dp))
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center) { Controls(player, centre, turn, atmosphere, Modifier.fillMaxWidth(), tight = true, close = close) }
            }
            LabForm.TABLET -> Column(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Head(close)
                object_(Modifier.weight(if (reading) 0.8f else 1f).fillMaxWidth().padding(vertical = 16.dp))
                if (reading) page(Modifier.weight(1f).fillMaxWidth())
                Controls(player, centre, turn, atmosphere, Modifier.widthIn(max = 620.dp).fillMaxWidth())
            }
            LabForm.TABLET_WIDE -> Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 8.dp)) {
                Head(close)
                Row(Modifier.weight(1f), Arrangement.spacedBy(40.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                        object_(Modifier.weight(1f).fillMaxWidth().padding(bottom = 16.dp))
                        Controls(player, centre, turn, atmosphere, Modifier.widthIn(max = 560.dp).fillMaxWidth())
                    }
                    if (reading) page(Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun Head(close: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Tap(Icons.Rounded.KeyboardArrowDown, "Close the player", size = 28.dp, onClick = close); Text("Test songs, no sound", color = Quiet, style = MaterialTheme.typography.bodySmall) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Controls(player: LabPlayer, centre: Centre, turn: (Centre) -> Unit, atmosphere: () -> Unit, modifier: Modifier, tight: Boolean = false, close: (() -> Unit)? = null) = Column(modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(player.song.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${player.song.artist} / ${player.song.album}", color = Quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        close?.let { Tap(Icons.Rounded.KeyboardArrowDown, "Close the player", size = 28.dp, onClick = it) }
    }
    var held by remember { mutableStateOf<Float?>(null) }
    // The numbers and the thumb step once a second here; only the words and reels need every frame.
    val at = held ?: (player.second * 1000f / player.song.durationMs)
    Slider(at.coerceIn(0f, 1f), { held = it }, Modifier.fillMaxWidth().height(if (tight) 34.dp else 44.dp).semantics { contentDescription = "Position in the song" }, onValueChangeFinished = { held?.let { player.seek((it * player.song.durationMs).toLong()) }; held = null },
        thumb = { Box(Modifier.size(16.dp).background(Color.White, CircleShape)) },
        track = { state -> Spacer(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).drawBehind { drawRect(Color.White.copy(alpha = 0.22f)); drawRect(Color.White, size = Size(size.width * state.value, size.height)) }) })
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { val now = (at * player.song.durationMs / 1000).toLong(); listOf(now, player.song.durationMs / 1000).forEach { Text("%d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60), color = Quiet, style = MaterialTheme.typography.bodySmall) } }
    Box(Modifier.fillMaxWidth(), Alignment.Center) { Transport(player, small = tight) }
    Row(Modifier.fillMaxWidth().padding(top = if (tight) 0.dp else 6.dp, bottom = if (tight) 0.dp else 8.dp), Arrangement.SpaceEvenly) {
        Tap(Icons.Rounded.Lyrics, "Lyrics", centre == Centre.LYRICS) { turn(Centre.LYRICS) }
        Tap(Icons.AutoMirrored.Rounded.QueueMusic, "Queue", centre == Centre.QUEUE) { turn(Centre.QUEUE) }
        Tap(Icons.Rounded.Voicemail, "Cassette", centre == Centre.CASSETTE) { turn(Centre.CASSETTE) }
        Tap(Icons.Rounded.AutoAwesome, "Atmosphere", onClick = atmosphere)
    }
}

@Composable
private fun Queue(player: LabPlayer, modifier: Modifier) = LazyColumn(modifier, contentPadding = PaddingValues(vertical = 8.dp)) {
    itemsIndexed(labSongs) { index, song ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (index == player.index) Color.White.copy(alpha = 0.10f) else Color.Transparent).clickable { player.play(index) }.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Cover(song, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
            Column { Text(song.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(song.artist, color = Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
        }
    }
}

/** One movement for all three parts of a word, where it can do them; or the player's quiet standard. */
private fun lookOf(effect: String?): WordsLook = WordMotion.entries.firstOrNull { it.name.equals(effect, ignoreCase = true) }
    ?.let { WordsLook(mode = WordsMode.FLOW, enter = it, act = it, leave = it, glow = 0.4f, symbols = it == WordMotion.EXPRESSION).sound() }
    ?: WordsLook(mode = WordsMode.FLOW, act = WordMotion.RHYTHM, glow = 0.35f, align = WordsAlign.LEFT)

@Composable
private fun Words(player: LabPlayer, look: WordsLook, modifier: Modifier, calm: Boolean) =
    LyricStage(player.song.lines, null, player.position, player.playing, look, Color(player.song.sun), calm, modifier, fixed = 30.dp, fits = true, energy = { 0f })

@Composable
private fun Cassette(player: LabPlayer, modifier: Modifier = Modifier) {
    val song = player.song; val at = player.index
    DesktopCassetteArtwork(
        PlayerArtworkFrame(song.title, labSongs[(at - 1).mod(labSongs.size)].title, labSongs[(at + 1).mod(labSongs.size)].title, song.title, song.artist, song.cover, Color(song.sky), player.playing, song.durationMs, player.shown, null, {}, {}, false, false),
        modifier.fillMaxSize(), skinOverride = CassetteSkin.TRANSPARENT,
    )
}

// ── Atmosphere ──────────────────────────────────────────────────────────────

@Composable
private fun Atmosphere(player: LabPlayer, preset: String, choose: (String) -> Unit, middle: Middle, put: (Middle) -> Unit, order: LabOrder, seen: Boolean, close: () -> Unit) {
    BackHandler(onBack = close)
    val window = (LocalContext.current as Activity).window
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
    val scene = (FactoryScene.entries.firstOrNull { it.label == preset } ?: FactoryScene.entries.last()).scene
    val colored = remember(scene, player.song) { if (scene.coloring == Coloring.ALBUM) scene.copy(palette = listOf(player.song.sky, player.song.sun, player.song.sea)) else scene }
    val light = remember { OnLight() }
    DisposableEffect(light) { onDispose { light.close() } }
    var flow by remember { mutableFloatStateOf(if (order.at >= 0) 20f else 0f) }
    val period = LocalMotionPace.current.machineNanos
    LaunchedEffect(player.playing, seen, period, scene.speed) {
        var last = 0L
        while (player.playing && seen && !order.calm) pacedFrame(period) { now -> if (last != 0L) flow += (now - last) / 1e9f * (0.25f + 1.5f * scene.speed); last = now }
    }
    var tools by remember { mutableStateOf(order.page == null) }
    LaunchedEffect(tools, preset, middle) { if (tools) { delay(4_000); tools = false } }
    Box(Modifier.fillMaxSize().drawBehind { drawIntoCanvas { light.draw(it.nativeCanvas, size.width, size.height, colored, flow, 0.5f, 0.5f, 0.3f) } }
        .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Show the controls") { tools = !tools }) {
        when (middle) {
            Middle.LYRICS -> LyricStage(player.song.lines, null, player.position, player.playing, scene.wordsLook.sound(), if (scene.wordsLook.highlight != 0) Color(scene.wordsLook.highlight) else Color(player.song.sun), order.calm, Modifier.safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp), letters = 0.12f, energy = { 0f })
            Middle.CASSETTE -> Cassette(player, Modifier.safeDrawingPadding().padding(24.dp))
            Middle.LIGHT -> Unit
        }
        if (tools) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))).safeDrawingPadding().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row { Tap(Icons.Rounded.Close, "Leave Atmosphere", onClick = close); Transport(player, small = true) }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { Middle.entries.forEach { Choice(it.label, it == middle) { put(it) } } }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { FactoryScene.entries.forEach { Choice(it.label, it.label == preset) { choose(it.label) } } }
        }
    }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) = Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.RadioButton, onClick = onClick), Alignment.Center) {
    Text(label, Modifier.clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 8.dp), color = if (on) Color.Black else Color.White, maxLines = 1, softWrap = false)
}
