package com.music.bitchord.desktop.atmosphere

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Typeface
import com.music.bitchord.desktop.refined.BrioButton
import com.music.bitchord.looks.PhoneFiles
import com.music.bitchord.slowWork
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.UniformTypeIdentifiers.UTTypeFont

// What the shared Atmosphere and lyrics editors ask of the system they stand on, answered for the iPhone and iPad.

internal const val HAS_POINTER = false
internal const val TWICE = "Double-tap"
internal const val WAKES = "A tap brings them back"

internal fun familyOf(face: org.jetbrains.skia.Typeface) = FontFamily(Typeface(face))

/** Atmosphere fills the screen it is on. */
@Composable
internal fun ScreenChoice() = Unit

@Composable
internal fun AddFont(onAnswer: (LyricFaces.Added) -> Unit) {
    val scope = rememberCoroutineScope()
    BrioButton("Add a font", {
        PhoneFiles.choose(listOf(UTTypeFont)) { url -> scope.launch { onAnswer(withContext(slowWork) { LyricFaces.add(url.lastPathComponent.orEmpty(), PhoneFiles.read(url.path.orEmpty())) }) } }
    }, icon = Icons.Rounded.Add)
}

/** Skia's own things are closed by hand here too, but Apple's build of it does not call them AutoCloseable. */
internal inline fun <T : org.jetbrains.skia.impl.Managed, R> T.use(block: (T) -> R): R = try { block(this) } finally { close() }
