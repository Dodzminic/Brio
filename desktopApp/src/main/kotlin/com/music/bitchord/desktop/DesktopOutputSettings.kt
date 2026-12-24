package com.music.bitchord.desktop

/** How much audio the device is asked to hold. Automatic is what Brio has always used. */
internal enum class OutputBuffer(val label: String, val millis: Int, val detail: String) {
    AUTOMATIC("Automatic", 0, "Brio picks a length that suits the output. Best for almost everyone."),
    LOW_LATENCY("Low latency", 50, "Controls answer a little faster. A busy PC may click or stutter."),
    BALANCED("Balanced", 150, "The same length for every output mode."),
    STABLE("Stable", 500, "For a busy PC or a device that stutters. Pause and seek answer a little later."),
    CUSTOM("Custom", -1, "Your own length."),
}

/** Why WASAPI Exclusive was asked for and not used. The numbers are the native side's. */
internal enum class ExclusiveRefusal(val code: Int, val reason: String) {
    CHANNELS(1, "Exclusive mode plays stereo only, and this track is not stereo"),
    FORMAT(2, "The device does not take this track's sample rate"),
    IN_USE(3, "Another app is using the device in exclusive mode"),
    NOT_ALLOWED(4, "Windows' settings for this device do not allow exclusive mode"),
    STALLED(5, "The device accepted exclusive mode, then stopped playing"),
    OTHER(6, "The device's driver refused exclusive mode"),
    ;

    companion object {
        fun of(code: Int): ExclusiveRefusal? = entries.firstOrNull { it.code == code }
    }
}

/** What one output device was set up with. A null field was never set for it and follows the general one. */
internal data class OutputDeviceSettings(
    val exclusive: Boolean? = null,
    val buffer: OutputBuffer? = null,
    val customMs: Int? = null,
    /** The highest DSD the listener says this DAC takes over DoP: 64, 128 or 256. Only ever set for a device by name. */
    val dopUpTo: Int? = null,
) {
    val isEmpty: Boolean get() = exclusive == null && buffer == null && customMs == null && dopUpTo == null

    companion object {
        const val MIN_MS = 20
        const val MAX_MS = 1_000
        const val DEFAULT_CUSTOM_MS = 200

        /** Devices come and go; the oldest are dropped past this many. */
        const val MAX_DEVICES = 40

        /** One device a line: its id, then the four settings, blank where not set. */
        fun encode(all: Map<String, OutputDeviceSettings>): String =
            all.entries.filterNot { it.value.isEmpty }.toList().takeLast(MAX_DEVICES).joinToString("\n") { (id, s) ->
                listOf(id, s.exclusive?.toString().orEmpty(), s.buffer?.name.orEmpty(), s.customMs?.toString().orEmpty(), s.dopUpTo?.toString().orEmpty())
                    .joinToString("\t")
            }

        fun decode(text: String): Map<String, OutputDeviceSettings> = text.lines().mapNotNull { line ->
            val parts = line.split('\t')
            val id = parts[0].takeIf(String::isNotBlank) ?: return@mapNotNull null
            id to OutputDeviceSettings(
                parts.getOrNull(1)?.toBooleanStrictOrNull(),
                parts.getOrNull(2)?.let { name -> OutputBuffer.entries.firstOrNull { it.name == name } },
                parts.getOrNull(3)?.toIntOrNull()?.coerceIn(MIN_MS, MAX_MS),
                // Anything but a choice Brio offers is off: a wrong one is noise in the speakers.
                parts.getOrNull(4)?.toIntOrNull()?.takeIf { it > 0 && it in DesktopDsd.DOP_CHOICES },
            ).also { if (it.isEmpty) return@mapNotNull null }
        }.toMap(LinkedHashMap())
    }
}

/** The length to ask the device for, in ms; 0 leaves it to the output mode's own value. */
internal fun bufferMillis(buffer: OutputBuffer, customMs: Int): Int =
    if (buffer == OutputBuffer.CUSTOM) customMs.coerceIn(OutputDeviceSettings.MIN_MS, OutputDeviceSettings.MAX_MS) else buffer.millis
