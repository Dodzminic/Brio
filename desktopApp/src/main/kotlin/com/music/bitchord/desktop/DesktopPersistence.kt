package com.music.bitchord.desktop

import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID
import java.util.prefs.Preferences

/** Small OS-backed store for desktop state; no Android Context is required. */
class DesktopPersistence(
    // A test passes its own node, so it never touches the listener's saved data.
    internal val preferences: Preferences = Preferences.userRoot().node(DesktopDataHome.PREFS_NODE),
) {
    private val sourceJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun likedIds(): Set<String> = readLines(KEY_LIKED_IDS).toSet()

    fun saveLikedIds(ids: Set<String>) = writeLines(KEY_LIKED_IDS, ids.toList())

    /** Thumbed-down tracks. */
    fun dislikedIds(): Set<String> = readLines(KEY_DISLIKED_IDS).toSet()

    fun saveDislikedIds(ids: Set<String>) = writeLines(KEY_DISLIKED_IDS, ids.toList())

    /** Every lyric database, in the order they are asked. */
    fun lyricsSourceOrder(): List<String> =
        // The phone's rule for a saved order meeting a newer build: hidden sources drop out, a new
        // one slots in beside its declared neighbour.
        LyricsSource.ordered(readNames(DesktopLyricsClient.KEY_LYRICS_ORDER).mapNotNull(::lyricsSourceNamed))
            .map { it.label }

    fun saveLyricsSourceOrder(names: List<String>) =
        saveString(DesktopLyricsClient.KEY_LYRICS_ORDER, names.joinToString(","))

    /** The ticked sources. */
    fun lyricsEnabledSources(): Set<String> {
        val known = DesktopLyricsClient.sources.map { it.name }
        val stored = string(DesktopLyricsClient.KEY_LYRICS_SOURCES, UNSET)
        if (stored == UNSET) return known.toSet()
        val ticked = stored.split(',').map(String::trim).filter(String::isNotBlank).toSet()
        val offered = readNames(DesktopLyricsClient.KEY_LYRICS_SOURCES_SEEN).toSet()
        return ticked + known.filterNot { it in offered }
    }

    fun saveLyricsEnabledSources(names: Set<String>) {
        saveString(DesktopLyricsClient.KEY_LYRICS_SOURCES, names.joinToString(","))
        // Whatever was on screen when this was saved has now been offered, so a source left
        // unticked here is a decision rather than an omission.
        saveString(
            DesktopLyricsClient.KEY_LYRICS_SOURCES_SEEN,
            DesktopLyricsClient.sources.joinToString(",") { it.name },
        )
    }

    private fun readNames(key: String): List<String> =
        string(key, "").split(',').map(String::trim).filter(String::isNotBlank)

    /**
     * Distinguishes "never chosen" from "chosen to be empty", which a plain blank string cannot.
     */
    private val UNSET = "\u0000unset"

    fun history(): List<Song> = readSongs(KEY_HISTORY)

    fun saveHistory(songs: List<Song>) = writeSongs(KEY_HISTORY, songs.take(MAX_HISTORY))

    fun queue(): List<Song> = readSongs(KEY_QUEUE)

    fun saveQueue(songs: List<Song>) = writeSongs(KEY_QUEUE, songs.take(MAX_QUEUE))

    /** Tracks pinned to YouTube's own upload — see [DesktopOriginalVersion]. */
    internal fun originalVersionIds(): Set<String> = readLines(KEY_ORIGINAL_VERSIONS).toSet()

    internal fun saveOriginalVersionIds(ids: Set<String>) = writeLines(KEY_ORIGINAL_VERSIONS, ids.toList())

    fun downloads(): List<Song> = readSongs(KEY_DOWNLOADS)

    fun saveDownloads(songs: List<Song>) =
        writeLines(KEY_DOWNLOADS, songs.map(::encodeSong) + unreadable(KEY_DOWNLOADS) { decodeSong(it) != null })

    fun playlists(): List<DesktopPlaylist> = readLines(KEY_PLAYLISTS).mapNotNull(::decodePlaylist)

    /**
     * Saves [playlists], keeping any stored playlist this version could not read: a damaged or newer
     * entry is carried along instead of being lost on the next save. The value being replaced is kept
     * as [KEY_PLAYLISTS_BACKUP], the last-known-good copy to recover from.
     */
    fun savePlaylists(playlists: List<DesktopPlaylist>): Boolean {
        val kept = unreadable(KEY_PLAYLISTS) { decodePlaylist(it) != null }
        DesktopPreferenceChunks.read(preferences, KEY_PLAYLISTS)?.let {
            DesktopPreferenceChunks.write(preferences, KEY_PLAYLISTS_BACKUP, it)
        }
        return writeLines(KEY_PLAYLISTS, playlists.map(DesktopPlaylist::toPreferenceLine) + kept)
    }

    /** Stored lines under [key] that [readable] rejects; logged, since they are kept rather than shown. */
    private fun unreadable(key: String, readable: (String) -> Boolean): List<String> =
        readLines(key).filterNot(readable).also {
            if (it.isNotEmpty()) DesktopTrackLog.log("data: kept ${it.size} unreadable $key entries instead of dropping them")
        }

    fun boolean(key: String, default: Boolean): Boolean = preferences.getBoolean(key, default)

    fun saveBoolean(key: String, value: Boolean) = preferences.putBoolean(key, value)

    fun int(key: String, default: Int): Int = preferences.getInt(key, default)

    fun saveInt(key: String, value: Int) = preferences.putInt(key, value)

    fun float(key: String, default: Float): Float = preferences.getFloat(key, default)

    fun saveFloat(key: String, value: Float) = preferences.putFloat(key, value)

    fun remove(key: String) = preferences.remove(key)

    fun sourceEnabled(sourceId: String): Boolean = boolean("source_${sourceId}_enabled", true)

    fun saveSourceEnabled(sourceId: String, enabled: Boolean) =
        saveBoolean("source_${sourceId}_enabled", enabled)

    /** The source list is the desktop equivalent of Android's encrypted SourceRegistry state. */
    internal fun sourceConfigs(): List<DesktopSourceConfig> {
        val protected = DesktopPreferenceChunks.read(preferences, KEY_SOURCE_CONFIGS_PROTECTED)
        val legacy = DesktopPreferenceChunks.read(preferences, KEY_SOURCE_CONFIGS)
        val value = protected ?: legacy
        val stored = value?.let(::decodeSources)
        // Something is stored and could not be read.
        if (value != null && stored == null) {
            DesktopTrackLog.log("stored sources could not be read; leaving them untouched")
            return listOf(
                DesktopSourceConfig("jiosaavn", DesktopSourceKind.JIOSAAVN, enabled = sourceEnabled("jiosaavn")),
                DesktopSourceConfig("youtube", DesktopSourceKind.YOUTUBE),
            )
        }
        // A build-seeded module index is no longer carried, and the one this app used to ship has
        // been withdrawn — it answers HTTP 404 now.
        val readable = stored ?: migrateLegacySources()
        // A list set aside while it could not be read comes back once it can be, without undoing newer choices.
        val setAside = DesktopPreferenceChunks.read(preferences, KEY_SOURCE_CONFIGS_UNREADABLE)?.let(::decodeSources)
        val initial = (readable + setAside.orEmpty().filter { old -> old.isUserAdded && readable.none { it.id == old.id } })
            .filterNot { it.kind == DesktopSourceKind.MODULE }
        val withBuiltIns = withPersonal(initial).toMutableList().apply {
            if (none { it.kind == DesktopSourceKind.JIOSAAVN }) {
                add(
                    DesktopSourceConfig(
                        "jiosaavn",
                        DesktopSourceKind.JIOSAAVN,
                        enabled = sourceEnabled("jiosaavn"),
                    ),
                )
            }
            if (none { it.kind == DesktopSourceKind.YOUTUBE }) {
                add(DesktopSourceConfig("youtube", DesktopSourceKind.YOUTUBE))
            }
        }

        // YouTube remains the non-removable catalogue fallback, matching the Android source
        // registry.
        val normalized = withBuiltIns.map {
            if (it.kind == DesktopSourceKind.YOUTUBE && !it.enabled) it.copy(enabled = true) else it
        }.inSourceOrder()
        // Built-in defaults alone are never written: a read that comes back empty must not save
        // over a list that holds the user's own sources.
        val worthSaving = protected != null || legacy != null || initial.isNotEmpty()
        if (worthSaving &&
            (stored == null || normalized.filterNot { it.kind.personal } != stored || (DesktopPlatform.isWindows && protected == null))
        ) {
            saveSourceConfigs(normalized)
            if (DesktopPlatform.isWindows && stored == null) {
                DesktopPreferenceChunks.remove(preferences, KEY_MODULE_INDEX_URL)
            }
        }
        if (setAside != null) DesktopPreferenceChunks.remove(preferences, KEY_SOURCE_CONFIGS_UNREADABLE)
        return normalized
    }

    /** A stored list, sealed by Windows or plain, or null when it cannot be read. */
    private fun decodeSources(value: String): List<DesktopSourceConfig>? = runCatching {
        sourceJson.decodeFromString<List<DesktopSourceConfig>>(opened(value))
    }.getOrNull()

    private fun opened(value: String): String = runCatching { Base64.getDecoder().decode(value) }.getOrNull()
        ?.let(DesktopWindowsCrypto::unprotect)
        ?.toString(StandardCharsets.UTF_8)
        ?: value

    /** A personal source and its place among the ones the listener added. */
    @Serializable
    private class PersonalSource(val at: Int, val source: DesktopSourceConfig)

    private fun decodePersonal(value: String): List<PersonalSource>? =
        runCatching { sourceJson.decodeFromString<List<PersonalSource>>(opened(value)) }.getOrNull()

    /** [configs] with the personal sources put back where the listener had them. */
    private fun withPersonal(configs: List<DesktopSourceConfig>): List<DesktopSourceConfig> {
        val personal = DesktopPreferenceChunks.read(preferences, KEY_PERSONAL_SOURCES)?.let(::decodePersonal).orEmpty()
        if (personal.isEmpty()) return configs
        val added = configs.filter { it.isUserAdded }.toMutableList()
        personal.sortedBy { it.at }.forEach { added.add(it.at.coerceIn(0, added.size), it.source) }
        return added + configs.filterNot { it.isUserAdded }
    }

    private fun savePersonal(configs: List<DesktopSourceConfig>) {
        val stored = DesktopPreferenceChunks.read(preferences, KEY_PERSONAL_SOURCES)
        val personal = configs.inSourceOrder().filter { it.isUserAdded }.mapIndexed(::PersonalSource).filter { it.source.kind.personal }
        if (stored == null && personal.isEmpty()) return
        // As with the main list: one that cannot be read is set aside, never written over.
        if (stored != null && decodePersonal(stored) == null) DesktopPreferenceChunks.write(preferences, "${KEY_PERSONAL_SOURCES}_unreadable", stored)
        val raw = sourceJson.encodeToString(personal)
        DesktopPreferenceChunks.write(preferences, KEY_PERSONAL_SOURCES, if (DesktopPlatform.isWindows) sealed(raw) else raw)
    }

    private fun sealed(raw: String): String = Base64.getEncoder().encodeToString(
        DesktopWindowsCrypto.protect(raw.toByteArray(StandardCharsets.UTF_8)) ?: error("Windows could not protect the configured source credentials"),
    )

    /** Saves [configs]. A stored list that cannot be read is set aside first instead of being written over. */
    internal fun saveSourceConfigs(configs: List<DesktopSourceConfig>) {
        (DesktopPreferenceChunks.read(preferences, KEY_SOURCE_CONFIGS_PROTECTED) ?: DesktopPreferenceChunks.read(preferences, KEY_SOURCE_CONFIGS))
            ?.takeIf { decodeSources(it) == null }
            ?.let {
                DesktopPreferenceChunks.write(preferences, KEY_SOURCE_CONFIGS_UNREADABLE, it)
                DesktopTrackLog.log("data: kept the unreadable sources instead of writing over them")
            }
        savePersonal(configs)
        val normalized = configs.filterNot { it.kind.personal }.map { config ->
            if (config.kind == DesktopSourceKind.ADDON) {
                config.copy(baseUrl = DesktopAddonClient.normalizeBase(config.baseUrl))
            } else {
                config
            }
        }
        val raw = sourceJson.encodeToString(normalized)
        if (DesktopPlatform.isWindows) {
            DesktopPreferenceChunks.write(preferences, KEY_SOURCE_CONFIGS_PROTECTED, sealed(raw))
            DesktopPreferenceChunks.remove(preferences, KEY_SOURCE_CONFIGS)
        } else {
            DesktopPreferenceChunks.write(preferences, KEY_SOURCE_CONFIGS, raw)
        }
    }

    /** The stream ceiling in force. */
    internal fun audioQuality(): DesktopAudioQuality =
        DesktopAudioQuality.stored(
            preferences.get(KEY_AUDIO_QUALITY, null),
            hasFourRungs = preferences.getBoolean(KEY_AUDIO_QUALITY_RUNGS, false),
        )

    internal fun saveAudioQuality(value: DesktopAudioQuality) {
        preferences.put(KEY_AUDIO_QUALITY, value.name)
        preferences.putBoolean(KEY_AUDIO_QUALITY_RUNGS, true)
        runCatching { preferences.flush() }
    }

    fun string(key: String, default: String = ""): String =
        DesktopPreferenceChunks.read(preferences, key) ?: default

    /** Null when nothing was ever saved, so an older key can stand in. */
    fun saved(key: String): String? = DesktopPreferenceChunks.read(preferences, key)

    fun saveString(key: String, value: String) {
        DesktopPreferenceChunks.write(preferences, key, value)
    }

    /** The single module URL older desktop builds stored, as a source entry. */
    private fun migrateLegacySources(): List<DesktopSourceConfig> {
        val legacyUrl = string(KEY_MODULE_INDEX_URL).trim()
        if (legacyUrl.isBlank()) return emptyList()
        return listOf(
            DesktopSourceConfig(
                id = "custom-module",
                kind = DesktopSourceKind.CUSTOM_MODULE,
                baseUrl = legacyUrl,
                enabled = sourceEnabled("module"),
            ),
        )
    }

    private fun readSongs(key: String): List<Song> = readLines(key).mapNotNull(::decodeSong)

    private fun writeSongs(key: String, songs: List<Song>) =
        writeLines(key, songs.map(::encodeSong))

    private fun readLines(key: String): List<String> =
        DesktopPreferenceChunks.read(preferences, key).orEmpty()
            .split('\n')
            .filter(String::isNotBlank)

    private fun writeLines(key: String, lines: List<String>) =
        DesktopPreferenceChunks.write(preferences, key, lines.joinToString("\n"))

    private fun encodeSong(song: Song): String = SongLine.encode(song)

    private fun decodeSong(value: String): Song? = SongLine.decode(value)

    private fun decodePlaylist(value: String): DesktopPlaylist? {
        val fields = value.split(PLAYLIST_DELIMITER)
        if (fields.size < 3) return null
        val id = decode(fields[0]).ifBlank { return null }
        val title = decode(fields[1]).ifBlank { return null }
        // A song this version cannot read stays in the line as it was, so the next save keeps it.
        val (songs, unreadable) = fields[2].split(SONG_DELIMITER).filter(String::isNotBlank)
            .map { it to decodeSong(it) }.partition { it.second != null }
        return DesktopPlaylist(id, title, songs.map { it.second!! }, unreadable.map { it.first })
    }

    private fun decode(value: String): String =
        runCatching { String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8) }.getOrDefault("")

    private companion object {
        const val KEY_LIKED_IDS = "liked_ids"
        const val KEY_DISLIKED_IDS = "disliked_ids"
        const val KEY_HISTORY = "history"
        const val KEY_QUEUE = "queue"
        const val KEY_DOWNLOADS = "downloads"
        const val KEY_PLAYLISTS = "playlists"
        const val KEY_PLAYLISTS_BACKUP = "playlists_backup"
        const val KEY_MODULE_INDEX_URL = "module_index_url"
        private const val KEY_ORIGINAL_VERSIONS = "original_versions"
        private const val KEY_AUDIO_QUALITY = "audio_quality"
        private const val KEY_AUDIO_QUALITY_RUNGS = "audio_quality_rungs"
        const val KEY_SOURCE_CONFIGS = "source_configs"
        const val KEY_SOURCE_CONFIGS_PROTECTED = "source_configs_dpapi_v1"
        /** Navidrome and Jamendo: apart, because an older Brio could not read a list that held them. */
        const val KEY_PERSONAL_SOURCES = "source_configs_personal_v1"
        const val KEY_SOURCE_CONFIGS_UNREADABLE = "source_configs_unreadable"
        const val MAX_HISTORY = 100
        const val MAX_QUEUE = 200
        const val PLAYLIST_DELIMITER = "#"
        const val SONG_DELIMITER = ";"
    }
}

