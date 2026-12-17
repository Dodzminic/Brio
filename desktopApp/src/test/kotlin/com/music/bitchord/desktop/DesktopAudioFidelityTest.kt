package com.music.bitchord.desktop

import com.music.bitchord.desktop.DesktopAudioFidelity.RouteKind
import com.music.bitchord.desktop.DesktopAudioFidelity.UsbVolumeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

class DesktopAudioFidelityTest {
    private fun input(
        route: RouteKind = RouteKind.USB,
        verified: Boolean = false,
        exact: Boolean = true,
        bypass: Boolean = false,
        direct: Boolean = false,
        equalizer: Boolean = false,
        spatial: Boolean = false,
        dsd: Boolean = false,
        rate: Int? = 96_000,
        outputRate: Int? = 96_000,
        bits: Int? = 24,
        outputBits: Int? = 24,
        dacLimited: Boolean = false,
    ) = DesktopAudioFidelity.Inputs(
        routeKind = route,
        verifiedTransportActive = verified,
        verifiedTransportExact = exact,
        dspBypassed = bypass,
        directPlaybackActual = direct,
        outputExact = exact,
        dacLimited = dacLimited,
        sourceBits = bits,
        outputBits = outputBits,
        equalizerActive = equalizer,
        spatialActive = spatial,
        dsd = dsd,
        sourceRateHz = rate,
        outputRateHz = outputRate,
    )

    @Test fun sharedModeIsScoredOnWhatTheWindowsMixerSendsTheDac() {
        // A 44.1 kHz 24-bit lossless track handed over as float, on headphones Windows has set to
        // 16 bit, 48000 Hz: the mixer resamples it and narrows it, and the score must say so.
        val pipeline = DesktopAudioPipeline(
            sourceFormat = DesktopStreamFormat(codec = "flac", sampleRateHz = 44_100, bitDepth = 24),
            decodedSampleRateHz = 44_100,
            outputSampleRateHz = 44_100,
            outputIsFloat = true,
            outputBytesPerSample = 4,
            deviceName = "Headphones (Realtek(R) Audio)",
            device = DesktopWindowsAudio.DeviceFormat(48_000, 16, isFloat = false),
        )
        val a = pipeline.fidelity()
        assertTrue(pipeline.windowsResampling)
        assertTrue(a.deductions.any { it.label.startsWith("Resampled") }, a.deductions.toString())
        assertTrue(a.deductions.any { it.label.contains("precision") }, a.deductions.toString())
        assertEquals(false, a.bitPerfectVerified)
        assertTrue(a.score < 100)

        // The same track on a device set to its own format is left untouched on the way.
        val matched = pipeline.copy(device = DesktopWindowsAudio.DeviceFormat(44_100, 24, isFloat = false)).fidelity()
        assertEquals(100, matched.score)
        assertEquals(false, matched.bitPerfectVerified)
    }

