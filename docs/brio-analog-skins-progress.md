# Analog player skins progress

Six skins over the existing Cassette and Reel-to-Reel mechanics. Transparent and Clear stay the
defaults and are unchanged. The owner approved the look on 2026-12-20.

## What was built

- **Choice and saving:** `DesktopAnalogSkins.kt` (`cassette_skin`, `reel_skin`; unknown values fall back
  to the default). Player Style shows a Skin row for Cassette and Reel-to-Reel; the preview uses the
  pending choice and Apply saves it. Changing skin only redraws; playback is untouched.
- **Cassette Studio / Classic:** `DesktopCassetteSkins.kt`, opaque shells drawn in the same layers and
  coordinates as the clear cassette, reusing its mechanism, tape and seek track. Studio writes the
  title and artist on its label; Classic prints the cover with burgundy stripes.
- **Cassette Deck:** `DesktopCassetteDeck.kt` wraps the unchanged clear cassette and receiver in a fixed
  graphite deck. The exchange is clipped to the well, so only the cassette moves.
- **Reel Reference / Heritage / Master Deck:** `DesktopMetalReelMaterials.kt` (spun metal, three
  windows over the same tape pack), all with the cover at the centre. `DesktopReelMasterDeck.kt`
  wraps the unchanged transport in a fixed machine with the meter panel; the bay clips the exchange.
- **VU meters:** `DesktopVuMeter.kt` reads left/right RMS and peaks from the blocks the engine already
  writes, beside `DesktopSpectrum.feed` (`DesktopAudioEngine.kt`). Read-only, and idle unless a meter
  is on screen. 0 VU = −18 dBFS RMS on a voltage-linear scale; the needle is a damped spring
  (≈300 ms, ≈1.5% overshoot) with end pins; the peak lamp lights within 1 dB of full scale.
  `DesktopVuMeterDial.kt` draws the face.
- **Performance Mode:** brushing, grain, glass and needle shadow off; meters update at 20 Hz. All frame
  loops stop when hidden or at rest.

## Verification

- 463 desktop tests passed (5 new in `DesktopAnalogSkinsTest`); compile has no warnings.
- On screen: Studio checked by Claude; the owner viewed the skins, the reel covers and the upgraded
  meters in the dev copy and approved them.

## Known limits

- Levels are measured as blocks are written, about one buffer (~100 ms) ahead of the speakers.
- Not checked: minimum window size and high DPI for Deck and Master Deck, the exchange animation
  inside both frames frame by frame, meters under WASAPI Exclusive, and long-run frame pacing.
