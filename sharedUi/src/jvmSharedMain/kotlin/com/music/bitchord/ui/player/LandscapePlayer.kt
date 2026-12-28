package com.music.bitchord.ui.player

import kotlin.math.roundToInt
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import dev.chrisbanes.haze.HazeState
import com.music.bitchord.sharedui.resources.*

import androidx.compose.animation.Crossfade
import com.music.bitchord.ui.components.LocalReduceMotion
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.ExplicitBadge
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.theme.stableStatusBarInsets
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasSource
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song

/**
 * The widest the two columns are allowed to get between them, centred in
 * whatever is left over.
 *
 * Without a cap the lyric column simply takes every pixel past the artwork,
 * and on a wide window that is a column of text with a hand's width of empty
 * backdrop trailing off the right of every line. Lyrics are read down, not
 * across: past a certain measure the extra width is further for the eye to
 * travel back rather than more room for the words.
 */
private val LANDSCAPE_PLAYER_MAX_WIDTH = 1100.dp

/**
 * Below this height the landscape player tightens its right column — smaller
 * transport, shorter gaps — so a phone on its side fits the credits, the
 * scrubber, the transport and the volume bar between its status and
 * navigation bars without any of them falling off the bottom.
 */
private val LANDSCAPE_COMPACT_HEIGHT = 440.dp

internal fun landscapeFooterBottomPadding(safeHeight: Dp): Dp =
    if (safeHeight < LANDSCAPE_COMPACT_HEIGHT) 8.dp else 20.dp

/**
 * Side margin of the landscape player's sleeve column and credits on a
 * phone-height window, in place of [PLAYER_GUTTER].
 */
private val LANDSCAPE_GUTTER_COMPACT = 20.dp

/**
 * How the right column hands over between the player, the lyrics and the
 * queue. The left column never moves, so a crossfade is the whole transition —
 * the same page being turned, not a panel being opened.
 */
private const val LANDSCAPE_PANE_FADE_IN_MS = 150
private const val LANDSCAPE_PANE_FADE_IN_DELAY_MS = 40
private const val LANDSCAPE_PANE_FADE_OUT_MS = 90

/** Which of its three things the player's content column is showing. */
internal enum class PlayerPane { Main, Lyrics, Queue }

/** The landscape sleeve's corner radius, at rest. */
internal val LANDSCAPE_ART_CORNER = 10.dp

/** The landscape sleeve's shape at rest, for a caller with no docking to do. */
private val LandscapeArtShape = RoundedCornerShape(LANDSCAPE_ART_CORNER)

/** The window's share the Modern player's cover region takes; the controls get the rest. */
private const val LANDSCAPE_HERO_REGION = 0.48f

/** The hero cover runs a little past its region, so its fade melts under the controls' margin. */
private const val LANDSCAPE_HERO_ART_SHARE = 0.56f

/** The margin each side of the Modern player's control column, as a share of the window. */
private const val LANDSCAPE_HERO_MARGIN = 0.055f

/**
 * The hero cover for a look that asks for one ([PlayerLookOverride.landscapeHeroArt]): the same
 * cover as the sleeve, cropped to fill. Null otherwise. A music video keeps its frame, and on a touch screen the look around it.
 */
@Composable
internal fun rememberLandscapeHeroArt(art: PlayerArtwork, video: Boolean): (@Composable (Modifier) -> Unit)? {
    val look = LocalPlayerLookOverride.current
    if (look?.landscapeHeroArt != true) return null
    // The video stands where the cover would, over the player's own backdrop.
    if (video) return if (look.uprightHeroArt) ({}) else null
    val current by rememberUpdatedState(art)
    return remember { { modifier -> LandscapeHeroCover(current, modifier) } }
}

/**
 * The hero cover, changing songs with the new cover easing in from slightly larger over the old
 * one as it fades: the photo settles into place rather than cutting.
 */
