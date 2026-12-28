package com.music.bitchord.ios

import com.music.bitchord.data.listentogether.JoinRequest
import com.music.bitchord.data.listentogether.PartyDeck
import com.music.bitchord.data.listentogether.PartyFollower
import com.music.bitchord.data.listentogether.PartyLine
import com.music.bitchord.data.listentogether.PartyTrack
import com.music.bitchord.data.listentogether.partyQueueIndexOf
import com.music.bitchord.ui.player.PartyUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import platform.Foundation.NSUUID

/**
 * Listen Together on this device. The party says which song and where; what is heard is always the listener's own copy.
 * Nothing about files or the private server ever goes into a party.
 */
internal object Party : PartyDeck {
    val server = words("party_server")
    /** This device, to the party server only; made here and says nothing about its owner. */
    private val device = words("party_device")

    private var line: PartyLine? = null
    private var follower: PartyFollower? = null
    private var jobs: Job? = null
    private val shown = MutableStateFlow(PartyLine.State())
    val state: StateFlow<PartyLine.State> get() = shown
    val ui = MutableStateFlow(PartyUi())
    /** The party's song, when it is not on this device. */
    val missing = MutableStateFlow<PartyTrack?>(null)
    val on get() = shown.value.inParty
    val hasNext: Boolean get() = shown.value.run { partyQueueIndexOf(queue, playback, playback.track?.videoId) < queue.items.lastIndex }

    private fun who(name: String): JoinRequest {
        if (device.value.isEmpty()) device.value = NSUUID().UUIDString
        Settings.name.value = name.trim()
        return JoinRequest(userId = "brio-${device.value}", deviceId = device.value, displayName = name.trim())
    }

    /** Null when it worked, else what to say. */
    suspend fun create(name: String) = enter { create(who(name)) }
    suspend fun join(code: String, name: String) = enter { join(code, who(name)) }

    private suspend fun enter(act: suspend PartyLine.() -> String?): String? {
        val base = PartyNet.checked(server.value) ?: return if (server.value.isBlank()) "Enter the address of a party server first." else "The address has to begin with https://."
        close()
        val next = PartyLine(Player.main, PartyNet(base))
        val problem = try { next.act() } catch (e: CancellationException) { throw e } catch (e: Exception) { "The party server did not answer." }
        if (problem != null) return problem
        val follows = PartyFollower(Player.main, next, this)
        line = next
        follower = follows
        jobs = Player.main.launch {
            launch { follows.missing.collect { missing.value = it; Player.tell() } }
            next.state.collect { now ->
                val was = shown.value
                shown.value = now
                ui.value = PartyUi(now.inParty, now.inParty && !now.mayControl, now.members, now.you, now.code)
                next.ticket?.let { (code, secret) -> if (!was.inParty) Keychain.put("party", "$code:$secret") }
                now.problem?.takeIf { it != was.problem }?.let { Player.message.value = it }
                if (was.inParty && !now.inParty) { over(); return@collect }
                if (was.queue !== now.queue || was.playback !== now.playback) Player.tell()
            }
        }
        shown.value = next.state.value
        // Own music would go on with keys that ask the party. It lies there again when the party is over.
        Player.partyRests()
        follows.start()
        return null
    }

    fun leave() { val old = line ?: return; Player.main.launch { old.leave() } }

    /** After a restart: the seat is still there for a while. */
    fun back() {
        val kept = Keychain.get("party") ?: return
        if (PartyNet.checked(server.value) == null) return
        Player.main.launch { if (enter { join(kept.substringBefore(':'), who(Settings.name.value), kept.substringAfter(':')) } != null) Keychain.put("party", null) }
    }

    private fun over() { close(); Keychain.put("party", null); partySong = null; missing.value = null; Player.partyOver() }
    private fun close() { jobs?.cancel(); jobs = null; follower?.stop(); follower = null; line = null; shown.value = PartyLine.State(); ui.value = PartyUi() }

    fun drive(act: PartyLine.() -> Unit) {
        if (shown.value.mayControl) line?.act() else Player.message.value = "Only the host can control this party."
    }
    /** A key of the player, which needs a song to act on. */
    fun key(act: PartyLine.() -> Unit) { if (shown.value.playback.track == null) Player.message.value = "Nobody has chosen a song in this party yet." else drive(act) }
    /** Own music and a party do not go together; the listener is told rather than taken out of the party. */
    fun leaveFirst(): Boolean { Player.message.value = "Leave the party to play your own music."; return false }
    fun ended() { follower?.ended() }
    /** A song that was missing may have been added. */
    fun libraryRead() { if (missing.value != null) follower?.again() }

    // ── What the follower asks

    override var partySong: String? = null
        private set
    override val playing: Boolean get() = Player.isPlaying
    override fun positionMs(): Long = Player.at
    override fun show(track: PartyTrack, atMs: Long, play: Boolean): Boolean {
        val own = Library.view.value.all.same(track.title, track.artist, track.durationMs) ?: run { partySong = null; return false }
        partySong = track.videoId
        Player.partyShows(own, atMs, play)
        return true
    }
    override fun place(atMs: Long, play: Boolean) = Player.partyPlaces(atMs, play)
    override fun rest() { partySong = null; Player.partyRests() }
}
