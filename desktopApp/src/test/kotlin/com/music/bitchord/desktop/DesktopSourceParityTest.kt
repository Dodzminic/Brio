package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress

class DesktopSourceParityTest {
    @Test
    fun `module track ids retain the configured source`() {
        assertEquals(
            DesktopModuleSource.ModuleTrackRef("custom-id", "tidal", "track-42"),
            DesktopModuleSource.parseTrack("module:custom-id::tidal::track-42"),
        )
    }

    @Test
    fun `legacy module track ids remain readable`() {
        assertEquals(
            DesktopModuleSource.ModuleTrackRef(null, "tidal", "track-42"),
            DesktopModuleSource.parseTrack("module:tidal::track-42"),
        )
    }

    @Test
    fun `malformed module track ids are rejected`() {
        assertNull(DesktopModuleSource.parseTrack("module:"))
        assertNull(DesktopModuleSource.parseTrack("youtube-video-id"))
    }

    @Test
    fun `source kinds follow android priority`() {
        assertEquals(
            listOf(
                DesktopSourceKind.ADDON,
                DesktopSourceKind.CUSTOM_MODULE,
                DesktopSourceKind.MODULE,
                DesktopSourceKind.JIOSAAVN,
                DesktopSourceKind.YOUTUBE,
                DesktopSourceKind.NAVIDROME,
                DesktopSourceKind.JAMENDO,
            ),
            DesktopSourceKind.entries,
        )
        // The walk is ranked rather than declared.
        assertEquals(
            listOf(0, 0, 1, 2, 3, 0, 0),
            DesktopSourceKind.entries.map { it.rank },
        )
    }

    @Test
    fun `a module source is recognised but its code is never fetched or run`() = runBlocking {
        val asked = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            asked += exchange.requestURI.path
            val index = exchange.requestURI.path == "/index.json"
            val bytes = (if (index) """{"category:music":[{"id":"fake","name":"Fake Module","download":"module.js"}]}""" else "module.exports = {}").toByteArray()
            exchange.sendResponseHeaders(if (index) 200 else 404, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/index.json"
            assertEquals(DesktopDetectedFormat.ModuleIndex(1, url), DesktopSourceFormats.identify(url).getOrThrow())
            val config = DesktopSourceConfig("custom-test", DesktopSourceKind.CUSTOM_MODULE, "Test source", url)
            asked.clear()
            assertNull(DesktopSourceRegistry.provider(config))
            assertEquals(true, DesktopSourceRegistry.test(config).isFailure)
            assertEquals(emptyList(), asked.toList(), "nothing may be asked of a module server")
        } finally {
            server.stop(0)
        }
    }
}
