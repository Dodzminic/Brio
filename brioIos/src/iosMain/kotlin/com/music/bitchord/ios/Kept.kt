package com.music.bitchord.ios

import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.settings.LyricsStyle
import com.music.bitchord.data.settings.NowPlayingLayout
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.data.settings.SmartAnalysis
import com.music.bitchord.data.settings.VinylAppearance
import com.music.bitchord.data.settings.VinylColorMode
import com.music.bitchord.data.settings.VinylFinish
import com.music.bitchord.looks.BrioCrossfeed
import com.music.bitchord.systemLanguageTag
import com.music.bitchord.ui.player.PlayerSettingsSource
import kotlin.enums.EnumEntries
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import platform.Foundation.NSUserDefaults

/** One setting: read once, kept at every change. */
internal class Kept<T>(private val key: String, first: T, private val write: (T) -> String, read: (String) -> T?) {
    private val saved get() = NSUserDefaults.standardUserDefaults
    private val now = MutableStateFlow(NSUserDefaults.standardUserDefaults.stringForKey("brio_$key")?.let { runCatching { read(it) }.getOrNull() } ?: first)
    val flow: StateFlow<T> get() = now
    var value: T
        get() = now.value
        set(next) { if (next != now.value) { now.value = next; saved.setObject(write(next), "brio_$key") } }
}
internal fun switch(key: String, first: Boolean = false) = Kept(key, first, { "$it" }, String::toBooleanStrictOrNull)
internal fun <E : Enum<E>> choice(key: String, first: E, all: EnumEntries<E>) = Kept(key, first, { it.name }, { name -> all.firstOrNull { it.name == name } })
internal fun words(key: String) = Kept(key, "", { it }, { it })