    @Test fun verifiedDirectUsbIs100() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true))
        assertEquals(100, a.score)
        assertEquals(DesktopAudioFidelity.Verification.VERIFIED, a.verification)
        assertEquals("Bit-Perfect", a.grade)
        assertEquals("Direct USB", a.outputLabel)
        assertTrue(a.bitPerfectVerified)
    }

    @Test fun usbVolumeFidelityFollowsTheAppliedGain() {
        val exact = input(verified = true, bypass = true)
        for (mode in UsbVolumeMode.entries) {
            val assessment = DesktopAudioFidelity.assess(exact.copy(selectedVolumeMode = mode))
            assertEquals(100, assessment.score)
            assertTrue(assessment.bitPerfectVerified)
        }
        val software = exact.copy(selectedVolumeMode = UsbVolumeMode.SOFTWARE)
        val attenuated = DesktopAudioFidelity.assess(software.copy(appliedGain = 0.5f))
        assertEquals(100, attenuated.score)
        assertTrue(attenuated.deductions.isEmpty())
        assertTrue(attenuated.bitPerfectVerified)
        val muted = DesktopAudioFidelity.assess(software.copy(appliedGain = 0f))
        assertEquals("USB software volume muted", muted.deductions.single().label)
        assertEquals(0, muted.score)
    }

    @Test fun androidBitPerfectMixerAlsoGets100WithoutPenalty() {
        val a = DesktopAudioFidelity.assess(
            input(verified = true, bypass = true).copy(transportDescription = "Android 14+ USB")
        )
        assertEquals(100, a.score)
        assertEquals(DesktopAudioFidelity.Verification.VERIFIED, a.verification)
        assertEquals("Bit-Perfect", a.grade)
        assertEquals("Android 14+ USB", a.outputLabel)
    }

    @Test fun openingUsbDoesNotUseStaleNormalOutputFormat() {
        val a = DesktopAudioFidelity.assess(input(exact = false, outputRate = 44_100).copy(usbOpening = true))
        assertEquals("USB output pending", a.outputLabel)
        assertEquals(DesktopAudioFidelity.Verification.UNVERIFIED, a.verification)
        assertTrue(a.deductions.isEmpty())
    }

    @Test fun ordinaryMixerCanBe100ButUnverified() {
        val a = DesktopAudioFidelity.assess(input(route = RouteKind.USB))
        assertEquals(100, a.score)
        assertEquals("Original Quality", a.grade)
        assertEquals("USB Audio", a.outputLabel)
        assertEquals(DesktopAudioFidelity.Verification.UNVERIFIED, a.verification)
        assertFalse(a.bitPerfectVerified)
        assertTrue(a.deductions.isEmpty())
    }

    @Test fun openDirectUsbPathWithoutKnownFormatsIsDirectUsb() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true, rate = null))
        assertEquals("Direct USB", a.outputLabel)
        assertEquals(DesktopAudioFidelity.Verification.UNVERIFIED, a.verification)
    }

    @Test fun directAudioTrackOffUsbKeepsDirectOutput() {
        val a = DesktopAudioFidelity.assess(input(route = RouteKind.WIRED, direct = true))
        assertEquals("Original Quality", a.grade)
        assertEquals("Direct Output", a.outputLabel)
    }

    @Test fun directAudioTrackOnUsbStaysUsbAudio() {
        val a = DesktopAudioFidelity.assess(input(direct = true))
        assertEquals(100, a.score)
        assertEquals("Original Quality", a.grade)
        assertEquals("USB Audio", a.outputLabel)
        assertEquals(DesktopAudioFidelity.Verification.UNVERIFIED, a.verification)
    }

    @Test fun missingTransitionExactnessDoesNotInventPrecisionLoss() {
        val a = DesktopAudioFidelity.assess(
            input(direct = true, exact = false).copy(outputExactKnown = false)
        )
        assertEquals(100, a.score)
        assertEquals(DesktopAudioFidelity.Verification.UNVERIFIED, a.verification)
        assertTrue(a.deductions.isEmpty())
        assertEquals("Checking Output", a.grade)
        assertEquals("USB Audio", a.outputLabel)
    }

    @Test fun confirmedNormalSinkPrecisionLossStillDeductsTwelve() {
        val a = DesktopAudioFidelity.assess(
            input(direct = true, exact = false).copy(outputExactKnown = true)
        )
        assertEquals(88, a.score)
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
        assertEquals("Modified", a.outputLabel)
        assertTrue(a.deductions.any { it.label.contains("precision") })
    }

    @Test fun stalePhoneRouteDoesNotPenalizeVerifiedUsbDriver() {
        val a = DesktopAudioFidelity.assess(input(route = RouteKind.PHONE, verified = true, bypass = true))
        assertEquals(100, a.score)
        assertEquals(DesktopAudioFidelity.Verification.VERIFIED, a.verification)
    }

    @Test fun nonExactUsbOutputIsModified() {
        val a = DesktopAudioFidelity.assess(input(verified = true, exact = false, bypass = true))
        assertTrue(a.score < 100)
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
    }

    @Test fun dacLimitedPrecisionConvertsAndLowersScore() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true, exact = false,
            dacLimited = true, outputBits = 16))
        assertTrue(a.score < 100)
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
    }

    @Test fun resamplingLowersScore() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true, outputRate = 48_000))
        assertTrue(a.deductions.any { it.label.startsWith("Resampled") })
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
    }

    @Test fun rateUnknownIsNotPenalizedButCannotBeVerified() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true, rate = null))
        assertEquals(100, a.score)
        assertEquals(DesktopAudioFidelity.Verification.UNVERIFIED, a.verification)
    }

    @Test fun widenedContainerPreservingSamplesIsValid() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true, bits = 16, outputBits = 24))
        assertEquals(100, a.score)
        assertEquals(DesktopAudioFidelity.Verification.VERIFIED, a.verification)
    }

    @Test fun narrowingPrecisionModifiesSamples() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true, bits = 24, outputBits = 16))
        assertTrue(a.score < 100)
    }

    @Test fun activeEqualizerModifiesPcm() {
        val a = DesktopAudioFidelity.assess(input(equalizer = true))
        assertTrue(a.score < 100)
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
    }

    @Test fun bitPerfectDriverBypassesEnabledButInactiveEffects() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true, spatial = true))
        assertEquals(100, a.score)
        assertTrue(a.activeEffects.isEmpty())
    }

    @Test fun dsdConversionIsReportedAsModification() {
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true, dsd = true))
        assertEquals(DesktopAudioFidelity.Verification.MODIFIED, a.verification)
    }

    @Test fun lossyCodecNeverAppearsInScoringInputs() {
        // This API has deliberately no codec, source bitrate or lossless flag.
        val a = DesktopAudioFidelity.assess(input(verified = true, bypass = true))
        assertEquals(100, a.score)
    }
}

