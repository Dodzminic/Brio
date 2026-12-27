package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.desktop.refined.DialogAction
import com.music.bitchord.playback.ToneLevels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Every sound setting a profile stands for, as Settings has them. Brio's volume is never one of them. */
@Serializable
internal data class SoundSettings(
    val pureMode: Boolean = false,
    val exclusive: Boolean = false,
    val buffer: String = OutputBuffer.AUTOMATIC.name,
    val customBufferMs: Int = OutputDeviceSettings.DEFAULT_CUSTOM_MS,
    val equalizer: Boolean = false,
    val equalizerMode: String = DesktopEqualizerMode.DYNAMIC.name,
    val toneX: Int = 0,
    val toneY: Int = 0,
    val focused: Boolean = false,
    val bands: List<Float> = emptyList(),
    val tuning: String = "",
    val balance: Float = 0f,
    val crossfeed: String = DesktopCrossfeed.Level.OFF.name,
    val impulseOn: Boolean = false,
    val impulse: String = "",
    val spatial: Boolean = false,
    val replayGain: String = DesktopVolumeLeveling.Mode.OFF.name,
    val replayGainPreamp: Float = 0f,
    val preventClipping: Boolean = true,
    val untagged: String = DesktopVolumeLeveling.Untagged.LEAVE.name,
    val untaggedDb: Float = -6f,
    val normalize: Boolean = false,
    /** The ten bands, as [ParametricText] keeps them. */
    val graphic: String = "",
    /** Bass, mid and treble, as [ToneLevels] keeps them. */
    val tone: String = "",
)

@Serializable
internal data class ListeningProfile(
    val name: String,
    val sound: SoundSettings,
    /** The output it goes with, if it was tied to one; its name is kept for when it is unplugged. */
    val device: String? = null,
    val deviceName: String? = null,
)

/**
 * Named sets of the sound settings. Choosing one writes the real settings, so nothing is kept twice
 * and every page shows what is on. Nothing switches by itself when a device comes or goes.
 */
internal object DesktopListeningProfiles {
    private const val KEY = "listening_profiles"
    private val json = Json { ignoreUnknownKeys = true }
    private val persistence by lazy { DesktopPersistence() }
    val all = MutableStateFlow(decode(persistence.string(KEY)))

    /** Spatial audio's setting lives in the window, which hands over these two. */
    var spatial: () -> Boolean = { false }
    var setSpatial: (Boolean) -> Unit = {}

    internal fun decode(text: String): List<ListeningProfile> =
        if (text.isBlank()) emptyList() else runCatching { json.decodeFromString<List<ListeningProfile>>(text) }.getOrDefault(emptyList())

    internal fun encode(list: List<ListeningProfile>): String = json.encodeToString(list)

    private fun store(list: List<ListeningProfile>) {
        persistence.saveString(KEY, encode(list))
        all.value = list
    }

    /** The settings as they are now. */
    fun now(): SoundSettings {
        val eq = DesktopEqualizerSettings
        val level = DesktopVolumeLeveling
        return SoundSettings(
            DesktopPureMode.active.value, DesktopAudioDevices.exclusive.value, DesktopAudioDevices.buffer.value.name, DesktopAudioDevices.customBufferMs.value,
            eq.enabled.value, eq.mode.value.name, eq.toneX.value, eq.toneY.value, eq.focused.value, eq.bands.value, ParametricText.encode(eq.tuning.value), eq.balance.value,
            DesktopDspSettings.crossfeed.value.name, DesktopDspSettings.impulseOn.value, DesktopDspSettings.impulseName.value, spatial(),
            level.replayGain.value.name, level.preampDb.value, level.preventClipping.value, level.untagged.value.name, level.untaggedDb.value, level.normalize.value,
            ParametricText.encode(eq.graphic.value),
            eq.tone.value.encode(),
        )
    }

    /** [wanted], or it with a number after it when that is taken. */
    internal fun free(wanted: String, taken: List<String>): String {
        val name = wanted.trim().take(32).ifBlank { "Profile" }
        return generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name $it" }.first { n -> taken.none { it.equals(n, ignoreCase = true) } }
    }

