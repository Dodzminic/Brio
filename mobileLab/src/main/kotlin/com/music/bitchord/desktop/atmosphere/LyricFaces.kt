package com.music.bitchord.desktop.atmosphere

import android.content.res.AssetManager
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.text.TextRunShaper
import android.os.Build
import androidx.annotation.RequiresApi

/** Brio's lyric fonts on Android, by the same names and rules as on Windows. Adding your own is not part of the trial. */
internal object LyricFaces {
    const val SANS = "inter"
    const val GOTHIC = "manufacturing-consent"
    /** Set once when the app starts. */
    lateinit var assets: AssetManager
    private val inter = mapOf(400 to "regular", 500 to "medium", 600 to "semibold", 700 to "bold", 800 to "extrabold")
    private val loaded = HashMap<String, Typeface?>()

    fun typeface(id: String, weight: Int): Typeface {
        if (id == SANS) return sans(weight)
        val step = (weight / 50 * 50).coerceIn(200, 900)
        return loaded.getOrPut("$id@$step") { read("fonts/$id.ttf", step) } ?: sans(weight)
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
}