/** A song as one line of text, the way everything saved here keeps it. */
internal object SongLine {
    fun encode(song: Song): String = listOf(
        song.videoId,
        song.title,
        song.artist,
        song.thumbnailUrl.orEmpty(),
        song.durationText.orEmpty(),
        song.artistId.orEmpty(),
        song.albumId.orEmpty(),
        song.albumName.orEmpty(),
        song.localUri.orEmpty(),
        song.localPath.orEmpty(),
        song.isVideo.toString(),
        song.isVideoOrigin.toString(),
        song.setVideoId.orEmpty(),
        song.fromAutoplay.toString(),
        song.localDateAddedSeconds?.toString().orEmpty(),
        song.localDateModifiedSeconds?.toString().orEmpty(),
        song.sourceQuality.orEmpty(),
        song.isExplicit?.toString().orEmpty(),
    ).joinToString("|", transform = ::field)

    fun decode(value: String): Song? {
        val fields = value.split("|").map(::text)
        if (fields.size < 10 || fields[0].isBlank()) return null
        val isVideo = fields.getOrNull(10)?.toBooleanStrictOrNull() ?: false
        return Song(
            videoId = fields[0],
            title = fields[1],
            artist = fields[2],
            thumbnailUrl = fields[3].ifBlank { null },
            durationText = fields[4].ifBlank { null },
            artistId = fields[5].ifBlank { null },
            albumId = fields[6].ifBlank { null },
            albumName = fields[7].ifBlank { null },
            localUri = fields[8].ifBlank { null },
            localPath = fields[9].ifBlank { null },
            isVideo = isVideo,
            isVideoOrigin = fields.getOrNull(11)?.toBooleanStrictOrNull() ?: isVideo,
            setVideoId = fields.getOrNull(12)?.ifBlank { null },
            fromAutoplay = fields.getOrNull(13)?.toBooleanStrictOrNull() ?: false,
            localDateAddedSeconds = fields.getOrNull(14)?.toLongOrNull(),
            localDateModifiedSeconds = fields.getOrNull(15)?.toLongOrNull(),
            sourceQuality = fields.getOrNull(16)?.ifBlank { null },
            isExplicit = fields.getOrNull(17)?.toBooleanStrictOrNull(),
        )
    }

