package com.music.bitchord.data.spotify

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LocalPlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
) {
    val browseId: String get() = "local:playlist:$id"
}

object LocalPlaylistStore {
    private const val PREF_NAME = "bitchord_local_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"
    private const val KEY_UNREAD = "playlists_json_unread"

    private lateinit var prefs: SharedPreferences

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    const val LOCAL_IMPORTED_PREFIX = "local:playlist:sp_local_"

    @Synchronized
    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        load()
    }

    @Synchronized
    internal fun initForTesting(testPrefs: SharedPreferences) {
        prefs = testPrefs
        _playlists.value = emptyList()
        load()
    }

    fun isImportedPlaylist(browseId: String): Boolean =
        browseId.startsWith(LOCAL_IMPORTED_PREFIX) || getPlaylist(browseId) != null

    /** True while saved playlists could not be read and could not be put aside either: nothing may be written over them. */
    private var locked = false

    private fun load() {
        if (!this::prefs.isInitialized) return
        locked = false
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return
        val list = mutableListOf<LocalPlaylist>()
        val whole = runCatching {
            val jsonArray = JSONArray(raw)
            // One damaged playlist does not take the others with it.
            (0 until jsonArray.length()).count { i -> runCatching { list.add(read(jsonArray.getJSONObject(i))) }.isFailure } == 0
        }.getOrDefault(false)
        // The next save writes only what was read, so what was not is kept as it stood.
        if (!whole) locked = !prefs.edit().putString(KEY_UNREAD, raw).commit()
        _playlists.value = list
    }

    private fun read(obj: JSONObject): LocalPlaylist {
        val songsArray = obj.getJSONArray("songs")
        val songs = (0 until songsArray.length()).map { j ->
            val sObj = songsArray.getJSONObject(j)
            Song(
                videoId = sObj.optString("videoId", ""),
                title = sObj.optString("title", ""),
                artist = sObj.optString("artist", ""),
                thumbnailUrl = sObj.optString("thumbnailUrl", null).takeIf { !it.isNullOrBlank() && it != "null" },
                durationText = sObj.optString("durationText", null).takeIf { !it.isNullOrBlank() && it != "null" },
                artistId = sObj.optString("artistId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                albumId = sObj.optString("albumId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                albumName = sObj.optString("albumName", null).takeIf { !it.isNullOrBlank() && it != "null" },
                isVideo = sObj.optBoolean("isVideo", false),
            )
        }
        return LocalPlaylist(obj.getString("id"), obj.getString("title"), songs)
    }

    @Synchronized
    fun savePlaylist(title: String, songs: List<Song>): LocalPlaylist {
        val id = "sp_local_" + System.currentTimeMillis()
        val playlist = LocalPlaylist(id = id, title = title, songs = songs)
        val updated = listOf(playlist) + _playlists.value.filterNot { it.id == id }
        _playlists.value = updated
        persist(updated)
        return playlist
    }

    @Synchronized
    fun deletePlaylist(id: String) {
        val updated = _playlists.value.filterNot { it.id == id || it.browseId == id || it.id == id.removePrefix("local:playlist:") }
        _playlists.value = updated
        persist(updated)
    }

    @Synchronized
    fun renamePlaylist(id: String, newTitle: String) {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        val updated = _playlists.value.map {
            if (it.id == cleanId || it.id == id || it.browseId == id) {
                it.copy(title = newTitle)
            } else it
        }
        _playlists.value = updated
        persist(updated)
    }

    /**
     * Takes one row of [song] out of the playlist at [browseId]. The first
     * copy, when the playlist holds it twice: rows here carry no per-row id
     * to say which copy was picked, and they play the same either way.
     */
    @Synchronized
    fun removeSong(browseId: String, song: Song) {
        val updated = _playlists.value.map { playlist ->
            if (playlist.browseId != browseId) return@map playlist
            val index = playlist.songs.indexOfFirst { it.videoId == song.videoId }
            if (index < 0) playlist else playlist.copy(songs = playlist.songs.filterIndexed { i, _ -> i != index })
        }
        _playlists.value = updated
        persist(updated)
    }

    /**
     * Replaces the song order for an imported local playlist.
     *
     * When [originalSnapshot] is supplied, rejects stale saves if the playlist changed
     * concurrently while the reorder screen was open. Also verifies [reordered] preserves
     * the exact multiset of `videoId`s (including duplicate rows) so no track is ever
     * silently dropped or duplicated.
     */
    @Synchronized
    fun reorder(id: String, reordered: List<Song>, originalSnapshot: List<Song>? = null): Boolean {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        val current = _playlists.value
        val targetIndex = current.indexOfFirst { it.id == cleanId || it.id == id || it.browseId == id }
        if (targetIndex < 0) return false
        val target = current[targetIndex]
        if (originalSnapshot != null) {
            if (target.songs.size != originalSnapshot.size ||
                target.songs.indices.any { target.songs[it].videoId != originalSnapshot[it].videoId }
            ) {
                return false
            }
        }
        if (reordered.size != target.songs.size) return false
        if (target.songs.groupingBy { it.videoId }.eachCount() != reordered.groupingBy { it.videoId }.eachCount()) {
            return false
        }
        val updated = current.toMutableList().apply {
            this[targetIndex] = target.copy(songs = reordered.toList())
        }
        _playlists.value = updated
        persist(updated)
        return true
    }

    fun getPlaylist(id: String): LocalPlaylist? {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        return _playlists.value.firstOrNull { it.id == cleanId || it.id == id || it.browseId == id }
    }

    private fun persist(list: List<LocalPlaylist>) {
        if (!this::prefs.isInitialized || locked) return
        runCatching {
            val jsonArray = JSONArray()
            for (playlist in list) {
                val pObj = JSONObject()
                pObj.put("id", playlist.id)
                pObj.put("title", playlist.title)
                val songsArray = JSONArray()
                for (song in playlist.songs) {
                    val sObj = JSONObject()
                    sObj.put("videoId", song.videoId)
                    sObj.put("title", song.title)
                    sObj.put("artist", song.artist)
                    sObj.put("thumbnailUrl", song.thumbnailUrl)
                    sObj.put("durationText", song.durationText)
                    sObj.put("artistId", song.artistId)
                    sObj.put("albumId", song.albumId)
                    sObj.put("albumName", song.albumName)
                    sObj.put("isVideo", song.isVideo)
                    songsArray.put(sObj)
                }
                pObj.put("songs", songsArray)
                jsonArray.put(pObj)
            }
            prefs.edit().putString(KEY_PLAYLISTS, jsonArray.toString()).apply()
        }
    }
}