@Composable
private fun LandscapeHeroCover(art: PlayerArtwork, modifier: Modifier) {
    val still = LocalReduceMotion.current
    AnimatedContent(
        targetState = art,
        contentKey = { it.url },
        transitionSpec = {
            (if (still) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                (fadeIn(tween(420)) + scaleIn(tween(650, easing = FastOutSlowInEasing), initialScale = 1.08f)) togetherWith
                    (fadeOut(tween(420)) + scaleOut(tween(650), targetScale = 0.97f))
            }).using(SizeTransform(clip = true))
        },
        modifier = modifier,
        label = "landscapeHeroCover",
    ) { shown ->
        AsyncImage(shown.request, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Room above the landscape columns for the sheet's drag handle. */
private val LANDSCAPE_HANDLE_STRIP = 24.dp

/**
 * The player in a landscape window — a tablet, or a phone on its side. See
 * [landscapePlayerAvailable].
 *
 * Two columns of equal width. The left one is the same in every state: the
 * sleeve, and under it the lyrics / output / queue row with the output name —
 * the controls for *which* of the three the right column shows. The right one
 * is that one thing: the credits and transport, the lyric sheet or the queue.
 * Nothing else is drawn twice and nothing moves between columns, so opening
 * the lyrics or the queue is only ever the right column's page being turned.
 *
 * Purely the arrangement. Every slot is built by [NowPlayingScreen], which is
 * where the state behind all of them lives — the same state the portrait
 * player reads, so rotating mid-song carries the open panel, the scrub and the
 * translation mode straight across.
 *
 * Held to [LANDSCAPE_PLAYER_MAX_WIDTH] and centred, inside the safe-drawing
 * insets: a phone on its side has its status bar, navigation bar and camera
 * cutout down the short edges, and the player's content keeps clear of all
 * three while its backdrop still runs underneath them.
 */
@Composable
internal fun LandscapePlayerLayout(
    pane: PlayerPane,
    background: @Composable (Modifier) -> Unit,
    /** The sleeve; handed a modifier that already fixes its square size. */
    artwork: @Composable (Modifier) -> Unit,
    /** The row under the sleeve, emitted into its column. */
    actions: @Composable () -> Unit,
    /** Credits and transport. [compact] is a phone-height window. */
    mainPane: @Composable (compact: Boolean) -> Unit,
    lyricsPane: @Composable () -> Unit,
    queuePane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    artworkAspect: Float = 1f,
    /** The cover drawn edge to edge down the left side in place of the sleeve; see [rememberLandscapeHeroArt]. */
    heroArt: (@Composable (Modifier) -> Unit)? = null,
    /** 1 with the player open, falling towards 0 as it docks into the mini player. */
    heroOpen: () -> Float = { 1f },
    /** The sleeve is a music video, which a hero cover does not stand in for. */
    video: Boolean = false,
) {
    Box(modifier = modifier.fillMaxSize()) {
        background(Modifier.fillMaxSize())
        if (heroArt != null) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Full height down the left, cropped to fit, fading out to the right.
                Box(Modifier.width(maxWidth * LANDSCAPE_HERO_ART_SHARE).fillMaxHeight()) {
                    heroArt(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = heroOpen() }
                            // Its own layer for the fade, made here rather than by the graphics
                            // layer: under the player's blur source an offscreen graphics layer is
                            // not kept apart, and the fade then cut away the backdrop too.
                            .drawWithContent {
                                val bounds = Rect(Offset.Zero, size)
                                drawContext.canvas.saveLayer(bounds, Paint())
                                drawContent()
                                drawRect(
                                    Brush.horizontalGradient(0.6f to Color.Black, 1f to Color.Transparent),
                                    blendMode = BlendMode.DstIn,
                                )
                                drawContext.canvas.restore()
                            },
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                // The status bar counted whether or not it is showing, so the
                // layout holds still when the player hides it.
                .windowInsetsPadding(WindowInsets.safeDrawing.union(stableStatusBarInsets())),
            contentAlignment = Alignment.TopCenter,
        ) {
            val compact = maxHeight < LANDSCAPE_COMPACT_HEIGHT
            val gutter = if (compact) LANDSCAPE_GUTTER_COMPACT else PLAYER_GUTTER
            val heroMargin = maxWidth * LANDSCAPE_HERO_MARGIN

            Row(
                modifier = Modifier
                    // Modern spans the window: its regions are shares of it, not of a centred band.
                    .then(if (heroArt == null) Modifier.widthIn(max = LANDSCAPE_PLAYER_MAX_WIDTH) else Modifier)
                    .fillMaxSize()
                    .padding(
                        top = LANDSCAPE_HANDLE_STRIP,
                        bottom = landscapeFooterBottomPadding(maxHeight),
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .weight(if (heroArt != null) LANDSCAPE_HERO_REGION else 1f)
                        .fillMaxHeight()
                        .padding(horizontal = gutter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The sleeve is square (or widescreen in video mode) and takes
                    // whichever axis runs out first once the row below has had its height.
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val ratio = artworkAspect.coerceIn(0.5f, 2.5f)
                        val fitW = minOf(maxWidth, maxHeight * ratio)
                        val fitH = fitW / ratio
                        // With the hero cover, the sleeve only shows on its way into the mini player.
                        artwork(
                            Modifier.size(fitW, fitH).then(
                                if (heroArt != null && !video) Modifier.graphicsLayer { alpha = 1f - heroOpen() } else Modifier,
                            ),
                        )
                    }
                    // With the hero cover the row is drawn under the cover instead; see above.
                    if (heroArt == null) {
                        Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
                        actions()
                    }
                }

                if (heroArt != null) {
                    Box(Modifier.weight(1f - LANDSCAPE_HERO_REGION).fillMaxHeight()) {
                        LandscapeHeroColumn(pane, heroMargin, compact, actions, mainPane, lyricsPane, queuePane)
                    }
                    return@Row
                }
                AnimatedContent(
                    targetState = pane,
                    transitionSpec = {
                        fadeIn(
                            tween(
                                LANDSCAPE_PANE_FADE_IN_MS,
                                delayMillis = LANDSCAPE_PANE_FADE_IN_DELAY_MS,
                            ),
                        ) togetherWith fadeOut(tween(LANDSCAPE_PANE_FADE_OUT_MS))
                    },
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    label = "landscapePane",
                ) { shown ->
                    when (shown) {
                        PlayerPane.Main -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = gutter),
                            contentAlignment = Alignment.Center,
                        ) {
                            mainPane(compact)
                        }
                        // The lyric sheet and the queue both reach back across
                        // [PLAYER_GUTTER] on their own (see
                        // [bleedHorizontally]), so that is the padding they
                        // get: their scroll areas then run exactly to the
                        // column's edges.
                        PlayerPane.Lyrics -> Box(
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = PLAYER_GUTTER),
                        ) {
                            lyricsPane()
                        }
                        PlayerPane.Queue -> Box(
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = PLAYER_GUTTER),
                        ) {
                            queuePane()
                        }
                    }
                }
            }

            // The sheet closes from a downward drag anywhere nothing else
            // claims, as it does in portrait; this is only the promise.
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = 8.dp)
                    .width(38.dp)
                    .height(5.dp)
                    .shadow(2.dp, RoundedCornerShape(3.dp), clip = false)
                    .clip(RoundedCornerShape(3.dp))
                    .additiveChrome(LocalPlayerChrome.current)
                    .background(chromeWhite(0.70f)),
            )
        }
    }
}

