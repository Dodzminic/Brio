package com.music.bitchord.desktop

import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.artworkAt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.player.HardwareTurntable
import com.music.bitchord.ui.player.PlayerArtworkFrame
import com.music.bitchord.ui.player.PlayerArtworkSeekTrack
import com.music.bitchord.ui.rememberIsForeground

/** Everything the machine shows and every action it can take, wired by the window to the engine. */
internal class HardwarePlayerArgs(
    val song: Song,
    val queue: List<Song>,
    val queueIndex: Int,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val position: PlaybackPosition,
    val durationMs: Long,
    val liked: Boolean,
    val shuffle: Boolean,
    val repeat: DesktopRepeatMode,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val onPlayPause: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onToggleLike: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onSetRepeat: (DesktopRepeatMode) -> Unit,
    val onOpenOutput: () -> Unit,
    val onOpenMenu: (Rect?) -> Unit,
    val lyrics: List<LyricLine>?,
    val lyricsUnavailable: Boolean,
    val sidePanel: @Composable (DesktopSidePanel, Song) -> Unit,
    /** Drawn in the Player style dialog: no tutorial, drawer or handle, and nothing it does reaches the engine. */
    val preview: Boolean = false,
    /** Leaves the machine for the player that suits the place it stands in. */
    val onStandard: () -> Unit = { DesktopHardwareMode.setMode(DesktopNowPlayingStyle.style.value, DisplayMode.STANDARD) },
    /** Shows the queue somewhere else than in the machine's own drawer. */
    val onQueue: (() -> Unit)? = null,
)

/** The machine is laid out in these units and scaled to the window, so it never stretches. */
private const val MACHINE_W = 1600f
private const val MACHINE_H = 660f

/**
 * Hardware Mode: the machine is the player. Its keys, switches, knob and display drive the same
 * engine as the standard player, so switching to it changes nothing about what is playing.
 *
 * Phase 1 foundation: shared chassis and controls around today's cassette, reel and record
 * drawings. Each machine's own mechanics come in its later phase.
 */
@Composable
internal fun DesktopHardwarePlayer(
    args: HardwarePlayerArgs,
    device: HardwareDevice,
    modifier: Modifier = Modifier,
    /** Off when the machine stands in a scene that is drawn already. */
    room: Boolean = true,
    pose: Modifier = Modifier,
) {
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    val reduced = LocalReduceMotion.current
    // Pictures that cannot be read leave the drawn machine in their place.
    val signature = rememberMachineSettings(device).look == MachineLook.SIGNATURE && !SignatureMachines.failed.collectAsState().value
    var panel by remember { mutableStateOf<DesktopSidePanel?>(null) }
    if (!args.preview) PanelCloses(panel != null) { panel = null }
    // The room fills the screen; the machine and its drawer stay clear of a camera in the screen's edge.
    val clear = if (room) Modifier.windowInsetsPadding(WindowInsets.displayCutout) else Modifier
    Box(modifier.fillMaxSize().then(if (room) Modifier.background(Color(0xFF0C0C0E)) else Modifier)) {
        // The room the machine sits in: the cover's own colours, dimmed well down and darkened toward
        // the edges like a spotlight on a shelf. Performance mode keeps the plain gradient.
        if (room && !plain) {
            MachineRoom(args.song.thumbnailUrl, Modifier.fillMaxSize())
        }
        if (room) Box(
            Modifier.fillMaxSize().background(
                if (plain) {
                    Brush.radialGradient(listOf(Color(0xFF242327), Color(0xFF0C0C0E)), radius = 1_800f)
                } else {
                    Brush.radialGradient(
                        0f to Color.Black.copy(alpha = 0.42f),
                        0.7f to Color.Black.copy(alpha = 0.72f),
                        1f to Color.Black.copy(alpha = 0.9f),
                        radius = 1_600f,
                    )
                },
            ),
        )
        // The source switch and the Player style dialog change machines: the new one fades in.
        androidx.compose.animation.Crossfade(device to signature, animationSpec = tween(if (reduced) 0 else 380), label = "machine") { (shown, rendered) ->
            BoxWithConstraints(Modifier.fillMaxSize().then(clear).then(pose), contentAlignment = Alignment.Center) {
                val width = minOf(maxWidth * 0.95f, maxHeight * 0.88f * (MACHINE_W / layoutFor(shown, rendered).height))
                androidx.compose.runtime.CompositionLocalProvider(LocalMachine provides rememberMachineSettings(shown)) {
                    Machine(args, shown, rendered, plain, reduced, width, panel) { panel = if (panel == it) null else it }
                }
            }
        }
        if (!args.preview) HardwareDrawer(
            panel, plain, "${args.song.title} · ${args.song.artist}", Modifier.align(Alignment.CenterEnd).then(clear), onClose = { panel = null },
        ) {
            args.sidePanel(it, args.song)
        }
        val seen by DesktopHardwareMode.tutorialsSeen.collectAsState()
        if (room && !args.preview && device !in seen) {
            HardwareTutorial(device, signature, Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)) {
                DesktopHardwareMode.markTutorialSeen(device)
            }
        }
        // Decorative, matching the standard player's sheet handle.
        if (room && !args.preview) Box(
            Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(44.dp, 5.dp)
                .background(Color.White.copy(alpha = 0.35f), RoundedCornerShape(3.dp)),
        )
    }
}

/** A rectangle in machine units. */
private class Spot(val x: Float, val y: Float, val w: Float, val h: Float)

/** Where each part sits on a machine, in units of the 1600 × 660 chassis. */
private class MachineLayout(
    val title: Spot,
    val bay: Spot,
    val mechanism: Spot,
    val display: Spot,
    val knob: Spot,
    val volumeLabel: Spot,
    val mute: Spot,
    val shuffle: Spot,
    val shuffleLabel: Spot,
    val repeat: Spot,
    val repeatLabel: Spot,
    val vuLeft: Spot,
    val vuRight: Spot,
    val previous: Spot,
    val play: Spot,
    val next: Spot,
    val cover: Spot,
    /** Favorite, Lyrics, Queue, Output, More, Standard. */
    val utilities: List<Spot>,
    /** The chassis height in units; every machine is 1600 wide. */
    val height: Float = MACHINE_H,
    /** False where the mechanism sits straight on the panel, as the reel deck's reels do. */
    val bayWell: Boolean = true,
    /** The turntable's cue lever, where the machine has one. */
    val cue: Spot? = null,
    /** A raised control plate, as on the turntable's right half. */
    val panel: Spot? = null,
    /** Where the body starts below a carrying handle, as on the boombox. */
    val bodyTop: Float = 0f,
)

