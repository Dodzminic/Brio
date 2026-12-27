package com.music.bitchord.desktop

import com.music.bitchord.nanoTime
import com.music.bitchord.ui.player.TurningMarks
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.player.PlayerArtworkFrame
import com.music.bitchord.ui.player.PlayerArtworkClock
import com.music.bitchord.ui.player.PlayerArtworkSeekTrack
import com.music.bitchord.ui.rememberIsForeground
import com.music.bitchord.playback.PlaybackPosition
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

internal const val CASSETTE_WIDTH = 600f
internal const val CASSETTE_HEIGHT = 354f
private val LEFT_HUB = Offset(177f, 174f)
private val RIGHT_HUB = Offset(423f, 174f)
internal val cassetteTape = DesktopTapeSimulation()
internal val zeroRotation = TapeRotation(0.0, 0.0)

private data class CassetteSnapshot(
    val frame: PlayerArtworkFrame,
    val fraction: Float,
    val rotation: TapeRotation,
) {
    fun stationaryFrame(shown: () -> Float = { fraction }) = frame.copy(shown = shown, onScrub = null, playing = false)
}

private class CassetteHistory(initial: PlayerArtworkFrame) {
    var latest = CassetteSnapshot(initial, initial.shown(), zeroRotation)
}

/** Both the player and its settings preview render this same cassette. */
@Composable
internal fun DesktopCassetteArtwork(
    frame: PlayerArtworkFrame,
    modifier: Modifier = Modifier,
    position: PlaybackPosition? = null,
    skinOverride: CassetteSkin? = null,
    // Hardware Mode's deck: its own housing replaces the Deck skin's, the exchange runs on the 2 s
    // timeline, and the deck reads [exchangeClock] to move its door with the cassette.
    hardware: Boolean = false,
    // Hardware Mode's change length, from its Quick or Authentic preset.
    hardwareMs: Int = 2_000,
    exchangeClock: Animatable<Float, AnimationVector1D>? = null,
    // 0..1: how far the deck's eject has popped the seated cassette up out of its pocket.
    ejected: () -> Float = { 0f },
    // The Signature deck lets every cassette out and in at the top of its door, whichever way the songs go.
    fromAbove: Boolean = false,
) {
    val savedSkin by DesktopAnalogSkins.cassette.collectAsState()
    val skin = skinOverride ?: LocalHardwareLook.current?.cassette ?: savedSkin
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    // The rendered pictures could not be read: the drawn clear cassette takes over rather than an empty player.
    val signature = skin == CassetteSkin.SIGNATURE && !SignatureAssets.failed.collectAsState().value
    val reduced = frame.reducedMotion || LocalReduceMotion.current
    val visible = rememberIsForeground()
    val live by rememberUpdatedState(frame)
    val history = remember { CassetteHistory(frame) }
    var outgoing by remember { mutableStateOf<CassetteSnapshot?>(null) }
    var interruptedPose by remember { mutableStateOf<CassettePose?>(null) }
    var direction by remember { mutableStateOf(0) }
    val ownClock = remember { Animatable(1f) }
    val exchange = exchangeClock ?: ownClock
    var presentedKey by remember { mutableStateOf(frame.trackKey) }
    val seated by remember(reduced) {
        derivedStateOf { DesktopCassetteExchange.canSeek(exchange.value, reduced) }
    }
    val motion = remember(frame.trackKey, signature) { TapeReelMotion(cassetteTape, frame.shown(), if (signature) METAL_REEL_EASING else PLASTIC_REEL_EASING) }
    val clock = remember(frame.trackKey, position) { position?.let(::PlayerArtworkClock) }
    var rotation by remember(frame.trackKey) { mutableStateOf(zeroRotation) }
    // Signature's packs follow a seek in a blink of winding; the playhead they follow is the real one.
    var wound by remember(frame.trackKey) { mutableStateOf(frame.shown()) }
    val rewind = remember(frame.trackKey) { Animatable(1f) }
    var rewindStart by remember(frame.trackKey) { mutableStateOf<CassetteSnapshot?>(null) }
    fun visualFraction(): Float {
        val start = rewindStart ?: return live.shown()
        return start.fraction + (live.shown() - start.fraction) * rewind.value
    }
    fun rewindRotation(): TapeRotation {
        val start = rewindStart ?: return rotation
        val delta = DesktopCassetteExchange.winding(rewind.value * DesktopCassetteExchange.TRANSFER_END,
            start.fraction, -1, start.frame.durationMs, cassetteTape)
        return TapeRotation(start.rotation.supply + delta.supply, start.rotation.takeUp + delta.takeUp)
    }
    LaunchedEffect(frame.trackKey, reduced, visible) {
        if (reduced || !visible) {
            rewindStart = null
            rewind.snapTo(1f)
        }
        reelRestarts.collectLatest { event ->
            if (event.trackKey != live.trackKey || reduced || !visible || live.durationMs <= 0 || exchange.value < 1f) return@collectLatest
            val start = CassetteSnapshot(live,
                if (rewindStart != null) visualFraction() else (event.positionMs.toFloat() / live.durationMs).coerceIn(0f, 1f),
                rewindRotation())
            rewind.snapTo(0f)
            rewindStart = start
            rewind.animateTo(1f, tween(350))
            val finalRotation = rewindRotation()
            motion.adoptRotation(finalRotation, live.shown(), live.durationMs)
            rotation = finalRotation
            clock?.reset(live.shown(), live.durationMs, nanoTime())
            rewindStart = null
        }
    }

    SideEffect {
        if (history.latest.frame.trackKey == frame.trackKey) {
            history.latest = history.latest.copy(frame = frame, fraction = frame.shown(), rotation = rotation)
        }
    }
    LaunchedEffect(frame.trackKey, reduced, visible) {
        val previous = history.latest
        if (previous.frame.trackKey != frame.trackKey) {
            val nextDirection = when (frame.trackKey) {
                previous.frame.previousKey -> -1
                previous.frame.nextKey -> 1
                else -> 0
            }
            if (visible && !frame.preview) {
                val progress = exchange.value
                val start = when {
                    reduced || progress >= 1f -> {
                        outgoing = previous
                        interruptedPose = null
                        direction = nextDirection
                        0f
                    }
                    progress < DesktopCassetteExchange.INSERT_START -> progress
                    else -> {
                        interruptedPose = if (signature && !hardware) DesktopCassetteExchange.signatureIncoming(progress, direction) else DesktopCassetteExchange.incoming(progress, if (fromAbove) -1 else direction)
                        outgoing = previous
                        direction = nextDirection
                        DesktopCassetteExchange.RELEASE_END
                    }
                }
                exchange.snapTo(start)
                history.latest = CassetteSnapshot(frame, frame.shown(), zeroRotation)
                presentedKey = frame.trackKey
                val fullMs = if (hardware) hardwareMs else DesktopCassetteExchange.DURATION_MS
                exchange.animateTo(1f, tween(
                    ((if (reduced) 140 else fullMs) * (1f - start)).toInt().coerceAtLeast(1),
                    // The 2 s timeline applies to a whole exchange; one picked up midway runs straight on.
                    easing = if (hardware && !reduced && start == 0f) DesktopCassetteExchange.hardwareEasing else LinearEasing,
                ))
            } else {
                history.latest = CassetteSnapshot(frame, frame.shown(), zeroRotation)
                presentedKey = frame.trackKey
            }
        }
        outgoing = null
        interruptedPose = null
        exchange.snapTo(1f)
    }
    val pace = LocalMotionPace.current.machineNanos
    LaunchedEffect(frame.trackKey, frame.playing, frame.durationMs, reduced, visible, pace) {
        if (reduced || !visible || frame.preview || frame.durationMs <= 0) {
            motion.settle(frame.shown(), frame.durationMs)
            clock?.reset(frame.shown(), frame.durationMs, nanoTime())
            wound = Float.NaN
            return@LaunchedEffect
        }
        var previousNanos = 0L
        suspend fun step() = pacedFrame(pace) { now ->
            val dt = if (previousNanos == 0L) 1.0 / 60 else (now - previousNanos) / 1e9
            previousNanos = now
            val value = live.shown()
            val smooth = clock?.sample(value, live.durationMs, live.playing, nanoTime())
            if (smooth?.rebase == true || exchange.value < DesktopCassetteExchange.ENGAGE_START || rewindStart != null) {
                motion.rebase(smooth?.fraction ?: value, live.durationMs)
            }
            rotation = motion.sample(smooth?.fraction ?: value, live.durationMs, dt)
            if (signature) wound = follow(wound, value, dt)
            if (history.latest.frame.trackKey == live.trackKey) {
                history.latest = CassetteSnapshot(live, value, rotation)
            }
        }
        if (frame.playing) {
            while (true) step()
        } else {
            // A paused seek still winds the reels, then all frame work comes to a stop.
            snapshotFlow { live.shown() }.collectLatest {
                previousNanos = 0
                repeat(if (signature) 45 else 16) { step() }
            }
        }
    }

    CassetteDeckFrame(!hardware && skin == CassetteSkin.DECK, plain, frame.playing && !frame.preview, modifier) { frameModifier ->
    // In Hardware Mode the cassette can rise out of the deck's bay, and Signature is lifted away, so nothing clips them.
    BoxWithConstraints(if (hardware || signature) frameModifier else frameModifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val aspect = if (signature) SIGNATURE_ASPECT else CASSETTE_WIDTH / CASSETTE_HEIGHT
        val width = if (signature) minOf(maxWidth, maxHeight * aspect) else minOf(maxWidth * 0.96f, maxHeight * 0.92f * aspect)
        val height = width / aspect
        // The receiver has the same fixed coordinate grid as the cassette and never inherits its pose.
        if (!signature) Canvas(Modifier.size(width, height)) {
            scale(size.width / CASSETTE_WIDTH, size.height / CASSETTE_HEIGHT, Offset.Zero) {
                cassetteReceiver()
            }
        }
        outgoing?.let { old ->
            Box(Modifier.size(width, height).graphicsLayer {
                val t = exchange.value
                if (reduced) {
                    alpha = 1f - t
                } else {
                    val pose = if (signature && !hardware) DesktopCassetteExchange.signatureOutgoing(t, direction, interruptedPose) else DesktopCassetteExchange.outgoing(t, if (fromAbove) 1 else direction, interruptedPose)
                    rotationX = pose.tilt
                    rotationZ = pose.lean
                    translationX = pose.x * size.width
                    translationY = pose.y * size.height
                    scaleX = pose.scale
                    scaleY = pose.scale
                    alpha = pose.opacity
                    transformOrigin = TransformOrigin(0.5f, 0.72f)
                    cameraDistance = size.width * 1.4f
                    shape = RoundedCornerShape(15.dp)
                    shadowElevation = if (signature) 0f else (4f + kotlin.math.abs(pose.y) * 18f) * density
                }
            }) {
                SkinnedCassette(skin, plain,
                    old.stationaryFrame {
                        if (reduced || interruptedPose != null) old.fraction
                        else DesktopCassetteExchange.transfer(exchange.value, old.fraction, direction)
                    },
                    {
                        if (reduced || interruptedPose != null) old.rotation else {
                            val delta = DesktopCassetteExchange.winding(exchange.value, old.fraction,
                                direction, old.frame.durationMs, cassetteTape)
                            TapeRotation(old.rotation.supply + delta.supply, old.rotation.takeUp + delta.takeUp)
                        }
                    },
                    width,
                    height,
                )
            }
        }
        Box(Modifier.size(width, height).graphicsLayer {
            val t = exchange.value
            if (t < 1f) {
                if (reduced) {
                    alpha = t
                } else {
                    val pose = if (signature && !hardware) DesktopCassetteExchange.signatureIncoming(t, direction) else DesktopCassetteExchange.incoming(t, if (fromAbove) -1 else direction)
                    translationX = pose.x * size.width
                    translationY = pose.y * size.height
                    rotationX = pose.tilt
                    rotationZ = pose.lean
                    scaleX = pose.scale
                    scaleY = pose.scale
                    alpha = pose.opacity
                    transformOrigin = TransformOrigin(0.5f, 0.72f)
                    cameraDistance = size.width * 1.4f
                    shape = RoundedCornerShape(15.dp)
                    shadowElevation = if (signature) 0f else (4f + kotlin.math.abs(pose.y) * 18f) * density
                }
            } else {
                val lift = ejected()
                if (lift > 0f) {
                    translationY = -0.075f * lift * size.height
                    rotationX = -5f * lift
                    transformOrigin = TransformOrigin(0.5f, 0.72f)
                    cameraDistance = size.width * 1.4f
                    shape = RoundedCornerShape(15.dp)
                    shadowElevation = if (signature) 0f else 6f * lift * density
                }
            }
        }) {
            val isCurrent = presentedKey == frame.trackKey
            val shownFrame = if (isCurrent) frame else history.latest.stationaryFrame()
            key(shownFrame.trackKey) {
                SkinnedCassette(skin, plain,
                    if (isCurrent) shownFrame.copy(
                        shown = { visualFraction() },
                        onScrub = shownFrame.onScrub.takeIf { seated && rewindStart == null },
                    ) else shownFrame.copy(onScrub = null),
                    {
                        if (!isCurrent) history.latest.rotation else rewindRotation()
                    }, width, height,
                    tape = { if (isCurrent && rewindStart == null && !wound.isNaN()) wound else shownFrame.let { if (isCurrent) visualFraction() else it.shown() } },
                )
            }
        }
    }
    }
}

