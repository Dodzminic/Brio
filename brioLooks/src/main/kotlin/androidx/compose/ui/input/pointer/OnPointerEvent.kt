package androidx.compose.ui.input.pointer

import androidx.compose.ui.Modifier

/** Compose has this on the desktop only; the knob and the keys of a machine ask for it by this name. A mouse on a tablet turns the knob too. */
fun Modifier.onPointerEvent(eventType: PointerEventType, pass: PointerEventPass = PointerEventPass.Main, onEvent: AwaitPointerEventScope.(event: PointerEvent) -> Unit): Modifier =
    pointerInput(eventType, pass, onEvent) {
        awaitPointerEventScope { while (true) { val event = awaitPointerEvent(pass); if (event.type == eventType) onEvent(event) } }
    }
