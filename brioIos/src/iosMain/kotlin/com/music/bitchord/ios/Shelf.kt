package com.music.bitchord.ios

import com.music.bitchord.data.model.Song
import com.music.bitchord.looks.PhoneFiles
import com.music.bitchord.wallClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

class OwnPlaylist(val id: String, val title: String, val songs: List<Song>)
class Played(val atMs: Long, val song: Song)

/** What the listener made: favorites, playlists, what was played and searched. Main thread only. */
internal object Shelf {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val songs = ListSerializer(Song.serializer())
    private val folder by lazy { PhoneFiles.folder("library") }

    private class Store<T>(private val name: String, first: T, private val write: (T) -> String, read: (String) -> T) {
        private val now = MutableStateFlow(runCatching { PhoneFiles.read("$folder/$name.json")?.let { read(it.decodeToString()) } }.getOrElse {
            // Whatever is damaged is put aside rather than written over.
            PhoneFiles.read("$folder/$name.json")?.let { PhoneFiles.write("$folder/$name-damaged-${wallClock()}.json", it) }
            null
        } ?: first)
        val flow: StateFlow<T> get() = now
        fun set(next: T) { now.value = next; PhoneFiles.write("$folder/$name.json", write(next).encodeToByteArray()) }
    }

    private val likes = Store("favorites", emptyList(), { json.encodeToString(songs, it) }, { json.decodeFromString(songs, it) })
    private val lists = Store("playlists", emptyList(), { all ->
        buildJsonArray { all.forEach { add(buildJsonObject { put("id", it.id); put("title", it.title); put("songs", json.encodeToJsonElement(songs, it.songs)) }) } }.toString()
    }, { text -> (json.parseToJsonElement(text) as JsonArray).map { it as JsonObject; OwnPlaylist(it.getValue("id").jsonPrimitive.content, it.getValue("title").jsonPrimitive.content, json.decodeFromJsonElement(songs, it.getValue("songs"))) } })
    private val past = Store("history", emptyList(), { all ->
        buildJsonArray { all.forEach { add(buildJsonObject { put("at", it.atMs); put("song", json.encodeToJsonElement(Song.serializer(), it.song)) }) } }.toString()
    }, { text -> (json.parseToJsonElement(text) as JsonArray).map { it as JsonObject; Played(it.getValue("at").jsonPrimitive.long, json.decodeFromJsonElement(Song.serializer(), it.getValue("song"))) } })
    private val asked = Store("searches", emptyList(), { it.joinToString("\n") }, { it.lines().filter(String::isNotBlank) })

    val favorites get() = likes.flow
    val playlists get() = lists.flow
    val history get() = past.flow
    val searches get() = asked.flow

    /** Songs are kept as what they are, not as where they stood in a queue. */
    private fun Song.plain() = copy(queueEntryId = null, queueTier = com.music.bitchord.data.model.QueueTier.CONTEXT, playbackSource = null, playbackSourceType = null, playbackSourceId = null)

    fun likes(id: String?) = likes.flow.value.any { it.videoId == id }
    fun like(song: Song) = likes.set(if (likes(song.videoId)) likes.flow.value.filter { it.videoId != song.videoId } else listOf(song.plain()) + likes.flow.value)
    fun played(song: Song) = past.set((listOf(Played(wallClock(), song.plain())) + past.flow.value).take(500))
    fun forgetHistory() = past.set(emptyList())
    fun searched(text: String) { val t = text.trim(); if (t.isNotEmpty()) asked.set((listOf(t) + asked.flow.value.filter { !it.equals(t, true) }).take(20)) }
    fun forgetSearch(text: String?) = asked.set(if (text == null) emptyList() else asked.flow.value - text)

    fun playlist(id: String) = lists.flow.value.firstOrNull { it.id == id }
    fun make(title: String, with: List<Song> = emptyList()): OwnPlaylist = OwnPlaylist("own:${wallClock()}", title.trim(), with.map { it.plain() }).also { lists.set(lists.flow.value + it) }
    fun change(id: String, title: String? = null, songs: ((List<Song>) -> List<Song>)? = null) =
        lists.set(lists.flow.value.map { if (it.id != id) it else OwnPlaylist(id, title?.trim() ?: it.title, songs?.invoke(it.songs) ?: it.songs) })
    fun addTo(id: String, song: Song) = change(id) { if (it.any { s -> s.videoId == song.videoId }) it else it + song.plain() }
    fun delete(id: String) = lists.set(lists.flow.value.filter { it.id != id })

    // The queue as it was left. The place in the song is kept apart, because it changes all the time.
    fun keepQueue(list: List<Song>, index: Int, shuffle: Boolean, repeat: Int) = PhoneFiles.write("$folder/queue.json", buildJsonObject {
        put("index", index); put("shuffle", shuffle); put("repeat", repeat); put("songs", json.encodeToJsonElement(songs, list))
    }.toString().encodeToByteArray())
    class Left(val songs: List<Song>, val index: Int, val shuffle: Boolean, val repeat: Int)
    fun queue(): Left? = runCatching {
        val all = json.parseToJsonElement(PhoneFiles.read("$folder/queue.json")!!.decodeToString()) as JsonObject
        Left(json.decodeFromJsonElement(songs, all.getValue("songs")), all.getValue("index").jsonPrimitive.content.toInt(), all.getValue("shuffle").jsonPrimitive.content.toBoolean(), all.getValue("repeat").jsonPrimitive.content.toInt())
    }.getOrNull()
}
