package com.music.bitchord.desktop.atmosphere

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Typeface
import com.music.bitchord.desktop.DesktopFolderPicker
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.desktop.refined.StudioChoices
import com.music.bitchord.desktop.refined.StudioGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// What the shared Atmosphere and lyrics editors ask of the system they stand on, answered for the PC. Android's answers
// are in brioLooks, under the same names.

internal const val HAS_POINTER = true
internal const val TWICE = "Double-click"
internal const val WAKES = "The mouse or a key brings them back"

internal fun familyOf(face: org.jetbrains.skia.Typeface) = FontFamily(Typeface(face))

/** Which screen Atmosphere fills, where there is more than one. */
@Composable
internal fun ScreenChoice() {
    val screens = remember { screensNow() }
    val picked by Atmosphere.screen.collectAsState()
    if (screens.size > 1) StudioGroup("Full screen on") {
        StudioChoices(listOf("") + screens.map { it.id }, picked.takeIf { id -> screens.any { it.id == id } }.orEmpty(), { id ->
            val at = screens.indexOfFirst { it.id == id }
            if (at < 0) "The screen it is on" else "Screen ${at + 1} (${screens[at].bounds.width} × ${screens[at].bounds.height})"
        }) { Atmosphere.pickScreen(it) }
    }
}

@Composable
internal fun AddFont(onAnswer: (LyricFaces.Added) -> Unit) {
    val scope = rememberCoroutineScope()
    BrioButton("Add a font", {
        scope.launch {
            val file = DesktopFolderPicker.file("Choose a font", "Fonts", "ttf", "otf") ?: return@launch
            onAnswer(withContext(Dispatchers.IO) { LyricFaces.add(file) })
        }
    }, icon = Icons.Rounded.Add)
}
