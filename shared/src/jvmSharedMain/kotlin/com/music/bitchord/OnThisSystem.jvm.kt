package com.music.bitchord

import com.music.bitchord.data.Http
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.text.Normalizer
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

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
actual fun decimals(value: Double, places: Int, own: Boolean, signed: Boolean): String =
    String.format(if (own) Locale.getDefault() else Locale.ROOT, "%${if (signed) "+" else ""}.${places}f", value)

actual val slowWork: CoroutineDispatcher get() = Dispatchers.IO
actual fun dayInWords(): String = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
actual fun timeOfDay(): String = LocalTime.now().format(DateTimeFormatter.ofPattern(if (twelveHours) "h:mm" else "HH:mm"))
private val twelveHours by lazy { runCatching { (DateFormat.getTimeInstance(DateFormat.SHORT) as SimpleDateFormat).toPattern().contains('a') }.getOrDefault(false) }

actual fun askAddress(address: String, query: List<Pair<String, String>>, agent: String): String? {
    val url = address.toHttpUrl().newBuilder().apply { query.forEach { (name, value) -> addQueryParameter(name, value) } }.build()
    return Http.client.newCall(Request.Builder().url(url).header("User-Agent", agent).build()).execute().use { if (it.isSuccessful) it.body?.string() else null }
}
