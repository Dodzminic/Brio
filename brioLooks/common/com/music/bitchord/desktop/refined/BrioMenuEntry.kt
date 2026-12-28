package com.music.bitchord.desktop.refined

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

/** One line of a [BrioMenu]. */
internal sealed interface BrioMenuEntry {
    data object Divider : BrioMenuEntry

    data class Header(val title: String) : BrioMenuEntry

    /** A sentence or two at the foot, over as many lines as it needs. */
    data class Note(val text: String) : BrioMenuEntry

    /** A value from 0 to 1, turned with the mouse or, once landed on, the left and right arrows. Slides away while not [visible]. */
    class Slider(
        val label: String,
        val about: String,
        val value: Float,
        val visible: Boolean,
        val onDone: () -> Unit,
        val onValue: (Float) -> Unit,
    ) : BrioMenuEntry

    class Item(
        val label: String,
        val icon: ImageVector? = null,
        val value: String = "",
        val selected: Boolean = false,
        val enabled: Boolean = true,
        val destructive: Boolean = false,
        /** Stays up after a click, for something ticked on and off. */
        val keepOpen: Boolean = false,
        /** Slides in over this list; [onClick] is then unused. */
        val submenu: List<BrioMenuEntry>? = null,
        /** A quieter second line, for what is too long to stand at the end. */
        val about: String = "",
        /** Stands at the end of the row. */
        val end: (@Composable () -> Unit)? = null,
        val onClick: () -> Unit = {},
    ) : BrioMenuEntry
}

/** A list of choices with one ticked, as entries. */
internal fun <T> brioChoices(
    options: List<T>,
    chosen: T?,
    label: (T) -> String,
    onChoose: (T) -> Unit,
): List<BrioMenuEntry> = options.map { option ->
    BrioMenuEntry.Item(label(option), selected = option == chosen, onClick = { onChoose(option) })
}