    private fun field(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(StandardCharsets.UTF_8))

    private fun text(value: String): String =
        runCatching { String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8) }.getOrDefault("")
}

data class DesktopPlaylist(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val songs: List<Song> = emptyList(),
    /** Saved songs this version could not read, written back unchanged instead of being lost. */
    val unreadableSongs: List<String> = emptyList(),
)

private fun DesktopPlaylist.toPreferenceLine(): String = listOf(
    Base64.getUrlEncoder().withoutPadding().encodeToString(id.toByteArray(StandardCharsets.UTF_8)),
    Base64.getUrlEncoder().withoutPadding().encodeToString(title.toByteArray(StandardCharsets.UTF_8)),
    (songs.map { song ->
        listOf(
            song.videoId,
            song.title,
            song.artist,
            song.thumbnailUrl.orEmpty(),
            song.durationText.orEmpty(),
            song.artistId.orEmpty(),
            song.albumId.orEmpty(),
            song.albumName.orEmpty(),
            song.localUri.orEmpty(),
            song.localPath.orEmpty(),
            song.isVideo.toString(),
            song.isVideoOrigin.toString(),
            song.setVideoId.orEmpty(),
            song.fromAutoplay.toString(),
            song.localDateAddedSeconds?.toString().orEmpty(),
            song.localDateModifiedSeconds?.toString().orEmpty(),
            song.sourceQuality.orEmpty(),
            song.isExplicit?.toString().orEmpty(),
        ).joinToString("|", transform = { field ->
            Base64.getUrlEncoder().withoutPadding().encodeToString(field.toByteArray(StandardCharsets.UTF_8))
        })
    } + unreadableSongs).joinToString(";"),
).joinToString("#")
