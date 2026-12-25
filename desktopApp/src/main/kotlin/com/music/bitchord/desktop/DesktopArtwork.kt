package com.music.bitchord.desktop

import coil3.request.SuccessResult
import coil3.request.ImageResult
import coil3.request.ErrorResult
import coil3.intercept.Interceptor
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.desktop.refined.LocalBrioTokens
import com.music.bitchord.data.model.youTubeThumbnailFallback
import java.io.FileNotFoundException

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.roundToInt
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.memory.MemoryCache
import org.jetbrains.skia.Image as SkiaImage
import kotlinx.coroutines.CompletableDeferred

/**
 * Decoded artwork, kept to a budget.
 *
 * It used to be an unbounded map. Every distinct URL a session ever loaded stayed decoded for the
 * life of the process, so browsing Explore and Search for a while was hundreds of megabytes of
 * bitmaps nothing would ever ask for again — which is where the gigabyte people reported was going.
 */
internal object DesktopArtworkCache {

    /** Four bytes a pixel, which is what every format here decodes to. The budget is the profile's. */
    private val images = DesktopByteBudgetLru<ImageBitmap>(budget(DesktopPerformance.profile.value)) {
        it.width.toLong() * it.height.toLong() * 4L
    }

    /** Downloaded covers as their original bytes, so a restart does not fetch them all again. */
    private val directory: Path by lazy {
        val cache = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank)
            ?: "${System.getProperty("user.home")}/.cache"
        Path.of(cache, DesktopDataHome.FOLDER, "artwork").also { runCatching { Files.createDirectories(it) } }
    }

    private fun budget(profile: DesktopPerformanceProfile) = profile.coverCacheMb * 1024L * 1024

    /** Holds the covers in memory to [profile]'s budget from now on. */
    @OptIn(DelicateCoilApi::class)
    fun fit(profile: DesktopPerformanceProfile) {
        images.budgetBytes = budget(profile)
        // This Coil cannot resize a cache, so the next cover asked for gets a new loader; a picture on screen stays.
        SingletonImageLoader.setUnsafe(::playerCovers)
    }

    /**
     * The full player loads its covers through Coil, whose own default keeps 128 MB of them. Room for the
     * song playing, its neighbours and a few before is all the player ever asks for again.
     */
    fun limitPlayerCovers() = SingletonImageLoader.setSafe(::playerCovers)

    private fun playerCovers(context: PlatformContext): ImageLoader {
        val bytes = DesktopPerformance.profile.value.playerCacheMb * 1024L * 1024
        return ImageLoader.Builder(context).memoryCache { MemoryCache.Builder().maxSizeBytes(bytes).build() }
            .components { add(CoverStandIn(::saved)) }.build()
    }

    /** What came of a load; not [finished] when whoever ran it left before it did. */
    private class Outcome(val image: ImageBitmap?, val finished: Boolean)

    /** One load per cover and size: tiles showing the same one at once wait for it instead of each fetching it. */
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Outcome>>()

    /**
     * Few at once, so covers scrolled past while they wait their turn are dropped without being read.
     * Downloads have turns of their own: a slow connection must not hold up covers already on this PC.
     */
    private val turns = Semaphore(LOADS_AT_ONCE)
    private val downloads = Semaphore(LOADS_AT_ONCE)

    private val pruned = AtomicBoolean(false)

    /** Everything held, dropped — what the Storage settings' "Clear image cache" does. */
    fun clear() {
        images.clear()
        coverPalettes.clear()
        coverMeshes.clear()
        Thread({ runCatching { listed().forEach { Files.deleteIfExists(it) } } }, "artwork-clear").apply { isDaemon = true }.start()
    }

    /** [url] at [px] if it is already decoded, for a cover that can be drawn at once. */
    fun cached(url: String?, px: Int): ImageBitmap? = url?.let { images.get(name(it, step(px))) }

    /** The cover at [url], decoded no larger than a place [px] pixels wide can show. */
    suspend fun load(url: String?, px: Int): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        val size = step(px)
        val name = name(url, size)
        while (true) {
            images.get(name)?.let { return it }
            val mine = CompletableDeferred<Outcome>()
            val other = inFlight.putIfAbsent(name, mine)
            if (other != null) {
                val outcome = other.await()
                if (outcome.finished) return outcome.image
                continue
            }
            var outcome = Outcome(null, finished = false)
            try {
                // Another load may have ended between the look above and taking the name.
                val image = images.get(name) ?: fetch(url, size)?.also { images.put(name, it) }
                outcome = Outcome(image, finished = true)
                return image
            } finally {
                inFlight.remove(name, mine)
                mine.complete(outcome)
            }
        }
    }

    /** The next size up that covers are kept at, so places of nearly one size share one picture. */
    internal fun step(px: Int): Int = STEPS.firstOrNull { it >= px } ?: STEPS.last()

    private fun name(url: String, size: Int) = "$size $url"

    private suspend fun fetch(url: String, size: Int): ImageBitmap? {
        if (pruned.compareAndSet(false, true)) Thread(::prune, "artwork-prune").apply { isDaemon = true }.start()
        if (!url.startsWith("http")) return turns.withPermit { runCatching { local(url, size) }.getOrNull() }
        val file = directory.resolve(key(url))
        // A saved copy that no longer decodes is fetched again rather than kept failing.
        turns.withPermit { runCatching { decodeCover(Files.readAllBytes(file), size) }.getOrNull() }?.let { return it }
        return downloads.withPermit {
            runCatching {
                val bytes = downloadCover(url, ::download)
                decodeCover(bytes, size).also { keep(file, bytes) }
            }.getOrNull()
        }
    }

    /** A local file's cover, whose own size is whatever its tagger left: small ones are kept on disk ready made. */
    private fun local(url: String, size: Int): ImageBitmap {
        val source = runCatching { Path.of(URI(url)) }.getOrNull()
        if (source == null || size > SAVED_STEP_MAX) return decodeCover(download(url), size)
        val small = directory.resolve(key("$url|$size|${Files.getLastModifiedTime(source).toMillis()}"))
        runCatching { decodeCover(Files.readAllBytes(small), size) }.getOrNull()?.let { return it }
        val original = Files.readAllBytes(source)
        val decoded = decodeCover(original, size)
        // Only where reading the small one is clearly less work than the original.
        if (original.size > SAVED_WORTH_BYTES) encodeCover(decoded)?.let { keep(small, it) }
        return decoded
    }

    /** The bytes saved for the picture at [url] in the largest size there is, or null. Nothing is fetched. */
    fun saved(url: String): ByteArray? = (STEPS.reversed().map { url.artworkAt(it) } + url).distinct().firstNotNullOfOrNull { sized ->
        sized?.let { name -> runCatching { Files.readAllBytes(directory.resolve(key(name))) }.getOrNull()?.takeIf(ByteArray::isNotEmpty) }
    }

    /** Keeps the picture fetched from [url], so it is not asked for again. */
    fun save(url: String, bytes: ByteArray) = keep(directory.resolve(key(url)), bytes)

    private fun keep(file: Path, bytes: ByteArray) {
        runCatching {
            val temporary = Files.createTempFile(directory, "art", ".part")
            Files.write(temporary, bytes)
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun download(url: String): ByteArray =
        URI(url).toURL().openConnection().apply {
            connectTimeout = 10_000
            readTimeout = 10_000
        }.getInputStream().use { it.readBytes() }

    private fun listed(): List<Path> = Files.newDirectoryStream(directory).use { it.toList() }

    /** Keeps the saved covers under [DISK_BUDGET_BYTES], dropping the oldest first. Never throws. */
    // shortcut: "oldest" is by download date, not last use, so a cover shown daily can be dropped and fetched once more; track use if the budget is ever hit often.
    private fun prune() {
        runCatching {
            val files = listed().map { it to Files.readAttributes(it, BasicFileAttributes::class.java) }
            var total = files.sumOf { it.second.size() }
            files.sortedBy { it.second.lastModifiedTime() }.forEach { (file, attributes) ->
                if (total <= DISK_BUDGET_BYTES) return@runCatching
                if (runCatching { Files.deleteIfExists(file) }.getOrDefault(false)) total -= attributes.size()
            }
        }
    }

    private fun key(url: String): String =
        MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

    private const val DISK_BUDGET_BYTES = 200L * 1024 * 1024
    private const val LOADS_AT_ONCE = 8

    private val STEPS = intArrayOf(96, 128, 192, 256, 384, 512, 768, 1_200)

    /** Larger ones are few on screen, and a second JPEG of them would show. */
    private const val SAVED_STEP_MAX = 256
    private const val SAVED_WORTH_BYTES = 40_000
}

/**
 * A cover that cannot be had, offline or because an old video has no large one, gives way to the one every
 * video has, or to the best copy [saved] on this PC.
 */
internal class CoverStandIn(private val saved: (String) -> ByteArray?) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val missing = chain.proceed()
        val url = chain.request.data as? String
        if (missing !is ErrorResult || url == null) return missing
        suspend fun instead(data: Any?) = data?.let {
            chain.withRequest(chain.request.newBuilder().data(it).build()).proceed() as? SuccessResult
        }
        return instead(youTubeThumbnailFallback(url)) ?: instead(withContext(Dispatchers.IO) { saved(url) }) ?: missing
    }
}