/**
 * The Modern player's right region: one control column, [LANDSCAPE_HERO_MARGIN] in from each
 * side, with the lyrics / output / queue row under whatever page it shows.
 *
 * The credits-and-transport group sits centred in the column. The lyric sheet and the queue open between its two halves:
 * the credits go up, the controls down, and every one of them stays in reach.
 */
@Composable
private fun LandscapeHeroColumn(
    pane: PlayerPane,
    margin: Dp,
    compact: Boolean,
    actions: @Composable () -> Unit,
    mainPane: @Composable (compact: Boolean) -> Unit,
    lyricsPane: @Composable () -> Unit,
    queuePane: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = margin), contentAlignment = Alignment.TopCenter) {
        val group = minOf(maxWidth, HERO_GROUP_WIDTH)
        CompositionLocalProvider(LocalHeroPane provides HeroPane(pane, group, actions, lyricsPane, queuePane)) { mainPane(compact) }
    }
}

/** What [LandscapeMainPane] opens between its credits and its controls in the Modern player. */
private class HeroPane(
    val pane: PlayerPane,
    /** The width transport and actions share, so their outer icons stand over each other. */
    val group: Dp,
    val actions: @Composable () -> Unit,
    val lyrics: @Composable () -> Unit,
    val queue: @Composable () -> Unit,
)

private val LocalHeroPane = compositionLocalOf<HeroPane?> { null }

/** Where the skip icons stand from the middle in the Modern player: over the lyrics and queue icons. */
internal val heroTransportReach: Dp?
    @Composable get() = LocalHeroPane.current?.let { actionReach(it.group) }

