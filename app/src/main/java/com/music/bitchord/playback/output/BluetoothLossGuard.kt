package com.music.bitchord.playback.output

/**
 * Losing Bluetooth or a headphone cable pauses, as players do: nobody wants the room to hear the rest. USB hands
 * playback on, for Android sends the same notice while a DAC is only being claimed.
 * [pause] runs when the Bluetooth output being heard is lost, whichever of the
 * "becoming noisy" notice and the route change arrives first.
 */
internal class BluetoothLossGuard(
    /** Whether Android still lists a Bluetooth output. */
    private val bluetoothListed: () -> Boolean,
    private val pause: () -> Unit,
) {
    /** Whether the route last applied was Bluetooth, which a removal replaces before it is noticed. */
    private var heard = false
    /** The same of a headphone cable. The notice comes before the route has moved, so no second look is needed. */
    private var cabled = false

    fun onRoute(isBluetooth: Boolean, isWired: Boolean = false) {
        if (heard && !isBluetooth && !bluetoothListed()) pause()
        heard = isBluetooth
        cabled = isWired
    }

    /** [onBluetooth] says whether the current output is Bluetooth, asked only if needed. */
    fun onBecomingNoisy(onBluetooth: () -> Boolean) {
        if (heard || cabled || onBluetooth()) pause()
    }
}
