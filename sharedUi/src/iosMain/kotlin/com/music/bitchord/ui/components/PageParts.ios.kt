package com.music.bitchord.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput

@Composable
actual fun rememberBlurredBackdrop(url: String?): Any? = url

/** The second button of a mouse or trackpad on an iPad. */
actual fun Modifier.contextClick(onClick: (() -> Unit)?): Modifier = if (onClick == null) this else pointerInput(onClick) {
    awaitEachGesture {
        val event = awaitPointerEvent()
        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
            event.changes.forEach { it.consume() }
            onClick()
        }
    }
}

@Composable
actual fun ListScrollbar(state: LazyListState, modifier: Modifier) = Unit