/**
 * The cassette deck, after the approved mockup: the cassette compartment and its door on the left,
 * the display with the function keys and transport under it, the meters and volume on the right.
 */
private val cassetteLayout = MachineLayout(
    title = Spot(100f, 44f, 0f, 0f),
    bay = Spot(92f, 108f, 648f, 448f),
    mechanism = Spot(112f, 128f, 608f, 408f),
    display = Spot(768f, 112f, 420f, 200f),
    knob = Spot(1262f, 300f, 206f, 206f),
    volumeLabel = Spot(1326f, 514f, 0f, 0f),
    mute = Spot(1492f, 318f, 86f, 66f),
    shuffle = Spot(226f, 574f, 96f, 40f),
    shuffleLabel = Spot(112f, 584f, 0f, 0f),
    repeat = Spot(478f, 574f, 140f, 40f),
    repeatLabel = Spot(370f, 584f, 0f, 0f),
    vuLeft = Spot(1206f, 112f, 182f, 136f),
    vuRight = Spot(1398f, 112f, 182f, 136f),
    previous = Spot(902f, 428f, 88f, 84f),
    play = Spot(1000f, 428f, 100f, 84f),
    next = Spot(1110f, 428f, 78f, 84f),
    cover = Spot(768f, 428f, 120f, 84f),
    utilities = List(5) { Spot(768f + it * 86f, 334f, 78f, 70f) } + Spot(1492f, 404f, 86f, 66f),
)

/**
 * The reel deck, after the approved mockup: both reels and the lit head straight on the brushed panel,
 * the switches and keys beside the head, the display, meters, transport and function keys on the right.
 * The mockup's speed, EQ and bias controls are left out: they would suggest changing the music.
 */
private val reelLayout = MachineLayout(
    title = Spot(40f, 20f, 0f, 0f),
    bay = Spot(0f, 0f, 0f, 0f),
    // Taller than the reels themselves so they fill its width; they span y 24–562.
    mechanism = Spot(90f, -6f, 880f, 598f),
    display = Spot(966f, 40f, 420f, 196f),
    knob = Spot(1414f, 74f, 162f, 162f),
    volumeLabel = Spot(1454f, 244f, 0f, 0f),
    mute = Spot(800f, 470f, 70f, 62f),
    shuffle = Spot(98f, 474f, 96f, 34f),
    shuffleLabel = Spot(102f, 450f, 0f, 0f),
    repeat = Spot(98f, 540f, 140f, 34f),
    repeatLabel = Spot(102f, 516f, 0f, 0f),
    vuLeft = Spot(966f, 252f, 204f, 104f),
    vuRight = Spot(1182f, 252f, 204f, 104f),
    previous = Spot(990f, 380f, 112f, 62f),
    play = Spot(1120f, 380f, 136f, 62f),
    next = Spot(1274f, 380f, 112f, 62f),
    cover = Spot(0f, 0f, 0f, 0f),
    utilities = List(5) { Spot(966f + it * 106f, 468f, 96f, 76f) } + Spot(880f, 470f, 70f, 62f),
    height = 610f,
    bayWell = false,
)

/**
 * The turntable, after the approved mockup: the plinth and platter under a rear-hinged dust cover on
 * the left with the tonearm and cue lever beside the record, and the control panel on the right. The
 * mockup's 33 / 45 / 78 selector is left out: it would suggest changing the music's speed.
 */
private val turntableLayout = MachineLayout(
    title = Spot(846f, 44f, 0f, 0f),
    // The plinth under the cover; the record's own box is sized so the shared geometry gives a
    // 258-unit record centred at (370, 330), its platter rim inside the plinth, the tonearm pivot near (656, 170).
    bay = Spot(24f, 22f, 752f, 616f),
    mechanism = Spot(96f, 72f, 637f, 580f),
    display = Spot(830f, 100f, 400f, 190f),
    knob = Spot(1306f, 236f, 226f, 226f),
    volumeLabel = Spot(1386f, 470f, 0f, 0f),
    mute = Spot(1306f, 552f, 104f, 60f),
    shuffle = Spot(836f, 572f, 96f, 34f),
    shuffleLabel = Spot(840f, 548f, 0f, 0f),
    repeat = Spot(966f, 572f, 140f, 34f),
    repeatLabel = Spot(970f, 548f, 0f, 0f),
    vuLeft = Spot(1246f, 100f, 160f, 104f),
    vuRight = Spot(1414f, 100f, 160f, 104f),
    previous = Spot(842f, 320f, 112f, 66f),
    play = Spot(966f, 320f, 136f, 66f),
    next = Spot(1114f, 320f, 112f, 66f),
    cover = Spot(1132f, 548f, 120f, 62f),
    utilities = List(5) { Spot(836f + it * 92f, 424f, 82f, 78f) } + Spot(1426f, 552f, 104f, 60f),
    bayWell = false,
    cue = Spot(728f, 330f, 40f, 112f),
    panel = Spot(796f, 24f, 786f, 612f),
)

/**
 * The boombox, after its mockup: a carrying handle over the body, a speaker at each end, the meters
 * either side of the display, the function keys and source switch left of the cassette window, the
 * transport under it, and Eject, the volume knob and Mute to its right. Shuffle and Repeat sit
 * under the left speaker. It plays the cassette deck's mechanism. The mockup's level bars on the
 * display are left out: Brio has no real level reading to put there.
 */
private val boomboxLayout = MachineLayout(
    title = Spot(64f, 108f, 0f, 0f),
    bay = Spot(583f, 262f, 415f, 228f),
    mechanism = Spot(597f, 272f, 387f, 208f),
    display = Spot(583f, 104f, 437f, 146f),
    knob = Spot(1064f, 278f, 160f, 160f),
    volumeLabel = Spot(1100f, 442f, 0f, 0f),
    mute = Spot(1168f, 500f, 70f, 56f),
    shuffle = Spot(60f, 532f, 96f, 30f),
    shuffleLabel = Spot(62f, 504f, 0f, 0f),
    repeat = Spot(190f, 532f, 140f, 30f),
    repeatLabel = Spot(192f, 504f, 0f, 0f),
    vuLeft = Spot(366f, 116f, 194f, 112f),
    vuRight = Spot(1040f, 116f, 194f, 112f),
    previous = Spot(592f, 502f, 124f, 60f),
    play = Spot(722f, 502f, 148f, 60f),
    next = Spot(876f, 502f, 124f, 60f),
    cover = Spot(1004f, 392f, 54f, 64f),
    utilities = List(6) { Spot(388f + (it % 2) * 90f, 256f + (it / 2) * 74f, 80f, 64f) },
    height = 600f,
    bodyTop = 78f,
)

