# Clear Reel-to-Reel progress

The Clear default player is implemented locally. The finalized Cassette appearance
and rendering remain separate. The player uses the existing settings, artwork cache,
playback clock, audio metadata and seek transaction.

The revised visual exchange lasts 1.6 seconds: rapid transfer (0–400 ms),
disengage (400–600 ms), eject (600–850 ms), empty transport (850–950 ms),
mount (950–1250 ms), and rethread (1250–1600 ms). Previous reverses transfer
and mounting direction. Previous restarting a song winds the same reels without
an exchange. Visual transfer does not seek the outgoing audio.

The stationary transport uses tangent spans and guide arcs to route tape between
the changing pack radii. The normal progress bar is available during transitions;
angular reel scrubbing is enabled when seated.

## Verification

- Local desktop assembly and 582 desktop/shared UI tests passed offline, with no skips.
- Native Windows bridge loaded. Live screenshots confirmed forward transfer,
  tape disengagement, incoming mounting and rethreading, reverse downward ejection,
  empty fixed transport, and incoming mounting from above. Previous restart showed
  gradual rewind of the same reels and the real playhead returned to zero.
- A four-second whole-process playback sample measured 5.29% machine CPU and
  789 MB working set. This is not a sustained FPS measurement.

## Remaining acceptance checks

- Owner visual approval of timing and appearance; the written brief was available,
  but no video attachment was received.
- Extended rapid-skip, auto-advance, repeat-one, reduced-motion, angular drag,
  minimum-size and high-DPI checks; live JAM and WASAPI Exclusive regression checks.
- No commits, pushes, releases or version changes before owner approval.