/** One frame of a tape pack on its way to [target]: most of a jump is wound in a quarter of a second. */
internal fun follow(shown: Float, target: Float, seconds: Double): Float {
    val next = shown + (target - shown) * (1 - exp(-seconds.coerceIn(0.0, 0.1) * 11)).toFloat()
    return if (next.isNaN() || abs(target - next) < 0.0005f) target else next
}

/** Deck holds the clear cassette; Studio and Classic are opaque shells over the same parts. */
@Composable
private fun SkinnedCassette(
    skin: CassetteSkin,
    plain: Boolean,
    frame: PlayerArtworkFrame,
    rotation: () -> TapeRotation,
    width: Dp,
    height: Dp,
    tape: () -> Float = { frame.shown() },
) = when (skin) {
    CassetteSkin.SIGNATURE -> if (SignatureAssets.failed.collectAsState().value) TransparentCassette(frame, rotation, width, height)
        else SignatureCassette(frame, plain, rotation, tape, width)
    CassetteSkin.STUDIO, CassetteSkin.CLASSIC -> OpaqueCassette(skin, plain, frame, rotation, width, height)
    CassetteSkin.TRANSPARENT, CassetteSkin.DECK -> TransparentCassette(frame, rotation, width, height)
}

@Composable
private fun TransparentCassette(
    frame: PlayerArtworkFrame,
    rotation: () -> TapeRotation,
    width: Dp,
    height: Dp,
) {
    val tint = frame.accent.takeUnless { it == Color.Unspecified } ?: Color(0xFF85808B)
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            scale(size.width / CASSETTE_WIDTH, size.height / CASSETTE_HEIGHT, Offset.Zero) {
                cassetteHousing(tint)
            }
        }
        // The label fills the cassette face. Crop at the label's boundary at the original aspect ratio.
        val labelShape = RoundedCornerShape(width * 0.019f)
        Box(
            Modifier.offset(width * 0.065f, height * 0.09f).size(width * 0.87f, height * 0.60f)
                .clip(labelShape)
                .background(Brush.horizontalGradient(listOf(
                    lerp(Color(0xFF242027), tint, 0.22f),
                    lerp(Color(0xFF30272E), tint, 0.44f),
                    lerp(Color(0xFF242027), tint, 0.20f),
                ))),
        ) {
            // The fallback is beneath the image, so cached artwork never flashes with duplicate text.
            Text(
                frame.artist, color = Color(0xFFEDE5E2), fontWeight = FontWeight.Medium,
                fontSize = (width.value * 0.029f).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopStart).offset(width * 0.025f, height * 0.025f)
                    .size(width * 0.24f, height * 0.17f),
            )
            Text(
                frame.title, color = Color(0xFFEDE5E2), fontWeight = FontWeight.Medium,
                fontSize = (width.value * 0.025f).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopEnd).offset(-width * 0.025f, height * 0.025f)
                    .size(width * 0.25f, height * 0.17f),
            )
            if (frame.artwork != null) {
                // Keep portrait subjects visible above the tape window instead of cropping off the top.
                AsyncImage(
                    frame.artwork, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, -0.65f),
                )
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            scale(size.width / CASSETTE_WIDTH, size.height / CASSETTE_HEIGHT, Offset.Zero) {
                cassetteFront(tint)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val radii = cassetteTape.radii(frame.shown(), frame.durationMs)
            val angles = rotation()
            scale(size.width / CASSETTE_WIDTH, size.height / CASSETTE_HEIGHT, Offset.Zero) {
                cassetteMechanism(
                    cassetteTape.normalizedRadius(radii.supply) * 55f,
                    cassetteTape.normalizedRadius(radii.takeUp) * 55f,
                    angles, tint,
                )
            }
        }
        PlayerArtworkSeekTrack(
            frame,
            Modifier.offset(width * 0.205f, height * 0.70f)
                .size(width * 0.59f, height * 0.14f),
            engraved = true,
        )
    }
}

