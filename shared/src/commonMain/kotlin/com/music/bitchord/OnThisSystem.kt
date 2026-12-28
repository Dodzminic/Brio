package com.music.bitchord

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
expect fun decimals(value: Float, places: Int, own: Boolean = false, signed: Boolean = false): String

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
    fun remove(key: K): V? = kept.remove(key)
    fun containsKey(key: K) = key in kept
    fun clear() = kept.clear()
}