    private fun names(except: ListeningProfile? = null) = all.value.filter { it != except }.map { it.name }

    fun create(name: String) = store(all.value + ListeningProfile(free(name, names()), now()))
    fun duplicate(profile: ListeningProfile) = store(all.value + profile.copy(name = free("${profile.name} copy", names())))
    fun remove(profile: ListeningProfile) = store(all.value - profile)
    fun rename(profile: ListeningProfile, name: String) = replace(profile, profile.copy(name = free(name, names(profile))))
    fun update(profile: ListeningProfile) = replace(profile, profile.copy(sound = now()))

    /** The templates not taken yet; one that was is among the listener's own profiles, theirs to change. */
    fun templatesLeft(profiles: List<ListeningProfile>) = ProfileTemplate.entries.filter { t -> profiles.none { it.name.equals(t.label, ignoreCase = true) } }

    /** Makes a profile of [template] on top of the output settings in use, and puts it on. */
    fun start(template: ProfileTemplate) {
        val profile = ListeningProfile(free(template.label, names()), template.on(now()))
        store(all.value + profile)
        apply(profile)
    }

    fun tie(profile: ListeningProfile, toDevice: Boolean) {
        val id = DesktopAudioDevices.selected.value
        replace(profile, if (toDevice && id != DesktopAudioDevices.SYSTEM_DEFAULT) profile.copy(device = id, deviceName = DesktopAudioDevices.label()) else profile.copy(device = null, deviceName = null))
    }

    private fun replace(old: ListeningProfile, new: ListeningProfile) = store(all.value.map { if (it == old) new else it })

    /** Puts [profile] on, after asking when that would be clearly louder than now. */
    fun apply(profile: ListeningProfile) {
        var device = DesktopAudioDevices.selected.value
        var missing = false
        DesktopLouderGate.ask("Use ${profile.name}?", {
            profile.device?.let { wanted -> if (DesktopAudioDevices.available().any { it.id == wanted }) device = wanted else missing = true }
            louder(profile.sound, device)
        }) {
            if (missing) DesktopPlayerHost.showMessage("${profile.deviceName ?: "Its device"} is not connected. ${profile.name} is on, on the device in use.")
            write(profile.sound, device)
        }
    }

    private fun louder(sound: SoundSettings, device: String): List<DesktopPureMode.Louder> {
        val pipeline = DesktopPlayerHost.readPipeline()
        val opensExclusive = sound.pureMode || sound.exclusive
        val levelAfter = if (sound.pureMode) 0f else sound.leveling()?.let { DesktopPlayerHost.levelWith(it) } ?: 0f
        return DesktopPureMode.louder(
            (pipeline.levelingDb ?: 0f) - levelAfter,
            (pipeline.equalizerPreampDb ?: 0f) - (if (sound.pureMode) 0f else preampOf(sound)),
            if (opensExclusive && DesktopPlatform.isWindows) DesktopWindowsAudio.details(device) else null,
            !opensExclusive || (pipeline.device?.exclusive == true && device == DesktopAudioDevices.selected.value),
        )
    }

    private fun SoundSettings.leveling(): DesktopVolumeLeveling.Choice? {
        val mode = DesktopVolumeLeveling.Mode.entries.firstOrNull { it.name == replayGain } ?: return null
        val other = DesktopVolumeLeveling.Untagged.entries.firstOrNull { it.name == untagged } ?: return null
        return DesktopVolumeLeveling.Choice(mode, replayGainPreamp, preventClipping, other, untaggedDb, normalize)
    }

    /** What the profile's equalizer would take off; only the ones made of filters are known without playing them. */
    internal fun preampOf(sound: SoundSettings): Float =
        when (sound.equalizerMode.takeIf { sound.equalizer }) {
            DesktopEqualizerMode.PARAMETRIC.name -> ParametricText.decode(sound.tuning)
            DesktopEqualizerMode.GRAPHIC.name -> ParametricText.decode(sound.graphic)
            DesktopEqualizerMode.TONE.name -> ToneLevels.decode(sound.tone).tuning()
            else -> null
        }?.effectivePreampDb()?.toFloat() ?: 0f