internal fun DrawScope.roundRect(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float, stroke: Float = 0f) {
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r), style = if (stroke > 0) Stroke(stroke) else androidx.compose.ui.graphics.drawscope.Fill)
}

/** Fixed graphite transport, with spindle centres identical to the cassette's two reel hubs. */
private fun DrawScope.cassetteReceiver() {
    roundRect(Color.Black.copy(alpha = 0.3f), 1f, 8f, 598f, 345f, 25f)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF636168), Color(0xFF27262B), Color(0xFF161519)),
            0f, 354f), Offset(0f, 0f), Size(600f, 354f), CornerRadius(24f),
    )
    roundRect(Color(0xFF96939B).copy(alpha = 0.5f), 1.5f, 1.5f, 597f, 351f, 23f, 1.5f)
    roundRect(Color(0xFF16161A), 7f, 7f, 586f, 340f, 21f, 4f)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF0C0C0E), Color(0xFF323137), Color(0xFF1B1A1F)),
            20f, 334f), Offset(16f, 18f), Size(568f, 318f), CornerRadius(15f),
    )
    roundRect(Color.Black.copy(alpha = 0.70f), 16f, 18f, 568f, 318f, 15f, 3f)
    drawLine(Color.Black.copy(alpha = 0.63f), Offset(31f, 31f), Offset(569f, 31f), 13f, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.13f), Offset(41f, 332f), Offset(559f, 332f), 1.5f)
    // Recessed side rails, stops, and the two latches that locate the shell.
    for (x in listOf(23f, 553f)) {
        roundRect(Color(0xFF202026), x, 70f, 24f, 202f, 5f)
        roundRect(Color(0xFF4B4A50), x + 2f, 72f, 2f, 196f, 1f)
        for (y in listOf(41f, 284f)) {
            roundRect(Color(0xFF29292E), x, y, 27f, 26f, 5f)
            roundRect(Color(0xFF68666C), x + 2f, y + 2f, 23f, 22f, 4f, 0.9f)
        }
    }
    for (center in listOf(LEFT_HUB, RIGHT_HUB)) {
        drawCircle(Color.Black.copy(alpha = 0.7f), 26f, center + Offset(0f, 3f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFB5B4B8), Color(0xFF4E4D52), Color(0xFF17171B)),
            center - Offset(5f, 6f), 28f), 25f, center)
        drawCircle(Color(0xFFAAA9AE), 22f, center, style = Stroke(1.2f))
        drawCircle(Brush.linearGradient(listOf(Color(0xFFE5E3E0), Color(0xFF4D4D52), Color(0xFFB9B8BC)),
            center - Offset(12f, 12f), center + Offset(12f, 12f)), 14f, center)
        drawCircle(Color(0xFF27262B), 7f, center)
        for (i in 0 until 6) {
            val a = i * PI / 3.0
            val v = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawLine(Color(0xFFE1DEDD), center + v * 7f, center + v * 13f, 4f, StrokeCap.Round)
        }
    }
    // Fixed playback head, guides and capstan assembly.
    roundRect(Color(0xFF0E0E11), 234f, 267f, 132f, 59f, 8f)
    for (x in listOf(247f, 353f)) {
        val center = Offset(x, 301f)
        drawCircle(Color(0xFF0A0A0D), 15f, center + Offset(0f, 2f))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF727176), Color(0xFF333238), Color(0xFF151519)),
            center - Offset(3f, 4f), 16f), 13f, center)
        drawCircle(Color(0xFF8A888C), 5f, center)
    }
    roundRect(Color.Black, 273f, 272f, 54f, 39f, 4f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFDDDBD5), Color(0xFF5C5B60), Color(0xFFA4A2A0)),
        274f, 307f), Offset(276f, 274f), Size(48f, 33f), CornerRadius(4f))
    roundRect(Color(0xFFE3DFD6).copy(alpha = 0.65f), 278f, 276f, 44f, 27f, 3f, 1f)
    drawLine(Color(0xFF343336), Offset(300f, 279f), Offset(300f, 302f), 1f)
    for (x in listOf(23f, 577f)) for (y in listOf(24f, 330f)) screw(Offset(x, y), 8f, Color(0xFF85838A))
}

