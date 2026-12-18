# Transparent Cassette progress

## Scope and owner decisions

The current work refines the existing Transparent Cassette only, using the supplied
interaction board as the acceptance reference. Reel-to-Reel, extra cassette skins,
and Virtual DACs are deferred. Keep all changes local until the owner approves delivery.
Visual Studio 2022 Build Tools are now installed with MSVC 14.44, CMake 3.31.6 and
Windows SDK 10.0.26100.0. Both Brio native build tasks succeeded offline and produced
fresh Windows bridge and audio analysis DLLs.

## Implementation

- The cassette label uses an aspect-preserving full-bleed artwork crop, with its mechanical
  window, reels, screws and clear shell drawn in separate layers. The crop is biased upward
  to keep portrait subjects visible above the tape window. A printed artist/title inlay
  underneath the image covers loading and missing-artwork cases.
- The graphite receiver is a stationary layer with fixed drive spindles, mounting rails,
  guide rollers and a playback head. The spindle centres use the same coordinates as the
  cassette hubs.
- A 1,000 ms exchange defines disengage (0–120 ms), eject (120–320 ms), empty receiver
  (320–460 ms), insert (460–780 ms), and engage (780–1,000 ms). The receiver never inherits
  the moving cassette's transforms. The incoming cassette can be retargeted during rapid skips.
- The existing playback position, tape-area calculations, seek transaction, artwork cache,
  quality metadata and transport callbacks remain in use. No audio processing was added.
- The moving cassette's seek surface only becomes interactive when it is seated. The
  ordinary playback progress bar remains available throughout the exchange.
- The Cassette-specific landscape controls reserve space for credits and lyrics to reduce
  layout movement. The existing styles retain their own layouts.
- Reduced motion uses the short transition and the visual rotation follows the existing
  foreground and playback state. Unknown durations remain safe.
- Reel angles now follow the timestamped audio playhead using the existing lyric clock
  between 250 ms playback reports. The visible tape distribution and seeking still use
  the real playhead. Stale readings, buffering and pause stop extrapolation; the reels
  settle without an unintended backward turn.
- The enhanced exchange uses 1,500 ms: rapid internal winding (0–350 ms), disengage
  (350–500 ms), eject (500–800 ms), empty receiver (800–950 ms), insert (950–1250 ms)
  and engage (1250–1500 ms). Next ejects upward and inserts from below; Previous
  reverses tape travel and cartridge movement. A same-track Previous restart rewinds
  the mounted cassette without exchanging it. Shared Reel-to-Reel winding math is reused.

## Main files

- `desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopCassetteArtwork.kt`
- `desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopCassetteExchange.kt`
- `desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopTapeSimulation.kt`
- `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player/PlayerArtworkClock.kt`
- `desktopApp/src/main/kotlin/com/music/bitchord/desktop/DesktopNowPlayingStyle.kt`
- `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player/PlayerArtworkFrame.kt`
- `sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player/AlternateNowPlaying.kt`

## Verification

The previous iteration passed 568 tests (426 desktop and 142 shared UI). Live checks
included streaming, pause/resume, both seek controls, drag, Next/Previous, queue selection,
lyrics, fullscreen, and style persistence after restarting. A five-stage exchange test was
added for the current revision, including the empty interval and interrupted insertion.

Receiver revision: compilation succeeded and all 571 tests passed offline (429 desktop and
142 shared UI, zero failures). Brio opened from source successfully. Live screenshots showed
the seated cassette with full-face artwork, disengagement, ejection, the fully empty receiver
with both spindles and playback head visible, insertion, and the next cassette seated.
The receiver stayed in the same position and the transport controls remained within the
viewport even with long track titles. A four-second sample during playback measured about
4.21% of machine CPU and 706 MB working set for the whole app. This is not an FPS measurement.

Native-enabled revision: all 572 tests passed offline, including the new seated-seek gate.
The Windows bridge loaded successfully. Live playback on Realtek speakers reported WASAPI
Exclusive, 24-bit PCM at 44.1 kHz, no resampler rate change, and DSP off. Cassette seeking
worked with the exclusive stream; rapid Next presses landed on the latest track with the
correct artwork. No independent end-to-end bit comparison was performed.
The final artwork framing and fallback layering adjustment also passed all 572 tests
offline with no skips. On-screen review of the reference track confirmed the upward
crop and full-width label. The cassette and controls remained usable in the restored
regular-size window, and the original maximized window was restored afterward.
A short five-second native playback sample measured 6.30% of total machine CPU and
844 MB working set; paused measured 0.44% CPU and 841 MB. The last sample does not
establish sustained frame rate or long-term memory behavior.

Smooth-reel revision: all 576 tests passed offline, none skipped. The new tests cover
continuous frame-by-frame motion between quarter-second audio samples, stale and paused
motion, explicit seeking, and rebasing without unwinding. Live Brio playback showed
changing reel angles across consecutive screenshots, and the cassette correctly sought
forward and backward, settled on pause and resumed. Owner visual approval of the new
rolling motion is the remaining gate before Reel-to-Reel.

Enhanced cassette exchange: local assembly succeeded and all 583 automated tests passed
offline, none skipped. The build opened with the Windows bridge loaded. Direction,
temporary tape transfer, and empty receiver boundaries are covered by tests. With only
the development copy running, live screenshots confirmed both exchange directions:
the tape transfer, stationary empty receiver, incoming artwork and settled cassette.
Previous from 1:56 restarted the same song and visibly rewound the tape without ejecting.
A four-second playback sample measured 4.86% of machine CPU and 872 MB working set;
the application was responsive. This sample does not establish frame rate. Rapid
Next/Next/Previous/Next inputs landed on the latest track with its correct artwork and
the cassette seated. Reduced-motion, automatic track advance and long-duration performance
were not rechecked live for this revision.

## Remaining checks and known limits

- Obtain the owner's visual approval of the revised materials and exchange timing.
- Validate a genuinely unavailable image on screen with the final fallback layering.
  Long metadata, rapid Next presses and the restored regular-size window were checked,
  but the minimum-size window, high-DPI scaling and more repeated skip sequences remain
  useful regression checks.
- Measure longer-running rendering performance, including frame pacing, paused and minimized
  behaviour.
- Live WASAPI Exclusive playback has been observed on the current Realtek speakers.
  Shared-mode fallback with other devices and live JAM compatibility remain unverified.
- Confirm final visual quality with the owner before starting another skin or Reel-to-Reel.
- Never commit, push, merge, change version numbers or publish until the owner approves.
