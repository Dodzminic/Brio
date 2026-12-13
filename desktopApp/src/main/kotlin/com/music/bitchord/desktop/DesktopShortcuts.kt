package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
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

    val typing = AtomicInteger(0)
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
internal val TYPING_SAFE_KEYS = setOf(Key.F, Key.L, Key.Comma)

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
        "$mod + F" to DesktopStrings["d_shortcut_search", "Search"],
        "$mod + ," to DesktopStrings["d_shortcut_settings", "Settings"],
        "Alt + ←" to DesktopStrings["d_shortcut_back", "Go back"],
        "Esc" to DesktopStrings["d_shortcut_close", "Close the player or panel"],
        "F11" to DesktopStrings["d_shortcut_fullscreen", "Full screen"],
        "$mod + Q" to DesktopStrings["d_shortcut_quit", "Quit ReChord"],
        "?" to DesktopStrings["d_shortcut_list", "This list"],
    )
    // Opened outside the app's theme scope, like the close prompt, so it brings the theme along.
    MaterialTheme(colorScheme = desktopColorScheme(), typography = desktopTypography()) {
        AlertDialog(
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
                                    .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(DesktopStrings["d_done", "Done"]) }
            },
        )
    }
}
