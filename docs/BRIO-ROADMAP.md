# Brio roadmap

25 Dec 2026. Public version: 1.22.10. Next: **1.22.17**, prepared on `brio-refined` for the owner's final test. Not merged, not published.

## In 1.22.17

| Item | Status |
|---|---|
| Refined look | Completed and tested |
| Local Music, continuous albums, cue sheets | Completed and tested; continuous albums not judged by ear |
| Performance and stability | Completed and tested |
| Installer and uninstaller | Completed and tested |
| Repeated cover saving, saved sources protection | Completed and tested (automated tests) |
| Large Spotify playlist deletion, click-through on the floating player bar | Fixed, confirmed by the owner |
| Brio Studio looks | Implemented but not fully tested: other screens and scaling |
| Animated workspace switcher, Manage Workspaces, Brio Reference workspace | Completed and tested on screen |
| Brio Resolve: find a copy | Implemented but not fully tested: Spotify and Apple links in the app, a real download |
| Brio Resolve: Identify Music | Completed and tested; two songs looked up for real, the rest with recorded answers |
| Brio Metadata: health, editor, duplicates, organizing, undo | Completed and tested on temporary files; not on the car unit, a real USB stick or a network folder |
| Brio Reference (Pure Mode, equalizer, DSP, analysis, profiles) | Implemented but not fully tested: listening, a USB DAC |
| DSD as PCM | Implemented but not fully tested: listening, a USB DAC |
| DoP | Implemented but not fully tested. **Off by default, marked unverified** until a real DAC confirms it |
| WASAPI with Equalizer APO and Peace | Implemented but not fully tested: explained in the app, never tried with the two programs |
| Audio popping | Implemented but not fully tested: none heard by the owner; the user who reported it has not answered |

## Built after the 1.22.17 installer

| Item | Status |
|---|---|
| Smart downloads: folders for playlists and albums, using files already here, three storage modes, playlist files, moving from ReChord | Completed and tested on temporary files (`brio-downloads-report.md`); not on a USB stick, a network folder or a pulled drive |
| Brio Signature: photorealistic cassette in five finishes, and its hardware deck | Built, tested and measured 2026-12-25; cassette approved, deck and finishes wait for the owner's look (`brio-signature-report.md`) |

The current installer has neither. Whether smart downloads joins 1.22.17 or the next version is the owner's choice.

## Before release

1. The owner tests 1.22.17 and approves it.
2. Merge into `main`, tag `v1.22.17`, GitHub checks. Each needs the owner's yes.
3. The owner publishes the release with `docs/releases/brio-v1.22.17.md`.

## Deferred to later versions

- Audio fingerprints (Chromaprint and AcoustID): need a new library and a free key registered by the owner
- More RAM work
- ASIO and native DSD (`brio-asio-report.md`)
- Virtual DAC (`brio-virtual-dac-plan.md`)
- Brio Analog and Brio Sync: not started, on the owner's word
- Brio Signature: Reel-to-Reel, Turntable and Boombox, only after the owner's approval
- The website update: a separate phase

## Known limits

- Brio is not signed, so Windows shows an unknown publisher.
- If an update fails halfway, Brio must be installed again. Settings are kept.
- The owner's three lossless add-ons refused Brio when last checked (17 Dec).
- Some new wording is in English only.