/** The cover at [url]; an old video without the larger one asked for gives the one every video has. */
internal fun downloadCover(url: String, get: (String) -> ByteArray): ByteArray = try {
    get(url)
} catch (missing: FileNotFoundException) {
    get(youTubeThumbnailFallback(url) ?: throw missing)
}

/** [bytes] as a picture whose shorter side is at most [size]. The full-size one never outlives the call. */
internal fun decodeCover(bytes: ByteArray, size: Int): ImageBitmap = SkiaImage.makeFromEncoded(bytes).use { full ->
    val scale = (size.toFloat() / minOf(full.width, full.height)).coerceAtMost(1f)
    val width = (full.width * scale).roundToInt().coerceAtLeast(1)
    val height = (full.height * scale).roundToInt().coerceAtLeast(1)
    val picture = Bitmap()
    picture.allocPixels(ImageInfo(width, height, ColorType.N32, if (full.isOpaque) ColorAlphaType.OPAQUE else ColorAlphaType.PREMUL, ColorSpace.sRGB))
    val sampling = if (scale < 1f) FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR) else SamplingMode.DEFAULT
    Canvas(picture).use { canvas ->
        canvas.clear(0)
        canvas.drawImageRect(full, Rect.makeWH(full.width.toFloat(), full.height.toFloat()), Rect.makeWH(width.toFloat(), height.toFloat()), sampling, null, true)
    }
    picture.setImmutable()
    picture.asComposeImageBitmap()
}