/** One at a time, never on top of each other. */
internal enum class Equalizer(val label: String) { OFF("Off"), TONE("Tone"), PARAMETRIC("Parametric") }
internal enum class PageTheme(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark"), BLACK("Black") }

internal enum class SongOrder(val label: String) { TITLE("Title"), ARTIST("Artist"), ALBUM("Album"), NEWEST("Newest") }

/** Everything the listener sets on this device. Names and first values are Android's, so both behave alike. */
internal object Settings : PlayerSettingsSource {
    private val off = MutableStateFlow(false)

    val theme = choice("theme", PageTheme.SYSTEM, PageTheme.entries)
    val layout = choice("layout", NowPlayingLayout.DEFAULT, NowPlayingLayout.entries)
    val order = choice("song_order", SongOrder.TITLE, SongOrder.entries)
    val sort = choice("library_sort", LibrarySort.DEFAULT, LibrarySort.entries)
    val volume = Kept("volume", 1f, { "$it" }, { it.toFloatOrNull()?.takeIf { v -> v in 0f..1f } })
    val name = words("name")

    // Sound
    val parametric = words("parametric")
    val equalizer = choice("equalizer", Equalizer.OFF, Equalizer.entries)
    /** The listener's own parametric presets. */
    val parametricKept = words("parametric_kept")
    val crossfeed = choice("crossfeed", BrioCrossfeed.OFF, BrioCrossfeed.entries)

    // Players
    val volumeBarHidden = switch("hide_volume")
    val vinylVolumeHidden = switch("hide_volume_vinyl")
    val posterVolumeHidden = switch("hide_volume_poster")
    val fullCover = switch("full_cover", true)
    val look = choice("player_theme", PlayerTheme.DEFAULT, PlayerTheme.entries)
    val vinyl = Kept("vinyl", VinylAppearance(), { "${it.colorMode.name},${it.finish.name},${it.customColor},${it.secondaryColor ?: ""}" }, { text ->
        text.split(',').let { VinylAppearance(VinylColorMode.valueOf(it[0]), VinylFinish.valueOf(it[1]), it[2].toInt(), it[3].toIntOrNull()) }
    })
    val fullDisc = switch("vinyl_full_disc")
    val edge = switch("poster_visualizer")
    val touch = switch("poster_touch_lyrics", true)

    // Lyrics
    val synced = switch("synced_lyrics", true)
    /** Asking LRCLIB sends a song's title, artist, album and length to it, so it can be switched off. */
    val online = switch("online_lyrics", true)
    val effect = choice("lyrics_effect", LyricsStyle.DEFAULT, LyricsStyle.entries)
    val offset = Kept("lyrics_offset", 0, { "$it" }, String::toIntOrNull)
    val offsets = Kept("lyrics_offsets", emptyMap(), { all -> all.entries.joinToString("\n") { "${it.value}\t${it.key}" } }, { text ->
        text.lines().filter { '\t' in it }.associate { it.substringAfter('\t') to (it.substringBefore('\t').toIntOrNull() ?: 0) }
    })

    // Motion
    val still = switch("reduce_animation")
    val solid = switch("reduce_blur")

    private val screen = choice("last_player_screen", LastPlayerScreen.MAIN, LastPlayerScreen.entries)

    override val animatedCanvas: StateFlow<Boolean> = off
    override val audioQualityCellular: StateFlow<AudioQuality> = MutableStateFlow(AudioQuality.LOSSLESS)
    override val audioQualityWifi: StateFlow<AudioQuality> = MutableStateFlow(AudioQuality.LOSSLESS)
    override val canvasOverCellular: StateFlow<Boolean> = off
    override val fullBleedArtwork get() = fullCover.flow
    override val hideSongStatus: StateFlow<Boolean> = off
    override val showQueueHistory: StateFlow<Boolean> = MutableStateFlow(true)
    override val hideVolumeBar get() = volumeBarHidden.flow
    override fun hideVolumeBarFor(layout: NowPlayingLayout) = volumeHidden(layout).flow
    fun volumeHidden(layout: NowPlayingLayout) = when (layout) {
        NowPlayingLayout.DEFAULT -> volumeBarHidden
        NowPlayingLayout.VINYL -> vinylVolumeHidden
        NowPlayingLayout.POSTER -> posterVolumeHidden
    }
    override val hideStatusBar: StateFlow<Boolean> = off
    override val lastPlayerScreen get() = screen.flow
    override val lyricsStyle get() = effect.flow
    override val vinylAppearance get() = vinyl.flow
    override val posterVisualizer get() = edge.flow
    override val posterInteractiveLyrics get() = touch.flow
    override val vinylLandscapeFullDisc get() = fullDisc.flow
    override val playerTheme get() = look.flow
    override val lyricsBlur: StateFlow<Boolean> = MutableStateFlow(true)
    override val lyricsOffsetMs get() = offset.flow
    override val perSongLyricsOffsets get() = offsets.flow
    override val lyricsSourceOrder: StateFlow<List<LyricsSource>> = MutableStateFlow(listOf(LyricsSource.LRCLIB))
    override val meteredConnection: StateFlow<Boolean?> = MutableStateFlow(null)
    override val streamCeilingOverride: StateFlow<AudioQuality?> = MutableStateFlow(null)
    override val prioritizeSpotifyCanvas: StateFlow<Boolean> = off
    override val reduceAnimation get() = still.flow
    override val reduceDynamicBlur get() = solid.flow
    override val disableBlendEffects: StateFlow<Boolean> = off
    override val showNerdStats: StateFlow<Boolean> = off
    override val showBestPart: StateFlow<Boolean> = off
    override val smartAnalysis: StateFlow<SmartAnalysis> = MutableStateFlow(SmartAnalysis())
    override val automixDetail: StateFlow<String?> = MutableStateFlow(null)
    override val smartFadeEnabled: StateFlow<Boolean> = off
    override val smartMixInProgress: StateFlow<Boolean> = off
    override val smartMixBlend = MutableStateFlow(null)
    override val smartMixView = MutableStateFlow(null)
    override val smartMixProgress: StateFlow<Float> = MutableStateFlow(0f)
    override val smartMixPreview = MutableStateFlow(null)
    override val smartTransitionWindow = MutableStateFlow(null)
    override val spotifyCanvasAutoHide: StateFlow<Boolean> = off
    override val syncedLyrics get() = synced.flow
    override val translationLanguage: StateFlow<String> = MutableStateFlow(systemLanguageTag())
    override val versionAlignmentInProgress: StateFlow<Boolean> = off
    override fun setLastPlayerScreen(value: LastPlayerScreen) { screen.value = value }
    override fun setLyricsOffsetMs(value: Int) { offset.value = value }
    override fun setLyricsOffsetFor(songId: String, value: Int) { offsets.value = if (value == 0) offsets.value - songId else offsets.value + (songId to value) }
    override fun setMixViewOpen(open: Boolean) = Unit
}
