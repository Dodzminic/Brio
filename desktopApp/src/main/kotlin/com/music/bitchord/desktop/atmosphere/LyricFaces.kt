package com.music.bitchord.desktop.atmosphere

import com.music.bitchord.desktop.DesktopDataHome
import com.music.bitchord.desktop.DesktopTrackLog
import java.nio.file.Files
import java.nio.file.Path
import java.text.Normalizer
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.Typeface

internal enum class FaceKind(val label: String) {
    SANS("Modern sans"), SERIF("Elegant serif"), GOTHIC("Gothic and blackletter"), METAL("Heavy metal"), CONDENSED("Condensed"), HAND("Handwritten"),
    VINTAGE("Vintage"), MONO("Digital and monospace"), PUNK("Punk and grunge"), OWN("My fonts"),
}

/** One font the lyrics can wear. [id] is what a preset remembers. */
internal class LyricFace(val id: String, val label: String, val kind: FaceKind)

/**
 * The fonts for lyrics: Brio's own, which come with it under free licences (see resources/lyricfonts), and any the
 * listener added. Added ones are copies in Brio's own folder, so the file they came from can go.
 */
internal object LyricFaces {
    const val SANS = "inter"
    const val GOTHIC = "manufacturing-consent"
    private const val OWN = "own:"
    private const val MOST_BYTES = 30L * 1024 * 1024
    private val WEIGHTS = mapOf(400 to "regular", 500 to "medium", 600 to "semibold", 700 to "bold", 800 to "extrabold")

    val brio = listOf(
        LyricFace(SANS, "Inter", FaceKind.SANS),
        LyricFace("playfair-display", "Playfair Display", FaceKind.SERIF),
        LyricFace(GOTHIC, "Manufacturing Consent", FaceKind.GOTHIC),
        LyricFace("grenze-gotisch", "Grenze Gotisch", FaceKind.GOTHIC),
        LyricFace("pirata-one", "Pirata One", FaceKind.GOTHIC),
        LyricFace("metal-mania", "Metal Mania", FaceKind.METAL),
        LyricFace("anton", "Anton", FaceKind.CONDENSED),
        LyricFace("caveat", "Caveat", FaceKind.HAND),
        LyricFace("limelight", "Limelight", FaceKind.VINTAGE),
        LyricFace("righteous", "Righteous", FaceKind.VINTAGE),
        LyricFace("share-tech-mono", "Share Tech Mono", FaceKind.MONO),
        LyricFace("permanent-marker", "Permanent Marker", FaceKind.PUNK),
    )

    private val added by lazy { MutableStateFlow(list(home())) }
    val own: StateFlow<List<LyricFace>> get() = added
    fun find(id: String): LyricFace? = brio.firstOrNull { it.id == id } ?: own.value.firstOrNull { it.id == id }

    private val loaded = HashMap<String, Typeface?>()

    /** [id] at [weight]; Inter where it is gone or cannot be read, so there is always something to read. */
    @Synchronized
    fun typeface(id: String, weight: Int): Typeface {
        val step = (weight / 50 * 50).coerceIn(200, 900)
        if (id == SANS) return sans(step)
        return loaded.getOrPut("$id@$step") { base(id)?.let { at(it, step) } } ?: sans(step)
    }

    private fun sans(weight: Int): Typeface {
        val nearest = WEIGHTS.keys.minBy { abs(it - weight) }
        return loaded.getOrPut("$SANS@$nearest") { resource("composeResources/bitchord.desktopapp.generated.resources/font/inter_${WEIGHTS[nearest]}.ttf") } ?: Typeface.makeEmpty()
    }

    private fun base(id: String): Typeface? = loaded.getOrPut(id) {
        if (id.startsWith(OWN)) runCatching { read(home().resolve(id.removePrefix(OWN))) }.getOrNull() else if (brio.any { it.id == id }) resource("lyricfonts/$id.ttf") else null
    }

    private fun resource(path: String): Typeface? = runCatching {
        LyricFaces::class.java.classLoader.getResourceAsStream(path)!!.use { it.readBytes() }.let { FontMgr.default.makeFromData(Data.makeFromBytes(it)) }
    }.onFailure { DesktopTrackLog.log("lyric fonts: $path could not be read (${it.message})") }.getOrNull()

    /** A font that carries its weights in it is set to the one asked for. */
    private fun at(face: Typeface, weight: Int): Typeface {
        val axis = face.variationAxes?.firstOrNull { it.tag == "wght" } ?: return face
        return runCatching { face.makeClone(FontVariation("wght", weight.toFloat().coerceIn(axis.minValue, axis.maxValue))) }.getOrDefault(face)
    }

