package com.music.bitchord

import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.currentLocale
import platform.Foundation.decimalSeparator
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.localizedStringForLanguageCode
import platform.Foundation.preferredLanguages
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.uppercaseStringWithLocale

/** Every step is under one lock; what is handed out to walk through is a copy. */
private class SharedMap<K : Any, V : Any>(private val held: MutableMap<K, V> = HashMap()) : MutableMap<K, V> {
    override val size get() = locked(held) { held.size }
    override val entries get() = locked(held) { HashMap(held).entries }
    override val keys get() = locked(held) { HashMap(held).keys }
    override val values get() = locked(held) { HashMap(held).values }
    override fun isEmpty() = size == 0
    override fun get(key: K) = locked(held) { held[key] }
    override fun containsKey(key: K) = locked(held) { key in held }
    override fun containsValue(value: V) = locked(held) { held.containsValue(value) }
    override fun put(key: K, value: V) = locked(held) { held.put(key, value) }
    override fun remove(key: K) = locked(held) { held.remove(key) }
    override fun putAll(from: Map<out K, V>) = locked(held) { held.putAll(from) }
    override fun clear() = locked(held) { held.clear() }
}

private class SharedSet<T : Any>(private val held: MutableSet<T> = HashSet()) : AbstractMutableSet<T>() {
    override val size get() = locked(held) { held.size }
    override fun add(element: T) = locked(held) { held.add(element) }
    override fun remove(element: T) = locked(held) { held.remove(element) }
    override fun contains(element: T) = locked(held) { element in held }
    override fun clear() = locked(held) { held.clear() }
    override fun iterator() = locked(held) { HashSet(held).iterator() }
}

actual fun <K : Any, V : Any> sharedMap(): MutableMap<K, V> = SharedMap()
actual fun <T : Any> sharedSet(): MutableSet<T> = SharedSet()
actual fun wallClock(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

@Suppress("CAST_NEVER_SUCCEEDS")
actual fun withoutMarks(text: String): String = (text as NSString).decomposedStringWithCanonicalMapping.filterNot { it in '\u0300'..'\u036f' }

actual fun languageOf(tag: String): String = when (val two = tag.replace('_', '-').substringBefore('-').lowercase()) { "iw" -> "he"; "in" -> "id"; "ji" -> "yi"; else -> two }
actual fun systemLanguageTag(): String = NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"
actual fun languageName(code: String, inTag: String): String = NSLocale(localeIdentifier = inTag).localizedStringForLanguageCode(code)?.takeUnless { it.equals(code, ignoreCase = true) }.orEmpty()

@Suppress("CAST_NEVER_SUCCEEDS")
actual fun capitalized(text: String, inTag: String): String =
    if (text.firstOrNull()?.isLowerCase() != true) text else (text.take(1) as NSString).uppercaseStringWithLocale(NSLocale(localeIdentifier = inTag)) + text.drop(1)

actual fun decimals(value: Double, places: Int, own: Boolean, signed: Boolean): String {
    var whole = 1L
    repeat(places) { whole *= 10 }
    val steps = floor(abs(value) * whole + 0.5).toLong()
    val sign = if (value < 0) "-" else if (signed) "+" else ""
    if (places == 0) return "$sign$steps"
    return "$sign${steps / whole}${if (own) NSLocale.currentLocale.decimalSeparator else "."}${(steps % whole).toString().padStart(places, '0')}"
}

actual val slowWork: CoroutineDispatcher get() = Dispatchers.IO
actual fun dayInWords(): String = NSDateFormatter().run { setLocalizedDateFormatFromTemplate("EEEEdMMMM"); stringFromDate(NSDate()) }
/** Without the letters for morning and evening, as on Windows. */
actual fun timeOfDay(): String = NSDateFormatter().run { dateStyle = NSDateFormatterNoStyle; timeStyle = NSDateFormatterShortStyle; stringFromDate(NSDate()) }.filter { it.isDigit() || it == ':' || it == '.' }.trim('.')
