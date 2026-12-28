package com.music.bitchord

import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineDispatcher

// What Brio needs that Kotlin itself does not have on every system.

/** A steady clock in nanoseconds, the one a screen's frames are timed by. */
expect fun nanoTime(): Long

/** Runs [block] while no other thread runs one with the same [lock]. */
expect fun <T> locked(lock: Any, block: () -> T): T

/** A map that several threads may use at once; a look-up and a change are each one step, two together are not. */
expect fun <K : Any, V : Any> sharedMap(): MutableMap<K, V>
/** The same for a set. */
expect fun <T : Any> sharedSet(): MutableSet<T>

/** Milliseconds since 1970. */
expect fun wallClock(): Long

/** The letters without the marks written over or under them: "é" as "e". */
expect fun withoutMarks(text: String): String

/** The language in a tag like "pt-BR", in small letters; empty when there is none. */
expect fun languageOf(tag: String): String

/** The system's own language, as a tag. */
expect fun systemLanguageTag(): String

/** What the language [code] is called in the language [inTag]; empty when the system does not know it. */
expect fun languageName(code: String, inTag: String): String

/** [text] with a capital first letter, as the language [inTag] writes it. */
expect fun capitalized(text: String, inTag: String): String

/** [value] with exactly [places] decimals: with a point, or with [own] the way the reader's language writes it. [signed] puts a plus before what is not negative. */
expect fun decimals(value: Double, places: Int, own: Boolean = false, signed: Boolean = false): String
fun decimals(value: Float, places: Int, own: Boolean = false, signed: Boolean = false): String = decimals(value.toDouble(), places, own, signed)

/** Keeps the [most] entries used last. Not for several threads at once. */
class Recent<K : Any, V : Any>(private val most: Int, private val gone: (V) -> Unit = {}) {
    private val kept = LinkedHashMap<K, V>()
    val size get() = kept.size

    operator fun get(key: K): V? = kept.remove(key)?.also { kept[key] = it }
    operator fun set(key: K, value: V) {
        kept.remove(key)
        kept[key] = value
        while (kept.size > most) kept.remove(kept.keys.first())?.let(gone)
    }
    fun remove(key: K): V? = kept.remove(key)
    fun containsKey(key: K) = key in kept
    operator fun contains(key: K) = key in kept
    val values: Collection<V> get() = kept.values
    fun forEach(each: (K, V) -> Unit) = kept.forEach { each(it.key, it.value) }
    inline fun getOrPut(key: K, make: () -> V): V = this[key] ?: make().also { this[key] = it }
    fun clear() = kept.clear()
}

/** Where slow things are done: files and the like. */
expect val slowWork: CoroutineDispatcher

/** The time as a clock on this system shows it, and the day in words. */
expect fun timeOfDay(): String
expect fun dayInWords(): String

fun radians(degrees: Double) = degrees * (PI / 180)

/** The same throws as java.util.Random's for the same [seed], so a picture made by chance is the same picture everywhere. */
class Dice(seed: Long) {
    private var state = (seed xor 0x5DEECE66DL) and MASK
    private var spare = Double.NaN

    private fun bits(count: Int): Int {
        state = (state * 0x5DEECE66DL + 0xBL) and MASK
        return (state ushr (48 - count)).toInt()
    }
    fun nextFloat(): Float = bits(24) / (1 shl 24).toFloat()
    fun nextDouble(): Double = ((bits(26).toLong() shl 27) + bits(27)) / (1L shl 53).toDouble()
    fun nextGaussian(): Double {
        if (!spare.isNaN()) return spare.also { spare = Double.NaN }
        while (true) {
            val a = 2 * nextDouble() - 1; val b = 2 * nextDouble() - 1
            val s = a * a + b * b
            if (s >= 1 || s == 0.0) continue
            val by = sqrt(-2 * ln(s) / s)
            spare = b * by
            return a * by
        }
    }
    private companion object { const val MASK = (1L shl 48) - 1 }
}

/** What an https address answers with these in its query, or null for anything but a yes. Waits; not for the main thread. */
expect fun askAddress(address: String, query: List<Pair<String, String>>, agent: String): String?
