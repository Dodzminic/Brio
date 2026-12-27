package com.music.bitchord.desktop

import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.desktop.refined.DesktopAlert
import com.music.bitchord.desktop.refined.BrioTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.unit.dp
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import java.util.concurrent.atomic.AtomicInteger

/** How far ← and → move through the song. */
internal const val SEEK_STEP_MS = 5_000L

/** Arrow presses closer together than this seek from the last one's target. */
internal const val KEY_SEEK_CHAIN_MS = 1_000L

/** A held key comes again within this: Windows waits a second at most before the first repeat. */
private const val HELD_GAP_MS = 1_200L

/** How much Ctrl+↑ and Ctrl+↓ change the volume. */
internal const val VOLUME_STEP = 0.05f

/**
 * The app's keyboard shortcuts, taken at the window before focus traversal can claim the arrows
 * or a focused row the space bar. Typing is left alone: [typing] counts the text fields taking
 * input, as [TrackTyping] sees them start and stop.
 */
internal object DesktopKeys {
    @Volatile
    var handle: (KeyEvent) -> Boolean = { false }

    /** Escape, once no menu, dialog or field had a use for it: closes the innermost layer, false when there is none. */
    @Volatile
    var back: () -> Boolean = { false }

    val typing = AtomicInteger(0)

    /** Brio menus on screen; while there is one, its keys are its own. */
    val menus = AtomicInteger(0)

    private var held: Key? = null

    /** Whether the key now being told of was down already: Windows sends a held key again and again. */
    var repeating = false
        private set

    /** Whether focus was last moved with Tab, so the ring on screen says what Space will press. */
    var tabbing = false

    /** Space was left to the control the ring is on; if that has no use for it, it plays and pauses. */
    var spaceOffered = false

    /** Hears every key before [handle], in every window that has shortcuts. */
    fun watch(event: KeyEvent, now: Long = System.currentTimeMillis()) {
        if (event.type == KeyEventType.KeyUp && event.key == held) held = null
        if (event.type != KeyEventType.KeyDown) return
        // By time as well: a key let go of over another program is never heard coming up.
        repeating = event.key == held && now - lastKeyDownMs < HELD_GAP_MS
        held = event.key
        lastKeyDownMs = now
        spaceOffered = false
        if (event.key == Key.Tab) tabbing = true
    }

    /**
     * For a window of its own: Space plays and pauses ahead of the button last clicked, as in Brio's window. It is left
     * to the control the ring is on, to menus and dialogs, and to typing.
     */
    fun spaceFirst(event: KeyEvent, playPause: () -> Unit): Boolean {
        watch(event)
        if (event.key != Key.Spacebar || tabbing || menus.get() > 0 || typing.get() > 0) return false
        if (event.type == KeyEventType.KeyDown && !repeating) playPause()
        return true
    }

    /** When a key last went down; a page opened by the keyboard appears at once, without the fade. */
    @Volatile
    var lastKeyDownMs = 0L

    /** Ctrl+A and Escape for the list on screen, while it can be picked from. */
    var selectAll: (() -> Boolean)? = null
    var clearSelection: (() -> Boolean)? = null

    /** Whether a drop adds to Local Music, on its page, instead of playing. */
    var dropAdds = false

    /** Takes what is dropped while the Metadata Studio is up. */
    var dropStudio: ((List<java.nio.file.Path>) -> Unit)? = null

    /** Plays or pauses, as the play button does; the app fills it in. */
    @Volatile
    var playPause: () -> Unit = {}

    /** Plays files and folders dropped on the window; the app fills it in. */
    @Volatile
    var playFiles: (List<java.nio.file.Path>) -> Unit = {}
}

