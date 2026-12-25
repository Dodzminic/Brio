package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.music.bitchord.desktop.SignatureGeometry.SCALE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import kotlin.math.roundToInt

internal const val SIGNATURE_PLATES = 8
internal const val SIGNATURE_TEETH = 16
private val LEVELS = listOf(0.25f, 0.375f, 0.5f, 0.625f, 0.75f, 1f)

/**
 * The smallest level that still has a pixel for each of the [pixels] the cassette is drawn across. Kept at full size,
 * the pictures alone overran Balanced's 64 MB texture cache and were sent to the graphics chip again every frame.
 */
internal fun signatureLevel(pixels: Float): Float = LEVELS.firstOrNull { it * SignatureGeometry.WIDTH >= pixels } ?: 1f

/** One reel's pictures: its wound tape, its flange at eight angles, the same blurred by speed, the flange behind, and the drive teeth. */
internal class SignatureReel(val pack: Image, val plate: List<Image>, val blur: Image, val rear: List<Image>, val teeth: List<Image>)

internal class SignatureSet(
    /** How large the pictures are kept, against the size they were packed at. */
    val level: Float,
    val front: Image,
    val shadow: Image,
    val left: SignatureReel,
    val right: SignatureReel,
) {
    val images = listOf(front, shadow) + listOf(left, right).flatMap { it.plate + it.rear + it.teeth + it.pack + it.blur }
    val bytes get() = images.sumOf { it.width.toLong() * it.height * 4 }
}

/**
 * The Signature cassette's pictures, in memory only while something shows them: the first user loads them, and
 * they go a few seconds after the last has left, so a style change or a closed dialog does not load them twice.
 */
