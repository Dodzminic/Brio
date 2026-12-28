package com.music.bitchord.data.sources

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SubsonicServerTest {
    private val asked = mutableListOf<String>()
    private fun server(status: Int = 200, address: String = "https://music.example", body: String) =
        SubsonicServer(ServerSignIn(address, "me & you", "salt:token")) { asked += it; SubsonicServer.Reply(status, body) }
    private fun ok(inner: String) = """{"subsonic-response":{"status":"ok",$inner}}"""

    @Test fun `songs are read and carry neither address nor sign-in`() = runBlocking<Unit> {
        val song = server(body = ok(""""searchResult3":{"song":[{"id":"a/1","title":"One","artist":"Ana","duration":125,"suffix":"FLAC","bitDepth":24,"coverArt":"c1"},{"id":"x"}]}""")).search("tide & moon").single()
        assertEquals(listOf("navidrome:a/1", "2:05", "navidrome-cover:c1"), listOf(song.videoId, song.durationText, song.thumbnailUrl))
        assertTrue(song.sourceHiRes)
        assertFalse("example" in song.toString() || "token" in song.toString())
        assertTrue(asked.single().startsWith("https://music.example/rest/search3.view?u=me%20%26%20you&s=salt&t=token&") && "query=tide%20%26%20moon" in asked.single())
    }

    @Test fun `a refused sign-in is not tried again`() = runBlocking<Unit> {
        val server = server(body = """{"subsonic-response":{"status":"failed","error":{"code":40,"message":"x"}}}""")
        repeat(3) { assertFailsWith<ServerProblem> { server.hello() } }
        assertEquals(1, asked.size)
    }

    @Test fun `it is left alone when it asks for that, and never asked without https`() = runBlocking<Unit> {
        val busy = server(status = 429, body = "")
        repeat(2) { assertFailsWith<ServerProblem> { busy.hello() } }
        assertEquals(1, asked.size)
        assertFailsWith<ServerProblem> { server(address = "http://music.example", body = ok("\"a\":1")).hello() }
        assertEquals(1, asked.size)
        assertFailsWith<ServerProblem> { server(body = "<html>").hello() }
    }

    @Test fun `a pasted page leads to the server`() {
        for (typed in listOf("music.example", " https://music.example/app/#/album ", "https://music.example/rest/")) assertEquals("https://music.example", SubsonicServer.address(typed))
    }
}
