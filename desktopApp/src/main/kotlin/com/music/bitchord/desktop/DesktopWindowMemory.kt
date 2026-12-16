package com.music.bitchord.desktop

import java.awt.GraphicsEnvironment
import java.awt.Rectangle

/**
 * How the window was left, so the next start opens the same way: its last ordinary size and place,
 * and whether it was maximized. Nothing saved yet means a first start, which opens maximized.
 * Full screen is not remembered; it is something the player asks for, not a way of leaving the app.
 */
internal object DesktopWindowMemory {
    private const val KEY = "window_placement"

    /** In the window's own units, the same ones Compose's dp map to here. */
    data class Saved(val bounds: Rectangle, val maximized: Boolean)

    fun load(): Saved? = parse(DesktopPersistence().string(KEY))?.takeIf { onScreen(it.bounds) }

    /** [bounds] is the ordinary size and place; while maximized the last ordinary one is kept. */
    fun save(bounds: Rectangle?, maximized: Boolean) {
        val kept = bounds ?: parse(DesktopPersistence().string(KEY))?.bounds ?: return
        DesktopPersistence().saveString(KEY, format(Saved(kept, maximized)))
    }

    internal fun format(saved: Saved) =
        with(saved.bounds) { "$x,$y,$width,$height,${saved.maximized}" }

    internal fun parse(text: String?): Saved? {
        val parts = text?.split(',') ?: return null
        if (parts.size != 5) return null
        val (x, y, w, h) = parts.take(4).map { it.trim().toIntOrNull() ?: return null }
        if (w <= 0 || h <= 0) return null
        return Saved(Rectangle(x, y, w, h), parts[4].trim().toBooleanStrictOrNull() ?: return null)
    }

    /** A monitor unplugged since last time would leave the window somewhere nobody can reach. */
    private fun onScreen(bounds: Rectangle): Boolean = runCatching {
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { screen ->
            val visible = screen.defaultConfiguration.bounds.intersection(bounds)
            visible.width >= 200 && visible.height >= 100
        }
    }.getOrDefault(false)
}
