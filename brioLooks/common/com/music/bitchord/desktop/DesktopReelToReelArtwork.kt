package com.music.bitchord.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.nanoTime
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalMotionPace
import com.music.bitchord.ui.components.LocalReduceMotion
import com.music.bitchord.ui.components.pacedFrame
import com.music.bitchord.ui.player.PlayerArtworkClock
import com.music.bitchord.ui.player.PlayerArtworkFrame
import com.music.bitchord.ui.rememberIsForeground
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

// A large open reel with a 7.5 ips transport, independent of the compact cassette dimensions.
private val openReelTape = DesktopTapeSimulation(hubRadius = 52.0, fullRadius = 126.0, tapeSpeed = 190.5)
private val stillReels = TapeRotation(0.0, 0.0)

private data class ReelSnapshot(val frame: PlayerArtworkFrame, val fraction: Float, val rotation: TapeRotation) {
    fun frozenFrame(shown: () -> Float = { fraction }) = frame.copy(shown = shown, onScrub = null, playing = false)
}

private class ReelHistory(frame: PlayerArtworkFrame) {
    var latest = ReelSnapshot(frame, frame.shown(), stillReels)
}

/** The clear transport has a stationary mounting plate and separate, exchangeable reels. */
@Composable
internal fun DesktopReelToReelArtwork(
    frame: PlayerArtworkFrame,
    modifier: Modifier = Modifier,
    position: PlaybackPosition? = null,
    skinOverride: ReelSkin? = null,
    // Hardware Mode's deck: its own housing replaces the Master Deck's, the exchange runs on the 2 s
    // timeline with visible hub locks, and the deck reads [exchangeClock] to know a change is under way.
    hardware: Boolean = false,
    // Hardware Mode's change length, from its Quick or Authentic preset.
    hardwareMs: Int = 2_000,
    exchangeClock: Animatable<Float, AnimationVector1D>? = null,
    /** The rendered machine these reels turn on, in Hardware Mode. */
    stage: SignatureStage? = null,
) {
    val savedSkin by DesktopAnalogSkins.reel.collectAsState()
    val chosen = skinOverride ?: LocalHardwareLook.current?.reel ?: savedSkin
    // Pictures that could not be read leave the drawn reels in their place.
    val unread = SignatureReels.failed.collectAsState().value || SignatureMachines.failed.collectAsState().value
    val skin = if (chosen == ReelSkin.SIGNATURE && unread) ReelSkin.REFERENCE else chosen
    val rendered = skin == ReelSkin.SIGNATURE
    val plain by DesktopAppearanceSettings.performanceMode.collectAsState()
    val reduced = frame.reducedMotion || LocalReduceMotion.current
    val visible = rememberIsForeground()
    val live by rememberUpdatedState(frame)
    val history = remember { ReelHistory(frame) }
    val ownClock = remember { Animatable(1f) }
    val exchange = exchangeClock ?: ownClock
    var outgoing by remember { mutableStateOf<ReelSnapshot?>(null) }
    var outgoingPose by remember { mutableStateOf<ReelMountPose?>(null) }
    var outgoingThread by remember { mutableStateOf(1f) }
    var reverse by remember { mutableStateOf(false) }
    var presentedKey by remember { mutableStateOf(frame.trackKey) }
    val seated by remember(reduced) { derivedStateOf { DesktopReelExchange.canSeek(exchange.value, reduced) } }
    val motion = remember(frame.trackKey) { TapeReelMotion(openReelTape, frame.shown()) }
    val clock = remember(frame.trackKey, position) { position?.let(::PlayerArtworkClock) }
    var rotation by remember(frame.trackKey) { mutableStateOf(stillReels) }
    var scrubbing by remember(frame.trackKey) { mutableStateOf(false) }
    val rewind = remember(frame.trackKey) { Animatable(1f) }
    var rewindStart by remember(frame.trackKey) { mutableStateOf<ReelSnapshot?>(null) }
    fun visualFraction(): Float {
        val start = rewindStart ?: return live.shown()
        return start.fraction + (live.shown() - start.fraction) * rewind.value
    }
    fun rewindRotation(): TapeRotation {
        val start = rewindStart ?: return rotation
        val delta = DesktopReelExchange.winding(rewind.value * DesktopReelExchange.TRANSFER_END,
            start.fraction, true, start.frame.durationMs, openReelTape)
        return TapeRotation(start.rotation.supply + delta.supply, start.rotation.takeUp + delta.takeUp)
    }
    LaunchedEffect(frame.trackKey, reduced, visible) {
        if (reduced || !visible) {
            rewindStart = null
            rewind.snapTo(1f)
        }
        reelRestarts.collectLatest { event ->
            if (event.trackKey != live.trackKey || reduced || !visible || live.durationMs <= 0 || exchange.value < 1f) return@collectLatest
            val start = ReelSnapshot(live,
                if (rewindStart != null) visualFraction() else (event.positionMs.toFloat() / live.durationMs).coerceIn(0f, 1f),
                rewindRotation())
            rewind.snapTo(0f)
            rewindStart = start
            rewind.animateTo(1f, tween(400))
            val finalRotation = rewindRotation()
            motion.adoptRotation(finalRotation, live.shown(), live.durationMs)
            rotation = finalRotation
            clock?.reset(live.shown(), live.durationMs, nanoTime())
            rewindStart = null
        }
    }

    SideEffect {
        if (history.latest.frame.trackKey == frame.trackKey) {
            history.latest = ReelSnapshot(frame, frame.shown(), rotation)
        }
    }
    LaunchedEffect(frame.trackKey, reduced, visible) {
        val previous = history.latest
        if (previous.frame.trackKey != frame.trackKey) {
            if (visible && !frame.preview) {
                val progress = exchange.value
                val start = when {
                    reduced || progress >= 1f -> {
                        reverse = frame.trackKey == previous.frame.previousKey
                        outgoing = previous
                        outgoingPose = null
                        outgoingThread = 1f
                        0f
                    }
                    progress < DesktopReelExchange.MOUNT_START -> progress
                    else -> {
                        outgoing = previous
                        outgoingPose = DesktopReelExchange.incoming(progress, reverse)
                        reverse = frame.trackKey == previous.frame.previousKey
                        outgoingThread = DesktopReelExchange.incomingThread(progress)
                        DesktopReelExchange.DISENGAGE_END
                    }
                }
                exchange.snapTo(start)
                history.latest = ReelSnapshot(frame, frame.shown(), stillReels)
                presentedKey = frame.trackKey
                val fullMs = if (hardware) hardwareMs else DesktopReelExchange.DURATION_MS
                exchange.animateTo(1f, tween(
                    ((if (reduced) 140 else fullMs) * (1 - start)).toInt().coerceAtLeast(1),
                    // The 2 s timeline applies to a whole exchange; one picked up midway runs straight on.
                    easing = if (hardware && !reduced && start == 0f) DesktopReelExchange.hardwareEasing else LinearEasing,
                ))
            } else {
                history.latest = ReelSnapshot(frame, frame.shown(), stillReels)
                presentedKey = frame.trackKey
            }
        }
        outgoing = null
        outgoingPose = null
        outgoingThread = 1f
        exchange.snapTo(1f)
    }
    val pace = LocalMotionPace.current.machineNanos
    LaunchedEffect(frame.trackKey, frame.playing, frame.durationMs, reduced, visible, pace) {
        if (reduced || !visible || frame.preview || frame.durationMs <= 0L) {
            motion.settle(frame.shown(), frame.durationMs)
            clock?.reset(frame.shown(), frame.durationMs, nanoTime())
            return@LaunchedEffect
        }
        var lastFrame = 0L
        suspend fun step() = pacedFrame(pace) { now ->
            val seconds = if (lastFrame == 0L) 1.0 / 60 else (now - lastFrame) / 1e9
            lastFrame = now
            val fraction = live.shown()
            val reading = clock?.sample(fraction, live.durationMs, live.playing, nanoTime())
            val smooth = reading?.fraction ?: fraction
            if (reading?.rebase == true || exchange.value < DesktopReelExchange.THREAD_START || rewindStart != null) {
                motion.rebase(smooth, live.durationMs)
            }
            rotation = motion.sample(smooth, live.durationMs, seconds)
            if (history.latest.frame.trackKey == live.trackKey) {
                history.latest = ReelSnapshot(live, fraction, rotation)
            }
        }
        if (frame.playing) {
            while (true) step()
        } else {
            snapshotFlow { live.shown() }.collectLatest {
                lastFrame = 0
                repeat(16) { step() }
            }
        }
    }

    // The Hardware Mode deck is a metal machine: the Clear skin's plastic reels become Reference's aluminium ones.
    val look = if (hardware) skin.inMachine else skin
    CompositionLocalProvider(LocalReelLook provides ReelLook(look, plain)) {
    val finish = rememberMachineSettings(HardwareDevice.REEL_TO_REEL).finish
    ReelMasterDeckFrame(!hardware && skin == ReelSkin.MASTER_DECK, plain, frame.playing && !frame.preview, modifier) { frameModifier ->
    // In Hardware Mode the reels lift off the open panel, so nothing clips them there.
    BoxWithConstraints(if (hardware) frameModifier else frameModifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val g = DesktopReelGeometry
        val alone = rendered && !hardware
        val machine = SignatureReelDeck
        // The rendered transport reaches past the drawing's 720 by 440, so that is made a little smaller.
        val width = if (alone) minOf(maxWidth * 0.98f / machine.alone.width, maxHeight * 0.98f / machine.alone.height) * machine.transport.width
            else minOf(maxWidth * 0.98f, maxHeight * 0.90f * (g.WIDTH / g.HEIGHT))
        val height = width * (g.HEIGHT / g.WIDTH)
        val level = signatureLevel(with(LocalDensity.current) { width.toPx() }, machine.transport.width * machine.scale)
        val body = if (alone) SignatureStage(machine, SignatureMachines.rememberSet(machine to finish, level)) else stage
        val reels = if (rendered) (if (frame.preview && frame.reducedMotion) SignatureStandingReels else SignatureReels).rememberSet(Unit, level) else null
        Box(Modifier.size(width, height)) {
            when {
                body == null -> Canvas(Modifier.fillMaxSize()) { drawOpenReelTransport(plate = !hardware) }
                alone -> SignatureTransport(body, Modifier.fillMaxSize())
            }
            val isCurrent = presentedKey == frame.trackKey
            val shownFrame = if (isCurrent) frame else history.latest.frozenFrame()

            // The magnetic tape is painted over the fixed plate, but beneath the removable reels.
            // Both moving drawings have a layer of their own, or the still machine is drawn again with every frame.
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                val t = exchange.value
                val old = outgoing
                if (old != null && (if (reduced) t < 0.5f else t < DesktopReelExchange.EMPTY_START)) {
                    val pose = if (reduced) ReelMountPose() else DesktopReelExchange.outgoing(t, reverse, outgoingPose)
                    val thread = if (reduced) 1f else DesktopReelExchange.outgoingThread(t) * outgoingThread
                    val fraction = if (reduced || outgoingPose != null) old.fraction else DesktopReelExchange.transfer(t, old.fraction, reverse)
                    val radii = openReelTape.radii(fraction, old.frame.durationMs)
                    drawOpenReelTape(radii, pose, thread, openReelTape, takeUp = old.rotation.takeUp + if (reduced || outgoingPose != null) 0.0 else DesktopReelExchange.winding(t, old.fraction, reverse, old.frame.durationMs, openReelTape).takeUp)
                } else if (if (reduced) t >= 0.5f else t >= DesktopReelExchange.THREAD_START) {
                    val pose = if (reduced) ReelMountPose() else DesktopReelExchange.incoming(t, reverse)
                    val radii = openReelTape.radii(if (isCurrent) visualFraction() else shownFrame.shown(), shownFrame.durationMs)
                    drawOpenReelTape(radii, pose, if (reduced) 1f else DesktopReelExchange.incomingThread(t), openReelTape, fromSupply = true, takeUp = (if (isCurrent) rewindRotation() else history.latest.rotation).takeUp)
                }
            }
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                val takeUp = (if (isCurrent) rewindRotation() else history.latest.rotation).takeUp
                if (body != null) signatureRollers(body, takeUp) else (size.width / g.WIDTH).let { unit ->
                    for (guide in g.guides) rollerMarks(Offset(guide.center.x, guide.center.y) * unit, guide.radius * unit * 0.6f, guide.radius, takeUp)
                }
            }
            outgoing?.let { old ->
                key("outgoing", old.frame.trackKey) {
                    OpenReelAssembly(old.frozenFrame {
                        if (reduced || outgoingPose != null) old.fraction else DesktopReelExchange.transfer(exchange.value, old.fraction, reverse)
                    }, width, {
                        val t = exchange.value
                        if (reduced) ReelMountPose(opacity = 1 - t) else DesktopReelExchange.outgoing(t, reverse, outgoingPose)
                    }, {
                        if (reduced || outgoingPose != null) old.rotation else {
                            val delta = DesktopReelExchange.winding(exchange.value, old.fraction, reverse, old.frame.durationMs, openReelTape)
                            TapeRotation(old.rotation.supply + delta.supply, old.rotation.takeUp + delta.takeUp)
                        }
                    }, false, reels, {})
                }
            }
            key(shownFrame.trackKey) {
                OpenReelAssembly(if (isCurrent) shownFrame.copy(shown = { visualFraction() }) else shownFrame, width, {
                    val t = exchange.value
                    if (reduced) ReelMountPose(opacity = t) else DesktopReelExchange.incoming(t, reverse)
                }, { if (isCurrent) rewindRotation() else history.latest.rotation },
                    seated && isCurrent && rewindStart == null && frame.onScrub != null, reels, { scrubbing = it })
            }
            if (reels != null) {
                Canvas(Modifier.fillMaxSize()) {
                    val turned = if (isCurrent) rewindRotation() else history.latest.rotation
                    signatureLocks(reels.value, turned.supply, turned.takeUp, if (reduced) 0f else DesktopReelExchange.lockTurn(exchange.value))
                }
            } else if (hardware) {
                // The hub locks stay on the spindles: turned free, the reels lift past them.
                Canvas(Modifier.fillMaxSize()) {
                    val turn = if (reduced) 0f else DesktopReelExchange.lockTurn(exchange.value)
                    scale(size.width / g.WIDTH, size.height / g.HEIGHT, Offset.Zero) {
                        for (hub in listOf(g.leftHub, g.rightHub)) drawHubLock(Offset(hub.x, hub.y), turn)
                    }
                }
            }
            if (scrubbing) {
                val seconds = (shownFrame.shown().coerceIn(0f, 1f) * shownFrame.durationMs / 1000).toLong()
                Text(
                    "${seconds / 60}:${two(seconds % 60)}",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.BottomCenter).offset(y = -height * 0.19f)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
    }
    }
}

@Composable
private fun OpenReelAssembly(
    frame: PlayerArtworkFrame,
    width: Dp,
    pose: () -> ReelMountPose,
    rotation: () -> TapeRotation,
    canSeek: Boolean,
    /** The rendered reels, where those are chosen. */
    rendered: State<SignatureParts?>?,
    onScrubbing: (Boolean) -> Unit,
) {
    val g = DesktopReelGeometry
    val cover = if (rendered != null) rememberSignatureCover(frame.artwork) else null
    val plain = LocalReelLook.current.plain
    val blurs = remember { listOf(ReelBlur(), ReelBlur()) }
    val diameter = width * (2 * g.OUTER_RADIUS / g.WIDTH)
    val tint = frame.accent.takeUnless { it == Color.Unspecified } ?: Color(0xFF9B949F)
    for ((index, center) in listOf(g.leftHub, g.rightHub).withIndex()) {
        Box(
            Modifier.offset(width * ((center.x - g.OUTER_RADIUS) / g.WIDTH),
                width * ((center.y - g.OUTER_RADIUS) / g.WIDTH))
                .size(diameter)
                .graphicsLayer {
                    val p = pose()
                    alpha = p.opacity
                    translationY = p.lift * size.height
                    rotationX = p.tilt
                    scaleX = p.scale
                    scaleY = p.scale
                    shape = CircleShape
                    shadowElevation = (4 + abs(p.lift) * 13) * density
                    cameraDistance = size.width * 1.6f
                }
                .then(Modifier.reelScrub(frame, canSeek, onScrubbing)),
        ) {
            if (rendered != null) Canvas(Modifier.fillMaxSize()) {
                val phase = rotation()
                val degrees = if (index == 0) phase.supply else phase.takeUp
                val radii = openReelTape.radii(frame.shown(), frame.durationMs)
                signatureReel(rendered.value, index == 0, degrees, openReelTape.normalizedRadius(if (index == 0) radii.supply else radii.takeUp),
                    if (plain) 0f else blurs[index].sample(degrees, nanoTime()), cover?.value, plain)
            } else Box(Modifier.fillMaxSize().graphicsLayer {
                val phase = rotation()
                rotationZ = if (index == 0) -phase.supply.toFloat() else -phase.takeUp.toFloat()
            }) {
                ClearOpenReel(frame, tint, diameter, supply = index == 0)
            }
        }
    }
}

@Composable
private fun ClearOpenReel(frame: PlayerArtworkFrame, tint: Color, diameter: Dp, supply: Boolean) {
    val look = LocalReelLook.current
    if (look.skin != ReelSkin.CLEAR) {
        MetalOpenReel(look, frame, diameter, supply)
        return
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { drawClearReelBack(tint) }
        Canvas(Modifier.fillMaxSize()) {
            val radii = openReelTape.radii(frame.shown(), frame.durationMs)
            val radius = openReelTape.normalizedRadius(if (supply) radii.supply else radii.takeUp)
            drawOpenTapePack(radius * DesktopReelGeometry.FULL_PACK_RADIUS)
        }
        Canvas(Modifier.fillMaxSize()) { drawClearReelFront(tint) }
        Box(
            Modifier.align(Alignment.Center).size(diameter * 0.40f).clip(CircleShape)
                .background(Brush.linearGradient(listOf(lerp(Color(0xFF252126), tint, 0.35f), Color(0xFF222025)))),
            contentAlignment = Alignment.Center,
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = diameter * 0.04f, vertical = diameter * 0.04f),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                Text(frame.artist, color = Color(0xFFE8E3E1), fontSize = (diameter.value * 0.046f).sp,
                    fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center)
                Text(frame.title, color = Color(0xFFDBD4D8), fontSize = (diameter.value * 0.038f).sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            if (frame.artwork != null) {
                AsyncImage(frame.artwork, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Canvas(Modifier.fillMaxSize()) { drawOpenReelHub(tint) }
    }
}

@Composable
private fun Modifier.reelScrub(
    frame: PlayerArtworkFrame,
    enabled: Boolean,
    onScrubbing: (Boolean) -> Unit,
): Modifier {
    if (!enabled || frame.durationMs <= 0L) return this
    val latest by rememberUpdatedState(frame)
    val report by rememberUpdatedState(onScrubbing)
    return pointerInput(frame.trackKey) {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            val center = ReelPoint(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) / 2f
            val start = ReelPoint(down.position.x, down.position.y)
            val initialDistance = (start - center).length()
            if (initialDistance < radius * 0.24f || initialDistance > radius) return@awaitEachGesture
            // Reserve the reel for angular scrubbing; a click never commits a seek.
            down.consume()
            val transaction = latest
            var lastAngle: Float? = reelAngle(center, start)
            var accumulated = 0f
            val startFraction = transaction.shown().takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            var dragging = false
            var committed = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    val point = ReelPoint(change.position.x, change.position.y)
                    change.consume()
                    if ((point - center).length() > radius * 0.16f) {
                        val angle = reelAngle(center, point)
                        lastAngle?.let { accumulated += shortestReelAngle(it, angle) }
                        lastAngle = angle
                    } else lastAngle = null
                    if (!dragging && (point - start).length() > viewConfiguration.touchSlop && abs(accumulated) >= 8f) {
                        dragging = true
                        report(true)
                    }
                    if (dragging) {
                        transaction.onScrub?.invoke((startFraction + reelSeekDelta(accumulated, transaction.durationMs)).coerceIn(0f, 1f))
                    }
                    if (!change.pressed) {
                        if (dragging) {
                            transaction.onFinish()
                            committed = true
                        }
                        break
                    }
                }
            } finally {
                if (dragging) {
                    report(false)
                    if (!committed) transaction.onCancel()
                }
            }
        }
    }
}

/** The reel skin and Performance mode, handed down to every mounted reel. */
internal data class ReelLook(val skin: ReelSkin, val plain: Boolean)

internal val LocalReelLook = staticCompositionLocalOf { ReelLook(ReelSkin.CLEAR, false) }

/** Reference, Heritage and Master Deck: spun metal reels over the same wound tape. */
@Composable
private fun MetalOpenReel(look: ReelLook, frame: PlayerArtworkFrame, diameter: Dp, supply: Boolean) {
    val metal = when (look.skin) {
        ReelSkin.HERITAGE -> heritageMetal
        ReelSkin.MASTER_DECK -> masterMetal
        else -> referenceMetal
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { drawMetalReelBack(metal) }
        Canvas(Modifier.fillMaxSize()) {
            val radii = openReelTape.radii(frame.shown(), frame.durationMs)
            val radius = openReelTape.normalizedRadius(if (supply) radii.supply else radii.takeUp)
            drawOpenTapePack(radius * DesktopReelGeometry.FULL_PACK_RADIUS)
        }
        Canvas(Modifier.fillMaxSize()) { drawMetalReelFront(metal, look.plain) }
        val heritage = look.skin == ReelSkin.HERITAGE
        Box(
            Modifier.align(Alignment.Center).size(diameter * 0.30f).clip(CircleShape)
                .background(if (heritage) Color(0xFFEFE4CC) else Color(0xFF151517)),
            contentAlignment = Alignment.Center,
        ) {
            if (heritage) {
                // A cream label printed with the cover, ringed in burgundy.
                if (frame.artwork != null) {
                    AsyncImage(frame.artwork, null, Modifier.fillMaxSize(0.78f).clip(CircleShape), contentScale = ContentScale.Crop)
                } else {
                    Text(frame.artist, color = Color(0xFF6E1F2D), fontSize = (diameter.value * 0.035f).sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Color(0xFF6E1F2D), size.minDimension * 0.41f, style = androidx.compose.ui.graphics.drawscope.Stroke(size.minDimension * 0.025f))
                }
            } else if (frame.artwork != null) {
                // The cover fills the centre label, inside a thin dark rim.
                AsyncImage(frame.artwork, null, Modifier.fillMaxSize(0.9f).clip(CircleShape), contentScale = ContentScale.Crop)
            } else {
                Text("BRIO", color = Color(0xFFD9D9DC), fontWeight = FontWeight.Bold,
                    fontSize = (diameter.value * 0.042f).sp, letterSpacing = (diameter.value * 0.004f).sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = diameter * 0.045f))
            }
        }
        Canvas(Modifier.fillMaxSize()) { drawMetalReelHub(metal) }
    }
}

/** A three-eared reel lock; a 60° turn lines its ears up with the reel's slots so the reel lifts off. */
private fun DrawScope.drawHubLock(center: Offset, turn: Float) {
    rotate(turn * 60f, center) {
        for (i in 0 until 3) {
            rotate(i * 120f, center) {
                drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(center.x - 5f, center.y - 25f), Size(10f, 17f), CornerRadius(4f))
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color(0xFFE2E0DC), Color(0xFF77757A)), center.y - 26f, center.y - 9f),
                    Offset(center.x - 4.2f, center.y - 26f), Size(8.4f, 16f), CornerRadius(3.6f),
                )
            }
        }
    }
    drawCircle(Color.Black.copy(alpha = 0.5f), 12.5f, center + Offset(0f, 1.5f))
    drawCircle(
        Brush.sweepGradient(listOf(Color(0xFFE4E2DE), Color(0xFF5E5C62), Color(0xFFD2D0CC), Color(0xFF66646A), Color(0xFFE4E2DE)), center),
        11f, center,
    )
    drawCircle(Color(0xFF2B2A2F), 4f, center)
}
