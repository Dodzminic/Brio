package com.music.bitchord.desktop

import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

class DesktopTrayIconTest {
    /** The tray glyph must still be mostly ink at the tray's 16 px, not a speck. */
    @Test
    fun theTrayIconIsLegibleAtSixteenPixels() {
        val svg = File("src/main/composeResources/drawable/tray_icon.svg").readBytes()
        for (size in listOf(16, 32)) {
            val image = renderSvg(svg, size)!!.toImage()
            System.getenv("TRAY_ICON_DUMP")?.let { ImageIO.write(image, "png", File(it, "tray$size.png")) }
            var inked = 0
            for (y in 0 until image.height) for (x in 0 until image.width) {
                if ((image.getRGB(x, y) ushr 24) > 128) inked++
            }
            assertTrue(inked > size * size / 6, "only $inked of ${size * size} pixels drawn at $size px")
        }
    }
}
