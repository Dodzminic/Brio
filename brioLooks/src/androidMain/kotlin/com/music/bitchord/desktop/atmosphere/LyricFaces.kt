package com.music.bitchord.desktop.atmosphere

import android.net.Uri
import android.provider.OpenableColumns
import com.music.bitchord.desktop.Android
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import android.content.res.AssetManager
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.text.TextRunShaper
import android.os.Build
import androidx.annotation.RequiresApi

/** Brio's lyric fonts on Android, by the same names and rules as on Windows: Brio's own, and copies of those the listener added. */
internal object LyricFaces {
    const val SANS = "inter"
    const val GOTHIC = "manufacturing-consent"
    /** Set once when the app starts. */
    lateinit var assets: AssetManager
    private const val OWN = "own:"
    private const val MOST_BYTES = 30 * 1024 * 1024
    private val inter = mapOf(400 to "regular", 500 to "medium", 600 to "semibold", 700 to "bold", 800 to "extrabold")
    private val loaded = HashMap<String, Typeface?>()

    val brio get() = BRIO_FACES
    private val added by lazy { MutableStateFlow(list()) }
    val own: StateFlow<List<LyricFace>> get() = added
    fun find(id: String): LyricFace? = brio.firstOrNull { it.id == id } ?: own.value.firstOrNull { it.id == id }

    fun typeface(id: String, weight: Int): Typeface {
        if (id == SANS) return sans(weight)
        val step = (weight / 50 * 50).coerceIn(200, 900)
        return loaded.getOrPut("$id@$step") { if (id.startsWith(OWN)) runCatching { at(File(home(), id.removePrefix(OWN)), step) }.getOrNull() else read("fonts/$id.ttf", step) } ?: sans(weight)
    }

    private fun sans(weight: Int): Typeface {
        val nearest = inter.keys.minBy { kotlin.math.abs(it - weight) }
        return loaded.getOrPut("$SANS@$nearest") { read("fonts/inter_${inter[nearest]}.ttf", null) } ?: Typeface.SANS_SERIF
    }

    /** A font that carries its weights in it is set to the one asked for; the others ignore it. */
    private fun read(path: String, weight: Int?): Typeface? = runCatching { Typeface.Builder(assets, path).apply { if (weight != null) setFontVariationSettings("'wght' $weight") }.build() }.getOrNull()

    fun forLine(id: String, weight: Int, text: String): String = if (whole(typeface(id, weight), text, own = true)) id else SANS

    /** Never two fonts in one word: [id] if it has every letter, else Inter, which Android helps out with its own where it must. */
    fun forWord(id: String, weight: Int, text: String): Typeface = typeface(id, weight).let { if (id == SANS || whole(it, text, own = true)) it else sans(weight) }

    /** Whether every letter of [text] comes from one font, and with [own] from [face] itself. shortcut: always yes below Android 12, which cannot say. */
    fun whole(face: Typeface, text: String, own: Boolean): Boolean = Build.VERSION.SDK_INT < 31 || fontsOf(face, text.filter(Char::isLetterOrDigit)).let { used -> used.size <= 1 && (!own || used.isEmpty() || used == fontsOf(face, "a")) }

    @RequiresApi(31)
    private fun fontsOf(face: Typeface, text: String): Set<Font> {
        if (text.isEmpty()) return emptySet()
        val glyphs = TextRunShaper.shapeTextRun(text, 0, text.length, 0, text.length, 0f, 0f, false, Paint().apply { typeface = face; textSize = 40f })
        return (0 until glyphs.glyphCount()).mapTo(HashSet()) { glyphs.getFont(it) }
    }

    // ── The listener's own ──────────────────────────────────────────────────

    sealed interface Added { class Yes(val face: LyricFace) : Added; class No(val why: String) : Added }

    /** Copies the font at [uri] to Brio's own folder and lists it. The file itself is only read. */
    fun add(uri: Uri): Added = runCatching {
        val from = Android.app.contentResolver
        val called = from.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
        val bytes = from.openInputStream(uri)?.use { it.readAtMost(MOST_BYTES) } ?: return Added.No("That font is larger than 30 MB.")
        keep(bytes, called)
    }.getOrElse { Added.No("Brio could not read that font.") }

    /** [bytes] as a font of the listener's, or why not. Told by what it begins with, not by its name. */
    internal fun keep(bytes: ByteArray, called: String, into: File = home()): Added {
        val ending = endingOf(bytes) ?: return Added.No("Only TTF and OTF fonts can be added.")
        val stem = called.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(60).ifEmpty { "font" }
        into.mkdirs()
        val file = generateSequence(1) { it + 1 }.map { File(into, if (it == 1) "$stem.$ending" else "$stem $it.$ending") }.first { !it.exists() || it.length() == bytes.size.toLong() && it.readBytes().contentEquals(bytes) }
        val fresh = !file.exists()
        file.writeBytes(bytes)
        if (at(file, 400) == null) { if (fresh) file.delete(); return Added.No("Brio could not read that font.") }
        synchronized(this) { loaded.keys.removeAll { it.startsWith(OWN + file.name) } }
        added.value = list()
        return Added.Yes(LyricFace(OWN + file.name, file.nameWithoutExtension, FaceKind.OWN))
    }

    /** Removes Brio's copy; what wears it goes back to the presentation's own font. */
    fun remove(face: LyricFace) {
        if (!face.id.startsWith(OWN)) return
        File(home(), face.id.removePrefix(OWN)).delete()
        synchronized(this) { loaded.keys.removeAll { it.startsWith(face.id) } }
        added.value = list()
    }

    private fun list(): List<LyricFace> = home().listFiles().orEmpty().filter { it.extension.lowercase() in setOf("ttf", "otf") }.sortedBy { it.name.lowercase() }.map { LyricFace(OWN + it.name, it.nameWithoutExtension, FaceKind.OWN) }
    private fun home() = File(Android.app.filesDir, "lyric-fonts")
    private fun at(file: File, weight: Int): Typeface? = Typeface.Builder(file).setFontVariationSettings("'wght' $weight").build()
}

/** "ttf" or "otf" by a file's first four bytes, or null for anything else. */
internal fun endingOf(bytes: ByteArray): String? = when {
    bytes.size < 12 -> null
    bytes[0].toInt() == 0 && bytes[1].toInt() == 1 && bytes[2].toInt() == 0 && bytes[3].toInt() == 0 -> "ttf"
    String(bytes, 0, 4, Charsets.ISO_8859_1) == "true" -> "ttf"
    String(bytes, 0, 4, Charsets.ISO_8859_1) == "OTTO" -> "otf"
    else -> null
}

/** Everything in the stream, or null as soon as it is more than [most]. */
private fun InputStream.readAtMost(most: Int): ByteArray? {
    val out = ByteArrayOutputStream(); val part = ByteArray(64 * 1024)
    while (true) { val got = read(part); if (got < 0) return out.toByteArray(); if (out.size() + got > most) return null; out.write(part, 0, got) }
}
