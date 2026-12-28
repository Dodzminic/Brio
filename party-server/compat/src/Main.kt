// One app of a party, told what to do over standard input: a command a line, one line of JSON back.
package com.music.bitchord.desktop

import com.music.bitchord.data.listentogether.JamInviteLink
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.listentogether.PartyActivity
import com.music.bitchord.data.listentogether.PartyMember
import com.music.bitchord.data.listentogether.PartyPlayback
import com.music.bitchord.data.listentogether.PartyQueue
import com.music.bitchord.data.listentogether.PartyTrack
import com.music.bitchord.data.listentogether.ServerUrlValidationResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Seen(
    val result: String?, val failure: String?, val code: String?, val connection: String, val you: PartyMember?, val members: List<PartyMember>,
    val maxMembers: Int, val hostOnlyControl: Boolean, val playback: PartyPlayback, val queue: PartyQueue, val clockSynced: Boolean, val roundTripMs: Long,
    val error: String?, val server: String, val positionMs: Long?, val atMs: Long, val activity: List<PartyActivity>,
    // What the iPhone's player does about it.
    val hears: String? = null, val hearsMs: Long? = null, val hearsPlaying: Boolean? = null, val missing: String? = null,
)

internal interface App {
    suspend fun server(url: String): String
    suspend fun create(): Result<String>
    suspend fun join(code: String): Result<String>
    suspend fun open(link: String): Result<String>
    suspend fun leave()
    fun control(words: List<String>)
    fun seen(result: String?, failure: String?): Seen
}

internal fun songs(ids: String) = ids.split(',').filter(String::isNotEmpty).map { PartyTrack(it, "Song $it", "Someone", "https://i.ytimg.com/vi/$it/hq.jpg", 200_000) }

private object Phone : App {
    private val it get() = ListenTogether
    override suspend fun server(url: String): String {
        it.init(android.content.Context())
        val valid = it.parseAndNormalizeServerUrl(url) as ServerUrlValidationResult.Valid
        return it.setCustomServerUrl(valid.normalizedUrl)::class.simpleName!!
    }
    override suspend fun create() = it.createParty()
    override suspend fun join(code: String) = it.previewParty(code).fold({ _ -> it.joinParty(code) }, { e -> Result.failure(e) })
    override suspend fun open(link: String): Result<String> {
        val invite = JamInviteLink.parseInvite(link) ?: return Result.failure(Exception("not an invite"))
        return it.previewParty(invite.code, invite.serverUrl).map { party -> "${invite.code} ${invite.serverUrl} ${party.hostName} ${party.memberCount}" }
    }
    override suspend fun leave() = it.leaveParty()
    override fun control(words: List<String>) {
        when (words[0]) {
            "play" -> it.play(words.getOrNull(1)?.toLong()); "pause" -> it.pause(words.getOrNull(1)?.toLong()); "seek" -> it.seek(words[1].toLong())
            "next" -> it.next(); "previous" -> it.previous(); "track" -> it.setTrack(songs(words[1]).single(), words[2].toLong())
            "queue" -> it.setQueue(songs(words[1]), words[2].toInt()); "add" -> it.queueAdd(songs(words[1]), words.getOrNull(2) == "next")
            "remove" -> it.queueRemove(words[1]); "clear" -> it.queueClear(); "move" -> it.queueMove(words[1].toInt(), words[2].toInt(), words.getOrNull(3))
            "size" -> it.setMaxMembers(words[1].toInt()); "kick" -> it.kick(words[1]); "autoplay" -> it.setAutoplay(words[1].toBoolean())
            "hostonly" -> it.setHostOnlyControl(words[1].toBoolean()); "state" -> Unit; else -> error("unknown command ${words[0]}")
        }
    }
    override fun seen(result: String?, failure: String?) = it.state.value.let { s ->
        Seen(result, failure, s.code, s.connection.name, s.you, s.members, s.maxMembers, s.hostOnlyControl, s.playback, s.queue, s.clockSynced, s.roundTripMs, s.error,
            it.serverConnectionState.value::class.simpleName!!, it.partyPositionMs(), System.currentTimeMillis(), it.activity.value)
    }
}

private object Brio : App {
    private val it get() = DesktopListenTogether
    override suspend fun server(url: String): String {
        it.setCustomServerUrl(url).getOrThrow()
        return it.testServer(url).getOrThrow().health.name
    }
    override suspend fun create() = it.createParty()
    override suspend fun join(code: String) = it.previewParty(code).fold({ room -> it.joinParty(room) }, { e -> Result.failure(e) })
    override suspend fun open(link: String) = it.previewParty(link).map { room -> "${room.party.code} ${room.server} ${room.party.hostName} ${room.party.memberCount}" }
    override suspend fun leave() = it.leaveParty()
    override fun control(words: List<String>) {
        when (words[0]) {
            "play" -> it.play(words.getOrNull(1)?.toLong()); "pause" -> it.pause(words.getOrNull(1)?.toLong()); "seek" -> it.seek(words[1].toLong())
            "next" -> it.next(); "previous" -> it.previous(); "track" -> it.setTrack(songs(words[1]).single(), words[2].toLong())
            "queue" -> it.setQueue(songs(words[1]), words[2].toInt()); "add" -> it.queueAdd(songs(words[1]), words.getOrNull(2) == "next")
            "remove" -> it.queueRemove(words[1]); "clear" -> it.queueClear(); "move" -> it.queueMove(words[1].toInt(), words[2].toInt(), words.getOrNull(3))
            "size" -> it.setMaxMembers(words[1].toInt()); "kick" -> it.kick(words[1]); "autoplay" -> it.setAutoplay(words[1].toBoolean())
            "hostonly" -> it.setHostOnlyControl(words[1].toBoolean()); "state" -> Unit; else -> error("unknown command ${words[0]}")
        }
    }
    override fun seen(result: String?, failure: String?) = it.state.value.let { s ->
        Seen(result, failure, s.code, s.connection.name, s.you, s.members, s.maxMembers, s.hostOnlyControl, s.playback, s.queue, s.clockSynced, s.roundTripMs, s.error,
            it.serverStatus.value.health.name, it.partyPositionMs(), System.currentTimeMillis(), it.activity.value)
    }
}

fun main(args: Array<String>): Unit = runBlocking {
    val app = when (args[0]) { "phone" -> Phone; "iphone" -> Iphone; else -> Brio }
    val json = Json { encodeDefaults = true }
    while (true) {
        val words = (readlnOrNull() ?: break).split(' ')
        val answer: Result<String?> = runCatching {
            when (words[0]) {
                "server" -> app.server(words[1])
                "create" -> app.create().getOrThrow()
                "join" -> app.join(words[1]).getOrThrow()
                "open" -> app.open(words[1]).getOrThrow()
                "leave" -> { app.leave(); null }
                else -> { app.control(words); null }
            }
        }
        println(json.encodeToString(app.seen(answer.getOrNull(), answer.exceptionOrNull()?.let { it.message ?: it::class.simpleName })))
    }
    kotlin.system.exitProcess(0)
}
