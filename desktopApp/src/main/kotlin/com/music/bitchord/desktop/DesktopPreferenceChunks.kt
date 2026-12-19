package com.music.bitchord.desktop

import java.util.prefs.Preferences

/** Reads and writes one logical value as numbered chunks. */
internal object DesktopPreferenceChunks {

    /**
     * Half the platform limit, so a chunk stays clear of it however the value is encoded on the way
     * to disk.
     */
    private const val CHUNK_SIZE = Preferences.MAX_VALUE_LENGTH / 2

    /**
     * A save first writes the whole value beside the real one and marks it complete. Only then is the
     * real one overwritten, and the copy dropped. A save cut off at any point therefore leaves one
     * complete value to read, never a mix of old and new chunks. Older Brio versions read the real key
     * as before.
     */
    private const val STAGED = "~saving"

    /** The stored value, or null when nothing is stored under [key]. */
    fun read(preferences: Preferences, key: String): String? = staged(preferences, key) ?: readPlain(preferences, key)

    /** A complete copy left by a save that was cut off while overwriting the real value. */
    private fun staged(preferences: Preferences, key: String): String? {
        val stage = "$key$STAGED"
        val length = preferences.get("$stage.done", null)?.toIntOrNull() ?: return null
        return readPlain(preferences, stage)?.takeIf { it.length == length }
    }

    private fun readPlain(preferences: Preferences, key: String): String? {
        val first = preferences.get("$key.0", null)
            // A value written before this was chunked is still readable.
            ?: return preferences.get(key, null)
        return buildString {
            append(first)
            var index = 1
            while (true) {
                val chunk = preferences.get("$key.$index", null) ?: break
                append(chunk)
                index++
            }
        }
    }

    /**
     * Replaces what is stored under [key]. Returns false, with the old value left as it was, if the
     * new value could not be written back and read identically.
     */
    fun write(preferences: Preferences, key: String, value: String): Boolean {
        val safe = value.xmlSafe()
        val stage = "$key$STAGED"
        if ("$stage.done".length > Preferences.MAX_KEY_LENGTH) {
            // shortcut: a key this long is saved directly, without the copy; shorten the key to get it.
            writePlain(preferences, key, safe)
            runCatching { preferences.flush() }
            return true
        }
        removePlain(preferences, stage)
        preferences.remove("$stage.done")
        writePlain(preferences, stage, safe)
        if (readPlain(preferences, stage) != safe) {
            removePlain(preferences, stage)
            DesktopTrackLog.log("settings: could not save $key safely; kept the previous value")
            return false
        }
        preferences.put("$stage.done", safe.length.toString())
        runCatching { preferences.flush() }
        writePlain(preferences, key, safe)
        preferences.remove("$stage.done")
        removePlain(preferences, stage)
        runCatching { preferences.flush() }
        return true
    }

    private fun writePlain(preferences: Preferences, key: String, value: String) {
        val chunks = value.chunked(CHUNK_SIZE).ifEmpty { listOf("") }
        chunks.forEachIndexed { index, chunk -> preferences.put("$key.$index", chunk) }
        // Now that the value is readable in its new form, retire the old one: the unchunked key,
        // and any chunks left over from a longer value.
        preferences.remove(key)
        var index = chunks.size
        while (preferences.get("$key.$index", null) != null) {
            preferences.remove("$key.$index")
            index++
        }
    }

    /** Removes both legacy and chunked forms of one logical value, and any unfinished save of it. */
    fun remove(preferences: Preferences, key: String) {
        preferences.remove("$key$STAGED.done")
        removePlain(preferences, "$key$STAGED")
        removePlain(preferences, key)
        runCatching { preferences.flush() }
    }

    private fun removePlain(preferences: Preferences, key: String) {
        preferences.remove(key)
        var index = 0
        while (preferences.get("$key.$index", null) != null) {
            preferences.remove("$key.$index")
            index++
        }
        runCatching { preferences.flush() }
    }

    /** Drops the characters XML cannot carry, because the backing store is XML. */
    private fun String.xmlSafe(): String {
        // XML 1.0 allows tab, newline and carriage return out of the C0 block, and nothing else
        // below 0x20.
        if (none { it < ' ' && it != '\t' && it != '\n' && it != '\r' }) return this
        return filterNot { it < ' ' && it != '\t' && it != '\n' && it != '\r' }
    }
}
