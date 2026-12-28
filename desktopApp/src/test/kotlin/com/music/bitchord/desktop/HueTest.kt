package com.music.bitchord.desktop

import com.music.bitchord.desktop.refined.hueOf
import kotlin.test.Test
import kotlin.test.assertEquals

class HueTest {
    /** The shared sum must stand where the PC's own stood, or a saved colour would move its slider. */
    @Test fun `a hue is the one Java gives`() {
        for (r in 0..255 step 15) for (g in 0..255 step 15) for (b in 0..255 step 15) {
            val color = 0xFF shl 24 or (r shl 16) or (g shl 8) or b
            assertEquals(java.awt.Color.RGBtoHSB(r, g, b, null)[0], hueOf(color), 0.0001f, "$r $g $b")
        }
    }
}
