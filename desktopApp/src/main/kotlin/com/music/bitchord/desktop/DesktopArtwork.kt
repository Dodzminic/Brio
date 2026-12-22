package com.music.bitchord.desktop

import com.music.bitchord.data.model.artworkAt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.decodeToImageBitmap
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred

/**
 * Decoded artwork, kept to a budget.
 *
 * It used to be an unbounded map. Every distinct URL a session ever loaded stayed decoded for the
 * life of the process, so browsing Explore and Search for a while was hundreds of megabytes of
 * bitmaps nothing would ever ask for again — which is where the gigabyte people reported was going.
 */
internal object DesktopArtworkCache {

    /**
     * A sixth of the heap, within reason.
     *
     * Derived rather than fixed so the budget still makes sense against whatever `-Xmx` the
     * launcher was given, and clamped at both ends so a small heap still caches something and a
     * large one does not decide it may hold half a gigabyte of thumbnails.
     */
    internal val budgetBytes: Long =
        (Runtime.getRuntime().maxMemory() / 6).coerceIn(32L * 1024 * 1024, 128L * 1024 * 1024)

    /** Four bytes a pixel, which is what every format here decodes to. */
    private val images = DesktopByteBudgetLru<ImageBitmap>(budgetBytes) {
        it.width.toLong() * it.height.toLong() * 4L
    }

    /** Downloaded covers as their original bytes, so a restart does not fetch them all again. */
    private val directory: Path by lazy {
        val cache = System.getenv("XDG_CACHE_HOME")?.takeIf(String::isNotBlank)
            ?: "${System.getProperty("user.home")}/.cache"
        Path.of(cache, DesktopDataHome.FOLDER, "artwork").also { runCatching { Files.createDirectories(it) } }
    }

    /** One download per cover: tiles showing the same one at once wait for it instead of each fetching it. */
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

    private val pruned = AtomicBoolean(false)

    /** Everything held, dropped — what the Storage settings' "Clear image cache" does. */
    fun clear() {
        images.clear()
        Thread({ runCatching { listed().forEach { Files.deleteIfExists(it) } } }, "artwork-clear").apply { isDaemon = true }.start()
    }

    /** [url] if it is already decoded, for a cover that can be drawn at once. */
    fun cached(url: String?): ImageBitmap? = url?.let(images::get)

    suspend fun load(url: String?): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        images.get(url)?.let { return it }
        val mine = CompletableDeferred<ImageBitmap?>()
        inFlight.putIfAbsent(url, mine)?.let { return it.await() }
        var image: ImageBitmap? = null
        try {
            image = fetch(url)?.also { images.put(url, it) }
            return image
        } finally {
            mine.complete(image)
            inFlight.remove(url, mine)
        }
    }

    private fun fetch(url: String): ImageBitmap? = runCatching {
        // Only web covers: local files' art already has its own cache (DesktopLocalArtwork).
        if (!url.startsWith("http")) return@runCatching download(url).decodeToImageBitmap()
        if (pruned.compareAndSet(false, true)) Thread(::prune, "artwork-prune").apply { isDaemon = true }.start()
        val file = directory.resolve(key(url))
        val saved = runCatching { Files.readAllBytes(file) }.getOrNull()
        // A saved copy that no longer decodes is fetched again rather than kept failing.
        saved?.let { bytes -> runCatching { bytes.decodeToImageBitmap() }.getOrNull() }?.let { return@runCatching it }
        val bytes = download(url)
        val decoded = bytes.decodeToImageBitmap()
        runCatching {
            val temporary = Files.createTempFile(directory, "art", ".part")
            Files.write(temporary, bytes)
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
        }
        decoded
    }.getOrNull()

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
    val sized = if (px != null) url.artworkAt(px) else url
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = sized) {
        value = withContext(Dispatchers.IO) {
            DesktopArtworkCache.load(sized)
        }
    }
    if (bitmap == null) {
        Box(modifier.background(Color(0xFF2B2B35)))
    } else {
        Image(
            painter = BitmapPainter(bitmap!!),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    }
}