/** Counts every text field's input session under [content] into [DesktopKeys.typing]. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TrackTyping(content: @Composable () -> Unit) {
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            DesktopKeys.typing.incrementAndGet()
            try {
                next.startInputMethod(request)
            } finally {
                DesktopKeys.typing.decrementAndGet()
            }
        },
        content = content,
    )
}

/** Ctrl shortcuts that still work while typing: none of them mean anything in a text field. */
internal val TYPING_SAFE_KEYS = setOf(Key.F, Key.K, Key.L, Key.Comma)

/** The platform's shortcut modifier: ⌘ on a Mac, Ctrl everywhere else. */
internal fun KeyEvent.isShortcutPressed(): Boolean = if (DesktopPlatform.isMac) isMetaPressed else isCtrlPressed

/** The list "?" opens. */
@Composable
internal fun DesktopShortcutsDialog(onDismiss: () -> Unit) {
    val mod = if (DesktopPlatform.isMac) "⌘" else "Ctrl"
    val rows = listOf(
        "Space" to DesktopStrings["d_shortcut_play_pause", "Play / pause"],
        "← / →" to DesktopStrings["d_shortcut_seek", "Back / forward 5 seconds"],
        "$mod + ← / →" to DesktopStrings["d_shortcut_skip", "Previous / next song"],
        "$mod + ↑ / ↓" to DesktopStrings["d_shortcut_volume", "Volume up / down"],
        "$mod + L" to DesktopStrings["d_shortcut_like", "Like the playing song"],
        "$mod + K, $mod + F" to DesktopStrings["d_shortcut_search", "Search"],
        "$mod + ," to DesktopStrings["d_shortcut_settings", "Settings"],
        "Alt + ←" to DesktopStrings["d_shortcut_back", "Go back"],
        "Alt + →" to DesktopStrings["d_shortcut_forward", "Go forward"],
        "Esc" to DesktopStrings["d_shortcut_close", "Close the player or panel"],
        "F11" to DesktopStrings["d_shortcut_fullscreen", "Full screen"],
        "$mod + Q" to DesktopStrings["d_shortcut_quit", "Quit Brio"],
        "?" to DesktopStrings["d_shortcut_list", "This list"],
    )
    // Opened outside the app's theme scope, like the close prompt, so it brings the theme along.
    BrioTheme {
        DesktopAlert(
            modifier = Modifier.desktopPopIn(),
            onDismissRequest = onDismiss,
            title = { Text(DesktopStrings["d_keyboard_shortcuts", "Keyboard shortcuts"]) },
            text = {
                Column(Modifier.widthIn(min = 360.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { (keys, action) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(action, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                keys,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .background(PanelInk.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                DialogAction(DesktopStrings["d_done", "Done"], onDismiss, primary = true)
            },
        )
    }
}

/**
 * Audio files and folders dropped anywhere on the window are played, with a tint over the window
 * while something playable is held over it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopFileDrop(onFiles: (List<java.nio.file.Path>) -> Unit, content: @Composable () -> Unit) {
    var hovering by remember { mutableStateOf(false) }
    val currentOnFiles by rememberUpdatedState(onFiles)
    val target = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { hovering = true }
            override fun onExited(event: DragAndDropEvent) { hovering = false }
            override fun onEnded(event: DragAndDropEvent) { hovering = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                hovering = false
                val files = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty()
                    .mapNotNull { runCatching { java.nio.file.Path.of(java.net.URI(it)) }.getOrNull() }
                if (files.isEmpty()) return false
                currentOnFiles(files)
                return true
            }
        }
    }
    Box(
        Modifier.fillMaxSize().dragAndDropTarget(
            shouldStartDragAndDrop = { it.dragData() is DragData.FilesList },
            target = target,
        ),
    ) {
        content()
        if (hovering) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(24.dp)
                    .border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (DesktopKeys.dropStudio != null) DesktopStrings["md_drop", "Drop a picture for the artwork, or folders to check"]
                    else if (DesktopKeys.dropAdds) DesktopStrings["d_drop_to_add", "Drop to add to Local Music"] else DesktopStrings["d_drop_to_play", "Drop to play"],
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                )
            }
        }
    }
}