/** Modern draws no sleeve, and so not the measured stream on it either. */
internal val streamSpelledOut: Boolean
    @Composable get() = LocalHeroPane.current == null

private val HERO_GROUP_WIDTH = 480.dp
private const val HERO_TURN_MS = 340

/** With less than this left between them, the credits, then the volume, give the lyrics their room. */
private val HERO_PANEL_MIN = 230.dp

/**
 * The Modern player's column: heading, lyric line, controls. One composition for every page, so opening the lyrics only
 * moves things; it is measured once and placed while it moves.
 */
@Composable
private fun HeroMainPane(
    hero: HeroPane,
    heading: @Composable () -> Unit,
    strip: (@Composable () -> Unit)?,
    controls: @Composable () -> Unit,
    volume: (@Composable () -> Unit)?,
) {
    val open = hero.pane != PlayerPane.Main
    val turn = animateFloatAsState(if (open) 1f else 0f, if (LocalReduceMotion.current) snap() else tween(HERO_TURN_MS, easing = FastOutSlowInEasing), label = "heroTurn")
    val gone by remember { derivedStateOf { turn.value == 0f } }
    // The page that is closing stays what it was while it fades.
    val last = remember { arrayOf(hero.pane) }
    if (open) last[0] = hero.pane
    Layout(
        content = {
            Box { heading() }
            Box { strip?.invoke() }
            Column { controls() }
            Box { volume?.invoke() }
            Box(contentAlignment = Alignment.Center) { Column(Modifier.width(hero.group), horizontalAlignment = Alignment.CenterHorizontally) { hero.actions() } }
            Box {
                if (open || !gone) Crossfade(last[0], animationSpec = tween(LANDSCAPE_PANE_FADE_IN_MS), label = "heroPanel") { page ->
                    if (page == PlayerPane.Queue) hero.queue() else hero.lyrics()
                }
            }
        },
        modifier = Modifier.widthIn(max = PLAYER_MAX_WIDTH).fillMaxSize(),
    ) { parts, bounds ->
        val width = bounds.maxWidth
        val height = bounds.maxHeight
        val row = Constraints(minWidth = width, maxWidth = width)
        val (head, line, keys, level, foot) = parts.take(5).map { it.measure(row) }
        val gap = 10.dp.roundToPx()
        val footGap = 20.dp.roundToPx()
        val levelGap = if (level.height > 0) 10.dp.roundToPx() else 0
        val base = head.height + gap + keys.height + footGap + foot.height
        // Closed: in the middle, and on a very low window without the lyric line, then without the volume.
        val levelShut = base + levelGap + level.height <= height
        val lineShut = levelShut && base + levelGap + level.height + line.height <= height
        val whole = base + (if (levelShut) levelGap + level.height else 0) + if (lineShut) line.height else 0
        val top = ((height - whole) / 2).coerceAtLeast(0)
        // Open: credits at the top, controls at the bottom, the page between them.
        val least = HERO_PANEL_MIN.roundToPx()
        val levelOpen = levelShut && height - base - levelGap - level.height - gap >= least
        val under = keys.height + footGap + foot.height + if (levelOpen) levelGap + level.height else 0
        val headOpen = height - head.height - under - 2 * gap >= least * 2 / 3
        val pageTop = if (headOpen) head.height + gap else 0
        val page = parts[5].measure(Constraints.fixed(width, (height - under - gap - pageTop).coerceAtLeast(0)))
        layout(width, height) {
            val t = turn.value
            fun between(a: Int, b: Int) = (a + (b - a) * t).roundToInt()
            if (headOpen || t < 1f) head.placeWithLayer(0, between(top, 0)) { alpha = if (headOpen) 1f else 1f - t }
            if (lineShut && t < 1f) line.placeWithLayer(0, top + head.height + gap) { alpha = (1f - 2f * t).coerceAtLeast(0f) }
            val keysAt = between(top + head.height + gap + if (lineShut) line.height else 0, height - under)
            keys.place(0, keysAt)
            if (levelShut && (levelOpen || t < 1f)) level.placeWithLayer(0, keysAt + keys.height + levelGap) { alpha = if (levelOpen) 1f else 1f - t }
            foot.place(0, between(top + whole - foot.height, height - foot.height))
            page.placeWithLayer(0, pageTop) { alpha = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f) }
        }
    }
}