/** A rendered machine's layout, from the places its render was made with. */
private fun SignatureMachine.layout(): MachineLayout {
    val unit = MACHINE_W / viewWidth
    fun Rect.spot() = Spot(left * unit, top * unit, width * unit, height * unit)
    val none = Spot(0f, 0f, 0f, 0f)
    val whole = Spot(0f, 0f, MACHINE_W, viewHeight * unit)
    return MachineLayout(
        title = none, bay = bay.spot(), mechanism = mechanism.spot(), display = display.spot(), knob = dial.spot(), volumeLabel = level.spot(),
        mute = mute.spot(), shuffle = shuffle.spot(), shuffleLabel = none, repeat = repeat.spot(), repeatLabel = none,
        vuLeft = whole, vuRight = whole, previous = previous.spot(), play = play.spot(), next = next.spot(), cover = eject?.spot() ?: none,
        utilities = (functions + standard).map { it.spot() }, height = whole.h, bayWell = false, cue = cue?.spot(),
    )
}

private val signatureLayouts by lazy { HardwareDevice.entries.map { it.signature }.associateWith { it.layout() } }

private fun layoutFor(device: HardwareDevice, signature: Boolean) = if (signature) signatureLayouts.getValue(device.signature) else when (device) {
    HardwareDevice.CASSETTE -> cassetteLayout
    HardwareDevice.REEL_TO_REEL -> reelLayout
    HardwareDevice.TURNTABLE -> turntableLayout
    HardwareDevice.BOOMBOX -> boomboxLayout
}

