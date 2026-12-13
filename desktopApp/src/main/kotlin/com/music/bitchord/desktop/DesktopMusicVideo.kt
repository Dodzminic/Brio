package com.music.bitchord.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.metrolist.innertubex.extraction.StreamResolveException
import com.music.bitchord.data.innertube.InnerTubeXResolver
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.ui.player.MusicVideoQualityUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A music video's picture over the song the engine is already playing — the phone's
 * MusicVideoEngine, minus its second player: the audio stays where it is, and the picture is
 * decoded here and held to the audio's clock.
 */
internal object DesktopMusicVideo {
    private val persistence by lazy { DesktopPersistence() }

    /** The playing video's width over its height, for the player's layout. */
    val aspect = MutableStateFlow(16f / 9f)

    val quality = MutableStateFlow(
        MusicVideoQualityUi(held = persistence.string(KEY_QUALITY, "").toIntOrNull()),
    )

    /**
     * Videos found to have no picture worth showing (a catalogue track's still cover). Compose
     * state, so the player re-reads [PlayerHost.showsMusicVideoPicture] when it changes.
     */
    var noPicture by mutableStateOf<Set<String>>(emptySet())
        private set

    private class Resolved(val stream: InnerTubeXResolver.VideoStream, val at: Long)

    private val streams = ConcurrentHashMap<String, Resolved>()

    fun setQuality(height: Int?) {
        persistence.saveString(KEY_QUALITY, height?.toString().orEmpty())
        quality.update { it.copy(held = height) }
    }

    fun capFor(held: Int?): Int = held ?: AUTO_HEIGHT

    fun markNoPicture(videoId: String) {
        noPicture = noPicture + videoId
    }

    /** Clients whose picture googlevideo refused, per video: the next resolve skips them, as the phone's does. */
    private val refused = ConcurrentHashMap<String, Set<String>>()

    /** googlevideo refused [profileId]'s stream for [videoId]: forget it, and ask another client next time. */
    fun refuse(videoId: String, profileId: String) {
        streams.keys.removeIf { it.startsWith("$videoId@") }
        refused.merge(videoId, setOf(profileId)) { old, new -> old + new }
    }

    /** [videoId]'s picture at most [cap] tall: asked plainly, then as age-restricted, then of NewPipe. */
    suspend fun resolve(videoId: String, cap: Int): InnerTubeXResolver.VideoStream? {
        val key = "$videoId@$cap"
        streams[key]?.takeIf { System.currentTimeMillis() - it.at < STREAM_TTL_MS }?.let { return it.stream }
        val skip = refused[videoId].orEmpty()
        val found = withContext(Dispatchers.IO) {
            innerTube(videoId, cap, skip, ageRestricted = false)
                ?: innerTube(videoId, cap, skip, ageRestricted = true)
                ?: if ("newpipe" in skip) null else StreamResolver.extractVideoFallback(videoId, cap)
        }
        found?.let { streams[key] = Resolved(it, System.currentTimeMillis()) }
        return found
    }

