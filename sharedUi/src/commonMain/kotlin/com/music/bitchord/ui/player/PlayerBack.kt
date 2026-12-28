package com.music.bitchord.ui.player

import com.music.bitchord.locked

/**
 * The back stack of Windows and the iPhone for the player's layers — the lyrics, the queue, a
 * drawer, a dialog. The window routes Escape here; the newest enabled layer
 * takes it, the same order Android's back dispatcher gives them.
 */
object PlayerBack {
    class Entry(val onBack: () -> Unit)

    private val entries = ArrayList<Entry>()

    internal fun push(entry: Entry) {
        locked(entries) {
            entries.remove(entry)
            entries.add(entry)
        }
    }

    internal fun remove(entry: Entry) {
        locked(entries) { entries.remove(entry) }
    }

    /** Back, from the window. False when no layer of the player wanted it. */
    fun dispatch(): Boolean {
        val top = locked(entries) { entries.lastOrNull() } ?: return false
        top.onBack()
        return true
    }
}
