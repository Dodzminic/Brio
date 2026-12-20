package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopHardwareModeTest {
    @Test
    fun onlyTheAnalogStylesHaveAMachine() {
        assertEquals(HardwareDevice.CASSETTE, DesktopPlayerStyle.CASSETTE.hardwareDevice)
        assertEquals(HardwareDevice.REEL_TO_REEL, DesktopPlayerStyle.REEL_TO_REEL.hardwareDevice)
        assertEquals(HardwareDevice.TURNTABLE, DesktopPlayerStyle.TURNTABLE.hardwareDevice)
        assertEquals(HardwareDevice.TURNTABLE, DesktopPlayerStyle.VINYL.hardwareDevice)
        assertNull(DesktopPlayerStyle.CLASSIC.hardwareDevice)
        assertNull(DesktopPlayerStyle.MODERN.hardwareDevice)
    }

    @Test
    fun anUnknownSavedModeFallsBackToStandard() {
        assertEquals(DisplayMode.STANDARD, DesktopAnalogSkins.parse("SOMETHING", DisplayMode.STANDARD))
        assertEquals(DisplayMode.HARDWARE, DesktopAnalogSkins.parse("HARDWARE", DisplayMode.STANDARD))
    }

    @Test
    fun theStagesFollowTheTwoSecondTimelineInOrder() {
        // 0–200 ms disengage, 200–500 open, 500–850 remove, 850–1200 insert, 1200–1600 close, 1600–2000 engage.
        val at = { ms: Int -> MechanicalTiming.stageAt(ms / 2_000f) }
        assertEquals(MechanicalStage.DISENGAGE, at(0))
        assertEquals(MechanicalStage.OPEN, at(200))
        assertEquals(MechanicalStage.REMOVE, at(500))
        assertEquals(MechanicalStage.INSERT, at(850))
        assertEquals(MechanicalStage.CLOSE, at(1_200))
        assertEquals(MechanicalStage.ENGAGE, at(1_600))
        assertEquals(MechanicalStage.IDLE, at(2_000))
        assertEquals(0.5f, MechanicalTiming.within(0.70f, MechanicalStage.CLOSE), 1e-4f)
        assertEquals(0f, MechanicalTiming.within(0.1f, MechanicalStage.ENGAGE))
        assertEquals(1f, MechanicalTiming.within(0.9f, MechanicalStage.OPEN))
    }

    @Test
    fun theDirectionComesFromWhereTheNewTrackSatInTheQueue() {
        assertEquals(TransitionDirection.FORWARD, MechanicalTiming.directionOf("b", "a", "b"))
        assertEquals(TransitionDirection.BACKWARD, MechanicalTiming.directionOf("a", "a", "b"))
        // A jump to some other song in the queue loads forward.
        assertEquals(TransitionDirection.FORWARD, MechanicalTiming.directionOf("z", "a", "b"))
    }

    @Test
    fun theDeckDoorIsShutWhileTheCassettePlaysAndOpenWhileItIsSwapped() {
        val door = DesktopCassetteExchange::doorOpenness
        assertEquals(0f, door(0f))
        assertEquals(0f, door(1f))
        // Fully open from release until the new cassette is in.
        assertEquals(1f, door(DesktopCassetteExchange.RELEASE_END))
        assertEquals(1f, door(DesktopCassetteExchange.EMPTY_START))
        // Shut before the transport engages, so the cassette never passes a closed door.
        assertEquals(0f, door(DesktopCassetteExchange.ENGAGE_START))
    }

    @Test
    fun theDeckSpendsItsTwoSecondsOnThePromptTimeline() {
        val ease = DesktopCassetteExchange.hardwareEasing
        val at = { ms: Int -> ease.transform(ms / 2_000f) }
        assertEquals(DesktopCassetteExchange.TRANSFER_END, at(200), 1e-4f)
        assertEquals(DesktopCassetteExchange.RELEASE_END, at(500), 1e-4f)
        assertEquals(DesktopCassetteExchange.EMPTY_START, at(850), 1e-4f)
        assertEquals(DesktopCassetteExchange.ENGAGE_START, at(1_600), 1e-4f)
        assertEquals(1f, at(2_000), 1e-4f)
        var last = -1f
        for (ms in 0..2_000 step 20) {
            val now = at(ms)
            assert(now >= last) { "time ran backwards at $ms ms" }
            last = now
        }
    }

    @Test
    fun theReelDeckLocksHoldTheReelsExceptWhileTheyAreSwapped() {
        val lock = DesktopReelExchange::lockTurn
        assertEquals(0f, lock(0f))
        assertEquals(0f, lock(1f))
        // Free before the old reels lift, still free while the new ones mount.
        assertEquals(1f, lock(DesktopReelExchange.DISENGAGE_END))
        assertEquals(1f, lock(DesktopReelExchange.MOUNT_START))
        // Shut again well before the transport engages.
        assertEquals(0f, lock(DesktopReelExchange.THREAD_START + 0.1f))
        val at = { ms: Int -> DesktopReelExchange.hardwareEasing.transform(ms / 2_000f) }
        assertEquals(DesktopReelExchange.DISENGAGE_END, at(500), 1e-4f)
        assertEquals(DesktopReelExchange.EMPTY_START, at(850), 1e-4f)
        assertEquals(DesktopReelExchange.THREAD_START, at(1_350), 1e-4f)
        assertEquals(1f, at(2_000), 1e-4f)
    }

    @Test
    fun aClosedTurntableCoverLiftsForARecordChangeAndComesBackDown() {
        val cover = MechanicalTiming::coverOpenness
        assertEquals(0f, cover(0f))
        assertEquals(1f, cover(0.2f))
        assertEquals(1f, cover(0.8f))
        assertEquals(0f, cover(1f))
    }

    @Test
    fun mechanicalSoundsPeakAtAQuarterOfFullScale() {
        HardwareSound.entries.forEach { sound ->
            val peak = DesktopHardwareSounds.synthesize(sound).maxOf { kotlin.math.abs(it.toInt()) }
            assertEquals((Short.MAX_VALUE * DesktopHardwareSounds.LEVEL).toInt(), peak, sound.name)
        }
    }

    @Test
    fun songChangePresetsGetLongerAndInstantSkipsTheMechanism() {
        assertEquals(0, HardwareSpeed.INSTANT.ms)
        assertEquals(true, HardwareSpeed.QUICK.ms in 700..1_000)
        assertEquals(MechanicalTiming.AUTHENTIC_MS, HardwareSpeed.AUTHENTIC.ms)
    }

    @Test
    fun theCassetteStylePlaysOnTheBoomboxOnlyWhenChosen() {
        assertEquals(HardwareDevice.CASSETTE, DesktopHardwareMode.machineFor(DesktopPlayerStyle.CASSETTE, boombox = false))
        assertEquals(HardwareDevice.BOOMBOX, DesktopHardwareMode.machineFor(DesktopPlayerStyle.CASSETTE, boombox = true))
        assertEquals(HardwareDevice.TURNTABLE, DesktopHardwareMode.machineFor(DesktopPlayerStyle.TURNTABLE, boombox = true))
        assertEquals(true, HardwareDevice.BOOMBOX.playsCassette)
        assertEquals(false, HardwareDevice.REEL_TO_REEL.playsCassette)
    }

    @Test
    fun theKnobStepsOnItsDetentsAndStopsAtBothEnds() {
        assertEquals(0.52f, KnobTravel.step(0.5f, 1, 50), 1e-4f)
        assertEquals(1f, KnobTravel.step(0.99f, 5, 50))
        assertEquals(0f, KnobTravel.step(0.01f, -5, 50))
        assertEquals(-135f, KnobTravel.angle(0f))
        assertEquals(135f, KnobTravel.angle(1f))
    }
}