    /** Whether [face] can draw every letter of [text]; signs it lacks are of no matter, a letter would leave a hole. */
    fun covers(face: Typeface, text: String): Boolean = missing(face, text) == null
    private fun missing(face: Typeface, text: String): Int? = Normalizer.normalize(text, Normalizer.Form.NFC).codePoints().filter { Character.isLetterOrDigit(it) && face.getUTF32Glyph(it).toInt() == 0 }.findFirst().let { if (it.isPresent) it.asInt else null }

    /** [id], or Inter where it lacks a letter of this line: one plain word among painted ones would look like a mistake. */
    fun forLine(id: String, weight: Int, text: String): String = if (covers(typeface(id, weight), text)) id else SANS

    /** The font a whole word is drawn in: [id] where it has all its letters, else Inter, else what Windows has for that script. Never two in one word. */
    @Synchronized
    fun forWord(id: String, weight: Int, text: String): Typeface {
        val wanted = typeface(id, weight)
        if (covers(wanted, text)) return wanted
        val plain = sans(weight)
        val lacks = missing(plain, text) ?: return plain
        val block = Character.UnicodeScript.of(lacks)
        return loaded.getOrPut("script:$block@${if (weight >= 600) 700 else 400}") { FontMgr.default.matchFamilyStyleCharacter(null, if (weight >= 600) FontStyle.BOLD else FontStyle.NORMAL, null, lacks) }
            ?.takeIf { covers(it, text) } ?: plain
    }

    // ── The listener's own ──────────────────────────────────────────────────

    sealed interface Added { class Yes(val face: LyricFace) : Added; class No(val why: String) : Added }

    /** Copies the font at [file] to Brio's folder and lists it. The file itself is only read. */
    fun add(file: Path, into: Path = home()): Added {
        val ending = file.fileName.toString().substringAfterLast('.', "").lowercase()
        if (ending != "ttf" && ending != "otf") return Added.No("Only TTF and OTF fonts can be added.")
        return runCatching {
            if (Files.size(file) > MOST_BYTES) return Added.No("That font is larger than 30 MB.")
            val bytes = Files.readAllBytes(file)
            val face = FontMgr.default.makeFromData(Data.makeFromBytes(bytes))
            if (face == null || face.unitsPerEm <= 0) return Added.No("Brio could not read that font.")
            Files.createDirectories(into)
            val stem = file.fileName.toString().substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(60).ifEmpty { "font" }
            val name = generateSequence(1) { it + 1 }.map { if (it == 1) "$stem.$ending" else "$stem $it.$ending" }
                .first { val there = into.resolve(it); !Files.exists(there) || Files.size(there) == bytes.size.toLong() && Files.readAllBytes(there).contentEquals(bytes) }
            Files.write(into.resolve(name), bytes)
            synchronized(this) { loaded.keys.removeAll { it.startsWith(OWN + name) } }
            if (into == home()) added.value = list(into)
            Added.Yes(LyricFace(OWN + name, labelOf(face, stem), FaceKind.OWN))
        }.getOrElse { DesktopTrackLog.log("lyric fonts: not added (${it::class.simpleName})"); Added.No("Brio could not read that font.") }
    }

    /** Removes Brio's copy; what wears it goes back to the presentation's own font. */
    fun remove(face: LyricFace) {
        if (!face.id.startsWith(OWN)) return
        runCatching { Files.deleteIfExists(home().resolve(face.id.removePrefix(OWN))) }.onFailure { DesktopTrackLog.log("lyric fonts: could not be removed (${it::class.simpleName})") }
        synchronized(this) { loaded.keys.removeAll { it.startsWith(face.id) } }
        added.value = list(home())
    }

    internal fun list(folder: Path): List<LyricFace> = runCatching {
        if (!Files.isDirectory(folder)) return emptyList()
        Files.list(folder).use { all -> all.filter { it.toString().lowercase().let { name -> name.endsWith(".ttf") || name.endsWith(".otf") } }.toList() }
            .mapNotNull { path -> runCatching { read(path) }.getOrNull()?.let { LyricFace(OWN + path.fileName, labelOf(it, path.fileName.toString().substringBeforeLast('.')), FaceKind.OWN) } }
            .sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())

    private fun read(path: Path): Typeface? = FontMgr.default.makeFromData(Data.makeFromBytes(Files.readAllBytes(path)))
    private fun labelOf(face: Typeface, otherwise: String): String = runCatching { face.familyName }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.take(48) ?: otherwise
    private fun home(): Path = Path.of(System.getenv("XDG_DATA_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.local/share", DesktopDataHome.FOLDER, "lyric-fonts")
}