/**
 * The landscape player's sleeve: the still cover, and over it the looping
 * clip when there is one.
 *
 * Draws from the screen's own [request][PlayerArtwork.request] rather than a
 * request of its own, so it shares the portrait sleeve's bitmap, its retries
 * and its [loaded][PlayerArtwork.loaded] — rotating never reloads the cover.
 *
 * The clip keeps playing whichever pane is up. The portrait player stops it
 * because its sleeve shrinks to a thumbnail behind a panel; this one never
 * shrinks.
 */
@Composable
internal fun LandscapeArtwork(
    art: PlayerArtwork,
    autoMixFrames: AutoMixCoverFrames?,
    artLoaded: Boolean,
    canvas: CanvasArtwork?,
    canvasPair: AutoMixCanvasTracks?,
    canvasRendered: Boolean,
    isPlaying: Boolean,
    onCanvasRenderedChange: (Boolean) -> Unit,
    hideCanvas: Boolean,
    /** A hidden clip's opacity: zero, or an outgoing Spotify Canvas fading out before an AutoMix reveal. */
    hiddenCanvasAlpha: () -> Float = { 0f },
    /** Hold the outgoing clip on its frame for the AutoMix reveal. */
    freezeCanvas: Boolean = false,
    transitionAlpha: () -> Float,
    transitionStill: () -> ImageBitmap?,
    transitionStillVisible: () -> Boolean,
    captureStill: Boolean,
    onStillCaptured: (ImageBitmap?, Long) -> Unit,
    onClipResumed: () -> Unit,
    modifier: Modifier = Modifier,
    /** Halts the clip for a transition — see [CanvasArtworkPlayer]'s own. */
    pausedForTransition: Boolean = false,
    /**
     * The sleeve's shape, asked for each frame: its corner rounds off into the
     * mini player's cover's as the player docks into it.
     */
    sleeveShape: () -> Shape = { LandscapeArtShape },
    /** How much of the sleeve's shadow is cast, 1 at rest. */
    shadowFraction: () -> Float = { 1f },
    videoRendered: Boolean = false,
    video: (@Composable BoxScope.() -> Unit)? = null,
    coverOffsetFraction: (() -> Float)? = null,
    prevCover: Any? = null,
    nextCover: Any? = null,
    prevKey: String? = null,
    nextKey: String? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val casts = artLoaded || canvasRendered || videoRendered
    val effectiveAutoMixFrames = if (videoRendered) null else autoMixFrames
    val effectiveCanvasPair = if (videoRendered) null else canvasPair
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    shadowElevation = if (casts) 14.dp.toPx() * shadowFraction() else 0f
                    shape = sleeveShape()
                    clip = casts
                }
                .graphicsLayer {
                    shape = sleeveShape()
                    clip = true
                }
                .background(Color.Black.copy(alpha = if (videoRendered) 1f else 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            if (!artLoaded && !canvasRendered && !videoRendered) {
                Icon(
                    imageVector = BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxSize(0.36f),
                )
            }
            val swipeOffset = if (!videoRendered) coverOffsetFraction?.invoke() ?: 0f else 0f
            if (kotlin.math.abs(swipeOffset) > 0.001f) {
                if (prevKey != null) {
                    key(prevKey) {
                        LayoutArtwork(
                            prevCover,
                            Modifier.fillMaxSize().graphicsLayer {
                                translationX = (-1f + swipeOffset) * size.width
                            },
                        )
                    }
                }
                if (nextKey != null) {
                    key(nextKey) {
                        LayoutArtwork(
                            nextCover,
                            Modifier.fillMaxSize().graphicsLayer {
                                translationX = (1f + swipeOffset) * size.width
                            },
                        )
                    }
                }
            }
            AutoMixPlayerCover(
                art = art,
                frames = effectiveAutoMixFrames.baseUnderCanvas(effectiveCanvasPair),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val o = if (!videoRendered) coverOffsetFraction?.invoke() ?: 0f else 0f
                        translationX = o * size.width
                    }
                    .drawWithContent {
                        if (!videoRendered && (artLoaded || !canvasRendered)) drawContent()
                        if (!videoRendered && !hideCanvas && canvas?.source == CanvasSource.APPLE && transitionStillVisible()) {
                            transitionStill()?.let { drawCropped(it, if (artLoaded) transitionAlpha() else 1f) }
                        }
                    },
            )
            CanvasPresentationHost(canvas, effectiveCanvasPair?.incomingClip) { clip, standby ->
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = isPlaying,
                    pausedForTransition = pausedForTransition || (standby && effectiveCanvasPair?.started != true) ||
                        (!standby && freezeCanvas),
                    presentationAlpha = {
                        if (standby) 1f
                        else if (hideCanvas) hiddenCanvasAlpha()
                        else if (clip.source != CanvasSource.APPLE) 1f
                        else if (transitionStillVisible()) 0f
                        else if (artLoaded) transitionAlpha() else 1f
                    },
                    captureStill = !standby && !hideCanvas && clip.source == CanvasSource.APPLE && captureStill,
                    onStillCaptured = { image, position ->
                        if (!standby && clip.source == CanvasSource.APPLE) onStillCaptured(image, position)
                    },
                    onResumed = { if (!standby && clip.source == CanvasSource.APPLE) onClipResumed() },
                    onRenderedChanged = {
                        if (standby) effectiveCanvasPair?.reportIncoming(it) else {
                            onCanvasRenderedChange(it)
                            effectiveCanvasPair?.reportOutgoing(it)
                        }
                    },
                    revealInstantly = standby,
                    nowPlaying = true,
                    organicReveal = if (standby) effectiveCanvasPair?.standbyReveal(!pausedForTransition) else null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val incoming = effectiveAutoMixFrames?.incoming
            if (incoming != null && effectiveCanvasPair?.liveOutgoing == true && !effectiveCanvasPair.liveIncoming) {
                AutoMixIncomingStill(incoming, effectiveCanvasPair::reveal, effectiveCanvasPair.generation)
            }
            video?.invoke(this)
        }
        overlay()
    }
}

