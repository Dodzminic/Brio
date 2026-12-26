package com.music.bitchord.desktop

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/**
 * What is left of module sources: recognising one, and reading the ids of songs saved from them.
 * They were JavaScript sent by a server, and Brio no longer runs code from a server. The entries
 * themselves stay in the listener's list until the listener removes them.
 */
internal object DesktopModuleSource {
    private const val TRACK_PREFIX = "module:"
    private const val SEPARATOR = "::"
    internal const val LOSSLESS = "LOSSLESS"
    internal const val DOLBY = "DOLBY"
    private const val HIGH = "HIGH"
    private const val LOW = "LOW"
    private val EXCLUDED_CATEGORIES = setOf("category:artworks", "category:testing")

    internal data class ModuleTrackRef(
        val sourceId: String?,
        val moduleId: String,
        val trackId: String,
    )

    /** How many modules an index document lists. */
    internal fun countModules(index: JsonObject): Int = index.entries
        .filter { it.key.startsWith("category:") && it.key !in EXCLUDED_CATEGORIES }
        .flatMap { it.value as? JsonArray ?: emptyList() }
        .mapNotNull { module ->
            val fields = module as? JsonObject ?: return@mapNotNull null
            fun text(key: String) = runCatching { fields[key]?.jsonPrimitive?.contentOrNull }.getOrNull()?.takeIf(String::isNotBlank)
            text("id").takeIf { text("download") != null }
        }
        .distinct().size

    internal fun parseTrack(videoId: String): ModuleTrackRef? {
        if (!videoId.startsWith(TRACK_PREFIX)) return null
        val encoded = videoId.removePrefix(TRACK_PREFIX)
        val first = encoded.indexOf(SEPARATOR)
        if (first < 1) return null
        val firstPart = encoded.substring(0, first)
        val remainder = encoded.substring(first + SEPARATOR.length)
        val second = remainder.indexOf(SEPARATOR)
        return if (second < 1) {
            // Track ids written by the first desktop implementation omitted the source id.
            ModuleTrackRef(null, firstPart, remainder)
        } else {
            ModuleTrackRef(firstPart, remainder.substring(0, second), remainder.substring(second + SEPARATOR.length))
        }
    }

    internal fun qualityTier(text: String): String? {
        val value = text.uppercase(Locale.ROOT)
        return when {
            "ATMOS" in value || "DOLBY" in value || "EAC3" in value || "E-AC-3" in value -> DOLBY
            "LOSSLESS" in value || "FLAC" in value || "ALAC" in value ||
                "HI-RES" in value || "HIRES" in value || "24-BIT" in value -> LOSSLESS
            Regex("\\b(320|256|192)\\s*KBPS\\b").containsMatchIn(value) || "HIGH" in value -> HIGH
            Regex("\\b(64|96|128)\\s*KBPS\\b").containsMatchIn(value) || "LOW" in value -> LOW
            else -> null
        }
    }
}
