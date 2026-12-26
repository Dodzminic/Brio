package com.music.bitchord.desktop.connect

import com.music.bitchord.desktop.DesktopAudioQuality
import com.music.bitchord.desktop.DesktopPersistence
import com.music.bitchord.desktop.DesktopPlatform
import com.sun.jna.platform.win32.COM.Unknown
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

internal enum class Metered { NO, YES, UNKNOWN }

/** Whether Windows counts the data of the connection in use. It does not say what kind of connection it is. */
internal object DesktopConnection {
    private const val FRESH_MS = 15_000L
    private const val UNRESTRICTED = 0x1
    private const val FIXED = 0x2
    private const val VARIABLE = 0x4
    private const val OVER_LIMIT = 0x10000
    private const val ROAMING = 0x40000

    val state = MutableStateFlow(Metered.UNKNOWN)

    @Volatile
    private var readAt = 0L

    suspend fun refresh() {
        val now = System.nanoTime() / 1_000_000
        if (readAt != 0L && now - readAt < FRESH_MS) return
        readAt = now
        state.value = withContext(Dispatchers.IO) { read() }
    }

    fun meaning(cost: Int): Metered = when {
        cost and (FIXED or VARIABLE or OVER_LIMIT or ROAMING) != 0 -> Metered.YES
        cost and UNRESTRICTED != 0 -> Metered.NO
        else -> Metered.UNKNOWN
    }

    /** Windows' own INetworkCostManager. Anything that goes wrong is "not known", never "not metered". */
    fun read(): Metered {
        if (!DesktopPlatform.isWindows) return Metered.UNKNOWN
        return runCatching {
            val entered = Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED).toInt() >= 0
            try {
                val made = PointerByReference()
                val result = Ole32.INSTANCE.CoCreateInstance(MANAGER, null, ANY_CONTEXT, COST_MANAGER, made)
                if (result.toInt() < 0) return Metered.UNKNOWN
                val manager = CostManager(made.value)
                try {
                    val cost = IntByReference()
                    if (manager.cost(cost) < 0) Metered.UNKNOWN else meaning(cost.value)
                } finally {
                    manager.Release()
                }
            } finally {
                if (entered) Ole32.INSTANCE.CoUninitialize()
            }
        }.getOrDefault(Metered.UNKNOWN)
    }

    private class CostManager(at: Pointer) : Unknown(at) {
        /** GetCost, the first method after IUnknown's three; no address means the whole connection. */
        fun cost(out: IntByReference): Int = _invokeNativeInt(3, arrayOf(pointer, out, Pointer.NULL))
    }

    private const val ANY_CONTEXT = 23
    private val MANAGER = Guid.CLSID("{DCB00C01-570F-4A9B-8D69-199FDBA5723B}")
    private val COST_MANAGER = Guid.IID("{DCB00008-570F-4A9B-8D69-199FDBA5723B}")
}

/** How much of the connection music may use. Everything starts as Brio always behaved. */
internal object DataPreferences {
    private const val UPGRADES = "connect_upgrades"
    private const val PAUSE = "connect_metered_no_upgrades"
    private const val LIMIT = "connect_metered_quality"

    val upgrades = MutableStateFlow(DesktopPersistence().string(UPGRADES) != "off")
    val pauseOnMetered = MutableStateFlow(DesktopPersistence().string(PAUSE) == "on")

    /** The most a metered connection is asked for; null for the ordinary choice. */
    val meteredLimit = MutableStateFlow(DesktopPersistence().string(LIMIT).let { name -> DesktopAudioQuality.entries.firstOrNull { it.name == name } })

    fun setUpgrades(on: Boolean) { upgrades.value = on; DesktopPersistence().saveString(UPGRADES, if (on) "on" else "off") }
    fun setPauseOnMetered(on: Boolean) { pauseOnMetered.value = on; DesktopPersistence().saveString(PAUSE, if (on) "on" else "off") }
    fun setMeteredLimit(limit: DesktopAudioQuality?) { meteredLimit.value = limit; DesktopPersistence().saveString(LIMIT, limit?.name.orEmpty()) }

    /** Asks Windows again, but only when an answer would change anything, so songs start as fast as before. */
    suspend fun refresh() {
        if (pauseOnMetered.value || meteredLimit.value != null) DesktopConnection.refresh()
    }

    fun limited(chosen: DesktopAudioQuality, metered: Metered = DesktopConnection.state.value, limit: DesktopAudioQuality? = meteredLimit.value) =
        if (metered == Metered.YES && limit != null && limit < chosen) limit else chosen

    fun mayUpgrade(metered: Metered = DesktopConnection.state.value, on: Boolean = upgrades.value, pause: Boolean = pauseOnMetered.value) =
        on && !(pause && metered == Metered.YES)

    /** Megabytes an hour at [kbps], by arithmetic. */
    fun hourly(kbps: Int): Int = (kbps * 3_600L / 8 / 1_000).toInt()
}

/** A usual bitrate for each choice, for the estimate only. FLAC varies with the music. */
internal val DesktopAudioQuality.usualKbps: IntRange
    get() = when (this) {
        DesktopAudioQuality.LOW -> 64..64
        DesktopAudioQuality.MEDIUM -> 128..171
        DesktopAudioQuality.HIGH -> 160..320
        DesktopAudioQuality.PREFER_LOSSLESS -> 700..1_100
        DesktopAudioQuality.LOSSLESS -> 700..4_600
    }
