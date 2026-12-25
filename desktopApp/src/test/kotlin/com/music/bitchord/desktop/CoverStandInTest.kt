package com.music.bitchord.desktop

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CoverStandInTest {
    /** Nothing listens there, so it fails at once, as every address does without a connection. */
    private val unreachable = "http://127.0.0.1:1/cover=w1200-h1200"

    private fun load(saved: (String) -> ByteArray?) = runBlocking {
        val context = PlatformContext.INSTANCE
        ImageLoader.Builder(context).diskCache(null).components { add(CoverStandIn(saved)) }.build()
            .execute(ImageRequest.Builder(context).data(unreachable).build())
    }

    @Test
    fun `a cover that cannot be fetched gives way to the copy on this PC`() {
        val picture = Surface.makeRasterN32Premul(7, 7).makeImageSnapshot().encodeToData()!!.bytes
        val asked = mutableListOf<String>()
        assertEquals(7, assertIs<SuccessResult>(load { asked += it; picture }).image.width)
        assertEquals(listOf(unreachable), asked)
    }

    @Test
    fun `with no copy either it is still a missing cover`() {
        assertIs<ErrorResult>(load { null })
    }
}