@Composable
private fun Machine(
    args: HardwarePlayerArgs,
    device: HardwareDevice,
    signature: Boolean,
    plain: Boolean,
    reduced: Boolean,
    width: Dp,
    panel: DesktopSidePanel?,
    onPanel: (DesktopSidePanel) -> Unit,
) {
    fun x(units: Float): Dp = width * (units / MACHINE_W)
    fun Spot.place(): Modifier = Modifier.offset(x(this.x), x(y)).size(x(w), x(h))
    val layout = layoutFor(device, signature)
    // A rendered machine's body, keys, dial and meters are stage, and so carry their own panel.
    val stage = device.signature.takeIf { signature }?.let {
        SignatureStage(it, SignatureMachines.rememberSet(it to LocalMachine.current.finish, signatureLevel(with(LocalDensity.current) { width.toPx() }, it.viewWidth * it.scale)))
    }
    fun Spot.art() = stage?.let { SignatureKeyArt(it, (it.machine.viewWidth / MACHINE_W).let { cm -> Rect(this.x * cm, y * cm, (this.x + w) * cm, (y + h) * cm) }) }
    val savedCassette by DesktopAnalogSkins.cassette.collectAsState()
    val cassette = LocalHardwareLook.current?.cassette ?: savedCassette
    val song = args.song
    val trackKey = song.queueEntryId ?: song.videoId
    val previousKey = args.queue.getOrNull(args.queueIndex - 1)?.let { it.queueEntryId ?: it.videoId }
    val nextKey = args.queue.getOrNull(args.queueIndex + 1)?.let { it.queueEntryId ?: it.videoId }
    // Instant changes songs without the mechanism; Quick and Authentic set how long it takes.
    val settings = LocalMachine.current
    val speed = settings.speed
    val still = reduced || speed == HardwareSpeed.INSTANT
    val transition = rememberMechanicalTransition(trackKey, previousKey, nextKey, still, speed.ms)
    // The cassette or reel exchange is the deck's clock: the door moves with the cassette it lets through.
    val exchange = remember(device) { Animatable(1f) }
    // Read through derivedStateOf so the 2 s exchange only recomposes the machine when this flips.
    val changing by remember(device) {
        derivedStateOf { if (device == HardwareDevice.TURNTABLE) transition.progress.value < 1f else exchange.value < 1f }
    }
    val firstTrack = remember { trackKey }
    LaunchedEffect(trackKey) { if (trackKey != firstTrack) DesktopHardwareSounds.play(HardwareSound.MECHANISM, settings) }
    var scrub by remember(trackKey) { mutableStateOf<Float?>(null) }
    val duration = args.durationMs
    val frame = PlayerArtworkFrame(
        trackKey = trackKey,
        previousKey = previousKey,
        nextKey = nextKey,
        title = song.title,
        artist = song.artist,
        // A song names its list-sized picture; stretched over a card or a label that is a blur.
        artwork = song.artworkAt(PLAYER_ART_PX),
        accent = HardwareColors.amber,
        playing = args.isPlaying && !args.isLoading,
        durationMs = duration,
        shown = { scrub ?: if (duration > 0) (args.position.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f },
        onScrub = { scrub = it },
        onFinish = {
            scrub?.let { if (duration > 0) args.onSeek((it * duration).toLong()) }
            scrub = null
        },
        onCancel = { scrub = null },
        reducedMotion = still,
        preview = false,
    )
    // Opened by Eject (or a click on the door): playback pauses, the cassette pops up, and the track
    // and queue stay exactly as they were. Play, or any track change, shuts it again.
    // The turntable's dust cover is a preference: it stays where the listener left it, across songs and visits.
    val savedCover by DesktopHardwareMode.turntableCoverOpen.collectAsState()
    var cassetteDoor by remember(device) { mutableStateOf(false) }
    val coverOpen = if (device == HardwareDevice.TURNTABLE) savedCover else cassetteDoor
    fun setCover(open: Boolean) { if (device == HardwareDevice.TURNTABLE) DesktopHardwareMode.setTurntableCover(open) else cassetteDoor = open }
    LaunchedEffect(trackKey) { if (device.playsCassette) setCover(false) }
    LaunchedEffect(args.isPlaying) { if (args.isPlaying && device.playsCassette) setCover(false) }
    var showLyrics by remember { mutableStateOf(false) }
    val manualOpenState = animateFloatAsState(
        if (coverOpen) 1f else 0f, tween(if (reduced) 0 else 420, easing = FastOutSlowInEasing), label = "cover",
    )
    val manualOpen by manualOpenState
    // Read while drawing, so a moving door or cover redraws itself rather than the whole machine.
    val doorOpen: () -> Float = remember(device, still) {
        {
            val manual = manualOpenState.value
            when {
                still -> manual
                device.playsCassette -> maxOf(manual, DesktopCassetteExchange.doorOpenness(exchange.value))
                // A closed cover lifts for a record change and comes back down once the new record is on.
                device == HardwareDevice.TURNTABLE -> maxOf(manual, MechanicalTiming.coverOpenness(transition.progress.value))
                else -> manual
            }
        }
    }
    val doorShut by remember(doorOpen) { derivedStateOf { doorOpen() < 0.5f } }
    val toggleCover = {
        DesktopHardwareSounds.play(HardwareSound.LATCH, settings)
        if (!coverOpen && device.playsCassette && args.isPlaying) args.onPlayPause()
        setCover(!coverOpen)
    }

    Box(Modifier.size(width, width * (layout.height / MACHINE_W))) {
        if (stage != null) SignatureBody(stage, Modifier.fillMaxSize())
        // Its controls come with it, not before it.
        if (stage != null && !stage.ready) return@Box
        if (stage == null) HardwareChassis(plain, Modifier.offset(0.dp, x(layout.bodyTop)).size(width, x(layout.height - layout.bodyTop)))
        if (device == HardwareDevice.BOOMBOX) {
            if (stage == null) BoomboxBody(plain, Modifier.fillMaxSize()) else SignatureSpeakers(stage, settings, frame.playing, plain, reduced, Modifier.fillMaxSize())
        }
        layout.panel?.let { plate ->
            Canvas(plate.place()) {
                val corner = CornerRadius(size.height * 0.035f)
                drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(0f, size.height * 0.008f), size, corner)
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color(0xFF2E2D31), Color(0xFF222125), Color(0xFF1A191C))),
                    size = size, cornerRadius = corner,
                )
                drawRoundRect(Color.White.copy(alpha = 0.16f), size = size, cornerRadius = corner, style = androidx.compose.ui.graphics.drawscope.Stroke(size.height * 0.003f))
                val inset = size.height * 0.028f
                for (cx in listOf(inset, size.width - inset)) for (cy in listOf(inset, size.height - inset)) {
                    drawCircle(Color.Black.copy(alpha = 0.6f), size.height * 0.011f, Offset(cx, cy))
                    drawCircle(Color(0xFF8E8C91), size.height * 0.008f, Offset(cx, cy))
                }
            }
        }
        if (stage == null) Row(Modifier.offset(x(layout.title.x), x(layout.title.y)), verticalAlignment = Alignment.CenterVertically) {
            Text("BRIO", color = Color(0xFFD9D6CF), fontWeight = FontWeight.Bold, fontStyle = if (device == HardwareDevice.BOOMBOX) FontStyle.Italic else FontStyle.Normal, fontSize = (x(34f).value).sp, letterSpacing = (x(5f).value).sp)
            // The reel deck's reels reach the top edge, so it carries the name alone, as in its mockup.
            if (layout.bayWell && device != HardwareDevice.BOOMBOX) {
                Spacer(Modifier.width(x(22f)))
                HardwareLabel(device.title, x(26f))
            }
        }

        // The bay: a recessed well with a warm lamp along its top edge.
        if (layout.bayWell) Canvas(layout.bay.place()) {
            val corner = CornerRadius(size.height * 0.03f)
            drawRoundRect(Color(0xFF070708), cornerRadius = corner)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent), 0f, size.height * 0.25f),
                cornerRadius = corner,
            )
            if (device.playsCassette) {
                drawRoundRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, HardwareColors.amber.copy(alpha = 0.55f), Color.Transparent),
                        size.width * 0.3f, size.width * 0.7f,
                    ),
                    Offset(size.width * 0.3f, size.height * 0.015f), Size(size.width * 0.4f, size.height * 0.012f),
                    CornerRadius(size.height * 0.006f),
                )
            }
            drawRoundRect(HardwareColors.edge.copy(alpha = 0.55f), cornerRadius = corner, style = androidx.compose.ui.graphics.drawscope.Stroke(size.height * 0.006f))
        }
        val door: @Composable () -> Unit = {
            device.coverHinge?.let { hinge ->
                val glass = settings.glass
                if (stage != null) SignatureDoor(stage, doorOpen, glass, plain, Modifier.fillMaxSize()) else HingedCover(
                    doorOpen, hinge, plain,
                    Spot(layout.bay.x + 6f, layout.bay.y + 6f, layout.bay.w - 12f, layout.bay.h - 12f).place(),
                    glass = glass,
                )
            }
        }
        // Open, the door folds down in front of the bay and the cassette passes over it; shut, it is in front.
        if (!doorShut && stage == null) door()
        // Nothing clips the mechanism: cassettes, reels and records leave over the open machine.
        Box(layout.mechanism.place()) {
            when (device) {
                HardwareDevice.CASSETTE, HardwareDevice.BOOMBOX ->
                    // The display shows the cover sharp; the cassette shows the title on a clear label.
                    DesktopCassetteArtwork(
                        if (stage != null || cassette == CassetteSkin.SIGNATURE) frame else frame.copy(artwork = null), Modifier.fillMaxSize(), args.position,
                        hardware = true, hardwareMs = speed.ms, exchangeClock = exchange, ejected = { manualOpen }, fromAbove = stage != null,
                    )
                HardwareDevice.REEL_TO_REEL ->
                    DesktopReelToReelArtwork(frame, Modifier.fillMaxSize(), args.position, hardware = true, hardwareMs = speed.ms, exchangeClock = exchange, stage = stage)
                HardwareDevice.TURNTABLE -> HardwareTurntable(
                    frame.artwork, trackKey, frame.playing, duration, frame.shown, frame.onScrub, frame.onFinish, frame.onCancel,
                    exchange = { transition.progress.value },
                    forward = transition.direction == TransitionDirection.FORWARD,
                    accent = HardwareColors.amber,
                    modifier = Modifier.fillMaxSize(),
                    art = rememberTurntableArt(stage, with(LocalDensity.current) { width.toPx() } * layout.mechanism.w / MACHINE_W),
                )
            }
        }
        // The Signature door folds towards the viewer, and the cassette rises behind it.
        if (doorShut || stage != null) door()
        if (device.coverHinge != null && stage == null) {
            // The cover's two hinges, fixed to the chassis: under the cassette bay, along the turntable's rear edge.
            val hingeY = if (device.playsCassette) layout.bay.y + layout.bay.h - 14f else layout.bay.y - 8f
            listOf(0.17f, 0.75f).forEach { at ->
                Canvas(Spot(layout.bay.x + layout.bay.w * at, hingeY, 86f, 22f).place()) {
                    drawRoundRect(
                        Brush.verticalGradient(listOf(Color(0xFFD5D4D8), Color(0xFF6E6D72), Color(0xFF3A393D))),
                        cornerRadius = CornerRadius(size.height * 0.3f),
                    )
                    drawLine(Color.Black.copy(alpha = 0.4f), Offset(size.width * 0.5f, 0f), Offset(size.width * 0.5f, size.height), size.height * 0.08f)
                }
            }
        }

        // Shuffle and repeat are real switches; the Signature deck has keys that stay lit.
        if (stage != null) {
            HardwareButton("Shuffle", args.onToggleShuffle, layout.shuffle.place(), lit = args.shuffle, art = layout.shuffle.art(), state = if (args.shuffle) "On" else "Off") {
                KeyFace(Icons.Rounded.Shuffle, "Shuffle", x(layout.shuffle.h), args.shuffle)
            }
            val modes = DesktopRepeatMode.entries
            val repeating = args.repeat != DesktopRepeatMode.OFF
            HardwareButton(
                "Repeat", { args.onSetRepeat(modes[(args.repeat.ordinal + 1) % modes.size]) }, layout.repeat.place(),
                lit = repeating, art = layout.repeat.art(), state = listOf("Off", "All", "One")[args.repeat.ordinal],
            ) { KeyFace(if (args.repeat == DesktopRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat", x(layout.repeat.h), repeating) }
        } else {
            HardwareLabel("Shuffle", x(22f), Modifier.offset(x(layout.shuffleLabel.x), x(layout.shuffleLabel.y)))
            HardwareSwitch(
                listOf("Off", "On"), if (args.shuffle) 1 else 0, { if ((it == 1) != args.shuffle) args.onToggleShuffle() },
                "Shuffle", layout.shuffle.place(),
            )
            HardwareLabel(
                "Repeat", x(22f),
                Modifier.offset(x(layout.repeatLabel.x), x(layout.repeatLabel.y)),
            )
            HardwareSwitch(
                listOf("Off", "All", "One"), args.repeat.ordinal, { args.onSetRepeat(DesktopRepeatMode.entries[it]) },
                "Repeat", layout.repeat.place(),
            )
        }

        layout.cue?.let { spot ->
            // Raising the cue lifts the stylus and pauses; lowering it plays on from where the arm stands.
            // A pause from the Play key leaves the lever down, so the music stays stopped until a play action.
            var cueUp by remember { mutableStateOf(false) }
            LaunchedEffect(args.isPlaying) { if (args.isPlaying) cueUp = false }
            fun lift(up: Boolean) {
                if (up == cueUp) return
                cueUp = up
                if (up == args.isPlaying) args.onPlayPause()
            }
            if (stage != null) {
                HardwareButton(
                    if (cueUp) "Lower the stylus and play on" else "Raise the stylus and pause", { lift(!cueUp) }, spot.place(), lit = cueUp, art = spot.art(),
                    state = if (cueUp) "Up" else "Down",
                ) { KeyFace(Icons.Rounded.VerticalAlignTop, "Cue", x(spot.h), cueUp) }
                return@let
            }
            HardwareLabel("Cue", x(22f), Modifier.offset(x(spot.x + 2f), x(spot.y - 26f)))
            Text("▲", color = HardwareColors.label, fontSize = (x(16f).value).sp, modifier = Modifier.offset(x(spot.x - 26f), x(spot.y + 8f)))
            Text("▼", color = HardwareColors.label, fontSize = (x(16f).value).sp, modifier = Modifier.offset(x(spot.x - 26f), x(spot.y + spot.h - 30f)))
            HardwareSwitch(
                listOf("Down", "Up"), if (cueUp) 1 else 0,
                { lift(it == 1) },
                "Cue lever", spot.place(), vertical = true,
            )
        }
        InfoDisplay(args, frame, changing, showLyrics, layout.display.place(), bare = stage != null)

        val volume by DesktopPlayerHost.volume.level.collectAsState()
        var beforeMute by remember { mutableFloatStateOf(0.6f) }
        RotaryKnob(
            value = volume,
            onValueChange = { DesktopPlayerHost.volume.set(it) },
            description = "Volume",
            stateText = if (volume <= 0f) "Muted" else "${(volume * 100).toInt()}%",
            plain = plain,
            modifier = layout.knob.place(),
            face = stage?.let { shown -> { degrees, focused -> signatureKnob(shown, degrees, focused) } },
        )
        Column(Modifier.offset(x(layout.volumeLabel.x), x(layout.volumeLabel.y)).then(if (layout.volumeLabel.w > 0f) Modifier.width(x(layout.volumeLabel.w)) else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
            val ink = if (stage == null) HardwareColors.label else if (LocalMachine.current.finish.light) Color(0xFF17181A) else Color(0xFFF1EEE8)
            HardwareLabel("Volume", x(24f), color = ink)
            Text(if (volume <= 0f) "MUTED" else "${(volume * 100).toInt()}%", color = ink, fontSize = (x(22f).value).sp)
        }
        HardwareButton(
            if (volume <= 0f) "Unmute" else "Mute",
            onClick = {
                if (volume > 0f) {
                    beforeMute = volume
                    DesktopPlayerHost.volume.set(0f)
                } else {
                    DesktopPlayerHost.volume.set(beforeMute.takeIf { it > 0f } ?: 0.6f)
                }
            },
            lit = volume <= 0f,
            modifier = layout.mute.place(), art = layout.mute.art(),
        ) { KeyFace(Icons.AutoMirrored.Rounded.VolumeOff, "Mute", x(layout.mute.h), stage != null && volume <= 0f) }

        val needles = rememberVuNeedles(args.isPlaying && !args.isLoading)
        if (stage != null) {
            SignatureMeter(stage.machine, needles.left, true, plain, layout.vuLeft.place())
            SignatureMeter(stage.machine, needles.right, false, plain, layout.vuRight.place())
        } else {
            VuMeterDial(needles.left, plain, layout.vuLeft.place())
            VuMeterDial(needles.right, plain, layout.vuRight.place())
            HardwareLabel("L", x(20f), Modifier.offset(x(layout.vuLeft.x + layout.vuLeft.w / 2 - 6f), x(layout.vuLeft.y + layout.vuLeft.h + 4f)))
            HardwareLabel("R", x(20f), Modifier.offset(x(layout.vuRight.x + layout.vuRight.w / 2 - 6f), x(layout.vuRight.y + layout.vuRight.h + 4f)))
        }

        HardwareButton("Previous", args.onPrevious, layout.previous.place(), enabled = args.hasPrevious, art = layout.previous.art()) {
            KeyFace(Icons.Rounded.SkipPrevious, null, x(layout.previous.h))
        }
        HardwareButton(
            if (args.isPlaying) "Pause" else "Play", args.onPlayPause, layout.play.place(),
            lit = args.isPlaying && !changing, art = layout.play.art(),
        ) { KeyFace(if (args.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, x(layout.play.h), stage != null && args.isPlaying && !changing) }
        HardwareButton("Next", args.onNext, layout.next.place(), enabled = args.hasNext, art = layout.next.art()) {
            KeyFace(Icons.Rounded.SkipNext, null, x(layout.next.h))
        }

        device.coverKey?.let { label ->
            val eject = device.playsCassette
            HardwareButton(
                when {
                    eject && coverOpen -> "Close the cassette door"
                    eject -> "Eject: pause and open the cassette door"
                    coverOpen -> "Close the $label"
                    else -> "Open the $label"
                },
                toggleCover, layout.cover.place(), lit = coverOpen, art = layout.cover.art(),
            ) { KeyFace(Icons.Rounded.Eject, if (eject) "Eject" else label, x(layout.cover.h), stage != null && coverOpen) }
        }

        var menuBounds by remember { mutableStateOf<Rect?>(null) }
        val utilities = listOf(
            Triple(if (args.liked) "Remove from Favorites" else "Add to Favorites", if (args.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorite") to args.onToggleLike,
            Triple(if (showLyrics) "Show the track on the display" else "Show lyrics on the display", Icons.Rounded.Lyrics, "Lyrics") to { showLyrics = !showLyrics },
            Triple("Queue", Icons.AutoMirrored.Rounded.QueueMusic, "Queue") to { args.onQueue?.invoke() ?: onPanel(DesktopSidePanel.QUEUE) },
            Triple("Audio output", Icons.Rounded.Headphones, "Output") to args.onOpenOutput,
            Triple("More options", Icons.Rounded.MoreHoriz, "More") to { args.onOpenMenu(menuBounds) },
            Triple("Return to the standard player", Icons.Rounded.ViewAgenda, "Standard") to args.onStandard,
        )
        utilities.forEachIndexed { index, (face, action) ->
            val (description, icon, caption) = face
            val spot = layout.utilities[index]
            val lit = (index == 1 && showLyrics) || (index == 2 && panel == DesktopSidePanel.QUEUE) ||
                (index == 0 && args.liked)
            HardwareButton(
                description, action,
                spot.place().then(if (index == 4) Modifier.onGloballyPositioned { menuBounds = it.boundsInWindow() } else Modifier),
                lit = lit, art = spot.art(),
            ) { KeyFace(icon, caption.takeUnless { stage != null && x(spot.h) < 36.dp }, x(spot.h), stage != null && lit) }
        }
    }
}


/** An icon with an optional engraved caption, sized to its key. */
@Composable
private fun KeyFace(icon: ImageVector, caption: String?, keyHeight: Dp, lit: Boolean = false) = SnugLines {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = if (lit) HardwareColors.amber else Color(0xFFE4E1DA), modifier = Modifier.size(keyHeight * (if (caption == null) 0.5f else 0.36f)))
        if (caption != null) {
            Spacer(Modifier.height(keyHeight * 0.05f))
            HardwareLabel(caption, keyHeight * 0.26f, Modifier.padding(horizontal = keyHeight * 0.07f))
        }
    }
}

/** Text as tall as its letters: the app's own line height is made for paragraphs, and pushes icons and lines off a small key or display. */
@Composable
internal fun SnugLines(content: @Composable () -> Unit) =
    androidx.compose.material3.ProvideTextStyle(androidx.compose.ui.text.TextStyle(lineHeight = 1.2.em), content)

/** The track display: cover, title, artist, real stream format, time and an accessible seek bar. */
@Composable
private fun InfoDisplay(args: HardwarePlayerArgs, frame: PlayerArtworkFrame, changing: Boolean, showLyrics: Boolean, modifier: Modifier, bare: Boolean = false) {
    val format = playingFormat()
    val dim by animateFloatAsState(if (changing) 0.45f else 1f, tween(240), label = "displayDim")
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    val reduced = LocalReduceMotion.current
    // A soft lamp sweep down the glass each time the display changes page, like a display refreshing.
    val sweep = remember { Animatable(1f) }
    val firstPage = remember { booleanArrayOf(true) }
    LaunchedEffect(showLyrics) {
        if (firstPage[0]) { firstPage[0] = false; return@LaunchedEffect }
        if (reduced || plain) return@LaunchedEffect
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
    }
    BoxWithConstraints(
        modifier.clip(RoundedCornerShape(10.dp)).then(if (bare) Modifier else Modifier.background(Color(0xFF050506)))
            .padding(horizontal = 4.dp)
            .drawWithContent {
                drawContent()
                val t = sweep.value
                if (t < 1f) {
                    val band = size.height * 0.45f
                    val y = -band + (size.height + band) * t
                    val strength = kotlin.math.sin(t * kotlin.math.PI).toFloat()
                    drawRect(Color.White.copy(alpha = 0.035f * strength))
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, HardwareColors.amber.copy(alpha = 0.16f * strength), Color.Transparent),
                            y, y + band,
                        ),
                    )
                }
            },
    ) {
        if (maxHeight < 72.dp && maxWidth > maxHeight * 3f) return@BoxWithConstraints SlimGlass(args, frame, showLyrics, maxHeight, Modifier.graphicsLayer { alpha = dim })
        // The Signature deck's display is wider than the others for its height, and the quality badge never shrinks.
        val u = if (bare) minOf(maxWidth / 410f, (maxHeight - 24.dp).coerceAtLeast(24.dp) / 168f) else maxWidth / 410f
        // A phone's boombox: a few millimetres of glass, where the edge gives way so title and artist are whole.
        val tight = !bare && maxHeight < 100.dp && maxHeight < maxWidth * 0.4f
        Column(Modifier.fillMaxSize().padding(u * 18f, if (tight) u * 7f else u * 18f).graphicsLayer { alpha = dim }) {
            AnimatedContent(
                showLyrics, Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (reduced) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        // Lyrics rise in from below; the track info comes back down from above.
                        val toward = if (targetState) 1 else -1
                        (
                            fadeIn(tween(340, delayMillis = 110, easing = FastOutSlowInEasing)) +
                                slideInVertically(tween(480, easing = FastOutSlowInEasing)) { toward * it / 4 } +
                                scaleIn(tween(480, easing = FastOutSlowInEasing), initialScale = 0.96f)
                            ) togetherWith (
                            fadeOut(tween(170)) +
                                slideOutVertically(tween(260)) { -toward * it / 6 } +
                                scaleOut(tween(260), targetScale = 0.98f)
                            ) using SizeTransform(clip = true)
                    }
                },
                label = "displayPage",
            ) { lyricsPage ->
                // Each page is soft-focus while it moves and sharp once it lands.
                val focus by transition.animateFloat(label = "pageFocus") { if (it == EnterExitState.Visible) 0f else 1f }
                Column(Modifier.fillMaxSize().then(if (plain || reduced) Modifier else Modifier.blur((focus * 6f).dp))) {
            if (lyricsPage) {
                LyricsReadout(args, u, Modifier.weight(1f).fillMaxWidth())
            } else {
            SnugLines { Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    args.song.artworkAt(PLAYER_ART_PX), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(u * 104f).clip(RoundedCornerShape(u * 6f)).background(Color(0xFF1A1A1D)),
                )
                Spacer(Modifier.width(u * 16f))
                Column(Modifier.weight(1f)) {
                    Text(args.song.title, color = Color(0xFFF1EEE8), fontSize = (u.value * 26f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    PlayerByline(args.song, androidx.compose.material3.LocalTextStyle.current.copy(fontSize = (u.value * 19f).sp), Color(0xFFBDB9B1))
                    if (!tight) Spacer(Modifier.height(u * 8f))
                    if (!tight) Text(
                        // The badge between the clocks says "Loading"; the last song's figures are not this one's.
                        if (args.isLoading) "" else format,
                        color = Color(0xFF9D998F),
                        fontSize = (u.value * 15f).sp, maxLines = 1,
                    )
                }
            } }
                Spacer(Modifier.weight(1f))
            }
                }
            }
            PlayerArtworkSeekTrack(frame, Modifier.fillMaxWidth().height(u * 26f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(clock(args.position.positionMs), color = Color(0xFFE4E1DA), fontSize = (u.value * 15f).sp)
                // The same quality badge the other players show; the preview's pretend song has none.
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (!args.preview) {
                        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color(0xFFE4E1DA)) {
                            QualityLabel(args.song, args.isLoading)
                        }
                    }
                }
                Text(clock(args.durationMs), color = Color(0xFFE4E1DA), fontSize = (u.value * 15f).sp)
            }
        }
    }
}

