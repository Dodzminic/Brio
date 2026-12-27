package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopListenTogetherTest {

    @Test
    fun `desktop includes a usable server even without local configuration`() {
        val address = checkNotNull(javaClass.getResourceAsStream("/party-server.txt")).bufferedReader().use { it.readText().trim() }
        assertTrue(address.isNotEmpty() && DesktopListenTogether.normalizeServerUrl(address).isSuccess)
    }

    @Test
    fun `party codes and links keep their server without automatically trusting another host`() {
        val base = "https://party.example.com"
        val other = "https://other.example.com/path"
        fun parse(input: String) = DesktopPartyInvite.parse(input, base, other)
        assertEquals(DesktopPartyInvite("ABC123"), parse(" abc123 "))
        assertEquals(DesktopPartyInvite("ABC123", base), parse("$base/invite/abc123"))
        assertEquals(DesktopPartyInvite("ABC123", other), parse("$other/invite/abc123"))
        assertEquals(DesktopPartyInvite("ABC123"), parse("rechord://party/abc123"))
        assertEquals(DesktopPartyInvite("ABC123", other),
            parse("bitchord://party/ABC123?server=https%3A%2F%2Fother.example.com%2Fpath"))
        assertEquals(DesktopPartyInvite("ABC123", base),
            parse(com.music.bitchord.data.listentogether.JamInvite.url("abc123")))
        listOf("https://untrusted.example/invite/ABC123", "$base/invite/ABC1234",
            "bitchord://party/ABC123?server=https://unknown.example", "ABC1234",
            "$base/invite/ABC123/other", "https://user@party.example.com/invite/ABC123",
            "//party.example.com/invite/ABC123", "rechord://party/abc123?server=$base&server=$other",
        ).forEach { assertEquals(null, parse(it)) }
    }

    @Test
    fun `a server that is not working says why`() {
        assertTrue("switched off" in DesktopListenTogether.troubleOf(503, "<title>Service Suspended</title>"))
        assertTrue("503" in DesktopListenTogether.troubleOf(503, "upstream connect error"))
        assertTrue("not a party server" in DesktopListenTogether.troubleOf(200, "<html>"))
        assertEquals("The party server said 404.", DesktopListenTogether.troubleOf(404, ""))
    }

    @Test
    fun `server address is canonicalized before it is persisted`() {
        assertEquals(
            "https://party.example.com/base",
            DesktopListenTogether.normalizeServerUrl(" PARTY.Example.com/base/ ").getOrThrow(),
        )
        assertEquals("", DesktopListenTogether.normalizeServerUrl("  ").getOrThrow())
    }

    @Test
    fun `unsafe or ambiguous server addresses are rejected`() {
        listOf(
            "ftp://party.example.com",
            "https://user:pass@party.example.com",
            "https://party.example.com?secret=yes",
            "https://party.example.com/#fragment",
            "https://party.example.com/a/../b",
            "party example.com",
            "https://party.example.com:99999",
        ).forEach { address ->
            assertTrue(
                DesktopListenTogether.normalizeServerUrl(address).isFailure,
                "$address should not be accepted",
            )
        }
    }
}
