package com.music.bitchord.data.listentogether

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

class PartyLineTest {
    private class Net(var status: Int = 200) : PartyNetwork {
        val sent = mutableListOf<String>()
        var opened = 0
        lateinit var say: (String) -> Unit
        lateinit var drop: () -> Unit
        override suspend fun ask(method: String, path: String, token: String?, body: String?) = PartyNetwork.Answer(
            status, if (status == 503) "Service Suspended" else """{"code":"ABC123","token":"t","you":$me,"party":{"code":"ABC123","members":[$me]},"extra":1}""",
        )
        override fun open(path: String, token: String, onText: (String) -> Unit, onClosed: () -> Unit): PartyNetwork.Socket {
            opened++
            say = onText
            drop = onClosed
            return object : PartyNetwork.Socket { override fun send(text: String) { sent += text }; override fun close() = Unit }
        }
        companion object { const val me = """{"memberId":"m1","displayName":"Ana","isHost":false}""" }
    }
    private class Deck(private val own: Set<String>) : PartyDeck {
        override var partySong: String? = null
        override var playing = false
        var at = 0L
        override fun positionMs() = at
        override fun show(track: PartyTrack, atMs: Long, play: Boolean): Boolean {
            if (track.videoId !in own) return false
            partySong = track.videoId; at = atMs; playing = play
            return true
        }
        override fun place(atMs: Long, play: Boolean) { at = atMs; playing = play }
        override fun rest() { playing = false; partySong = null }
    }
    private val who = JoinRequest("u", "d", "Ana")
    private fun state(seq: Int, id: String, playing: Boolean, at: Long, anchor: Long = 0) =
        """{"type":"state","playback":{"seq":$seq,"track":{"videoId":"$id","title":"T","artist":"A","durationMs":200000},"isPlaying":$playing,"positionMs":$at,"anchorMs":$anchor}}"""

    @Test fun `the own copy follows, a missing one is named, and an old message changes nothing`() = runBlocking<Unit> {
        val net = Net()
        val clock = ServerClock { 1_000 }
        val line = PartyLine(this, net, clock)
        val deck = Deck(setOf("one"))
        val follower = PartyFollower(this, line, deck).apply { start() }
        assertNull(line.join("abc-123", who))
        delay(20)
        net.say("""{"type":"pong","clientMs":1000,"serverMs":5000}""")
        net.say(state(2, "one", playing = true, at = 10_000, anchor = 3_000))
        delay(20)
        assertEquals(Triple("one", true, 12_000L), Triple(deck.partySong, deck.playing, deck.at))
        net.say(state(1, "one", playing = false, at = 0))
        delay(20)
        assertTrue(deck.playing)
        net.say(state(3, "one", playing = false, at = 40_000))
        delay(20)
        assertEquals(false to 40_000L, deck.playing to deck.at)
        net.say(state(4, "two", playing = true, at = 0, anchor = 5_000))
        delay(20)
        assertEquals("two", follower.missing.value?.videoId)
        assertFalse(deck.playing)
        coroutineContext.cancelChildren()
    }

    @Test fun `it connects again by itself, and stops when the party is over`() = runBlocking<Unit> {
        val net = Net()
        val line = PartyLine(this, net)
        assertNull(line.create(who))
        delay(20)
        net.say("""{"type":"welcome","you":${Net.me},"party":{"code":"ABC123","hostOnlyControl":true,"members":[${Net.me}]}}""")
        delay(20)
        assertEquals(PartyLine.Connection.LIVE, line.state.value.connection)
        assertFalse(line.state.value.mayControl)
        net.drop()
        delay(1_700)
        assertEquals(2, net.opened)
        net.say("""{"type":"members","members":[{"memberId":"m1","displayName":"Ana","isHost":true}]}""")
        delay(20)
        assertTrue(line.state.value.mayControl)
        net.say("""{"type":"bye","reason":"kicked","message":"The host removed you from this party."}""")
        delay(20)
        assertFalse(line.state.value.inParty)
        assertNotNull(line.state.value.problem)
        assertNull(line.ticket)
        coroutineContext.cancelChildren()
    }

    @Test fun `a server that is switched off is said so, and codes are read kindly`() = runBlocking<Unit> {
        assertEquals("The party server is switched off.", PartyLine(this, Net(503)).create(who))
        assertEquals("ABC110", PartyLine.cleanCode(" abc-ilo "))
        assertEquals("ABC123", PartyLine.cleanCode("https://party.example/invite/abc123?x=1"))
        // The key on the invite page.
        assertEquals("ABC123", PartyLine.cleanCode("bitchord://party/ABC123?server=https%3A%2F%2Fparty.example"))
        assertNull(PartyLine.cleanCode("abc"))
        coroutineContext.cancelChildren()
    }
}
