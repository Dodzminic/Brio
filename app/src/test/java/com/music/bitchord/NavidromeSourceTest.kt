package com.music.bitchord

import com.music.bitchord.data.sources.NavidromeSource
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceHealth
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.StreamRequest
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

/** Against a made-up server on this computer. No real one is contacted. */
class NavidromeSourceTest {
    private val asked = ConcurrentLinkedQueue<String>()
    private var server: MockWebServer? = null

    @After
    fun stop() {
        server?.shutdown()
    }

    private fun serve(answer: (String) -> String): NavidromeSource {
        val made = MockWebServer().also { server = it }
        made.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty().also(asked::add)
                val what = path.substringBefore('?').substringAfterLast('/').removeSuffix(".view")
                return MockResponse().setBody("""{"subsonic-response":${answer(what)}}""")
            }
        }
        made.start()
        val blank = SourceConfig(id = "home", kind = SourceKind.NAVIDROME)
        return NavidromeSource(NavidromeSource.edited(blank, "http://127.0.0.1:${made.port}/app/", "me", "open sesame")!!)
    }

    private val song = """{"id":"7","title":"Paper Boats","artist":"Test Tone","album":"Tests","duration":150,"suffix":"flac","bitRate":2900,"samplingRate":96000,"bitDepth":24}"""

    @Test
    fun aSongIsFoundAndPlayedAsTheOriginalFile() = runBlocking {
        val source = serve { what -> if (what == "getSong") """{"status":"ok","song":$song}""" else """{"status":"ok","searchResult3":{"song":[$song,{"id":""}]}}""" }
        val row = source.search("paper boats").single()
        assertEquals("src:home::7", row.videoId)
        assertEquals("2:30", row.durationText)
        assertTrue(row.sourceHiRes)
        assertNull("a cover address would carry the sign-in", row.thumbnailUrl)
        val stream = source.stream("7", StreamRequest.Lossless)!!
        assertTrue("format=raw" in stream.url)
        assertEquals(96_000, stream.format.sampleRateHz)
        assertEquals(150, stream.durationSec)
        assertFalse("the password never travels", asked.any { "sesame" in it } || "sesame" in stream.url)
    }

    @Test
    fun aRefusedSignInIsNotRepeated() = runBlocking {
        val source = serve { """{"status":"failed","error":{"code":40,"message":"Wrong username or password"}}""" }
        assertTrue(source.health() is SourceHealth.Rejected)
        repeat(3) { runCatching { source.search("anything") } }
        assertTrue(source.health() is SourceHealth.Rejected)
        assertEquals(1, asked.size)
    }

    @Test
    fun aStoredSignInIsNeverSentToAnotherServer() {
        val saved = NavidromeSource.edited(SourceConfig(kind = SourceKind.NAVIDROME), "music.example.com/rest/", "me", "secret")!!
        assertEquals("https://music.example.com", saved.baseUrl)
        assertFalse("secret" in saved.secret)
        assertEquals(saved, NavidromeSource.edited(saved, saved.baseUrl, "me", ""))
        assertNull(NavidromeSource.edited(saved, "https://other.example.com", "me", ""))
        assertNull(NavidromeSource.edited(saved, saved.baseUrl, "", ""))
        assertNotNull(NavidromeSource.edited(saved, "https://other.example.com", "", "an-api-key"))
    }
}