/** The same display on a phone, where the glass is a finger high: one line of names beside the badge, and the seek bar between its clocks. */
@Composable
private fun SlimGlass(args: HardwarePlayerArgs, frame: PlayerArtworkFrame, showLyrics: Boolean, height: Dp, modifier: Modifier) {
    val ink = Color(0xFFE4E1DA)
    val name = (height.value * 0.25f).coerceIn(9f, 15f)
    Column(modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
        SnugLines {
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                if (showLyrics) return@Row LyricsReadout(args, (height.value * 0.55f / 23f).dp, Modifier.weight(1f).fillMaxHeight(), sungOnly = true)
                AsyncImage(args.song.artworkAt(PLAYER_ART_PX), null, Modifier.fillMaxHeight().aspectRatio(1f).clip(RoundedCornerShape(3.dp)).background(Color(0xFF1A1A1D)), contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f)) {
                    Text(args.song.title, if (LocalReduceMotion.current) Modifier else Modifier.basicMarquee(), color = Color(0xFFF1EEE8), fontSize = name.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    PlayerByline(args.song, androidx.compose.material3.LocalTextStyle.current.copy(fontSize = (name * 0.8f).sp), Color(0xFFBDB9B1))
                }
                if (!args.preview) androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink) { QualityLabel(args.song, args.isLoading) }
            }
        }
        Row(Modifier.fillMaxWidth().height(height * 0.3f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Text(clock(args.position.positionMs), color = ink, fontSize = (name * 0.75f).sp, maxLines = 1)
            PlayerArtworkSeekTrack(frame, Modifier.weight(1f).fillMaxHeight())
            Text(clock(args.durationMs), color = ink, fontSize = (name * 0.75f).sp, maxLines = 1)
        }
    }
}

