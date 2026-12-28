package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.music.bitchord.desktop.refined.refinedPicture
import com.music.bitchord.ui.player.PlayerArtworkFrame
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class DesktopSignatureTest {
    private val g = SignatureGeometry

    @Test
    fun `tape packs follow the playhead between hub and full reel`() {
        fun packs(p: Float) = cassetteTape.radii(p, 200_000).let { g.packRadius(it.supply) to g.packRadius(it.takeUp) }
        assertEquals(g.FULL_RADIUS, packs(0f).first, 1e-3f)
        assertEquals(g.HUB_RADIUS, packs(0f).second, 1e-3f)
        assertEquals(g.HUB_RADIUS, packs(1f).first, 1e-3f)
        assertEquals(g.FULL_RADIUS, packs(1f).second, 1e-3f)
        // The tape that leaves one reel is the tape on the other, wherever the song is.
        val whole = packs(0f).let { it.first * it.first + it.second * it.second }
        for (i in 0..20) packs(i / 20f).let { assertEquals(whole, it.first * it.first + it.second * it.second, 1e-3f) }
        // An unknown length or a broken position shows a whole reel, never a wrong one.
        assertEquals(g.FULL_RADIUS, g.packRadius(cassetteTape.radii(Float.NaN, 0).supply), 1e-3f)
    }

    @Test
    fun `the rendered steps meet without a jump`() {
        assertEquals(0 to 0f, g.step(0.0, 8, 120.0))
        assertEquals(0 to 0f, g.step(360.0, 8, 120.0))
        assertEquals(7, g.step(-1.0, 8, 120.0).first)
        for (tenth in -4000..4000) {
            val angle = tenth / 10.0
            val (index, part) = g.step(angle, 8, 120.0)
            assertTrue(index in 0..7 && part in 0f..1f)
            val off = (index * 15.0 + part * 15.0 - angle).mod(120.0)
            assertTrue(minOf(off, 120 - off) < 1e-3, "$angle")
        }
    }

    @Test
    fun `tape leaves both packs at right angles to their radius`() {
        for (left in listOf(true, false)) for (radius in listOf(g.HUB_RADIUS, 1.5f, g.FULL_RADIUS)) {
            val (roller, pack) = g.tapeRun(left, radius)
            val hub = Offset(if (left) -g.HUB_X else g.HUB_X, g.HUB_Y)
            val spoke = pack - hub
            val run = roller - pack
            assertEquals(radius, spoke.getDistance(), 1e-3f)
            assertEquals(0f, spoke.x * run.x + spoke.y * run.y, 1e-2f)
            // On the outside of the shell, where the rendered run between the rollers picks it up.
            assertTrue(abs(pack.x) > g.HUB_X && abs(roller.x) > 4f)
        }
    }

    @Test
    fun `turning a reel seeks and stops at the ends of the song`() {
        assertEquals(0.5f + 12_000f / 240_000, signatureScrub(0.5f, 360.0, 240_000), 1e-5f)
        assertEquals(0.5f - 6_000f / 240_000, signatureScrub(0.5f, -180.0, 240_000), 1e-5f)
        assertEquals(0f, signatureScrub(0.01f, -9_000.0, 240_000))
        assertEquals(1f, signatureScrub(0.99f, 9_000.0, 240_000))
        assertEquals(0.3f, signatureScrub(0.3f, 360.0, 0))
        assertEquals(true, g.reelAt(g.hub(true, g.PLATE_Z)))
        assertEquals(false, g.reelAt(g.hub(false, g.PLATE_Z) + Offset(100f, -100f)))
        assertNull(g.reelAt(g.place(0f, -2.5f, 0f)))
    }

    @Test
    fun `reels blur while winding, not while playing`() {
        fun settled(degreesPerSecond: Double) = ReelBlur().let { blur ->
            var last = 0f
            for (i in 0..60) last = blur.sample(degreesPerSecond * i / 60, 1_000_000_000L + i * 16_666_667L)
            last
        }
        assertEquals(0f, settled(0.0))
        assertEquals(0f, settled(280.0))
        assertEquals(1f, settled(2_000.0), 0.01f)
        assertEquals(1f, settled(-2_000.0), 0.01f)
    }

    @Test
    fun `a metal reel runs up and down without turning back`() {
        val duration = 240_000L
        val motion = TapeReelMotion(cassetteTape, 0f, METAL_REEL_EASING)
        val turns = mutableListOf<Double>()
        var at = 0f
        repeat(60) { at += 1f / 60 * 1000 / duration; turns += motion.sample(at, duration, 1.0 / 60).supply }
        // Pause: the playhead stops, the reel coasts on and stands still.
        motion.rebase(at, duration)
        repeat(45) { turns += motion.sample(at, duration, 1.0 / 60).supply }
        val steps = turns.zipWithNext { a, b -> b - a }
        assertTrue(steps.all { it >= 0 })
        assertTrue(steps[0] < steps[30] && steps[60] > steps[75])
        assertTrue(steps.last() < 0.1)
    }

    @Test
    fun `packs wind to a seek and then stay with the playhead`() {
        var shown = 0.1f
        repeat(15) { shown = follow(shown, 0.9f, 1.0 / 60) }
        assertTrue(shown > 0.8f && shown < 0.9f)
        repeat(60) { shown = follow(shown, 0.9f, 1.0 / 60) }
        assertEquals(0.9f, shown)
        assertEquals(0.4f, follow(Float.NaN, 0.4f, 1.0 / 60))
    }

    @Test
    fun `one cassette follows the other without an empty moment and both ends meet the seat`() {
        for (direction in listOf(-1, 0, 1)) {
            for (i in 0..100) {
                val t = i / 100f
                val seen = DesktopCassetteExchange.signatureOutgoing(t, direction).opacity + DesktopCassetteExchange.signatureIncoming(t, direction).opacity
                assertTrue(seen > 0.75f, "$direction at $t: $seen")
            }
            assertEquals(CassettePose(), DesktopCassetteExchange.signatureOutgoing(0f, direction))
            assertEquals(CassettePose(), DesktopCassetteExchange.signatureIncoming(1f, direction))
            // Skipping again halfway picks the arriving cassette up from exactly where it is.
            val caught = DesktopCassetteExchange.signatureIncoming(0.7f, direction)
            assertEquals(caught, DesktopCassetteExchange.signatureOutgoing(DesktopCassetteExchange.RELEASE_END, direction, caught))
        }
    }

    @Test
    fun `pictures are kept no larger than the screen needs`() {
        assertEquals(0.25f, signatureLevel(200f))
        assertEquals(0.625f, signatureLevel(854f))
        assertEquals(1f, signatureLevel(1500f))
        assertEquals(1f, signatureLevel(4000f))
    }

    private fun frame(at: Float, playing: Boolean = false, artwork: Any? = null) = PlayerArtworkFrame(
        trackKey = "a", previousKey = null, nextKey = null, title = "Midnight Current", artist = "The Harbour Lights", artwork = artwork,
        accent = Color.Unspecified, playing = playing, durationMs = 227_000, shown = { at }, onScrub = {}, onFinish = {}, onCancel = {},
        reducedMotion = false, preview = false,
    )

    @Test
    fun `it draws from the shipped pictures and lets them go`() {
        val store = SignatureAssets.store
        val platinum = SignatureFinish.PLATINUM
        val small = Any()
        val large = Any()
        fun loaded(level: Float) = runBlocking { withTimeout(20_000) { store.sets.first { it[platinum]?.level == level }.getValue(platinum) } }
        store.acquire(small, platinum, 0.5f)
        val half = loaded(0.5f)
        // The larger of two on screen decides, and the smaller one shares its pictures.
        store.acquire(large, platinum, 0.75f)
        val set = loaded(0.75f)
        assertTrue(set.bytes < 28_000_000, "${set.bytes} bytes of pictures")
        assertTrue(half.bytes < set.bytes / 2 + 100_000)
        fun shot(name: String, at: Float) = refinedPicture(name, 1080, 720) {
            Box(Modifier.fillMaxSize().background(Color(0xFF101114))) { DesktopCassetteArtwork(frame(at), Modifier.fillMaxSize(), skinOverride = CassetteSkin.SIGNATURE) }
        }
        val start = shot("signature-start", 0f)
        assertTrue(start.size > 200_000)
        assertTrue(!start.contentEquals(shot("signature-late", 0.8f)))
        store.release(small)
        store.release(large)
        runBlocking { withTimeout(15_000) { while (store.sets.value.isNotEmpty()) delay(100) } }
        assertNull(SignatureAssets.ready(platinum, null, 0.75f))
    }

    @Test
    fun `a standing picture needs few parts and looks the same`() {
        val black = SignatureFinish.BLACK
        val user = Any()
        fun loaded(store: SignatureStore<SignatureFinish, SignatureSet>) = store.run { acquire(user, black, 0.25f); runBlocking { withTimeout(20_000) { sets.first { black in it }.getValue(black) } } }
        val whole = loaded(SignatureAssets.store)
        val still = loaded(SignatureAssets.stills)
        assertTrue(still.images.distinct().size <= 12, "${still.images.distinct().size} pictures")
        fun drawn(set: SignatureSet) = signatureRaster(400, 266) { canvas ->
            canvas.scale(400 / SignatureGeometry.WIDTH, 266 / SignatureGeometry.HEIGHT)
            canvas.drawSignature(set, set.front, 300f, 200f, 0.0, 0.0, 0f, 0f, false, 0.4f)
        }.encodeToData()!!.bytes
        assertTrue(drawn(whole).contentEquals(drawn(still)))
        SignatureAssets.store.release(user)
        SignatureAssets.stills.release(user)
    }
}
