package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSpotifyWebTokenTest {
    private val now = 1_800_000_000_000L

    @Test
    fun `reads a signed-in token and keeps its expiry in milliseconds`() {
        val (token, anonymous) = DesktopSpotifyWebToken.parse(
            """{"clientId":"c1","accessToken":"abc","accessTokenExpirationTimestampMs":${now + 3_000_000},"isAnonymous":false}""",
            now,
        )!!
        assertFalse(anonymous)
        assertEquals("abc", token.token)
        assertEquals(now + 3_000_000, token.expiresAtMs)
        assertEquals("c1", token.clientId)
    }

    @Test
    fun `flags an anonymous token so it is never used as the sign-in`() {
        val (_, anonymous) = DesktopSpotifyWebToken.parse(
            """{"accessToken":"abc","accessTokenExpirationTimestampMs":${now + 1},"isAnonymous":true}""",
            now,
        )!!
        assertTrue(anonymous)
    }

    @Test
    fun `an expiry already past falls back to an hour from now`() {
        val (token, _) = DesktopSpotifyWebToken.parse(
            """{"accessToken":"abc","accessTokenExpirationTimestampMs":${now - 1}}""",
            now,
        )!!
        assertEquals(now + 3_600_000, token.expiresAtMs)
    }

    @Test
    fun `an error reply is not a token`() {
        assertNull(DesktopSpotifyWebToken.parse("""{"totpVerExpired":"error","error":{"code":400}}""", now))
        assertNull(DesktopSpotifyWebToken.parse("not json", now))
    }
}
