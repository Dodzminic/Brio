package com.music.bitchord

// The three things Brio's drawing code needs that Kotlin itself does not have on every system.

/** A steady clock in nanoseconds, the one a screen's frames are timed by. */
expect fun nanoTime(): Long

/** Runs [block] while no other thread runs one with the same [lock]. */
expect fun <T> locked(lock: Any, block: () -> T): T

/** Keeps the [most] entries used last. Not for several threads at once. */
class Recent<K : Any, V : Any>(private val most: Int) {
    private val kept = LinkedHashMap<K, V>()
    val size get() = kept.size

    operator fun get(key: K): V? = kept.remove(key)?.also { kept[key] = it }
    operator fun set(key: K, value: V) {
        kept.remove(key)
        kept[key] = value
        while (kept.size > most) kept.remove(kept.keys.first())
    }
    fun clear() = kept.clear()
}