/**
 * The lyrics on the machine's display: the sung line large, the lines either side dimmed. Timed
 * lyrics follow the music with the same per-song offset as the lyrics panel; untimed ones scroll.
 */
@Composable
private fun LyricsReadout(args: HardwarePlayerArgs, u: Dp, modifier: Modifier, sungOnly: Boolean = false) {
    val offsets by DesktopPlayerSettings.perSongLyricsOffsets.collectAsState()
    val lines = remember(args.lyrics) { args.lyrics.orEmpty().filter { it.text.isNotBlank() } }
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                if (args.lyricsUnavailable) "No lyrics found for this song" else "Looking for lyrics…",
                color = Color(0xFF9D998F), fontSize = (u.value * 17f).sp,
            )
        }
        return
    }
    if (lines.none { it.timeMs > 0 }) {
        Column(modifier.verticalScroll(rememberScrollState())) {
            lines.forEach { Text(it.text, color = Color(0xFFE4E1DA), fontSize = (u.value * 17f).sp) }
        }
        return
    }
    // A line shows once the music reaches its time plus the song's offset, as in the lyrics panel.
    val heard = args.position.positionMs - (offsets[args.song.videoId] ?: 0)
    val index = lines.indexOfLast { it.timeMs <= heard }
    AnimatedContent(
        index, modifier,
        transitionSpec = { (slideInVertically { it / 3 } + fadeIn(tween(260))) togetherWith (slideOutVertically { -it / 3 } + fadeOut(tween(200))) },
        label = "lyricLine",
    ) { at ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            if (!sungOnly) lines.getOrNull(at - 1)?.let {
                Text(it.text, color = Color(0xFF6F6B64), fontSize = (u.value * 15f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                lines.getOrNull(at)?.text ?: "♪", color = Color(0xFFF6F2EA), fontSize = (u.value * 23f).sp,
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                lineHeight = (u.value * 27f).sp, modifier = Modifier.padding(vertical = u * 4f),
            )
            if (!sungOnly) lines.getOrNull(at + 1)?.let {
                Text(it.text, color = Color(0xFF8C887F), fontSize = (u.value * 15f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun clock(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000).toInt()
    return "${total / 60}:${two(total % 60)}"
}

private val HardwareDevice.title: String
    get() = when (this) {
        HardwareDevice.CASSETTE -> "Cassette hardware mode"
        HardwareDevice.REEL_TO_REEL -> "Reel-to-reel hardware mode"
        HardwareDevice.TURNTABLE -> "Turntable hardware mode"
        HardwareDevice.BOOMBOX -> "Boombox hardware mode"
    }

/** Where the machine's cover hinges: the cassette door at the bottom, the dust cover at the back. */
private val HardwareDevice.coverHinge: Hinge?
    get() = when (this) {
        HardwareDevice.CASSETTE, HardwareDevice.BOOMBOX -> Hinge.BOTTOM
        HardwareDevice.TURNTABLE -> Hinge.TOP
        HardwareDevice.REEL_TO_REEL -> null
    }

private val HardwareDevice.coverKey: String?
    get() = when (this) {
        HardwareDevice.CASSETTE, HardwareDevice.BOOMBOX -> "Door"
        HardwareDevice.TURNTABLE -> "Cover"
        HardwareDevice.REEL_TO_REEL -> null
    }


/** What each machine's first-time guide points out. */
internal fun HardwareDevice.tutorialTips(signature: Boolean = false): List<String> = when (this) {
    HardwareDevice.CASSETTE -> listOf(
        "Eject pauses and opens the door. Play closes it and plays on.",
        if (signature) "Turn a reel by dragging it to move through the song." else "Drag along the cassette's tape to move through the song.",
        "Lyrics puts the words on the display. Standard returns to the usual player.",
    )
    HardwareDevice.REEL_TO_REEL -> listOf(
        "Turn a reel by dragging it to move through the song; the time shows as you go.",
        "Next and Previous change the reels. The music starts straight away.",
        "Lyrics puts the words on the display. Standard returns to the usual player.",
    )
    HardwareDevice.TURNTABLE -> listOf(
        "Drag the tonearm across the record to move through the song.",
        "Raise the cue lever to pause; lower it to play on.",
        "Cover lifts or lowers the dust cover, and it stays the way you leave it.",
    )
    HardwareDevice.BOOMBOX -> listOf(
        "Eject pauses and opens the cassette door. Play closes it and plays on.",
        "The source switch turns the boombox into the reel deck or the turntable.",
        "Lyrics puts the words on the display. Standard returns to the usual player.",
    )
}

/** A once-only guide to the machine's controls, dismissed with Got it. */
@Composable
private fun HardwareTutorial(device: HardwareDevice, signature: Boolean, modifier: Modifier, onDone: () -> Unit) {
    Column(
        modifier.widthIn(max = 520.dp)
            .background(Color(0xF0151517), RoundedCornerShape(16.dp))
            .border(1.dp, HardwareColors.amber.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(horizontal = 22.dp, vertical = 18.dp),
    ) {
        Text(
            when (device) {
                HardwareDevice.CASSETTE -> "Your cassette deck"
                HardwareDevice.REEL_TO_REEL -> "Your reel-to-reel deck"
                HardwareDevice.TURNTABLE -> "Your turntable"
                HardwareDevice.BOOMBOX -> "Your boombox"
            },
            color = Color(0xFFEDEAE3), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        device.tutorialTips(signature).forEach { tip ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("•", color = HardwareColors.amber, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Text(tip, color = Color(0xFFC9C6BF), fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        HardwareButton("Got it", onDone, Modifier.align(Alignment.End).size(104.dp, 38.dp)) {
            Text("Got it", color = Color(0xFFEDEAE3), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * The boombox's fixed parts, drawn once and cached: the carrying handle, both speakers behind their
 * grilles, the well under the transport keys and the headphone socket. In machine
 * units of the 1600-wide grid.
 */
@Composable
private fun BoomboxBody(plain: Boolean, modifier: Modifier) {
    Box(
        modifier.drawWithCache {
            fun u(v: Float) = v / MACHINE_W * size.width
            val chromeColors = listOf(Color(0xFFE8E7EB), Color(0xFF8B8A8F), Color(0xFF3E3D41), Color(0xFFA9A8AD))
            // Each chrome part shades over its own height, so the handle reads as a round bar.
            fun chrome(top: Float, bottom: Float) = Brush.verticalGradient(chromeColors, u(top), u(bottom))
            // The handle: two posts and a bar, with a ridged rubber grip.
            val handle = Path().apply {
                moveTo(u(300f), u(82f)); lineTo(u(344f), u(26f)); lineTo(u(1256f), u(26f)); lineTo(u(1300f), u(82f))
            }
            val speakers = listOf(Offset(u(194f), u(330f)), Offset(u(1406f), u(330f)))
            val radius = u(160f)
            val grilles = speakers.map { c -> Path().apply { addOval(Rect(c, radius)) } }
            val dot = u(2.6f)
            val step = u(9f)
            onDrawBehind {
                drawPath(handle, Color.Black.copy(alpha = 0.5f), style = Stroke(u(22f), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(handle, chrome(18f, 34f), style = Stroke(u(16f), cap = StrokeCap.Round, join = StrokeJoin.Round))
                listOf(276f, 1264f).forEach { px ->
                    drawRoundRect(chrome(66f, 86f), Offset(u(px), u(66f)), Size(u(60f), u(20f)), CornerRadius(u(4f)))
                }
                drawRoundRect(Color(0xFF111113), Offset(u(560f), u(8f)), Size(u(480f), u(38f)), CornerRadius(u(19f)))
                var gx = 580f
                while (gx < 1024f) {
                    drawLine(Color(0xFF2C2C30), Offset(u(gx), u(12f)), Offset(u(gx), u(42f)), u(3f))
                    gx += 12f
                }
                speakers.forEachIndexed { i, c ->
                    // Chrome trim ring, then the grille with the cone glowing faintly through it.
                    drawCircle(Brush.sweepGradient(listOf(Color(0xFF6E6D72), Color(0xFFDCDBDF), Color(0xFF5A595E), Color(0xFFC8C7CC), Color(0xFF6E6D72)), c), radius + u(12f), c)
                    drawCircle(Color(0xFF0C0C0E), radius + u(3f), c)
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF2A2A2E), Color(0xFF101012)), c, radius), radius, c)
                    if (!plain) clipPath(grilles[i]) {
                        var row = 0
                        var y = c.y - radius
                        while (y < c.y + radius) {
                            var x = c.x - radius + if (row % 2 == 0) 0f else step / 2
                            while (x < c.x + radius) {
                                drawCircle(Color.Black.copy(alpha = 0.75f), dot, Offset(x, y))
                                x += step
                            }
                            y += step * 0.87f
                            row++
                        }
                    }
                    drawCircle(Color.White.copy(alpha = 0.05f), radius * 0.32f, c)
                    for (k in 0 until 4) {
                        val a = radians(45.0 + k * 90.0)
                        screw(Offset(c.x + (radius + u(6f)) * kotlin.math.cos(a).toFloat(), c.y + (radius + u(6f)) * kotlin.math.sin(a).toFloat()), u(5f), HardwareColors.edge)
                    }
                }
                // The well the transport keys sit in.
                drawRoundRect(Color(0xFF09090A), Offset(u(582f), u(494f)), Size(u(428f), u(76f)), CornerRadius(u(8f)))
                drawRoundRect(HardwareColors.edge.copy(alpha = 0.5f), Offset(u(582f), u(494f)), Size(u(428f), u(76f)), CornerRadius(u(8f)), style = Stroke(u(2f)))
                // Headphone socket, decorative.
                val jack = Offset(u(1100f), u(528f))
                drawCircle(chrome(506f, 550f), u(22f), jack)
                drawCircle(Color(0xFF050506), u(12f), jack)
            }
        },
    )
}
