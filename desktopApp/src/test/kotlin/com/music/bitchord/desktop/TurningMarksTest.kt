package com.music.bitchord.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.music.bitchord.ui.player.TurningMarks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TurningMarksTest {
    private fun drawn(marks: TurningMarks, degrees: Float) = ImageBitmap(100, 100).also { image ->
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(100f, 100f)) {
            with(marks) { draw(Offset(50f, 50f), 20f, 45f, degrees) }
        }
    }.toPixelMap()

    @Test
    fun `the streaks turn with the record and the tape, and stay inside their ring`() {
        for (marks in listOf(TurningMarks.vinyl, TurningMarks.tape)) {
            val still = drawn(marks, 0f)
            val turned = drawn(marks, 90f)
            var streaks = 0
            for (x in 5 until 95) for (y in 5 until 95) {
                // A quarter turn clockwise takes the point (x, y) to (99 - y, x).
                // Up to a hair, where a gradient this steep falls between two points of so small a picture.
                assertEquals(still[x, y].alpha, turned[99 - y, x].alpha, 0.06f)
                if (still[x, y].alpha > 0.1f) streaks++
            }
            assertTrue(streaks > 500, "only $streaks points show a streak")
            assertEquals(0f, still[50, 50].alpha)
            assertEquals(0f, still[1, 1].alpha)
        }
    }

    @Test
    fun `a stretch of tape is shortened at both ends and the pattern keeps its length`() {
        val pattern = floatArrayOf(34f, 38f, 22f, 30f)
        for (inset in softSteps(6f)) assertEquals(pattern.sum(), shorter(pattern, inset).sum(), 0.001f)
        assertEquals(listOf(22f, 50f, 10f, 42f), shorter(pattern, 6f).toList())
    }

    @Test
    fun `the streaks go round the ring in order, so the colours never fold back`() {
        for (marks in listOf(TurningMarks.vinyl, TurningMarks.tape)) {
            val places = marks.stops.map { it.first }
            assertEquals(places.sorted(), places)
            assertTrue(places.first() >= 0f && places.last() <= 1f)
        }
    }
}
