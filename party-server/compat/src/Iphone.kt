// The iPhone's own party code. Only Apple's network code and the player are replaced: by Java's, and by a clock.
package com.music.bitchord.desktop

import com.music.bitchord.data.listentogether.JoinRequest
import com.music.bitchord.data.listentogether.PartyDeck
import com.music.bitchord.data.listentogether.PartyFollower
import com.music.bitchord.data.listentogether.PartyLine
import com.music.bitchord.data.listentogether.PartyNetwork
import com.music.bitchord.data.listentogether.PartyTrack
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

private class JavaNet(private val base: String) : PartyNetwork {
    private val http = HttpClient.newHttpClient()
    override suspend fun ask(method: String, path: String, token: String?, body: String?): PartyNetwork.Answer = withContext(Dispatchers.IO) {
        val request = HttpRequest.newBuilder(URI(base + path)).method(method, body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody())
        token?.let { request.header("Authorization", "Bearer $it") }
        body?.let { request.header("Content-Type", "application/json") }
        runCatching { http.send(request.build(), HttpResponse.BodyHandlers.ofString()) }.fold({ PartyNetwork.Answer(it.statusCode(), it.body()) }, { PartyNetwork.Answer(0, "") })
    }
    override fun open(path: String, token: String, onText: (String) -> Unit, onClosed: () -> Unit): PartyNetwork.Socket {
        val listener = object : WebSocket.Listener {
            private val text = StringBuilder()
            override fun onText(socket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                text.append(data)
                if (last) { onText(text.toString()); text.clear() }
                socket.request(1)
                return null
            }
            override fun onClose(socket: WebSocket, status: Int, why: String): CompletionStage<*>? { onClosed(); return null }
            override fun onError(socket: WebSocket, error: Throwable) = onClosed()
        }
        val socket = http.newWebSocketBuilder().header("Authorization", "Bearer $token").buildAsync(URI("ws" + base.removePrefix("http") + path), listener)
        socket.whenComplete { _, error -> if (error != null) onClosed() }
        var last: CompletableFuture<*> = socket
        return object : PartyNetwork.Socket {
            // Java takes one message after another only.
            override fun send(text: String) { last = last.handle { _, _ -> }.thenCompose { socket }.thenCompose { it.sendText(text, true) } }
            override fun close() { socket.whenComplete { it, _ -> it?.abort() }; onClosed() }
        }
    }
}

/** A player that has every song but "x" and only knows what time it is. */
private class ClockDeck : PartyDeck {
    private var from = 0L
    private var since = 0L
    override var partySong: String? = null
    override var playing = false
    override fun positionMs() = if (playing) from + (System.nanoTime() - since) / 1_000_000 else from
    override fun show(track: PartyTrack, atMs: Long, play: Boolean): Boolean {
        partySong = track.videoId.takeIf { it != "x" } ?: return false
        place(atMs, play)
        return true
    }
    override fun place(atMs: Long, play: Boolean) { from = atMs; since = System.nanoTime(); playing = play }
    override fun rest() { partySong = null; playing = false }
}

internal object Iphone : App {
    private val scope = CoroutineScope(Executors.newSingleThreadExecutor { Thread(it).apply { isDaemon = true } }.asCoroutineDispatcher())
    private val who = System.getProperty("who").let { JoinRequest(displayName = it, userId = "iphone-$it", deviceId = "iphone-$it") }
    private val deck = ClockDeck()
    private lateinit var line: PartyLine
    private lateinit var follower: PartyFollower

    override suspend fun server(url: String): String {
        line = PartyLine(scope, JavaNet(url))
        follower = PartyFollower(scope, line, deck).apply { start() }
        return "SET"
    }
    private suspend fun entered(enter: suspend () -> String?): Result<String> =
        withContext(scope.coroutineContext) { enter() }?.let { Result.failure(Exception(it)) } ?: Result.success(line.state.value.code!!)
    override suspend fun create() = entered { line.create(who) }
    override suspend fun join(code: String) = entered { line.join(code, who) }
    /** As pasted into the box for the code. */
    override suspend fun open(link: String) = PartyLine.cleanCode(link)?.let { Result.success(it) } ?: Result.failure(Exception("not an invite"))
    override suspend fun leave() = withContext(scope.coroutineContext) { line.leave() }
    override fun control(words: List<String>) = runBlocking(scope.coroutineContext) {
        val at = words.getOrNull(1)?.toLongOrNull() ?: line.positionMs() ?: 0
        val queue = line.state.value.queue.items
        when (words[0]) {
            "play" -> line.play(at); "pause" -> line.pause(at); "seek" -> line.seek(words[1].toLong()); "next" -> line.next(); "previous" -> line.previous()
            "track" -> line.setTrack(songs(words[1]).single(), queue.indexOfFirst { it.videoId == words[1] })
            "add" -> songs(words[1]).forEach { line.add(it, words.getOrNull(2) == "next") }
            "remove" -> line.take(queue.indexOfFirst { it.videoId == words[1] }, words[1])
            "move" -> line.move(words[1].toInt(), words[2].toInt(), words[3]); "kick" -> line.kick(words[1]); "hostonly" -> line.hostOnly(words[1].toBoolean())
            "state" -> Unit; else -> error("unknown command ${words[0]}")
        }
    }
    override fun seen(result: String?, failure: String?) = runBlocking(scope.coroutineContext) {
        line.state.value.let { s ->
            Seen(result, failure, s.code, s.connection.name, s.you, s.members, s.maxMembers, s.hostOnlyControl, s.playback, s.queue, s.synced, 0, s.problem,
                "", line.positionMs(), System.currentTimeMillis(), emptyList(), deck.partySong, deck.positionMs(), deck.playing, follower.missing.value?.videoId)
        }
    }
}
