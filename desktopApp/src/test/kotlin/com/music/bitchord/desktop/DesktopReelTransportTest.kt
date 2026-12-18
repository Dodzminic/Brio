package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopReelTransportTest {
    private val deck = DesktopReelGeometry
    private val exchange = DesktopReelExchange
    private val tape = DesktopTapeSimulation(hubRadius = 52.0, fullRadius = 126.0, tapeSpeed = 190.5)

    @Test
    fun routeRemainsTangentToBothPacksAndEveryGuide() {
        for (progress in 0..100) {
            val radii = tape.radii(progress / 100f, 180_000)
            val supply = tape.normalizedRadius(radii.supply) * deck.FULL_PACK_RADIUS
            val takeUp = tape.normalizedRadius(radii.takeUp) * deck.FULL_PACK_RADIUS
            val circles = listOf(ReelCircle(deck.leftHub, supply)) + deck.guides + ReelCircle(deck.rightHub, takeUp)
            val spans = deck.tapeRoute(supply, takeUp)
            assertEquals(5, spans.size)
            for (i in spans.indices) {
                val span = spans[i]
                val start = span.start - circles[i].center
                val end = span.end - circles[i + 1].center
                val direction = span.end - span.start
                assertEquals(circles[i].radius, start.length(), 0.002f)
                assertEquals(circles[i + 1].radius, end.length(), 0.002f)
                assertEquals(0f, start.x * direction.x + start.y * direction.y, 0.05f)
                assertEquals(0f, end.x * direction.x + end.y * direction.y, 0.05f)
            }
            // Entering and leaving each guide must follow the same winding direction,
            // otherwise the tape makes a cusp despite both spans individually being tangent.
            for (i in deck.guides.indices) {
                val center = deck.guides[i].center
                val incoming = spans[i]
                val outgoing = spans[i + 1]
                val entryRadius = incoming.end - center
                val exitRadius = outgoing.start - center
                val entryTravel = incoming.end - incoming.start
                val exitTravel = outgoing.end - outgoing.start
                assertTrue(entryRadius.x * entryTravel.y - entryRadius.y * entryTravel.x < 0f)
                assertTrue(exitRadius.x * exitTravel.y - exitRadius.y * exitTravel.x < 0f)
                assertTrue(shortestReelAngle(reelAngle(center, incoming.end), reelAngle(center, outgoing.start)) <= 0f)
            }
        }
    }

    @Test
    fun tapeQuantityIsConservedAndFullReelsTurnMoreSlowly() {
        val initial = tape.radii(0f, 180_000)
        val middle = tape.radii(0.5f, 180_000)
        val end = tape.radii(1f, 180_000)
        assertEquals(initial.supply, end.takeUp, 0.00001)
        assertEquals(initial.takeUp, end.supply, 0.00001)
        assertEquals(initial.supply * initial.supply + initial.takeUp * initial.takeUp,
            middle.supply * middle.supply + middle.takeUp * middle.takeUp, 0.0001)
        val rotation = tape.rotationDelta(0f, 0.01f, 180_000)
        assertTrue(rotation.takeUp > rotation.supply)
    }

    @Test
    fun exchangeHasMandatoryEmptyTransportThenMountAndRethread() {
        for (millisecond in 850 until 950) {
            val t = millisecond.toFloat() / exchange.DURATION_MS
            assertEquals(0f, exchange.outgoing(t).opacity, 0f)
            assertEquals(0f, exchange.incoming(t).opacity, 0f)
            assertEquals(0f, exchange.outgoingThread(t), 0f)
            assertEquals(0f, exchange.incomingThread(t), 0f)
        }
        assertEquals(ReelMountPose(), exchange.outgoing(0f))
        assertTrue(exchange.outgoing(0.45f).lift < 0f)
        assertTrue(exchange.incoming(0.65f).lift > 0f)
        assertTrue(exchange.outgoing(0.45f, reverse = true).lift > 0f)
        assertTrue(exchange.incoming(0.65f, reverse = true).lift < 0f)
        assertEquals(ReelMountPose(), exchange.incoming(1f))
        assertEquals(1f, exchange.incomingThread(1f), 0f)
        assertFalse(exchange.canSeek(exchange.THREAD_START, false))
        assertTrue(exchange.canSeek(1f, false))
    }

    @Test
    fun interruptedReelMountStartsRemovalAtItsExistingPose() {
        val partlyMounted = exchange.incoming(0.64f)
        assertEquals(partlyMounted, exchange.outgoing(exchange.DISENGAGE_END, interrupted = partlyMounted))
        assertEquals(0f, exchange.outgoing(exchange.EMPTY_START, interrupted = partlyMounted).opacity, 0f)
    }

    @Test
    fun rapidTransferStartsAtActualPositionAndWindsInBothDirections() {
        assertEquals(0.4f, exchange.transfer(0f, 0.4f, false), 0f)
        assertEquals(0.99f, exchange.transfer(exchange.TRANSFER_END, 0.4f, false), 0.0001f)
        assertEquals(0.01f, exchange.transfer(exchange.TRANSFER_END, 0.4f, true), 0.0001f)
        val forward = exchange.winding(exchange.TRANSFER_END, 0.4f, false, 180_000, tape)
        val reverse = exchange.winding(exchange.TRANSFER_END, 0.4f, true, 180_000, tape)
        assertTrue(forward.supply > 0 && forward.takeUp > 0)
        assertTrue(reverse.supply < 0 && reverse.takeUp < 0)
    }

    @Test
    fun angularSeekingCrossesTheWrapInTheCorrectDirection() {
        assertEquals(20f, shortestReelAngle(170f, -170f), 0f)
        assertEquals(-20f, shortestReelAngle(-170f, 170f), 0f)
        assertEquals(-0.25f, reelSeekDelta(270f, 180_000L), 0.0001f)
        assertEquals(0.25f, reelSeekDelta(-270f, 180_000L), 0.0001f)
        assertEquals(0f, reelSeekDelta(90f, 0L), 0f)
    }
}