private fun DrawScope.cassetteHousing(tint: Color) {
    val pale = lerp(Color(0xFFD9D1D9), tint, 0.30f)
    for (i in 0..4) {
        roundRect(Color.Black.copy(alpha = 0.035f), 3f + i, 12f + i, 594f - i * 2, 339f - i, 25f - i)
    }
    roundRect(Color.Black.copy(alpha = 0.18f), 8f, 13f, 584f, 332f, 22f)
    drawRoundRect(
        Brush.verticalGradient(
            0f to lerp(Color(0xFF51434E), tint, 0.45f).copy(alpha = 0.83f),
            0.025f to pale.copy(alpha = 0.70f),
            0.085f to lerp(Color(0xFF3E313C), tint, 0.28f).copy(alpha = 0.76f),
            0.73f to lerp(Color(0xFF2B242C), tint, 0.30f).copy(alpha = 0.78f),
            0.95f to lerp(Color(0xFF57454F), tint, 0.40f).copy(alpha = 0.90f),
            1f to Color(0xFF1E191F), startY = 7f, endY = 342f,
        ),
        Offset(8f, 7f), Size(584f, 334f), CornerRadius(22f),
    )
    roundRect(pale.copy(alpha = 0.72f), 10f, 8f, 580f, 332f, 21f, 1.4f)
    roundRect(Color.Black.copy(alpha = 0.60f), 17f, 16f, 566f, 316f, 16f, 3f)
    roundRect(pale.copy(alpha = 0.22f), 21f, 20f, 558f, 306f, 13f, 1.5f)
    // Layered specular bands follow the clear mould's thickness at the perimeter.
    roundRect(Color.White.copy(alpha = 0.30f), 13f, 11f, 574f, 326f, 19f, 2.2f)
    roundRect(Color.White.copy(alpha = 0.11f), 24f, 23f, 552f, 300f, 12f, 2.5f)
    drawLine(Color.White.copy(alpha = 0.46f), Offset(19f, 31f), Offset(19f, 303f), 2.3f, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.24f), Offset(581f, 31f), Offset(581f, 303f), 1.9f, StrokeCap.Round)
    roundRect(Color(0xFF1A151B), 37f, 28f, 526f, 218f, 11f, 2f)
}

