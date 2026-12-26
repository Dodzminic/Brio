package com.music.bitchord.desktop.connect

import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAddonLimited
import com.music.bitchord.desktop.DesktopAddonSource
import com.music.bitchord.desktop.DesktopAudioQuality
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopPreferenceChunks
import com.music.bitchord.desktop.DesktopSourceConfig
import com.music.bitchord.desktop.DesktopSourceKind
import com.music.bitchord.desktop.DesktopSourceRegistry
import com.music.bitchord.desktop.DesktopStream
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.DesktopTrackLog
import com.music.bitchord.desktop.DesktopTrackMatcher
import com.music.bitchord.desktop.TestAudio
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Brio Connect against servers and audio made up here. No real provider is contacted. */
class ConnectTest {
    private val node = Preferences.userRoot().node("com.music.bitchord.desktop.test.connect")
    private val store = DesktopPersistence(node)
    private val servers = mutableListOf<HttpServer>()

    @AfterTest
    fun clean() {
        servers.forEach { it.stop(0) }
        System.clearProperty("brio.experimental")
        SourceHealthBook.all.value = emptyMap()
        runCatching { node.removeNode() }
    }

    private class Answer(val code: Int, val body: ByteArray, val headers: Map<String, String> = emptyMap()) {
        constructor(body: String, code: Int = 200, headers: Map<String, String> = emptyMap()) : this(code, body.toByteArray(), headers)
    }

    /** A server that notes what it was asked, path and query. */
    private fun serve(asked: MutableCollection<String> = ConcurrentLinkedQueue(), answer: (String) -> Answer): String {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also(servers::add)
        server.createContext("/") { exchange ->
            asked += exchange.requestURI.toString()
            val said = answer(exchange.requestURI.path)
            said.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
            exchange.sendResponseHeaders(said.code, said.body.size.toLong().takeIf { it > 0 } ?: -1)
            exchange.responseBody.use { it.write(said.body) }
        }
        server.start()
        return "http://127.0.0.1:${server.address.port}"
    }

