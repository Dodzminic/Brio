package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.music.bitchord.desktop.SignatureGeometry.SCALE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader

internal const val SIGNATURE_PLATES = 8
internal const val SIGNATURE_TEETH = 16
/** One reel's pictures: its wound tape, its flange at eight angles, the same blurred by speed, the flange behind, and the drive teeth. */
internal class SignatureReel(val pack: Image, val plate: List<Image>, val blur: Image, val rear: List<Image>, val teeth: List<Image>)

internal class SignatureSet(
    val finish: SignatureFinish,
    override val level: Float,
    val front: Image,
    val shadow: Image,
    val left: SignatureReel,
    val right: SignatureReel,
) : SignaturePictures {
    val images = listOf(front, shadow) + listOf(left, right).flatMap { it.plate + it.rear + it.teeth + it.pack + it.blur }
    val bytes get() = images.sumOf { it.width.toLong() * it.height * 4 }
}

/** The Signature cassette's pictures, one set for each finish on screen, and the covers printed on its card. */
internal object SignatureAssets {
    val store = SignatureStore<SignatureFinish, SignatureSet>(onEmpty = { synchronized(plates) { plates.clear() } }, ::load)
    val failed get() = store.failed

    // The cassette in the machine and the one just leaving it.
    private val plates = object : LinkedHashMap<Any, Image>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Any, Image>) = size > 2
    }

    private suspend fun load(finish: SignatureFinish, level: Float): SignatureSet = coroutineScope {
        fun picture(name: String) = async(Dispatchers.Default) { decode(finish, name, level) }
        fun reel(side: String) = async {
            SignatureReel(
                picture("pack_$side").await(), List(SIGNATURE_PLATES) { picture("plate_$side$it") }.awaitAll(), picture("blur_$side").await(),
                List(SIGNATURE_PLATES) { picture("rear_$side$it") }.awaitAll(), List(SIGNATURE_TEETH) { picture("teeth_$side$it") }.awaitAll(),
            )
        }
        val front = picture("front")
        val left = reel("l")
        val right = reel("r")
        SignatureSet(finish, level, front.await(), dropShadow(), left.await(), right.await())
    }

    private fun decode(finish: SignatureFinish, name: String, level: Float) = signaturePicture("${finish.folder}/$name", level)

    /** The soft shadow the shell throws on whatever is behind the player, at an eighth of the size. */
    private fun dropShadow() = signatureRaster((SignatureGeometry.WIDTH / 8).toInt(), (SignatureGeometry.HEIGHT / 8).toInt()) { canvas ->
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
    suspend fun plate(finish: SignatureFinish, artwork: Any?, level: Float): Image {
        val key = keyOf(finish, artwork, level)
        synchronized(plates) { plates[key] }?.let { return it }
        val cover = signatureCover(artwork, 1400)
        val printed = withContext(Dispatchers.Default) { print(finish, cover, level) }
        // A cover that did not arrive is tried again next time, not remembered as missing.
        if (artwork == null || cover != null) synchronized(plates) { plates[key] = printed }
        return printed
    }

    private fun keyOf(finish: SignatureFinish, artwork: Any?, level: Float): Any = Triple(finish, (artwork as? ImageRequest)?.data ?: artwork ?: "blank", level)

    fun ready(finish: SignatureFinish, artwork: Any?, level: Float): Image? = synchronized(plates) { plates[keyOf(finish, artwork, level)] }

    // The two pictures it is printed from are read for the moment only: a song brings one print.
    private fun print(finish: SignatureFinish, cover: Image?, level: Float): Image =
        decode(finish, "base", level).use { base -> decode(finish, "mask", level).use { mask -> print(base, mask, cover, level) } }

    private fun print(base: Image, mask: Image, cover: Image?, level: Float): Image = signatureRaster(base.width, base.height) { canvas ->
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

/** The picture behind [artwork], at most [size] pixels wide; null when there is none or it did not arrive. */
private suspend fun signatureCover(artwork: Any?, size: Int): Image? {
    // The player hands over an address or a request it made itself; either way the machine wants its own size.
    val request = ((artwork as? ImageRequest)?.newBuilder() ?: ImageRequest.Builder(PlatformContext.INSTANCE).data(artwork ?: return null)).size(size).build()
    val bitmap = (SingletonImageLoader.get(PlatformContext.INSTANCE).execute(request) as? SuccessResult)?.image?.toBitmap() ?: return null
    return withContext(Dispatchers.Default) { Image.makeFromBitmap(bitmap) }
}

/** The cover for a label that turns: as sharp as the largest label, and gone with the machine that shows it. */
@Composable
internal fun rememberSignatureCover(artwork: Any?): State<Image?> {
    val cover = remember { mutableStateOf<Image?>(null) }
    LaunchedEffect(artwork) { cover.value = signatureCover(artwork, 800) }
    DisposableEffect(Unit) { onDispose { cover.value = null } }
    return cover
}

/** The finish being tried in the Player style dialog; everywhere else the saved one applies. */
internal val LocalSignatureFinish = compositionLocalOf<SignatureFinish?> { null }

@Composable
internal fun rememberSignatureSet(pixels: Float): State<SignatureSet?> {
    val saved by DesktopAnalogSkins.finish.collectAsState()
    return SignatureAssets.store.rememberSet(LocalSignatureFinish.current ?: saved, signatureLevel(pixels))
}

/** The printed rear for [artwork]: at once when it was printed before, otherwise the blank card until the cover arrives. */
@Composable
internal fun rememberSignaturePlate(set: SignatureSet, artwork: Any?): State<Image?> {
    val plate = remember { mutableStateOf(SignatureAssets.ready(set.finish, artwork, set.level)) }
    LaunchedEffect(set, artwork) {
        if (plate.value == null) plate.value = SignatureAssets.plate(set.finish, null, set.level)
        plate.value = SignatureAssets.plate(set.finish, artwork, set.level)
    }
    DisposableEffect(Unit) { onDispose { plate.value = null } }
    return plate
}