private fun DrawScope.cassetteFront(tint: Color) {
    val edge = lerp(Color(0xFFE2D8E0), tint, 0.38f)
    // The moulded body, drop-in label, welded shell seam and lower access opening.
    roundRect(edge.copy(alpha = 0.22f), 22f, 23f, 556f, 297f, 13f, 1.5f)
    roundRect(edge.copy(alpha = 0.42f), 36f, 27f, 528f, 220f, 12f, 1f)
    drawRoundRect(
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, tint.copy(alpha = 0.10f))),
        Offset(37f, 28f), Size(526f, 218f), CornerRadius(11f),
    )
    val lower = Path().apply {
        moveTo(137f, 284f); lineTo(463f, 284f); lineTo(488f, 334f)
        lineTo(112f, 334f); close()
    }
    drawPath(lower, Brush.verticalGradient(listOf(edge.copy(alpha = 0.11f), Color.Black.copy(alpha = 0.40f)), 284f, 334f))
    drawPath(lower, edge.copy(alpha = 0.46f), style = Stroke(1.8f))
    drawLine(edge.copy(alpha = 0.28f), Offset(25f, 255f), Offset(575f, 255f), 1.2f)
    for (x in listOf(161f, 439f)) {
        drawCircle(edge.copy(alpha = 0.5f), 11f, Offset(x, 315f))
        drawCircle(Color(0xFF211D23), 8.5f, Offset(x, 315f))
    }
    for (x in listOf(217f, 383f)) {
        roundRect(edge.copy(alpha = 0.42f), x - 11, 303f, 22f, 20f, 4f)
        roundRect(Color(0xFF211D23), x - 8, 305f, 16f, 16f, 3f)
    }
    for (x in listOf(31f, 569f)) {
        for (y in listOf(30f, 317f)) screw(Offset(x, y), 11f, edge)
        drawLine(edge.copy(alpha = 0.26f), Offset(x, 59f), Offset(x, 286f), 1f)
    }
    // Narrow internal ribs and the polished mould seam remain fixed as the tapes turn.
    for (x in listOf(48f, 56f, 544f, 552f)) {
        drawLine(edge.copy(alpha = 0.16f), Offset(x, 249f), Offset(x, 291f), 2f, StrokeCap.Round)
        drawLine(Color.Black.copy(alpha = 0.30f), Offset(x + 2f, 250f), Offset(x + 2f, 291f), 1f)
    }
    screw(Offset(300f, 301f), 7f, edge)
    // Reflection catches the bevel and the clear material above the label.
    drawLine(Color.White.copy(alpha = 0.47f), Offset(25f, 12f), Offset(575f, 12f), 1.7f, StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.18f), Offset(25f, 19f), Offset(575f, 19f), 1f)
}