    private suspend fun innerTube(videoId: String, cap: Int, skip: Set<String>, ageRestricted: Boolean) = try {
        InnerTubeXResolver.extractVideo(
            videoId = videoId,
            maxHeight = cap,
            skipClients = skip,
            ageRestricted = ageRestricted,
            // Progressive first: a seek is a byte range there, where HLS refetches a playlist.
            allowHls = false,
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: StreamResolveException) {
        DesktopTrackLog.log("video: InnerTubeX refused $videoId (${e.reason})")
        null
    }

    private const val KEY_QUALITY = "music_video_quality"

    /** What Auto opens at: sharp on a desktop screen, and still cheap to decode in software. */
    private const val AUTO_HEIGHT = 720

    /** Narrower than this is a still cover passed off as a video. */
    const val MIN_VIDEO_ASPECT = 1.2f

    /** googlevideo URLs last hours; reasked well within that. */
    private const val STREAM_TTL_MS = 45 * 60 * 1000L
}

/**
 * The picture for [videoId], drawn to fill (or, with [fit], fit) its bounds, and kept on the
 * engine's clock: it follows seeks, holds its frame while paused, and drops frames it is late for.
 */
@Composable
internal fun DesktopMusicVideoSurface(
    videoId: String,
    fit: Boolean,
    onRenderedChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val link by DesktopMiniPlayer.link.collectAsState()
    val playback = link?.playback ?: return
    val held = DesktopMusicVideo.quality.collectAsState().value.held
    val cap = DesktopMusicVideo.capFor(held)
    var frame by remember(videoId) { mutableStateOf<ImageBitmap?>(null) }
    val reportRendered by rememberUpdatedState(onRenderedChanged)
    // Bumped when googlevideo refuses a remembered stream before a frame came of it.
    var attempt by remember(videoId, cap) { mutableIntStateOf(0) }

    LaunchedEffect(videoId, cap, attempt) {
        val stream = try {
            DesktopMusicVideo.resolve(videoId, cap)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DesktopTrackLog.log("video: could not resolve $videoId: ${e.message}")
            return@LaunchedEffect
        }
        if (stream == null || stream.aspect < DesktopMusicVideo.MIN_VIDEO_ASPECT) {
            DesktopTrackLog.log("video: no picture for $videoId")
            DesktopMusicVideo.markNoPicture(videoId)
            return@LaunchedEffect
        }
        DesktopMusicVideo.aspect.value = stream.aspect
        DesktopMusicVideo.quality.update { it.copy(heights = stream.heights, activeHeight = stream.height) }

        val hls = InnerTubeXResolver.isHlsStream(stream.url, stream.mimeType)
        val decoder = DesktopCanvasDecoder(maxEdge = MAX_EDGE, loop = false, minIntervalMs = 16L)
        val opened = withContext(Dispatchers.IO) { decoder.open(stream.url, stream.headers, windowed = !hls) }
        if (opened.isFailure) {
            DesktopTrackLog.log("video: could not open $videoId: ${opened.exceptionOrNull()?.message}")
            withContext(Dispatchers.IO) { decoder.close() }
            return@LaunchedEffect
        }
        DesktopTrackLog.log("video: playing $videoId at ${stream.width}x${stream.height} (${stream.mimeType})")
        try {
            val pixels = ByteArray(decoder.width * decoder.height * 4)
            val info = ImageInfo.makeN32(decoder.width, decoder.height, ColorAlphaType.OPAQUE)
            fun show() {
                // makeRaster copies the pixels into Skia, so the array is free for the next frame.
                frame = Image.makeRaster(info, pixels, decoder.width * 4).toComposeImageBitmap()
            }
            fun audioNow(): Long {
                val state = playback.value
                val running = state.isPlaying && !state.awaitingAudio
                return state.positionMs + if (running) (System.nanoTime() - state.positionSampledAtNanos) / 1_000_000 else 0
            }
            var seeks = Int.MIN_VALUE
            while (isActive) {
                // Another song (or the blend into one): nothing to keep time with until this one is back.
                val state = playback.first { it.song?.videoId == videoId }
                val target = audioNow()
                val drifted = decoder.lastFrameMs >= 0 && abs(decoder.lastFrameMs - target) > MAX_DRIFT_MS
                if (state.seeks != seeks || drifted) {
                    seeks = state.seeks
                    // Lands on the keyframe before the target and decodes up to it, so the frame on
                    // screen is the one the audio is at.
                    val landed = withContext(Dispatchers.IO) {
                        decoder.seekTo(target)
                        var decoded = false
                        var guard = 0
                        while (guard++ < MAX_SEEK_FRAMES && decoder.nextFrame(pixels)) {
                            decoded = true
                            if (decoder.lastFrameMs >= target - decoder.frameIntervalMillis) break
                        }
                        decoded
                    }
                    if (landed) {
                        show()
                    } else {
                        DesktopTrackLog.log("video: no frame at ${target}ms after a seek")
                        if (attempt < MAX_ATTEMPTS) {
                            DesktopMusicVideo.refuse(videoId, stream.profileId)
                            attempt++
                            return@LaunchedEffect
                        }
                    }
                }
                if (!playback.value.isPlaying) {
                    // Paused: the frame stays up until playback, a seek or a song change.
                    playback.first { it.isPlaying || it.seeks != seeks || it.song?.videoId != videoId }
                    continue
                }
                val decoded = withContext(Dispatchers.IO) { decoder.nextFrame(pixels) }
                if (!decoded) {
                    // The picture ran out before the song (or the read failed): hold the last frame.
                    DesktopTrackLog.log("video: no more frames at ${decoder.lastFrameMs}ms (audio at ${audioNow()}ms)")
                    // Short of the end, that is googlevideo refusing a window: carry on from another
                    // client, with this frame held on screen meanwhile.
                    val duration = playback.value.durationMs
                    if (attempt < MAX_ATTEMPTS && (duration <= 0 || audioNow() < duration - END_SLACK_MS)) {
                        DesktopMusicVideo.refuse(videoId, stream.profileId)
                        attempt++
                        return@LaunchedEffect
                    }
                    playback.first { it.seeks != seeks || it.song?.videoId != videoId }
                    continue
                }
                val wait = decoder.lastFrameMs - audioNow()
                if (wait < -LATE_MS) continue // late: skip it and catch up
                if (wait > 0) delay(wait.coerceAtMost(MAX_WAIT_MS))
                show()
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { decoder.close() }
        }
    }

    val rendered = frame != null
    LaunchedEffect(rendered) { reportRendered(rendered) }

    Canvas(modifier.clipToBounds()) {
        val image = frame ?: return@Canvas
        val clipAspect = image.width.toFloat() / image.height
        val viewAspect = size.width / size.height
        val (drawWidth, drawHeight) = when {
            fit == (clipAspect > viewAspect) -> size.width to size.width / clipAspect
            else -> size.height * clipAspect to size.height
        }
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(((size.width - drawWidth) / 2f).roundToInt(), ((size.height - drawHeight) / 2f).roundToInt()),
            dstSize = IntSize(drawWidth.roundToInt(), drawHeight.roundToInt()),
        )
    }
}

/** Fresh resolves tried after a refused stream before giving up on the picture. */
private const val MAX_ATTEMPTS = 4

/** A picture that runs out this close to the song's end has simply finished. */
private const val END_SLACK_MS = 3_000L

/** Frames are scaled to fit this edge: a 1080p video is drawn at 1080p, a 4K one is not. */
private const val MAX_EDGE = 1920

/** Further apart than this, the picture is re-seeked to the audio rather than caught up. */
private const val MAX_DRIFT_MS = 1_500L

/** A frame this late is dropped. */
private const val LATE_MS = 120L

/** Never sleeps longer than this for a frame, so a seek or pause is noticed soon. */
private const val MAX_WAIT_MS = 250L

/** Decoded on a seek before giving up on reaching the target: twenty seconds at 30 fps. */
private const val MAX_SEEK_FRAMES = 600
