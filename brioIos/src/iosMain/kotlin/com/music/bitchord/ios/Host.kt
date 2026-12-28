package com.music.bitchord.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.looks.BrioSpectrum
import com.music.bitchord.ui.AppUiHost
import com.music.bitchord.ui.player.AudioOutputDevice
import com.music.bitchord.ui.player.CanvasVideoSpec
import com.music.bitchord.ui.player.LyricsRomanizationResult
import com.music.bitchord.ui.player.LyricsTranslationResult
import com.music.bitchord.ui.player.OutputFormatUi
import com.music.bitchord.ui.player.PartyUi
import com.music.bitchord.ui.player.PlayerHost
import com.music.bitchord.ui.player.PlayerSettingsSource
import com.music.bitchord.ui.player.SystemVolume
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the shared player asks of the iPhone. */
internal object Host : PlayerHost, AppUiHost {
    override val settings: PlayerSettingsSource get() = Settings
    // Moving covers come from services Brio does not use on the iPhone.
    override fun cachedCanvas(song: Song): CanvasArtwork? = null
    override suspend fun canvasFor(song: Song): CanvasArtwork? = null
    @Composable override fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) = Unit
    @Composable override fun rememberRemoteArtworkUrl(song: Song?): String? = song?.thumbnailUrl
    override fun setVisualizerActive(active: Boolean) { BrioSpectrum.active = active }
    override fun readVisualizerSpectrum(out: FloatArray): Boolean = BrioSpectrum.read(out)

    /** Brio's own level: iOS lets no app set the phone's. */
    override val volume = object : SystemVolume {
        override val level get() = Settings.volume.flow
        override fun set(level: Float) { Settings.volume.value = level.coerceIn(0f, 1f) }
        override fun refresh() = Unit
    }

    @Composable override fun rememberAudioOutputs(): List<AudioOutputDevice> { val all by Outputs.list.collectAsState(); return all }
    @Composable override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit = onOpen
    override fun selectAudioOutput(id: Int?) = Outputs.choose()
    override val outputFormat: StateFlow<OutputFormatUi> = MutableStateFlow(OutputFormatUi())
    override val party: StateFlow<PartyUi> get() = Party.ui

    override val autoplaySupported get() = false
    override val lyricsTranslationSupported get() = false
    override val lyricsAutoSyncSupported get() = false
    override val downloadsSupported get() = false
    override suspend fun translateLyrics(trackId: String, lines: List<LyricLine>, targetLanguageTag: String): LyricsTranslationResult = LyricsTranslationResult.Unavailable
    override suspend fun romanizeLyrics(trackId: String, lines: List<LyricLine>, targetLanguageTag: String): LyricsRomanizationResult {
        if (lines.none { Latin.needed(it.text) }) return LyricsRomanizationResult.AlreadyRomanized
        val latin = Latin.of(lines.map { it.text })
        return LyricsRomanizationResult.Romanized(lines.mapIndexed { at, line -> line.copy(text = latin[at], words = emptyList()) })
    }

    override fun showMessage(message: String) { Player.message.value = message }
    @Composable override fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit) = Pipeline(onDismiss)
    override val openEffects: () -> Unit = { Go.sound = true }

    // The pages
    override val swipeToPlayNext: StateFlow<Boolean> = MutableStateFlow(false)
    override val pinnedPlaylists: StateFlow<List<String>> = MutableStateFlow(emptyList())
    override val librarySort: StateFlow<LibrarySort> get() = Settings.sort.flow
    @Composable override fun downloadedIds(): Set<String> = emptySet()
}