class DesktopAudioPipelineFidelityTest {
    @Test fun exclusiveRequiresMeasuredUnchangedPcm() {
        val flac = DesktopStreamFormat("flac", sampleRateHz = 96_000, bitDepth = 24, channels = 2)
        val wire = DesktopWindowsAudio.DeviceFormat(96_000, 24, false, exclusive = true, containerBytes = 4)
        val path = DesktopAudioPipeline(
            sourceFormat = flac, measuredPcm = flac, decodedSampleRateHz = 96_000, decodedChannels = 2,
            outputSampleRateHz = 96_000, outputChannels = 2, outputBytesPerSample = 4, outputIsFloat = false,
            outputApi = "WASAPI Exclusive", device = wire,
        )
        assertTrue(path.bitPerfectBlockers().isEmpty())
        assertEquals("24-bit PCM", path.pcmLabel)
        assertTrue(path.fidelity().bitPerfectVerified)
        listOf(
            path.copy(device = wire.copy(exclusive = false)), path.copy(device = wire.copy(bits = 16)),
            path.copy(measuredPcm = null), path.copy(measuredPcm = flac.copy(bitDepth = 32)),
            path.copy(measuredPcm = flac.copy(codec = "opus")), path.copy(measuredPcm = flac.copy(channels = 1)),
            path.copy(outputSampleRateHz = 48_000), path.copy(deviceBus = "BTHENUM"),
            path.copy(appVolume = .9999f), path.copy(levelingDb = 2f), path.copy(balanceChanged = true),
            path.copy(spatialAudio = true), path.copy(equalizerEnabled = true), path.copy(skipSilence = true),
            path.copy(speedChanged = true), path.copy(mixing = true),
        ).forEach {
            assertTrue(it.bitPerfectBlockers().isNotEmpty())
            assertFalse(it.fidelity().bitPerfectVerified)
        }
    }

    private val opusOn16Bit = DesktopAudioPipeline(
        sourceFormat = DesktopStreamFormat(codec = "opus", kbps = 148, sampleRateHz = 48_000, channels = 2),
        decodedSampleRateHz = 48_000,
        outputSampleRateHz = 48_000,
        outputIsFloat = false,
        outputBytesPerSample = 2,
        deviceName = "Primary Sound Driver",
    )