/**
 * The landscape player's right column in its main state: where the session
 * came from, the credits, the current line, the scrubber, the transport and
 * the volume bar — the portrait half-player, less the row the left column
 * already has.
 *
 * Centred in the column rather than pinned to its foot: there is no artwork
 * above it here to hand the spare height to.
 */
@Composable
internal fun LandscapeMainPane(
    compact: Boolean,
    /** "Playing from …", or null where Settings hides it. */
    caption: String?,
    onOpenCaption: () -> Unit,
    credits: @Composable () -> Unit,
    /** The one-line lyric over the scrubber; null where synced lyrics are off. */
    lyricStrip: (@Composable () -> Unit)?,
    scrubber: @Composable () -> Unit,
    transport: @Composable () -> Unit,
    /** Null where Settings hides the volume bar. */
    volume: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    LocalHeroPane.current?.let { hero ->
        HeroMainPane(
            hero,
            heading = {
                Column {
                    if (caption != null) {
                        PlaybackOriginCaption(caption, onOpenCaption, TextAlign.Start, PaddingValues(vertical = 2.dp))
                        Spacer(Modifier.height(6.dp))
                    }
                    credits()
                }
            },
            strip = lyricStrip,
            controls = {
                scrubber()
                Spacer(Modifier.height(if (compact) 0.dp else 8.dp))
                transport()
            },
            volume = volume,
        )
        return
    }
    Column(
        modifier = modifier
            .widthIn(max = PLAYER_MAX_WIDTH)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        if (caption != null) {
            PlaybackOriginCaption(
                text = caption,
                onClick = onOpenCaption,
                textAlign = TextAlign.Start,
                contentPadding = PaddingValues(vertical = 2.dp),
            )
            Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
        }
        credits()
        Spacer(Modifier.height(if (compact) 2.dp else 10.dp))
        lyricStrip?.invoke()
        scrubber()
        Spacer(Modifier.height(if (compact) 0.dp else 8.dp))
        transport()
        if (volume != null) {
            Spacer(Modifier.height(if (compact) 0.dp else 12.dp))
            volume()
        }
    }
}

/**
 * Title, artist, like and the three-dot menu, for the landscape player.
 *
 * Marquee rather than a plain ellipsis, matching the portrait player: a tablet
 * is wider, not infinitely wide, and a long title truncated on the one surface
 * with room to scroll it would be the odd one out.
 */