    private fun write(s: SoundSettings, device: String) {
        val eq = DesktopEqualizerSettings
        val level = DesktopVolumeLeveling
        // What holds the level down goes on before anything that could raise it.
        level.setPreventClipping(s.preventClipping)
        level.setPreamp(s.replayGainPreamp)
        level.setUntaggedDb(s.untaggedDb)
        DesktopVolumeLeveling.Untagged.entries.firstOrNull { it.name == s.untagged }?.let(level::setUntagged)
        level.setNormalize(s.normalize)
        DesktopVolumeLeveling.Mode.entries.firstOrNull { it.name == s.replayGain }?.let(level::setReplayGain)
        ParametricText.decode(s.tuning)?.let { eq.setTuning(it) }
        ParametricText.decode(s.graphic)?.let { eq.setGraphic(it) }
        if (s.tone.isNotBlank()) eq.setTone(ToneLevels.decode(s.tone))
        eq.setTone(s.toneX, s.toneY)
        eq.setFocused(s.focused)
        if (s.bands.isNotEmpty()) eq.setBands(s.bands)
        eq.setBalance(s.balance)
        DesktopEqualizerMode.entries.firstOrNull { it.name == s.equalizerMode }?.let(eq::setMode)
        eq.setEnabled(s.equalizer)
        DesktopCrossfeed.Level.entries.firstOrNull { it.name == s.crossfeed }?.let(DesktopDspSettings::setCrossfeed)
        if (s.impulse.isNotBlank()) DesktopDspSettings.useImpulse(s.impulse)
        DesktopDspSettings.setImpulseOn(s.impulseOn)
        setSpatial(s.spatial)
        // The device first: the output settings after it are saved as its own.
        if (device != DesktopAudioDevices.selected.value) DesktopAudioDevices.select(device)
        DesktopAudioDevices.setCustomBufferMs(s.customBufferMs)
        OutputBuffer.entries.firstOrNull { it.name == s.buffer }?.let(DesktopAudioDevices::setBuffer)
        DesktopAudioDevices.setExclusive(s.exclusive)
        DesktopPureMode.set(s.pureMode)
    }

}

/** The sound settings as they are, followed: any of these moving can make a profile the one in use, or no longer. */
@Composable
internal fun soundNow(): SoundSettings {
    val state = listOf(
        DesktopPureMode.active.collectAsState().value, DesktopAudioDevices.exclusive.collectAsState().value, DesktopAudioDevices.buffer.collectAsState().value,
        DesktopEqualizerSettings.enabled.collectAsState().value, DesktopEqualizerSettings.mode.collectAsState().value, DesktopEqualizerSettings.tuning.collectAsState().value, DesktopEqualizerSettings.graphic.collectAsState().value, DesktopEqualizerSettings.tone.collectAsState().value,
        DesktopEqualizerSettings.balance.collectAsState().value, DesktopEqualizerSettings.bands.collectAsState().value,
        DesktopDspSettings.crossfeed.collectAsState().value, DesktopDspSettings.impulseOn.collectAsState().value,
        DesktopVolumeLeveling.replayGain.collectAsState().value, DesktopVolumeLeveling.normalize.collectAsState().value,
        DesktopAudioDevices.selected.collectAsState().value, DesktopListeningProfiles.all.collectAsState().value,
    )
    return remember(state) { DesktopListeningProfiles.now() }
}

