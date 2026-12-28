@file:OptIn(ExperimentalForeignApi::class)

package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.desktop.signatureFile
import com.music.bitchord.locked
import com.music.bitchord.looks.PhoneFiles
import kotlin.math.abs
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.Typeface
import platform.Foundation.NSString
import platform.Foundation.precomposedStringWithCanonicalMapping

/** Brio's lyric fonts on the iPhone, by the same names and rules as on Windows: Brio's own, and copies of those the listener added. */
internal object LyricFaces {
    const val SANS = "inter"
    const val GOTHIC = "manufacturing-consent"
    private const val OWN = "own:"
    private const val MOST_BYTES = 30 * 1024 * 1024
    private val WEIGHTS = mapOf(400 to "regular", 500 to "medium", 600 to "semibold", 700 to "bold", 800 to "extrabold")
    private val loaded = HashMap<String, Typeface?>()
    private val lock = Any()

    val brio get() = BRIO_FACES
    private val folder by lazy { PhoneFiles.folder("lyric-fonts") }
    private val added by lazy { MutableStateFlow(list()) }
    val own: StateFlow<List<LyricFace>> get() = added
    fun find(id: String): LyricFace? = brio.firstOrNull { it.id == id } ?: own.value.firstOrNull { it.id == id }

    /** [id] at [weight]; Inter where it is gone or cannot be read, so there is always something to read. */
    fun typeface(id: String, weight: Int): Typeface = locked(lock) { face(id, weight) }

    private fun face(id: String, weight: Int): Typeface {
        val step = (weight / 50 * 50).coerceIn(200, 900)
        if (id == SANS) return sans(step)
        return loaded.getOrPut("$id@$step") { base(id)?.let { at(it, step) } } ?: sans(step)
    }

    private fun sans(weight: Int): Typeface {
        val nearest = WEIGHTS.keys.minBy { abs(it - weight) }
        return loaded.getOrPut("$SANS@$nearest") { read(signatureFile("fonts/inter_${WEIGHTS[nearest]}.ttf")) } ?: Typeface.makeEmpty()
    }

    private fun base(id: String): Typeface? = loaded.getOrPut(id) {
        if (id.startsWith(OWN)) read(PhoneFiles.read("$folder/${id.removePrefix(OWN)}")) else if (brio.any { it.id == id }) read(signatureFile("fonts/$id.ttf")) else null
    }

    private fun read(bytes: ByteArray?): Typeface? = bytes?.let { runCatching { FontMgr.default.makeFromData(Data.makeFromBytes(it)) }.getOrNull() }

    /** A font that carries its weights in it is set to the one asked for. */
    private fun at(face: Typeface, weight: Int): Typeface {
        val axis = face.variationAxes?.firstOrNull { it.tag == "wght" } ?: return face
        return runCatching { face.makeClone(FontVariation("wght", weight.toFloat().coerceIn(axis.minValue, axis.maxValue))) }.getOrDefault(face)
    }

    /** Whether [face] can draw every letter of [text]; signs it lacks are of no matter, a letter would leave a hole. */
    fun covers(face: Typeface, text: String): Boolean = missing(face, text) == null

    @Suppress("CAST_NEVER_SUCCEEDS")
    private fun missing(face: Typeface, text: String): Int? {
        val whole = (text as NSString).precomposedStringWithCanonicalMapping
        var at = 0
        while (at < whole.length) {
            val high = whole[at++]
            val code = if (high.isHighSurrogate() && at < whole.length && whole[at].isLowSurrogate()) 0x10000 + ((high.code - 0xD800) shl 10) + (whole[at++].code - 0xDC00) else high.code
            // Beyond the first plane only pictures are no letters.
            if ((if (code < 0x10000) high.isLetterOrDigit() else code !in 0x1F000..0x1FAFF) && face.getUTF32Glyph(code).toInt() == 0) return code
        }
        return null
    }

    /** [id], or Inter where it lacks a letter of this line: one plain word among painted ones would look like a mistake. */
    fun forLine(id: String, weight: Int, text: String): String = if (covers(typeface(id, weight), text)) id else SANS

    /** The font a whole word is drawn in: [id] where it has all its letters, else Inter, else what the phone has for that script. Never two in one word. */
    fun forWord(id: String, weight: Int, text: String): Typeface = locked(lock) {
        val wanted = face(id, weight)
        val plain = sans(weight)
        val lacks = if (covers(wanted, text)) return@locked wanted else missing(plain, text) ?: return@locked plain
        val heavy = weight >= 600
        loaded.getOrPut("letters:${lacks shr 7}@$heavy") { FontMgr.default.matchFamilyStyleCharacter(null, if (heavy) FontStyle.BOLD else FontStyle.NORMAL, null, lacks) }?.takeIf { covers(it, text) } ?: plain
    }

    // ── The listener's own ──────────────────────────────────────────────────

    sealed interface Added { class Yes(val face: LyricFace) : Added; class No(val why: String) : Added }

    /** Keeps [bytes] as a font of the listener's, or says why not. */
    fun add(called: String, bytes: ByteArray?): Added {
        if (bytes == null) return Added.No("Brio could not read that font.")
        if (bytes.size > MOST_BYTES) return Added.No("That font is larger than 30 MB.")
        val ending = called.substringAfterLast('.', "").lowercase()
        if (ending != "ttf" && ending != "otf") return Added.No("Only TTF and OTF fonts can be added.")
        val face = read(bytes)
        if (face == null || face.unitsPerEm <= 0) return Added.No("Brio could not read that font.")
        val stem = called.substringBeforeLast('.').filter { it.isLetterOrDigit() || it in " _-" }.trim().take(60).ifEmpty { "font" }
        val name = generateSequence(1) { it + 1 }.map { if (it == 1) "$stem.$ending" else "$stem $it.$ending" }.first { there -> PhoneFiles.read("$folder/$there")?.contentEquals(bytes) != false }
        if (!PhoneFiles.write("$folder/$name", bytes)) return Added.No("There is no room for that font.")
        locked(lock) { loaded.keys.removeAll { it.startsWith(OWN + name) } }
        added.value = list()
        return Added.Yes(LyricFace(OWN + name, labelOf(face, stem), FaceKind.OWN))
    }

    /** Removes Brio's copy; what wears it goes back to the presentation's own font. */
    fun remove(face: LyricFace) {
        if (!face.id.startsWith(OWN)) return
        PhoneFiles.delete("$folder/${face.id.removePrefix(OWN)}")
        locked(lock) { loaded.keys.removeAll { it.startsWith(face.id) } }
        added.value = list()
    }

    private fun list(): List<LyricFace> = PhoneFiles.names(folder).filter { it.lowercase().run { endsWith(".ttf") || endsWith(".otf") } }
        .mapNotNull { name -> read(PhoneFiles.read("$folder/$name"))?.let { LyricFace(OWN + name, labelOf(it, name.substringBeforeLast('.')), FaceKind.OWN) } }.sortedBy { it.label.lowercase() }
    private fun labelOf(face: Typeface, otherwise: String): String = runCatching { face.familyName }.getOrNull()?.trim()?.ifEmpty { null }?.take(48) ?: otherwise
}
