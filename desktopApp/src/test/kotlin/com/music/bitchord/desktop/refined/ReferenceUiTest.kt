package com.music.bitchord.desktop.refined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.desktop.DesktopAnalysisPage
import com.music.bitchord.desktop.DesktopAudioPages
import com.music.bitchord.desktop.DesktopAudioPipeline
import com.music.bitchord.desktop.DesktopAudioPipelineDialog
import com.music.bitchord.desktop.DesktopEqualizerSettings
import com.music.bitchord.desktop.DesktopSoundReport
import com.music.bitchord.desktop.DesktopStreamFormat
import com.music.bitchord.desktop.DesktopWindowsAudio
import com.music.bitchord.desktop.ExclusiveRefusal
import com.music.bitchord.desktop.LocalDesktopPanelIsPage
import com.music.bitchord.desktop.ParametricFilter
import com.music.bitchord.desktop.ParametricKind
import com.music.bitchord.desktop.ParametricTab
import com.music.bitchord.desktop.ParametricTuning
import com.music.bitchord.desktop.PathState
import com.music.bitchord.desktop.TestAudio
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Draws the audio pages in every state they have: a wrong number format only fails when it is drawn. */
class ReferenceUiTest {
    private val flac = DesktopStreamFormat("flac", kbps = 2_300, sampleRateHz = 96_000, bitDepth = 24, channels = 2)
    private val exclusive = DesktopAudioPipeline(
        sourceFormat = flac, measuredPcm = flac, decodedSampleRateHz = 96_000, decodedChannels = 2, outputSampleRateHz = 96_000, outputChannels = 2,
        outputBytesPerSample = 4, outputIsFloat = false, outputApi = "WASAPI Exclusive", deviceName = "Speakers (USB DAC)", deviceBus = "USB",
        bufferBytes = 96_000, device = DesktopWindowsAudio.DeviceFormat(96_000, 24, false, exclusive = true, containerBytes = 4),
    )
    private val shared = exclusive.copy(
        outputApi = "Windows mixer (shared)", outputIsFloat = true, device = DesktopWindowsAudio.DeviceFormat(48_000, 32, true),
        exclusiveRefusal = ExclusiveRefusal.IN_USE,
    )

    @AfterTest
    fun back() {
        DesktopEqualizerSettings.setTuning(ParametricTuning(), save = false)
        DesktopAudioPages.open = null
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(BrioTokens().ground)) {
        CompositionLocalProvider(LocalDesktopPanelIsPage provides true, content = content)
    }

    @Test
    fun `the pipeline says what it can prove, and draws in every state`() {
        val busy = shared.copy(
            appVolume = 0.6f, equalizerEnabled = true, equalizerPreampDb = -6.2f, parametricFilters = 5, crossfeed = "Medium", impulseResponse = "room.wav",
            levelingDb = -7.4f, balanceChanged = true, skipSilence = true, spatialAudio = true, speedChanged = true, mixing = true,
        )
        val dsd = shared.copy(sourceFormat = DesktopStreamFormat("dsd_lsbf_planar", sampleRateHz = 2_822_400, bitDepth = 1, channels = 2), decodedSampleRateHz = 352_800)
        val opus = shared.copy(sourceFormat = DesktopStreamFormat("opus", kbps = 140, sampleRateHz = 48_000, channels = 2), outputSampleRateHz = 48_000, decodedSampleRateHz = 48_000)
        val states = listOf(
            Triple("unmodified", exclusive, PathState.UNMODIFIED), Triple("busy", busy, PathState.PROCESSING),
            Triple("muted", exclusive.copy(appVolume = 0f), PathState.PROCESSING), Triple("resampled", shared, PathState.CONVERSION),
            Triple("dsd", dsd, PathState.CONVERSION), Triple("opus", opus, PathState.UNVERIFIED), Triple("idle", DesktopAudioPipeline(), null),
        )
        DesktopAudioPages.open = {}
        for ((name, pipeline, state) in states) {
            assertEquals(state, pipeline.state(), name)
            refinedPicture("pipeline-$name", 1280, 760) { DesktopAudioPipelineDialog(null, "Local Music", pipeline, {}) }
        }
        refinedPicture("pipeline-narrow", 640, 900) { DesktopAudioPipelineDialog(null, "Local Music", exclusive, {}) }
        refinedPicture("pipeline-small", 900, 600) { DesktopAudioPipelineDialog(null, "Local Music", shared, {}) }
        // 100 is for what is proven, and every other score is its own reasons added up.
        val scores = states.associate { it.first to it.second.score() }
        assertEquals(100, scores["unmodified"])
        assertEquals(null, scores["idle"])
        assertEquals(0, scores["muted"])
        assertEquals(99, scores["opus"])
        for ((name, pipeline, state) in states) if (state != null && state != PathState.UNMODIFIED) {
            assertEquals((100 - pipeline.reasons().sumOf { it.points }).coerceAtLeast(0), scores[name], name)
            assert(scores[name]!! < 100) { name }
        }
        assertEquals(91, shared.score()) // One rate change and Windows' own mixer.
        assertEquals(92, exclusive.copy(crossfeed = "Medium").score())
        assertEquals(92, exclusive.copy(impulseResponse = "room.wav").score())
    }

    @Test
    fun `the parametric tab draws its curve and rows`() {
        DesktopEqualizerSettings.setTuning(
            ParametricTuning(
                ParametricKind.entries.mapIndexed { at, kind -> ParametricFilter(at + 1, kind, listOf(1_200.0, 105.0, 8_000.0, 17_000.0, 25.0)[at], listOf(-5.0, 6.0, 3.5, 0.0, 0.0)[at], 0.9) },
                source = "A Headphone ParametricEQ",
            ),
            save = false,
        )
        refinedPicture("parametric", 860, 860) { Page { Column(Modifier.padding(20.dp)) { ParametricTab() } } }
    }

    @Test
    fun `a song's own pictures and figures draw`() {
        val file = TestAudio.write(java.nio.file.Files.createTempFile("brio-analysis", ".flac"), "flac", "flac", seconds = 12)
        val measured = assertNotNull(DesktopSoundReport.measure(file, null, true))
        assertEquals(1_200, measured.second!!.peaks.size)
        refinedPicture("analysis-stream", 900, 900) {
            Page { DesktopAnalysisPage(Song("v", "A stream", "Someone", null), { null }, { 0 }, { 1 }, {}, {}) }
        }
        java.nio.file.Files.deleteIfExists(file)
    }
}