internal fun DrawScope.screw(center: Offset, radius: Float, tint: Color) {
    drawCircle(Color.Black.copy(alpha = 0.64f), radius + 2f, center)
    drawCircle(Brush.linearGradient(listOf(Color(0xFFDDD2C5), Color(0xFF444047), tint),
        center - Offset(radius, radius), center + Offset(radius, radius)), radius, center)
    drawCircle(Color(0xFF27222A), radius * 0.77f, center, style = Stroke(0.9f))
    rotate(38f, center) {
        drawLine(Color(0xFF30292B), center - Offset(radius * 0.65f, 0f), center + Offset(radius * 0.65f, 0f), 2f, StrokeCap.Round)
        drawLine(Color(0xFF30292B), center - Offset(0f, radius * 0.65f), center + Offset(0f, radius * 0.65f), 2f, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.4f), center - Offset(radius * 0.62f, -1.5f), center + Offset(radius * 0.62f, 1.5f), 0.7f)
    }
}

internal fun DrawScope.cassetteMechanism(leftRadius: Float, rightRadius: Float, angle: TapeRotation, tint: Color) {
    val edge = lerp(Color(0xFFDBD1D4), tint, 0.28f)
    val left = LEFT_HUB
    val right = RIGHT_HUB
    val window = Path().apply {
        moveTo(177f, 110f)
        cubicTo(141f, 110f, 113f, 138f, 113f, 174f)
        cubicTo(113f, 209f, 141f, 238f, 177f, 238f)
        cubicTo(198f, 238f, 214f, 230f, 230f, 222f)
        lineTo(370f, 222f)
        cubicTo(386f, 230f, 402f, 238f, 423f, 238f)
        cubicTo(459f, 238f, 487f, 209f, 487f, 174f)
        cubicTo(487f, 138f, 459f, 110f, 423f, 110f)
        cubicTo(398f, 110f, 382f, 124f, 369f, 137f)
        lineTo(231f, 137f)
        cubicTo(218f, 124f, 202f, 110f, 177f, 110f)
        close()
    }
    drawPath(window, Color.Black.copy(alpha = 0.60f), style = Stroke(9f))
    drawPath(window, Brush.verticalGradient(
        listOf(Color(0xFF221B1D), Color(0xFF100E13), Color(0xFF342924)), 110f, 238f,
    ))
    drawPath(window, edge.copy(alpha = 0.84f), style = Stroke(2.6f))
    drawPath(window, Color.White.copy(alpha = 0.19f), style = Stroke(0.8f))
    // A common tangent connects the winding packs. Changing either radius moves the contact point.
    val normalX = (leftRadius - rightRadius) / (right.x - left.x)
    val normal = Offset(normalX, sqrt((1f - normalX * normalX).coerceAtLeast(0f)))
    val a = left + normal * leftRadius
    val b = right + normal * rightRadius
    drawLine(Color(0xFF301C13), a, b, 7f, StrokeCap.Round)
    drawLine(Color(0xFF79503A), a - Offset(0f, 2f), b - Offset(0f, 2f), 1.3f, StrokeCap.Round)
    // Lighter stretches run along with the tape: two rounds of the pattern to a turn of a half-full pack.
    val run = -(angle.takeUp / 360 * 252).toFloat()
    for (inset in softSteps(8f)) drawLine(Color(0xFFC08A62).copy(alpha = 0.13f), a, b, 5f, pathEffect = PathEffect.dashPathEffect(shorter(CASSETTE_RUN, inset), run - inset))
    cassetteReel(left, leftRadius, angle.supply.toFloat(), edge)
    cassetteReel(right, rightRadius, angle.takeUp.toFloat(), edge)
    drawPath(window, Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Black.copy(alpha = 0.09f)), 110f, 238f,
    ))
    drawLine(Color.White.copy(alpha = 0.40f), Offset(235f, 137f), Offset(365f, 137f), 1f)
}

