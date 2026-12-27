package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.music.bitchord.locked
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import kotlin.math.roundToInt

private val LEVELS = listOf(0.25f, 0.375f, 0.5f, 0.625f, 0.75f, 1f)

/**
 * The smallest level that still has a pixel for each of the [pixels] a picture packed [full] pixels wide is drawn across.
 * Kept at full size, the pictures alone overran Balanced's 64 MB texture cache and were sent to the graphics chip again every frame.
 */
internal fun signatureLevel(pixels: Float, full: Float = SignatureGeometry.WIDTH): Float = LEVELS.firstOrNull { it * full >= pixels } ?: 1f

/** Pictures loaded together, and how large they are kept against the size they were packed at. */
internal interface SignaturePictures {
    val level: Float
}

/**
 * Rendered pictures, in memory only while something shows them: the first user of a [K] loads its set, and it goes a
 * few seconds after the last has left, so a style change or a closed dialog does not load it twice.
 */
internal class SignatureStore<K : Any, V : SignaturePictures>(private val onEmpty: () -> Unit = {}, private val load: suspend (K, Float) -> V) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _sets = MutableStateFlow<Map<K, V>>(emptyMap())
    val sets: StateFlow<Map<K, V>> = _sets
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed

    // Each user on screen, with the set and level it needs; the largest level asked of a set is the one that is loaded.
    private val users = mutableMapOf<Any, Pair<K, Float>>()
    private val jobs = mutableMapOf<K, Job>()

    fun acquire(user: Any, key: K, level: Float) = locked(this) {
        val before = users.put(user, key to level)?.first
        settle(key)
        if (before != null && before != key) settle(before)
    }

    fun release(user: Any): Unit = locked(this) {
        users.remove(user)?.let { settle(it.first) }
        Unit
    }

    private fun wanted(key: K) = users.values.filter { it.first == key }.maxOfOrNull { it.second }

    private fun settle(key: K) {
        val level = wanted(key)
        jobs[key]?.cancel()
        jobs[key] = scope.launch {
            if (level == null) {
                delay(LINGER_MS)
                // Skia frees each picture once nothing draws it any more, so none is closed under a last frame.
                forget(key)
                return@launch
            }
            val held = _sets.value[key]
            if (held?.level == level) return@launch
            // While a window is being resized the pictures at hand stretch; the right ones follow once it rests.
            if (held != null) delay(RESIZE_REST_MS)
            runCatching { load(key, level) }
                .onSuccess { set -> _sets.update { it + (key to set) } }
                .onFailure { if (it !is CancellationException) _failed.value = true }
        }
    }

    private fun forget(key: K): Unit = locked(this) {
        if (wanted(key) == null) {
            _sets.update { it - key }
            if (users.isEmpty()) onEmpty()
        }
    }

    private companion object {
        const val LINGER_MS = 8_000L
        const val RESIZE_REST_MS = 300L
    }
}

/**
 * Keeps a set loaded while the caller is on screen; null until it is ready, and the last one while another loads. Draw from
 * the state, not from its value: Compose may hold a removed element for a long time, and the state is emptied when the caller leaves.
 */
@Composable
internal fun <K : Any, V : SignaturePictures> SignatureStore<K, V>.rememberSet(key: K, level: Float): State<V?> {
    val user = remember { Any() }
    val shown = remember { mutableStateOf(sets.value[key]) }
    LaunchedEffect(key, level) { acquire(user, key, level) }
    LaunchedEffect(key) { sets.collect { all -> all[key]?.let { shown.value = it } } }
    DisposableEffect(Unit) {
        onDispose {
            release(user)
            shown.value = null
        }
    }
    return shown
}

internal inline fun signatureRaster(width: Int, height: Int, draw: (Canvas) -> Unit): Image = Surface.makeRasterN32Premul(width, height).use {
    draw(it.canvas)
    it.makeImageSnapshot()
}

/** Reads /signature/[path].webp at [level]: decoded now, off the window's thread, rather than at its first draw. */
internal fun signaturePicture(path: String, level: Float): Image {
    val bytes = checkNotNull(signatureFile("signature/$path.webp")) { "Missing Signature picture $path" }
    return Image.makeFromEncoded(bytes).use { packed ->
        signatureRaster((packed.width * level).roundToInt(), (packed.height * level).roundToInt()) {
            it.drawImageRect(packed, Rect.makeWH(packed.width.toFloat(), packed.height.toFloat()), Rect.makeWH(packed.width * level, packed.height * level),
                if (level < 0.5f) FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR) else SamplingMode.LINEAR, null, true)
        }
    }
}