@Composable
internal fun LandscapeCredits(
    song: Song,
    infoTransition: SongInfoTransition,
    signedIn: Boolean,
    likeStatus: LikeStatus,
    /** The menu glyph is briefly the undo arrow after a quality upgrade. */
    showRevertCue: Boolean,
    onToggleLike: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    /** Null browse id for anyone but the lead credit — see [NowPlayingScreen]. */
    onOpenArtist: (browseId: String?, name: String) -> Unit,
    modifier: Modifier = Modifier,
    /** Blurred behind the star and ⋯ — see [GlassDiscPair]. */
    hazeState: HazeState? = null,
    overlayOpen: () -> Boolean = { false },
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        SlidingSongInfo(
            song = song,
            transition = infoTransition,
            modifier = Modifier.weight(1f).additiveChrome(LocalPlayerChrome.current),
        ) { infoSong ->
            val song = infoSong
            Column {
                var titleOverflowing by remember { mutableStateOf(false) }
                val artistColor = chromeWhite(0.55f)
                MarqueeText(
                    text = song.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    onOverflowChange = { titleOverflowing = it },
                    // Before the title, in the artist line's colour.
                    leading = if (song.isExplicit == true) {
                        { ExplicitBadge(artistColor) }
                    } else {
                        null
                    },
                    modifier = Modifier.opensAlbum(song, Color.White, onOpenAlbum),
                )
                Spacer(Modifier.height(2.dp))
                SongByline(
                    song = song,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.W500),
                    color = artistColor,
                    // A title that's also scrolling gets to go first — starting
                    // together reads as clutter, so the artist waits a beat.
                    startDelayMillis = if (titleOverflowing) MARQUEE_ARTIST_STAGGER_MS else 0L,
                    onOpenArtist = onOpenArtist,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        // Same gate as the portrait player's: no account to like against for a
        // guest — but a local file or a finished download is liked on the
        // device, which needs none.
        GlassDiscPair(hazeState = hazeState, overlayOpen = overlayOpen) {
            if (signedIn || song.localUri != null) {
                val liked = likeStatus == LikeStatus.LIKE
                CircleGlyph(
                    icon = if (liked) BitChordIcons.StarFilled else BitChordIcons.Star,
                    contentDescription = stringResource(
                        if (liked) Res.string.remove_from_liked else Res.string.like,
                    ),
                    onClick = onToggleLike,
                    active = liked,
                    haptic = if (liked) Haptic.ToggleOff else Haptic.ToggleOn,
                )
                Spacer(Modifier.width(8.dp))
            }
            CircleGlyph(
                icon = if (showRevertCue) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.MoreHoriz,
                contentDescription = stringResource(Res.string.more),
                onClick = onOpenMenu,
                modifier = Modifier.menuAnchor(),
            )
        }
    }
}

/**
 * The landscape player's right column with the lyrics open: the sheet, and
 * under it the romanize / source / translate bar.
 *
 * The bar is where the portrait player's status line and its two floating
 * toggles went. There the line sits over the scrubber and the toggles float
 * over the foot of the words; here there is no scrubber beside the lyrics, and
 * the bar gives all three a place of their own that costs the sheet no lines.
 */
@Composable
internal fun LandscapeLyricsPane(
    hasLyrics: Boolean,
    /** Shown in place of the sheet while there are no lines to draw. */
    placeholder: String,
    status: String,
    onStatusClick: () -> Unit,
    /** Whether lines are being picked, which is what the bar stands in for. */
    picking: Boolean = false,
    /** The pick bar itself, drawn in place of the row below. */
    pickBar: @Composable () -> Unit = {},
    romanizationToggle: @Composable () -> Unit,
    translationToggle: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    panel: @Composable (Modifier) -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (hasLyrics) {
                panel(Modifier.fillMaxSize())
            } else {
                // Held at a fixed line rather than through
                // [LyricsUnavailableLine] or [LyricsLoadingLine]: those fade
                // out after a few seconds, which here would leave the whole
                // column blank for as long as the track keeps playing.
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        // While a pick is open the row below gives way to the bar: the two
        // toggles in it would redraw the very lines the pick is indexing, and
        // the status line is the one thing the bar's own Cancel and Share sit
        // where.
        if (picking) {
            Box(Modifier.fillMaxWidth()) { pickBar() }
        } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Fixed slots either side whether or not the toggles are drawn, so
            // the status line stays centred as lyrics arrive.
            Box(Modifier.size(34.dp)) { if (hasLyrics) romanizationToggle() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                LyricsStatusWithChange(
                    status = status,
                    onStatusClick = onStatusClick,
                )
            }
            Box(Modifier.size(34.dp)) { if (hasLyrics) translationToggle() }
        }
        }
    }
}