private val CASSETTE_RUN = floatArrayOf(36f, 22f, 20f, 16f, 20f, 12f)

private fun DrawScope.cassetteReel(center: Offset, radius: Float, angle: Float, edge: Color) {
    drawCircle(Color(0xFF342A2D), 57f, center)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF3E281B), Color(0xFF79523C), Color(0xFF301D14)),
        center, radius.coerceAtLeast(1f)), radius, center)
    var groove = 25f
    while (groove < radius) {
        drawCircle(Color(0xFFBB8C62).copy(alpha = 0.21f), groove, center, style = Stroke(0.65f))
        groove += 1.7f
    }
    with(TurningMarks.tape) { draw(center, 29f, radius, -angle) }
    drawCircle(edge.copy(alpha = 0.26f), 56f, center, style = Stroke(2f))
    rotate(-angle, center) {
        // The translucent drive flange and its fine ribs catch the light over the brown pack.
        for (index in 0 until 3) {
            val radians = index * 2 * PI / 3 + PI / 6
            val v = Offset(cos(radians).toFloat(), sin(radians).toFloat())
            drawLine(edge.copy(alpha = 0.12f), center + v * 31f, center + v * 53f, 7f, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.19f), center + v * 35f, center + v * 52f, 1.2f)
        }
    }
    drawCircle(Brush.linearGradient(listOf(Color(0xFFF3ECE7), Color(0xFF4D484C),
        Color(0xFFB4ADAF), Color(0xFF3B3639)), center - Offset(29f, 29f), center + Offset(29f, 29f)), 29f, center)
    drawCircle(Color(0xFF534C50), 25.5f, center)
    drawCircle(Color(0xFF19161B), 22f, center)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFB2ADB1), Color(0xFF454145), Color(0xFF151318)),
        center - Offset(2f, 3f), 10f), 8f, center)
    rotate(-angle, center) {
        // Six drive teeth visibly turn independently with their respective hub.
        for (index in 0 until 6) {
            val radians = index * PI / 3
            val v = Offset(cos(radians).toFloat(), sin(radians).toFloat())
            drawLine(Color(0xFFE1D8D3), center + v * 16f, center + v * 23.5f, 5.4f, StrokeCap.Square)
            drawLine(Color(0xFF797074), center + v * 28f, center + v * 35f, 1.1f, StrokeCap.Round)
        }
    }
    drawCircle(Color.White.copy(alpha = 0.45f), 29f, center, style = Stroke(1f))
    drawCircle(Color.Black.copy(alpha = 0.55f), 23f, center, style = Stroke(1.3f))
}
