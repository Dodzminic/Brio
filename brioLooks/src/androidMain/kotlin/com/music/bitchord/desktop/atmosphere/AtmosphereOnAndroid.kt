package com.music.bitchord.desktop.atmosphere

import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.font.FontFamily
import com.music.bitchord.desktop.refined.BrioButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// What the shared Atmosphere and lyrics editors ask of the system they stand on, answered for Android.

internal const val HAS_POINTER = false
internal const val TWICE = "Double-tap"
internal const val WAKES = "A tap brings them back"

internal fun familyOf(face: Typeface) = FontFamily(androidx.compose.ui.text.font.Typeface(face))

/** Atmosphere fills the screen it is on. */
@Composable
internal fun ScreenChoice() = Unit

/** The system's own file picker, so Brio sees the one file that was chosen and nothing beside it. */
@Composable
internal fun AddFont(onAnswer: (LyricFaces.Added) -> Unit) {
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { onAnswer(withContext(Dispatchers.IO) { LyricFaces.add(uri) }) }
    }
    // Not every file app knows a font by its type, so all files are offered and the file itself is looked at.
    BrioButton("Add a font", { pick.launch(arrayOf("font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")) }, icon = Icons.Rounded.Add)
}
