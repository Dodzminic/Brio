package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopCassetteExchangeTest {
    private val exchange = DesktopCassetteExchange

    @Test
    fun receiverIsEmptyForTheEntireDefinedInterval() {
        for (millisecond in 800..949) {
            val t = millisecond / exchange.DURATION_MS.toFloat()
            for (direction in -1..1) {
                assertEquals(0f, exchange.outgoing(t, direction).opacity)
                assertEquals(0f, exchange.incoming(t, direction).opacity)
            }
        }
    }

    @Test
    fun bothDirectionsReleaseAndReturnToSameSeatedPose() {
        for (direction in -1..1) {
            assertEquals(CassettePose(), exchange.outgoing(0f, direction))
            assertTrue(exchange.outgoing(0.43f, direction).y * (if (direction < 0) 1 else -1) > 0)
            assertTrue(exchange.outgoing(0.43f, direction).tilt < 0)
            assertTrue(exchange.incoming(0.70f, direction).y * (if (direction < 0) -1 else 1) > 0)
            assertEquals(CassettePose(), exchange.incoming(1f, direction))
        }
    }

    @Test
    fun retargetingAnInsertionUsesItsCurrentPose() {
        val partiallyInserted = exchange.incoming(0.70f, 1)
        val outgoing = exchange.outgoing(exchange.RELEASE_END, -1, partiallyInserted)
        assertEquals(partiallyInserted, outgoing)
        assertEquals(0f, exchange.outgoing(exchange.EMPTY_START, -1, partiallyInserted).opacity)
    }

    @Test
    fun acceleratedTapeTransferAndWindingFollowDirection() {
        val tape = DesktopTapeSimulation()
        val start = 0.4f
        assertEquals(start, exchange.transfer(0f, start, 1), 0.0001f)
        assertEquals(0.99f, exchange.transfer(exchange.TRANSFER_END, start, 1), 0.0001f)
        assertEquals(0.01f, exchange.transfer(exchange.TRANSFER_END, start, -1), 0.0001f)
        val next = exchange.winding(exchange.TRANSFER_END, start, 1, 180_000, tape)
        val previous = exchange.winding(exchange.TRANSFER_END, start, -1, 180_000, tape)
        assertTrue(next.supply > 0 && next.takeUp > 0)
        assertTrue(previous.supply < 0 && previous.takeUp < 0)
    }

    @Test
    fun cassetteSeekIsAvailableOnlyWhenSeated() {
        assertFalse(exchange.canSeek(0.10f, false))
        assertFalse(exchange.canSeek(0.40f, false))
        assertFalse(exchange.canSeek(0.91f, false))
        assertTrue(exchange.canSeek(exchange.SEATED_AT, false))
        assertFalse(exchange.canSeek(0.99f, true))
        assertTrue(exchange.canSeek(1f, true))
    }
}
