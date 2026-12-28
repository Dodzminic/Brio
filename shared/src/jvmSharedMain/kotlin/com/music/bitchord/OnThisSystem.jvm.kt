package com.music.bitchord

import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

actual fun nanoTime(): Long = System.nanoTime()
actual fun <T> locked(lock: Any, block: () -> T): T = synchronized(lock, block)

actual fun <K : Any, V : Any> sharedMap(): MutableMap<K, V> = ConcurrentHashMap()
actual fun <T : Any> sharedSet(): MutableSet<T> = ConcurrentHashMap.newKeySet()
actual fun wallClock(): Long = System.currentTimeMillis()
actual fun withoutMarks(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "")
private val MARKS = Regex("\\p{InCombiningDiacriticalMarks}+")

actual fun languageOf(tag: String): String = Locale.forLanguageTag(tag).language.lowercase(Locale.ROOT)
actual fun systemLanguageTag(): String = Locale.getDefault().toLanguageTag()
actual fun languageName(code: String, inTag: String): String = Locale.forLanguageTag(code).getDisplayName(Locale.forLanguageTag(inTag)).takeUnless { it.equals(code, ignoreCase = true) }.orEmpty()
actual fun capitalized(text: String, inTag: String): String = text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag(inTag)) else it.toString() }
actual fun decimals(value: Float, places: Int, own: Boolean, signed: Boolean): String =
    String.format(if (own) Locale.getDefault() else Locale.ROOT, "%${if (signed) "+" else ""}.${places}f", value)