    private fun song(title: String = "Rises", artist: String = "The Band", length: String? = "4:00", id: String = "yt$title$artist$length") =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, durationText = length)

    private fun flac(source: String, bits: Int? = null, rate: Int? = null) =
        DesktopStream("http://x/$source$bits$rate", DesktopStreamFormat(codec = "flac", bitDepth = bits, sampleRateHz = rate), sourceId = source)

    private fun mp3(source: String, kbps: Int = 320) = DesktopStream("http://x/$source", DesktopStreamFormat(codec = "mp3", kbps = kbps), sourceId = source)

    // ── Saving and migration ─────────────────────────────────────────────

    @Test
    fun `personal sources keep their place and stay out of the list an older Brio reads`() {
        val addon = DesktopSourceConfig("a", DesktopSourceKind.ADDON, "Mine", "https://a.example/key123")
        val module = DesktopSourceConfig("m", DesktopSourceKind.CUSTOM_MODULE, "Old module", "https://m.example/index.json")
        val server = DesktopSourceConfig("n", DesktopSourceKind.NAVIDROME, "Home", "https://n.example", user = "me", secret = "salt:token")
        store.saveSourceConfigs(listOf(addon, module))
        store.saveSourceConfigs(listOf(addon, server, module) + store.sourceConfigs().filterNot { it.isUserAdded })

        val back = store.sourceConfigs()
        assertEquals(listOf("a", "n", "m", "jiosaavn", "youtube"), back.map { it.id })
        assertEquals(server, back[1])
        assertEquals(module, back[2], "a module entry is kept exactly as it was")

        val everything = node.keys().associateWith { node.get(it, "") }
        assertFalse(everything.values.any { "salt:token" in it || "key123" in it }, "secrets are sealed")
        // What an older Brio reads: the same key, without the kinds it does not know.
        DesktopPreferenceChunks.remove(node, "source_configs_personal_v1")
        assertEquals(listOf("a", "m", "jiosaavn", "youtube"), store.sourceConfigs().map { it.id })
    }

    @Test
    fun `an unreadable personal list is set aside before anything is written over it`() {
        DesktopPreferenceChunks.write(node, "source_configs_personal_v1", "%%damaged%%")
        store.saveSourceConfigs(store.sourceConfigs())
        assertEquals("%%damaged%%", DesktopPreferenceChunks.read(node, "source_configs_personal_v1_unreadable"))
    }

    @Test
    fun `a source never prints its address or secret`() {
        val config = DesktopSourceConfig("n", DesktopSourceKind.NAVIDROME, "Home", "https://n.example/k3y", user = "me", secret = "s3cret")
        listOf("k3y", "me)", "s3cret", "Home").forEach { assertFalse(it in config.toString(), it) }
        assertFalse("abc" in DesktopTrackLog.redact("api_key=abc client_id=abc https://x.example/abc?t=abc"))
    }

    // ── States ───────────────────────────────────────────────────────────

    @Test
    fun `an addon's refusals and limits are told apart, honoured, and never repeated for every song`() = runBlocking {
        fun addon(id: String, asked: MutableCollection<String>, code: Int, headers: Map<String, String> = emptyMap()) =
            DesktopSourceConfig(id, DesktopSourceKind.ADDON, "Shop", serve(asked) { path ->
                if (path == "/manifest.json") Answer("""{"id":"x","name":"X","resources":["search","stream"]}""") else Answer("{}", code, headers)
            } + "/s3cretkey")
        // The key is part of the address, so the manifest lives under it.
        fun at(id: String, code: Int, headers: Map<String, String> = emptyMap()): Pair<SourceHealth, Int> = runBlocking {
            val asked = ConcurrentLinkedQueue<String>()
            val config = addon(id, asked, code, headers).let { it.copy(baseUrl = it.baseUrl.removeSuffix("/s3cretkey")) }
            val began = System.nanoTime()
            repeat(4) { DesktopAddonSource.matches(config, song("Song $it")) }
            assertTrue((System.nanoTime() - began) / 1_000_000 < 6_000, "$id made a song wait")
            val health = SourceHealthBook.of(id)
            DesktopAddonSource.forget(id)
            health to asked.count { "/search" in it }
        }
        assertEquals(SourceState.SIGN_IN to 1, at("t401", 401).let { it.first.state to it.second })
        assertEquals(SourceState.REFUSED to 1, at("t403", 403).let { it.first.state to it.second })
        val (limited, times) = at("t429", 429, mapOf("Retry-After" to "120"))
        assertEquals(SourceState.LIMITED to 1, limited.state to times)
        assertTrue(assertNotNull(limited.until) - System.currentTimeMillis() in 100_000..121_000)
        assertEquals(SourceState.UNAVAILABLE, at("t502", 502).first.state)
        assertNull(limited.lastOkAt, "nothing is said to have worked that did not")
    }

    @Test
    fun `a wait is read as seconds or as a date`() {
        assertEquals(30_000L, DesktopAddonLimited.waitFrom("30"))
        assertNull(DesktopAddonLimited.waitFrom(null))
        assertNull(DesktopAddonLimited.waitFrom("soon"))
        val date = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).plusMinutes(2))
        assertTrue(assertNotNull(DesktopAddonLimited.waitFrom(date)) in 110_000L..121_000L)
    }

    @Test
    fun `the report names states and nothing private`() {
        val sources = listOf(
            DesktopSourceConfig("a", DesktopSourceKind.ADDON, "Shop", "http://a.example/s3cret"),
            DesktopSourceConfig("n", DesktopSourceKind.NAVIDROME, "", "https://private.example", user = "someone", secret = "s3cret"),
        )
        val lines = ConnectionReport.lines(sources) { SourceHealth(SourceState.REFUSED, checkedAt = 0L) }
        assertTrue("Shop | ADDON | on | REFUSED" in lines[0] && "not encrypted" in lines[0], lines[0])
        listOf("s3cret", "example", "someone").forEach { word -> assertFalse(lines.any { word in it }, word) }
    }

    // ── Quality ──────────────────────────────────────────────────────────

    @Test
    fun `verified quality decides first and the listener's order settles ties`() {
        fun best(quality: DesktopAudioQuality, vararg streams: DesktopStream) =
            streams.fold<DesktopStream, DesktopStream?>(null) { held, next -> DesktopSourceRegistry.betterOf(held, next, quality.name) }?.sourceId
        val top = DesktopAudioQuality.LOSSLESS
        assertEquals("hi", best(top, mp3("lossy"), flac("cd", 16, 44_100), flac("hi", 24, 96_000)))
        assertEquals("first", best(top, flac("first", 16, 44_100), flac("second", 16, 44_100)))
        assertEquals("cd", best(top, flac("cd", 16, 44_100), flac("unstated")), "what is not stated is not taken for more")
        assertEquals("cd", best(DesktopAudioQuality.PREFER_LOSSLESS, flac("hi", 24, 96_000), flac("cd", 16, 44_100), mp3("lossy")))
        assertEquals("hi", best(DesktopAudioQuality.PREFER_LOSSLESS, mp3("lossy"), flac("hi", 24, 96_000)))
    }

    @Test
    fun `audio is measured before it counts, and a false claim costs its source its word`() = runBlocking {
        val folder = Files.createTempDirectory("brio-connect")
        val real = Files.readAllBytes(TestAudio.write(folder.resolve("a.flac"), "flac", "flac"))
        val lossy = Files.readAllBytes(TestAudio.write(folder.resolve("b.mp3"), "mp3", "libmp3lame"))
        val base = serve { path -> if (path == "/real") Answer(200, real) else if (path == "/false") Answer(200, lossy) else Answer("", 404) }
        val claim = DesktopStreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000)
        val honest = DesktopStream("$base/real", claim, sourceId = "honest")
        val liar = DesktopStream("$base/false", claim, sourceId = "liar")
        try {
            val verified = assertNotNull(FormatCheck.verified(honest))
            assertEquals("flac", verified.format.codec)
            assertTrue(verified.format.sampleRateHz != 192_000, "the measured rate replaces the claimed one")
            assertNull(FormatCheck.verified(liar))
            assertNull(FormatCheck.verified(honest.copy(url = "$base/gone")))
            assertTrue(FormatCheck.believed(honest))
            assertFalse(FormatCheck.believed(liar))
            assertEquals("honest", DesktopSourceRegistry.firstTrue(listOf(liar, honest), "LOSSLESS", FormatCheck::verified)?.sourceId)
        } finally {
            FormatCheck.forget("liar")
            folder.toFile().deleteRecursively()
        }
    }

    @Test
    fun `copies that could be different recordings are left alone`() {
        val target = song()
        val sure = song(id = "sure")
        val nameless = song(artist = "", id = "nameless")
        assertEquals(listOf(sure), DesktopTrackMatcher.settled(listOf(nameless, sure), target))
        assertEquals(emptyList(), DesktopTrackMatcher.settled(listOf(nameless, song(artist = "", length = "4:10", id = "other")), target))
        assertEquals(emptyList(), DesktopTrackMatcher.settled(listOf(song(artist = "", length = null)), target), "a title alone is not a recording")
        // The song itself has no length: copies that agree with each other will do, ones that do not will not.
        val untimed = song(length = null)
        assertEquals(2, DesktopTrackMatcher.settled(listOf(song(length = "4:00"), song(length = "4:05")), untimed).size)
        assertEquals(emptyList(), DesktopTrackMatcher.settled(listOf(song(length = "4:00"), song(length = "9:00")), untimed))
    }

    // ── Data ─────────────────────────────────────────────────────────────

    @Test
    fun `limits apply only when Windows says the connection is metered`() {
        assertEquals(Metered.NO, DesktopConnection.meaning(0x1))
        listOf(0x2, 0x4, 0x10001, 0x40001).forEach { assertEquals(Metered.YES, DesktopConnection.meaning(it), "$it") }
        assertEquals(Metered.UNKNOWN, DesktopConnection.meaning(0))
        val top = DesktopAudioQuality.LOSSLESS
        val low = DesktopAudioQuality.LOW
        assertEquals(low, DataPreferences.limited(top, Metered.YES, low))
        assertEquals(top, DataPreferences.limited(top, Metered.UNKNOWN, low))
        assertEquals(low, DataPreferences.limited(low, Metered.YES, DesktopAudioQuality.HIGH), "a limit never raises the choice")
        assertTrue(DataPreferences.mayUpgrade(Metered.UNKNOWN, on = true, pause = true))
        assertFalse(DataPreferences.mayUpgrade(Metered.YES, on = true, pause = true))
        assertFalse(DataPreferences.mayUpgrade(Metered.NO, on = false, pause = false))
        assertEquals(144, DataPreferences.hourly(320))
        println("Windows says: ${DesktopConnection.read()}")
    }

    // ── Providers ────────────────────────────────────────────────────────

    private fun subsonic(inner: String) = Answer("""{"subsonic-response":{"status":"ok","type":"navidrome","serverVersion":"0.58.0 (x)",$inner}}""")

    @Test
    fun `a personal server is matched and streamed as the file it is, without the password`() = runBlocking {
        val asked = ConcurrentLinkedQueue<String>()
        val track = """{"id":"t1","title":"Rises","artist":"The Band","album":"Home","duration":241,"suffix":"flac","bitRate":2100,"bitDepth":24,"samplingRate":96000}"""
        val base = serve(asked) { path ->
            when (path) {
                "/rest/ping.view" -> subsonic("\"x\":1")
                "/rest/getUser.view" -> subsonic("\"user\":{\"downloadRole\":true}")
                "/rest/search3.view" -> subsonic("\"searchResult3\":{\"song\":[$track]}")
                "/rest/getSong.view" -> subsonic("\"song\":$track")
                else -> Answer("", 404)
            }
        }
        val config = DesktopSourceConfig("nav", DesktopSourceKind.NAVIDROME, baseUrl = NavidromeProvider.address("$base/app/"), user = "me", secret = NavidromeProvider.seal("hunter2"), allowDownloads = false)
        val provider = NavidromeProvider(config)
        assertEquals("Navidrome 0.58.0", provider.test().getOrThrow())
        assertEquals(SourceState.CONNECTED, SourceHealthBook.of("nav").state)
        assertTrue(provider.letsSave())
        assertFalse(provider.mayDownload, "only what the listener's server allowed is allowed")

        val match = assertNotNull(provider.match(song()))
        assertNull(match.thumbnailUrl, "a cover's address would carry the sign-in into saved songs")
        val stream = assertNotNull(provider.resolve(match, "LOSSLESS").getOrThrow())
        assertEquals(DesktopStreamFormat(codec = "flac", kbps = 2100, sampleRateHz = 96_000, bitDepth = 24), stream.format)
        assertTrue("format=raw" in stream.url && "id=t1" in stream.url, stream.url)
        assertFalse(asked.any { "hunter2" in it } || "hunter2" in config.secret)
        assertNull(provider.match(song(title = "Rises (Live)")), "another version is not the song")
    }

    @Test
    fun `a turned down sign-in is not tried again until the listener does`() = runBlocking {
        val asked = ConcurrentLinkedQueue<String>()
        val base = serve(asked) { Answer("""{"subsonic-response":{"status":"failed","error":{"code":40,"message":"Wrong username or password"}}}""") }
        val provider = NavidromeProvider(DesktopSourceConfig("nav2", DesktopSourceKind.NAVIDROME, baseUrl = base, user = "me", secret = "a:b"))
        repeat(5) { assertEquals(emptyList(), provider.matches(song("Song $it"))) }
        assertEquals(1, asked.size)
        assertEquals(SourceState.SIGN_IN, SourceHealthBook.of("nav2").state)
        assertTrue(provider.inTrouble)
        assertTrue(provider.test().isFailure)
        assertEquals(2, asked.size)
    }

    @Test
    fun `Jamendo stays out unless it is let in, credits the artist and allows no saving`() = runBlocking {
        val config = DesktopSourceConfig("jam", DesktopSourceKind.JAMENDO, secret = "cl1ent")
        assertNull(DesktopSourceRegistry.provider(config), "off in every ordinary Brio")
        System.setProperty("brio.experimental", "true")
        assertFalse(assertNotNull(DesktopSourceRegistry.provider(config)).mayDownload)

        val asked = ConcurrentLinkedQueue<String>()
        lateinit var base: String
        base = serve(asked) {
            Answer("""{"headers":{"status":"success","code":0},"results":[{"id":"9","name":"Rises","artist_name":"The Band","album_name":"Free","duration":240,
                "audio":"$base/a.flac","license_ccurl":"http://creativecommons.org/licenses/by/4.0/","shareurl":"https://www.jamendo.com/track/9"}]}""")
        }
        val provider = JamendoProvider(config, base, JamendoBudget(store))
        val match = assertNotNull(provider.match(song()))
        assertNull(provider.match(song(artist = "Somebody Famous")), "a cover is not the original")
        val stream = assertNotNull(provider.resolve(match, null).getOrThrow())
        assertNull(stream.format.bitDepth, "nothing Jamendo did not state")
        assertEquals("The Band" to "https://www.jamendo.com/track/9", JamendoProvider.credit.value?.let { it.artist to it.page })
        assertTrue(asked.first().let { "audioformat=flac" in it && "secret" !in it })
    }

    @Test
    fun `the month's requests stop before they run out`() {
        val budget = JamendoBudget(store, most = 2)
        repeat(2) { budget.take() }
        val stop = assertFailsWith<DesktopAddonLimited> { budget.take() }
        assertTrue(stop.until > System.currentTimeMillis())
    }
}