    @Test fun windowsSharedModeIsNeverBitPerfect() {
        // Even the cleanest path through the Windows mixer is named for what it is.
        val clean = opusOn16Bit.copy(outputIsFloat = true, outputBytesPerSample = 4, outputApi = "Windows mixer (shared)")
        assertEquals(listOf("Windows mixes the audio (shared mode)"), clean.bitPerfectBlockers())
        assertTrue(clean.lossySource)
    }

    @Test fun everyChangeOnTheWayIsListed() {
        val busy = opusOn16Bit.copy(
            outputApi = "Windows mixer (shared)",
            outputSampleRateHz = 48_000,
            device = DesktopWindowsAudio.DeviceFormat(44_100, 16, isFloat = false),
            appVolume = 0.6f,
            equalizerEnabled = true,
        )
        assertEquals(
            listOf(
                "Windows mixes the audio (shared mode)",
                "Brio's volume is at 60%",
                "Windows resamples 48.0 kHz → 44.1 kHz",
                "Windows converts it to 16-bit for the device",
                "Equalizer is on",
            ),
            busy.bitPerfectBlockers(),
        )
    }

    @Test fun noVerdictBeforeAnythingPlays() {
        assertEquals(emptyList(), DesktopAudioPipeline().bitPerfectBlockers())
        val lossless = opusOn16Bit.copy(sourceFormat = DesktopStreamFormat(codec = "flac", sampleRateHz = 44_100, bitDepth = 16))
        assertEquals(false, lossless.lossySource)
    }

    @Test fun lossyStreamOn16BitOutputLosesPrecisionPoints() {
        val a = opusOn16Bit.fidelity()
        assertEquals(88, a.score)
        assertEquals(listOf("Output cannot preserve decoded PCM precision"), a.deductions.map { it.label })
    }

    @Test fun spatialAudioIsDeducted() {
        val a = opusOn16Bit.copy(spatialAudio = true).fidelity()
        assertEquals(80, a.score)
        assertEquals(listOf("Spatial audio"), a.activeEffects)
    }

    @Test fun floatOutputAtTheSourceRateKeepsOriginalQuality() {
        val a = opusOn16Bit.copy(outputIsFloat = true, outputBytesPerSample = 4).fidelity()
        assertEquals(100, a.score)
        assertEquals("Original Quality", a.grade)
    }

    @Test fun lossless16BitOn16BitOutputIsExact() {
        val flac = opusOn16Bit.copy(sourceFormat = DesktopStreamFormat(codec = "flac", sampleRateHz = 48_000, bitDepth = 16))
        assertEquals(100, flac.fidelity().score)
    }

    @Test fun resamplingIsDeducted() {
        val a = opusOn16Bit.copy(outputIsFloat = true, outputBytesPerSample = 4, decodedSampleRateHz = 44_100).fidelity()
        assertEquals(92, a.score)
    }

    @Test fun routeKindReadsWindowsDeviceNames() {
        assertEquals(RouteKind.BLUETOOTH, routeKind("Headset (WH-1000XM4 Hands-Free AG Audio)"))
        assertEquals(RouteKind.USB, routeKind("Speakers (USB Audio DAC)"))
        assertEquals(RouteKind.HDMI, routeKind("LG TV (NVIDIA High Definition Audio)"))
        assertEquals(RouteKind.OTHER, routeKind("Primary Sound Driver"))
        assertEquals(RouteKind.OTHER, routeKind(null))
        // Windows' own answer wins over a name that gives nothing away.
        assertEquals(RouteKind.USB, routeKind("Speakers (FiiO K3)", "USB"))
        assertEquals(RouteKind.BLUETOOTH, routeKind("Headphones", "BTHENUM"))
        assertEquals(RouteKind.BLUETOOTH, routeKind("Headset", "BTHHFENUM"))
        assertEquals(RouteKind.HDMI, routeKind("LG TV (NVIDIA High Definition Audio)", "HDAUDIO"))
        assertEquals(RouteKind.OTHER, routeKind("Speakers (Realtek(R) Audio)", "HDAUDIO"))
    }
}