@Composable
internal fun ListeningProfileSettings() {
    val profiles by DesktopListeningProfiles.all.collectAsState()
    val selected by DesktopAudioDevices.selected.collectAsState()
    val now = soundNow()
    var removing by remember { mutableStateOf<Removal?>(null) }
    var naming by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ListeningProfile?>(null) }
    var open by remember { mutableStateOf<String?>(null) }

    profiles.forEach { profile ->
        val on = profile.sound.matches(now)
        SettingsNavigationRow(
            profile.name,
            listOfNotNull("In use".takeIf { on }, profile.sound.summary(), profile.deviceName?.let { "for $it" }).joinToString(" · "),
        ) { open = if (open == profile.name) null else profile.name }
        if (open == profile.name) {
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                DialogAction("Use", { DesktopListeningProfiles.apply(profile) }, !on, primary = true)
                DialogAction("Update", { DesktopListeningProfiles.update(profile) }, !on)
                DialogAction("Rename", { renaming = profile })
                DialogAction("Duplicate", { DesktopListeningProfiles.duplicate(profile) })
                if (profile.device != null) DialogAction("Any device", { DesktopListeningProfiles.tie(profile, false) })
                else DialogAction("Tie to this device", { DesktopListeningProfiles.tie(profile, true) }, selected != DesktopAudioDevices.SYSTEM_DEFAULT)
                DialogAction("Delete", { removing = Removal(profile.name) { DesktopListeningProfiles.remove(profile) } })
            }
        }
    }
    AudioSetting(
        if (profiles.isEmpty()) "Listening profiles" else "New profile",
        "Keeps the output, equalizer, DSP and loudness settings under a name, to switch between them. A preset is only the equalizer's part. Brio's volume is in neither, and a template keeps your output settings.",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DialogAction("Save the current settings", { naming = true })
            TemplateButton()
        }
    }
    removing?.let { RemovalQuestion(it) { removing = null } }
    if (naming) NameDialog("New profile", "", { naming = false }) { DesktopListeningProfiles.create(it) }
    renaming?.let { profile -> NameDialog("Rename profile", profile.name, { renaming = null }) { DesktopListeningProfiles.rename(profile, it); open = null } }
}

/** The same sound, whatever is stored for stages that are off. */
internal fun SoundSettings.matches(other: SoundSettings): Boolean = heard() == other.heard()

private fun SoundSettings.heard(): SoundSettings {
    val gain = replayGain != DesktopVolumeLeveling.Mode.OFF.name
    val lower = gain && untagged == DesktopVolumeLeveling.Untagged.LOWER.name
    val mode = if (equalizer) equalizerMode else ""
    return copy(
        customBufferMs = if (buffer == OutputBuffer.CUSTOM.name) customBufferMs else 0,
        equalizerMode = mode, balance = if (equalizer) balance else 0f,
        toneX = if (mode == DesktopEqualizerMode.DYNAMIC.name) toneX else 0,
        toneY = if (mode == DesktopEqualizerMode.DYNAMIC.name) toneY else 0,
        focused = mode == DesktopEqualizerMode.DYNAMIC.name && focused,
        bands = if (mode == DesktopEqualizerMode.MANUAL.name) bands else emptyList(),
        tuning = if (mode == DesktopEqualizerMode.PARAMETRIC.name) tuning.ifBlank { ParametricText.encode(ParametricTuning()) } else "",
        graphic = if (mode == DesktopEqualizerMode.GRAPHIC.name) graphic.ifBlank { ParametricText.encode(GraphicEq.clean(ParametricTuning())) } else "",
        tone = if (mode == DesktopEqualizerMode.TONE.name) ToneLevels.decode(tone).encode() else "",
        impulse = if (impulseOn) impulse else "",
        replayGainPreamp = if (gain) replayGainPreamp else 0f, preventClipping = !gain || preventClipping,
        untagged = if (gain) untagged else "", untaggedDb = if (lower) untaggedDb else 0f,
    )
}

/** What stands out in it, in a few words. */
internal fun SoundSettings.summary(): String = listOfNotNull(
    "Pure Mode".takeIf { pureMode },
    "Exclusive".takeIf { exclusive && !pureMode },
    when {
        !equalizer -> null
        equalizerMode == DesktopEqualizerMode.PARAMETRIC.name -> "Parametric equalizer"
        equalizerMode == DesktopEqualizerMode.GRAPHIC.name -> "Graphic equalizer"
        equalizerMode == DesktopEqualizerMode.TONE.name -> "Tone control"
        else -> "Equalizer"
    },
    "Crossfeed".takeIf { crossfeed != DesktopCrossfeed.Level.OFF.name },
    "Impulse response".takeIf { impulseOn },
    "Spatial audio".takeIf { spatial },
    "ReplayGain".takeIf { replayGain != DesktopVolumeLeveling.Mode.OFF.name },
    "Normalize volume".takeIf { normalize },
).joinToString(", ").ifBlank { "No effects" }