private fun encodeCover(picture: ImageBitmap): ByteArray? = runCatching {
    SkiaImage.makeFromBitmap(picture.asSkiaBitmap()).use { image ->
        if (!image.isOpaque) null else image.encodeToData(EncodedImageFormat.JPEG, 92)?.use { it.bytes }
    }
}.getOrNull()

/** [px] as this screen and the chosen profile want it: the asked sizes already cover a 200 % display. */
@Composable
internal fun coverPx(px: Int): Int {
    val profile by DesktopPerformance.profile.collectAsState()
    return (px * profile.coverScale * (LocalDensity.current.density / 2f).coerceAtLeast(1f)).roundToInt()
}

/** Artwork, fetched at the size the surface drawing it actually needs. */
@Composable
fun DesktopArtwork(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
    px: Int? = null,
) {
    val size = coverPx(px ?: UNSIZED_PX)
    val sized = if (px != null) url.artworkAt(size) else url
    val bitmap by produceState(DesktopArtworkCache.cached(sized, size), sized, size) {
        value = DesktopArtworkCache.cached(sized, size) ?: withContext(Dispatchers.IO) { DesktopArtworkCache.load(sized, size) }
    }
    if (bitmap == null) {
        Box(modifier.background(LocalBrioTokens.current.let { if (it.light) it.raised else Color(0xFF2B2B35) }))
    } else {
        Image(
            painter = BitmapPainter(bitmap!!),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    }
}

/** For a place that names no size: no cover in the pages is drawn larger. */
private const val UNSIZED_PX = 512
