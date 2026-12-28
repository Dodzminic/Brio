package com.music.bitchord.data.listentogether

import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The network a party goes through; every system has its own. */
interface PartyNetwork {
    /** [status] 0: no connection. */
    class Answer(val status: Int, val text: String)
    interface Socket { fun send(text: String); fun close() }

    suspend fun ask(method: String, path: String, token: String?, body: String?): Answer
    /** [onText] and [onClosed] may be called from any thread. */
    fun open(path: String, token: String, onText: (String) -> Unit, onClosed: () -> Unit): Socket
}

/**
 * One device's place in a Listen Together party, by the protocol of backend/README.md, for the iPhone and iPad. Android and
 * Windows have older clients of their own; all of them meet on the same server. It plays nothing: [PartyFollower] does.
 * [scope] has to run on one thread.
 */
class PartyLine(private val scope: CoroutineScope, private val network: PartyNetwork, private val clock: ServerClock = ServerClock()) {
    enum class Connection { OFF, CONNECTING, LIVE }
    data class State(
        val code: String? = null, val you: PartyMember? = null, val members: List<PartyMember> = emptyList(), val maxMembers: Int = 5, val hostOnlyControl: Boolean = false,
        val playback: PartyPlayback = PartyPlayback(), val queue: PartyQueue = PartyQueue(), val connection: Connection = Connection.OFF, val synced: Boolean = false,
        /** What the server refused or why the party is over, in its own words. */
        val problem: String? = null,
    ) {
        val inParty get() = code != null
        val mayControl get() = !hostOnlyControl || you?.isHost == true
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var token: String? = null
    private var loop: Job? = null
    private var socket: PartyNetwork.Socket? = null

    /** Null when it worked, else what to tell the listener. [secret] is what an earlier [join] of this party gave. */
    suspend fun create(who: JoinRequest): String? = enter("/api/parties", who, null)
    suspend fun join(typed: String, who: JoinRequest, secret: String? = null): String? {
        val code = cleanCode(typed) ?: return "A party code has six letters and numbers."
        return enter("/api/parties/$code/join", who, secret)
    }

    /** The place this device holds, to come back to it after a restart. */
    val ticket: Pair<String, String>? get() = _state.value.code?.let { code -> token?.let { code to it } }

    private suspend fun enter(path: String, who: JoinRequest, secret: String?): String? {
        leave()
        val answer = network.ask("POST", path, secret, json.encodeToString(JoinRequest.serializer(), who))
        if (answer.status !in 200..299) return refusal(answer)
        val place = runCatching { json.decodeFromString(PartyMembership.serializer(), answer.text) }.getOrNull() ?: return "That address answered, but not as a party server."
        token = place.token
        with(place.party) { _state.value = State(place.code, place.you, members, maxMembers, hostOnlyControl, playback, queue, Connection.CONNECTING) }
        loop = scope.launch { stayConnected(place.code, place.token) }
        return null
    }

    private fun refusal(answer: PartyNetwork.Answer): String {
        val said = runCatching { json.decodeFromString(ApiError.serializer(), answer.text) }.getOrNull()?.message.orEmpty()
        return said.ifBlank {
            when (answer.status) {
                0 -> "The party server did not answer. Check the connection and the server's address."
                503 -> "The party server is switched off."
                else -> "The party server answered HTTP ${answer.status}."
            }
        }
    }

    suspend fun leave() {
        val (code, held) = ticket ?: return forget(null)
        forget(null)
        runCatching { network.ask("POST", "/api/parties/$code/leave", held, null) }
    }

    private fun forget(why: String?) {
        loop?.cancel()
        loop = null
        socket?.close()
        socket = null
        token = null
        clock.reset()
        _state.value = State(problem = why)
    }

    // ── What this device asks of the party

    fun play(atMs: Long) = control("play") { put("positionMs", atMs) }
    fun pause(atMs: Long) = control("pause") { put("positionMs", atMs) }
    fun seek(atMs: Long) = control("seek") { put("positionMs", atMs) }
    fun next() = control("next")
    fun previous() = control("previous")
    fun setTrack(track: PartyTrack, index: Int) = control("setTrack") {
        put("track", json.encodeToJsonElement(PartyTrack.serializer(), track)); put("queueIndex", index); put("positionMs", 0); put("isPlaying", true)
    }
    fun add(track: PartyTrack, next: Boolean) = control("queueAdd") { put("track", json.encodeToJsonElement(PartyTrack.serializer(), track)); put("playNext", next) }
    fun take(index: Int, id: String) = control("queueRemove") { put("index", index); put("videoId", id) }
    fun move(from: Int, to: Int, id: String) = control("queueMove") { put("fromIndex", from); put("toIndex", to); put("videoId", id) }
    fun hostOnly(on: Boolean) = control("setHostOnlyControl") { put("enabled", on) }
    fun kick(memberId: String) = control("kick") { put("memberId", memberId) }

    private fun control(action: String, more: JsonObjectBuilder.() -> Unit = {}) = send(buildJsonObject { put("type", "control"); put("action", action); more() })
    private fun send(frame: JsonObject) { runCatching { socket?.send(frame.toString()) } }

    // ── Time

    /** Where the party's song is now; null until the server's clock is known or while nothing is on. */
    fun positionMs(): Long? {
        val now = _state.value.playback
        if (now.track == null) return null
        if (!now.isPlaying) return now.positionMs
        val server = clock.serverNowMs() ?: return null
        val at = now.positionMs + (server - now.anchorMs).coerceAtLeast(0)
        return now.track.durationMs?.takeIf { it > 0 }?.let { at.coerceAtMost(it) } ?: at
    }

    /** How long until everybody begins together. */
    fun startsInMs(): Long = _state.value.playback.takeIf { it.isPlaying }?.let { now -> clock.serverNowMs()?.let { (now.anchorMs - it).coerceAtLeast(0) } } ?: 0

    // ── The connection

    private suspend fun stayConnected(code: String, held: String) {
        var wait = 1_000L
        while (true) {
            val closed = CompletableDeferred<Unit>()
            var heard = false
            val line = try {
                network.open("/ws/parties/$code", held, { text -> scope.launch { heard = true; onFrame(text) } }, { closed.complete(Unit) })
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            socket = line
            if (line != null) {
                val talk = scope.launch { keepTalking() }
                try { closed.await() } finally { talk.cancel(); line.close() }
            }
            if (heard) wait = 1_000L
            socket = null
            // How far off this clock is has to be measured again after a gap.
            clock.reset()
            _state.update { it.copy(connection = Connection.CONNECTING, synced = false) }
            // Not everybody at once after an outage.
            delay(wait / 2 + Random.nextLong(wait + 1))
            wait = (wait * 2).coerceAtMost(30_000L)
        }
    }

    /** A few quick questions about the time, then one now and then, which also shows that this device is still there. */
    private suspend fun keepTalking() {
        var asked = 0
        while (true) {
            send(buildJsonObject { put("type", "ping"); put("clientMs", clock.nowMs()) })
            delay(if (++asked < 5) 300L else PING_MS)
        }
    }

    private fun onFrame(text: String) {
        val received = clock.nowMs()
        val frame = runCatching { json.parseToJsonElement(text) as JsonObject }.getOrNull() ?: return
        fun word(name: String) = runCatching { frame[name]?.jsonPrimitive?.contentOrNull }.getOrNull()
        fun <T> part(name: String, reader: kotlinx.serialization.KSerializer<T>): T? = frame[name]?.let { runCatching { json.decodeFromJsonElement(reader, it) }.getOrNull() }
        if (token == null) return
        when (word("type")) {
            "welcome" -> {
                val party = part("party", PartySnapshot.serializer()) ?: return
                val you = part("you", PartyMember.serializer())
                _state.update { it.copy(code = party.code, you = you ?: it.you, members = party.members, maxMembers = party.maxMembers, hostOnlyControl = party.hostOnlyControl, playback = party.playback, queue = party.queue, connection = Connection.LIVE, problem = null) }
            }
            "pong" -> {
                clock.record(word("clientMs")?.toLongOrNull() ?: return, word("serverMs")?.toLongOrNull() ?: return, received)
                _state.update { it.copy(synced = true) }
            }
            "state" -> {
                val playback = part("playback", PartyPlayback.serializer()) ?: return
                // An older one overtaken on the way says nothing.
                if (playback.seq < _state.value.playback.seq) return
                _state.update { it.copy(playback = playback) }
                if (playback.queueSeq != _state.value.queue.seq) send(buildJsonObject { put("type", "syncQueue") })
            }
            "queue" -> part("queue", PartyQueue.serializer())?.takeIf { it.seq >= _state.value.queue.seq }?.let { queue -> _state.update { it.copy(queue = queue) } }
            "members" -> {
                val members = part("members", ListSerializer(PartyMember.serializer())) ?: return
                _state.update { now -> now.copy(
                    members = members, maxMembers = word("maxMembers")?.toIntOrNull() ?: now.maxMembers, hostOnlyControl = word("hostOnlyControl")?.toBooleanStrictOrNull() ?: now.hostOnlyControl,
                    // The only place where becoming the host is told.
                    you = members.firstOrNull { it.memberId == now.you?.memberId } ?: now.you,
                ) }
            }
            "error" -> if (word("error") in OVER) forget(word("message") ?: "This party has ended.") else _state.update { it.copy(problem = word("message")) }
            "bye" -> forget(if (word("reason") == "left") null else word("message") ?: "This party has ended.")
        }
    }

    companion object {
        private const val PING_MS = 10_000L
        private val OVER = setOf("bad_token", "no_such_party")
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

        /** A code as it was read out or pasted, or null when it cannot be one. The server does not use I, L and O. */
        fun cleanCode(typed: String): String? {
            val code = (JamInvite.parse(typed) ?: typed.substringAfterLast("/invite/").substringAfterLast("//party/").substringBefore('?')).uppercase().filter { it.isLetterOrDigit() }.replace('I', '1').replace('L', '1').replace('O', '0')
            return code.takeIf { it.length == JamInvite.CODE_LENGTH }
        }
    }
}

/** What plays on this device, for [PartyFollower]. */
interface PartyDeck {
    /** The party's name for the song that is loaded, or null when it is none of the party's. */
    val partySong: String?
    val playing: Boolean
    fun positionMs(): Long
    /** Puts the listener's own copy of [track] on, at [atMs]. False when there is none here. */
    fun show(track: PartyTrack, atMs: Long, play: Boolean): Boolean
    fun place(atMs: Long, play: Boolean)
    /** Nothing of the party can be heard here at the moment. */
    fun rest()
}

/** Keeps [deck] where the party is. Each listener hears their own copy; the party only says which song and where. */
class PartyFollower(private val scope: CoroutineScope, private val line: PartyLine, private val deck: PartyDeck) {
    private var job: Job? = null
    private var movedAt = 0L
    private var start: Job? = null
    /** The party's song when this device has no copy of it. */
    val missing = MutableStateFlow<PartyTrack?>(null)

    fun start() {
        if (job != null) return
        job = scope.launch {
            launch { while (true) { delay(1_000); follow(false) } }
            var seq = -1L
            var synced = false
            line.state.collect { now ->
                if (!now.inParty) { seq = -1; synced = false; missing.value = null; start?.cancel(); return@collect }
                if (now.playback.seq == seq && now.synced == synced) return@collect
                seq = now.playback.seq
                synced = now.synced
                follow(true)
            }
        }
    }

    /** The own copy was looked for a second time and is here now. */
    fun again() { missing.value = null; follow(true) }

    fun stop() { job?.cancel(); job = null; start?.cancel(); missing.value = null }

    /** The own copy ran out. The party's next song is asked for only when nobody else did it in the meantime. */
    fun ended() {
        val before = line.state.value.playback
        scope.launch {
            delay(1_500)
            val now = line.state.value
            if (!now.inParty || !now.mayControl || now.playback.seq != before.seq) return@launch
            val at = partyQueueIndexOf(now.queue, now.playback, now.playback.track?.videoId)
            now.queue.items.getOrNull(at + 1)?.let { line.setTrack(it, at + 1) }
        }
    }

    private fun follow(told: Boolean) {
        val now = line.state.value.takeIf { it.inParty } ?: return
        val track = now.playback.track ?: return
        val at = line.positionMs() ?: return
        val play = now.playback.isPlaying
        // The song is over: whoever is first asks for the next.
        val over = track.durationMs?.let { it > 0 && at >= it - 500 } == true
        if (deck.partySong != track.videoId) {
            if (!told && missing.value?.videoId == track.videoId) return
            start?.cancel()
            val has = deck.show(track, at, play && line.startsInMs() == 0L)
            missing.value = if (has) null else track.also { deck.rest() }
            if (has) together(at, play)
            movedAt = clockMs()
            return
        }
        missing.value = null
        if (over && play) return
        val off = deck.positionMs() - at
        val far = off > DRIFT_MS || off < -DRIFT_MS
        when {
            play != deck.playing -> if (play) together(at, true) else { start?.cancel(); deck.place(at, false) }
            told && far -> together(at, play)
            // Now and then only: every correction is heard.
            far && play && clockMs() - movedAt > AGAIN_MS -> { deck.place(at, true); movedAt = clockMs() }
        }
    }

    /** Everybody begins at the moment the server named, not when its message happened to arrive. */
    private fun together(at: Long, play: Boolean) {
        start?.cancel()
        movedAt = clockMs()
        val wait = if (play) line.startsInMs() else 0
        if (wait <= 0) return deck.place(at, play)
        deck.place(at, false)
        start = scope.launch { delay(wait); if (line.state.value.playback.isPlaying) deck.place(line.positionMs() ?: at, true) }
    }

    private fun clockMs() = com.music.bitchord.nanoTime() / 1_000_000

    private companion object {
        /** Less is not heard between two rooms, and iPhones need a moment to begin. */
        const val DRIFT_MS = 350L
        const val AGAIN_MS = 5_000L
    }
}