internal object SignatureAssets {
    private const val LINGER_MS = 8_000L
    private const val RESIZE_REST_MS = 300L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _set = MutableStateFlow<SignatureSet?>(null)
    val set: StateFlow<SignatureSet?> = _set
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed
    // Each user on screen and the level it needs; the largest is the one that is loaded.
    private val users = mutableMapOf<Any, Float>()
    private var job: Job? = null
    // The cassette in the machine and the one just leaving it.
    private val plates = object : LinkedHashMap<Any, Image>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Any, Image>) = size > 2
    }

    @Synchronized
    fun acquire(user: Any, level: Float) {
        users[user] = level
        val wanted = users.values.max()
        job?.cancel()
        job = scope.launch {
            if (_set.value?.level == wanted) return@launch
            // While a window is being resized the pictures at hand stretch; the right ones follow once it rests.
            if (_set.value != null) delay(RESIZE_REST_MS)
            runCatching { load(wanted) }.onSuccess { _set.value = it }.onFailure { if (it !is kotlinx.coroutines.CancellationException) _failed.value = true }
        }
    }

    @Synchronized
    fun release(user: Any) {
        users -= user
        if (users.isNotEmpty()) return
        job?.cancel()
        job = scope.launch {
            delay(LINGER_MS)
            // Skia frees each picture once nothing draws it any more, so none is closed under a last frame.
            forget()
        }
    }

    @Synchronized
    private fun forget() {
        if (users.isNotEmpty()) return
        _set.value = null
        plates.clear()
    }

    private suspend fun load(level: Float): SignatureSet = coroutineScope {
        fun picture(name: String) = async { decode(name, level) }
        fun reel(side: String) = async {
            SignatureReel(
                picture("pack_$side").await(), List(SIGNATURE_PLATES) { picture("plate_$side$it") }.awaitAll(), picture("blur_$side").await(),
                List(SIGNATURE_PLATES) { picture("rear_$side$it") }.awaitAll(), List(SIGNATURE_TEETH) { picture("teeth_$side$it") }.awaitAll(),
            )
        }
        val front = picture("front")
        val left = reel("l")
        val right = reel("r")
        SignatureSet(level, front.await(), dropShadow(), left.await(), right.await())
    }

    private fun decode(name: String, level: Float): Image {
        val bytes = checkNotNull(javaClass.getResourceAsStream("/signature/platinum/$name.webp")) { "Missing Signature picture $name" }.use { it.readBytes() }
        // Decoded now, off the window's thread, rather than at its first draw.
        return Image.makeFromEncoded(bytes).use { packed ->
            raster((packed.width * level).roundToInt(), (packed.height * level).roundToInt()) {
                it.drawImageRect(packed, Rect.makeWH(packed.width.toFloat(), packed.height.toFloat()), Rect.makeWH(packed.width * level, packed.height * level),
                    if (level < 0.5f) FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR) else SamplingMode.LINEAR, null, true)
            }
        }
    }

    private inline fun raster(width: Int, height: Int, draw: (Canvas) -> Unit): Image = Surface.makeRasterN32Premul(width, height).use {
        draw(it.canvas)
        it.makeImageSnapshot()
    }

    /** The soft shadow the shell throws on whatever is behind the player, at an eighth of the size. */
    private fun dropShadow() = raster((SignatureGeometry.WIDTH / 8).toInt(), (SignatureGeometry.HEIGHT / 8).toInt()) { canvas ->
        val cm = SCALE / 8
        ImageFilter.makeBlur(cm * 0.16f, cm * 0.16f, FilterTileMode.DECAL).use { blur ->
            Paint().use { paint ->
                paint.imageFilter = blur
                paint.color = 0x8C000000.toInt()
                canvas.drawRRect(RRect.makeXYWH(cm * 0.5f, cm * 0.62f, cm * 9.8f, cm * 6.2f, cm * 0.4f), paint)
            }
        }
    }

    /** The rear of the cassette with [artwork] printed on its card, lit by the light the render recorded there. */
    suspend fun plate(artwork: Any?, level: Float): Image {
        val key = keyOf(artwork, level)
        synchronized(plates) { plates[key] }?.let { return it }
        val cover = artwork?.let { data ->
            // The player hands over an address or a request it made itself; either way the card wants its own size.
            val request = ((data as? ImageRequest)?.newBuilder() ?: ImageRequest.Builder(PlatformContext.INSTANCE).data(data)).size(1400).build()
            (SingletonImageLoader.get(PlatformContext.INSTANCE).execute(request) as? SuccessResult)?.image?.toBitmap()
        }
        val printed = withContext(Dispatchers.Default) { print(cover?.let { Image.makeFromBitmap(it) }, level) }
        // A cover that did not arrive is tried again next time, not remembered as missing.
        if (artwork == null || cover != null) synchronized(plates) { plates[key] = printed }
        return printed
    }

    private fun keyOf(artwork: Any?, level: Float): Any = ((artwork as? ImageRequest)?.data ?: artwork ?: "blank") to level

    fun ready(artwork: Any?, level: Float): Image? = synchronized(plates) { plates[keyOf(artwork, level)] }

    // The two pictures it is printed from are read for the moment only: a song brings one print.
    private fun print(cover: Image?, level: Float): Image = decode("base", level).use { base -> decode("mask", level).use { mask -> print(base, mask, cover, level) } }

    private fun print(base: Image, mask: Image, cover: Image?, level: Float): Image = raster(base.width, base.height) { canvas ->
        val all = Rect.makeWH(base.width.toFloat(), base.height.toFloat())
        canvas.drawImage(base, 0f, 0f)
        // The card's light times the picture's ink. The mask keeps the ink off everything that is not card.
        Paint().use { modulate ->
            modulate.blendMode = BlendMode.MULTIPLY
            canvas.saveLayer(all, modulate)
        }
        val topLeft = SignatureGeometry.place(-4.65f, 2.41f, SignatureGeometry.CARD_Z)
        val bottomRight = SignatureGeometry.place(4.65f, -2.41f, SignatureGeometry.CARD_Z)
        val card = Rect.makeLTRB(topLeft.x * level, topLeft.y * level, bottomRight.x * level, bottomRight.y * level)
        if (cover != null) {
            val scale = maxOf(card.width / cover.width, card.height / cover.height)
            val w = card.width / scale
            val h = card.height / scale
            // Faces sit in the upper half of most covers, and the reels cover the middle.
            val top = (cover.height - h) * 0.4f
            canvas.drawImageRect(cover, Rect.makeXYWH((cover.width - w) / 2, top, w, h), card, SamplingMode.MITCHELL, null, true)
        } else {
            Paint().use { paint ->
                Shader.makeLinearGradient(card.left, card.top, card.right, card.bottom, intArrayOf(0xFF3A3B40.toInt(), 0xFF17181B.toInt())).use { shade ->
                    paint.shader = shade
                    canvas.drawRect(card, paint)
                }
            }
        }
        Paint().use { cut ->
            cut.blendMode = BlendMode.DST_IN
            cut.colorFilter = ColorFilter.luma
            canvas.drawImage(mask, 0f, 0f, cut)
        }
        canvas.restore()
    }
}

/**
 * Keeps the pictures loaded while the caller is on screen; null until they are ready. Draw from the state, not from
 * its value: Compose may hold a removed element for a long time, and the state is emptied when the caller leaves.
 */
@Composable
internal fun rememberSignatureSet(pixels: Float): State<SignatureSet?> {
    val user = remember { Any() }
    val shown = remember { mutableStateOf(SignatureAssets.set.value) }
    val level = signatureLevel(pixels)
    LaunchedEffect(level) { SignatureAssets.acquire(user, level) }
    LaunchedEffect(Unit) { SignatureAssets.set.collect { shown.value = it } }
    DisposableEffect(Unit) {
        onDispose {
            SignatureAssets.release(user)
            shown.value = null
        }
    }
    return shown
}

/** The printed rear for [artwork]: at once when it was printed before, otherwise the blank card until the cover arrives. */
@Composable
internal fun rememberSignaturePlate(set: SignatureSet, artwork: Any?): State<Image?> {
    val plate = remember { mutableStateOf(SignatureAssets.ready(artwork, set.level)) }
    LaunchedEffect(set, artwork) {
        if (plate.value == null) plate.value = SignatureAssets.plate(null, set.level)
        plate.value = SignatureAssets.plate(artwork, set.level)
    }
    DisposableEffect(Unit) { onDispose { plate.value = null } }
    return plate
}
