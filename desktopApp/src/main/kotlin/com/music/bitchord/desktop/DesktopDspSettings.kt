package com.music.bitchord.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.name

/** Crossfeed and the impulse response: sound shaping beside the equalizer. Both start off. */
internal object DesktopDspSettings {
    private val persistence by lazy { DesktopPersistence() }

    val crossfeed = MutableStateFlow(
        persistence.string("dsp_crossfeed").let { name -> DesktopCrossfeed.Level.entries.firstOrNull { it.name == name } } ?: DesktopCrossfeed.Level.OFF,
    )

    fun setCrossfeed(level: DesktopCrossfeed.Level) {
        persistence.saveString("dsp_crossfeed", level.name)
        crossfeed.value = level
    }

    val impulseOn = MutableStateFlow(persistence.boolean("dsp_impulse_on", false))

    /** The imported file's name in Brio's own folder, or blank. */
    val impulseName = MutableStateFlow(persistence.string("dsp_impulse"))

    /** The response in use, once read. */
    val impulse = MutableStateFlow<ImpulseResponse?>(null)

    /** Why the last one could not be used, in words. */
    val impulseProblem = MutableStateFlow<String?>(null)

    fun setImpulseOn(on: Boolean) {
        persistence.saveBoolean("dsp_impulse_on", on)
        impulseOn.value = on
    }

    /** Goes back to a response imported before, by its name. */
    fun useImpulse(name: String) {
        if (name == impulseName.value) return
        persistence.saveString("dsp_impulse", name)
        impulse.value = null
        impulseName.value = name
    }

    private val folder: Path
        get() = Path.of(
            System.getenv("XDG_DATA_HOME")?.takeIf(String::isNotBlank) ?: "${System.getProperty("user.home")}/.local/share",
            DesktopDataHome.FOLDER, "impulse",
        )

    /** Reads the chosen response from Brio's copy, when it is not already loaded. */
    suspend fun load(name: String = impulseName.value) = withContext(Dispatchers.IO) {
        if (name.isBlank() || impulse.value?.name == name) return@withContext
        ImpulseResponse.read(folder.resolve(Path.of(name).name)).onSuccess {
            impulse.value = it
            impulseProblem.value = null
        }.onFailure {
            impulse.value = null
            impulseProblem.value = "$name could not be read"
            DesktopTrackLog.log("impulse response could not be read: ${it.message}")
        }
    }

    /** Checks [file] and copies it beside Brio's own data, so moving the original changes nothing. */
    suspend fun import(file: Path) = withContext(Dispatchers.IO) {
        ImpulseResponse.read(file).onSuccess {
            runCatching {
                Files.createDirectories(folder)
                Files.copy(file, folder.resolve(file.name), StandardCopyOption.REPLACE_EXISTING)
            }.onFailure { failure ->
                impulseProblem.value = "Could not copy the file: ${failure.message}"
                return@withContext
            }
            impulse.value = it
            impulseProblem.value = null
            persistence.saveString("dsp_impulse", file.name)
            impulseName.value = file.name
            setImpulseOn(true)
        }.onFailure { impulseProblem.value = it.message ?: "The file could not be read" }
    }
}
