package com.music.bitchord.data.sources

import com.music.bitchord.data.sources.GoogleClient.Asked
import com.music.bitchord.data.sources.GoogleClient.Reply
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking

class YouTubeAccountTest {
    private val asked = mutableListOf<Asked>()
    private fun client(id: String = "123-abc.apps.googleusercontent.com", answer: (Asked) -> Reply) = GoogleClient(id) { asked += it; answer(it) }
    private val token = Reply(200, """{"access_token":"A","expires_in":3600,"refresh_token":"R","scope":"${GoogleClient.SCOPE}"}""")
    private fun data(answer: (Asked) -> Reply) = YouTubeData(client { if (it.form != null) token else answer(it) }, "R")

    @Test fun `the page is Google's own and asks only to look`() {
        val page = client { token }.page("CH", "ST")
        assertTrue(page.startsWith("https://accounts.google.com/o/oauth2/v2/auth?client_id=123-abc.apps.googleusercontent.com&redirect_uri=com.googleusercontent.apps.123-abc%3A%2Fsigned-in&"))
        assertTrue("youtube.readonly" in page && "code_challenge=CH&code_challenge_method=S256&state=ST" in page && "secret" !in page)
        assertTrue(client { token }.valid)
        for (id in listOf("", "YOUR_ID", "123-abc.apps.googleusercontent.com.evil.example")) assertFalse(client(id) { token }.valid)
    }

    @Test fun `only the answer to this sign-in counts`() {
        val client = client { token }
        val back = "com.googleusercontent.apps.123-abc:/signed-in"
        assertEquals("4/x y", client.code("$back?state=ST&code=4%2Fx%20y", "ST"))
        assertNull(client.code("$back?error=access_denied&state=ST", "ST"))
        for (bad in listOf("$back?state=other&code=c", "$back?code=c", "evil:/signed-in?state=ST&code=c", "$back?state=ST")) assertFailsWith<ServerProblem> { client.code(bad, "ST") }
    }

    @Test fun `a box left empty at Google is said and a withdrawn sign-in too`() = runBlocking<Unit> {
        assertFailsWith<ServerProblem> { client { Reply(200, """{"access_token":"A","scope":"openid"}""") }.tokens("c", "v") }
        assertFailsWith<SignedOut> { client { Reply(400, """{"error":"invalid_grant"}""") }.renewed("R") }
        assertFailsWith<ServerProblem> { client { Reply(0, "") }.renewed("R") }
    }

    @Test fun `the profile is the chosen channel and its secret is never written out`() = runBlocking<Unit> {
        val mine = data { Reply(200, """{"items":[{"id":"UC1","snippet":{"title":"Ana","customUrl":"@ana","thumbnails":{"default":{"url":"https://p/1"}}}}]}""") }.profile()
        assertEquals(listOf("UC1", "Ana", "@ana", "https://p/1", "R"), listOf(mine.id, mine.name, mine.handle, mine.picture, mine.refresh))
        assertFalse("R" in "$mine".removePrefix("YouTubeAccount"))
        assertFailsWith<ServerProblem> { data { Reply(200, """{"items":[]}""") }.profile() }
        assertEquals("Ana", mine.fresh(mine.checkedMs + 1).name)
        assertEquals("" to null, mine.fresh(mine.checkedMs + 31L * 86_400_000).let { it.handle to it.picture })
    }

    @Test fun `lists leave out what is gone and go on where they stopped`() = runBlocking<Unit> {
        val part = data { Reply(200, """{"nextPageToken":"N","items":[
            {"snippet":{"title":"Rain &amp; Sun","videoOwnerChannelTitle":"Ana","resourceId":{"videoId":"abcdefghijk"}}},
            {"snippet":{"title":"Private video","resourceId":{"videoId":"abcdefghijl"}}},
            {"snippet":{"title":"Odd","videoOwnerChannelTitle":"B","resourceId":{"videoId":"../x"}}}]}""") }.playlist("PL1", "M")
        assertEquals(listOf("Rain & Sun"), part.all.map { it.title })
        assertEquals("N", part.next)
        assertTrue("playlistId=PL1&maxResults=50&pageToken=M" in asked.last().address && asked.last().token == "A" && "A" !in asked.last().address.substringAfter("pageToken"))
    }

    @Test fun `every long list asks for its next page`() = runBlocking<Unit> {
        val ours = data { Reply(200, """{"items":[],"nextPageToken":"P2"}""") }
        ours.liked("P1"); ours.popular("PH", "P1"); ours.playlists("P1"); ours.playlist("PL", "P1")
        asked.filter { it.form == null }.forEach { assertTrue("pageToken=P1" in it.address, it.address) }
    }

    @Test fun `one renewal serves all and a dead sign-in is asked once`() = runBlocking<Unit> {
        val ours = data { Reply(200, "{}") }
        List(5) { async { ours.playlists() } }.awaitAll()
        assertEquals(1, asked.count { it.form != null })
        asked.clear()
        val gone = data { Reply(401, "{}") }
        repeat(3) { assertFailsWith<SignedOut> { gone.liked() } }
        assertEquals(2, asked.count { it.form == null })
    }

    @Test fun `a used up day is said in words`() = runBlocking<Unit> {
        val said = assertFailsWith<ServerProblem> { data { Reply(403, """{"error":{"errors":[{"reason":"quotaExceeded"}]}}""") }.search("x") }
        assertTrue("today" in said.message!!)
    }

    @Test fun `YouTube plays only in its own player`() {
        assertEquals("https://www.youtube.com/embed/a?playsinline=1&autoplay=1&rel=0&playlist=b,c", YouTubeData.player(listOf("a", "b", "c")))
        assertFalse("playlist" in YouTubeData.player(listOf("a")))
    }
}
