package com.music.bitchord.data.model

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FlacTagsTest {
    private fun big(n: Int, count: Int) = ByteArray(count) { (n shr (8 * (count - 1 - it))).toByte() }
    private fun little(n: Int) = big(n, 4).reversedArray()
    private fun block(kind: Int, body: ByteArray, last: Boolean = false) = byteArrayOf((kind or if (last) 0x80 else 0).toByte()) + big(body.size, 3) + body
    private fun text(t: String) = t.encodeToByteArray()
    private val info = ByteArray(34).also { it[12] = 1; it[13] = 0x70 }
    private val comments = little(4) + text("Brio") + little(3) + listOf("title=Élan", "ARTIST=Ana", "Artist=Bo").map { text(it) }.fold(ByteArray(0)) { all, t -> all + little(t.size) + t }
    private val picture = big(3, 4) + big(9, 4) + text("image/png") + big(0, 4) + ByteArray(16) + big(3, 4) + byteArrayOf(7, 8, 9)
    private val file = text("fLaC") + block(0, info) + block(4, comments) + block(6, picture, last = true) + ByteArray(20)

    @Test fun `names picture and bit depth are read`() {
        val tags = assertNotNull(FlacTags.read(file))
        assertEquals(mapOf("TITLE" to "Élan", "ARTIST" to "Ana"), tags.names)
        assertContentEquals(byteArrayOf(7, 8, 9), tags.picture)
        assertEquals(24, tags.bitsPerSample)
    }

    @Test fun `damaged and other files do no harm`() {
        assertNull(FlacTags.read(text("RIFF....")))
        assertNull(FlacTags.read(ByteArray(0)))
        for (cut in 4 until file.size) FlacTags.read(file.copyOf(cut))
        for (at in 4 until file.size) FlacTags.read(file.copyOf().also { it[at] = -1 })
    }
}
