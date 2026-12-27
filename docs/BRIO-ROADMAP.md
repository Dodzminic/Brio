# Brio roadmap

26 Dec 2026. The Signature Console was the last planned big desktop feature. Public version: **1.22.24**, released on 26 Dec 2026 after the owner's own test. What was checked and what was not: [brio-release-readiness-report.md](brio-release-readiness-report.md).

**Roadmap A (the desktop app): development is finished.** What is left is the owner's final test, the installer and the release.

## Built up to 1.22.17 (never published)

| Item | Status |
|---|---|
| Refined look | Completed and tested |
| Local Music, continuous albums, cue sheets | Completed and tested; continuous albums not judged by ear |
| Performance and stability | Completed and tested |
| Installer and uninstaller | Completed and tested |
| Repeated cover saving, saved sources protection | Completed and tested (automated tests) |
| Large Spotify playlist deletion, click-through on the floating player bar | Fixed, confirmed by the owner; a list of 3,000 songs deleted smoothly in the final check |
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

## Built after that

| Item | Status |
|---|---|
| Smart downloads: folders for playlists and albums, using files already here, three storage modes, playlist files, moving from ReChord | Completed and tested on temporary files (`brio-downloads-report.md`); not on a USB stick, a network folder or a pulled drive |
| Brio Signature: cassette, reels and record, with a photorealistic deck, Reel-to-Reel, Turntable and Boombox | Built, tested and measured 2026-12-25; cassette approved, the rest waits for the owner's look (`brio-signature-report.md`) |
| Player style: each player keeps its own machine, skin and finish; Pulse is now an edge of Poster | Completed and tested |
| Brio Reference: ten-band graphic equalizer, Analog face and Signature Console | Built, tested and measured 2026-12-26; approved by the owner, not judged by ear (`brio-console-report.md`) |
| Equalizer presets and profiles: 15 factory presets, My Presets, six profile templates, deleting in the menus and on the Sound page | Completed and tested 2026-12-26; not judged by ear (`brio-console-report.md`) |
| Fader Motion on Analog and the Signature Console: Authentic (default), Reactive, Wave, Pulse; the picture only | Completed and tested 2026-12-26; waits for the owner's look (`brio-console-report.md`) |
| Equalizer polish: a MOTION key on both machines, one animated menu for all three faces, menus that fit the window, filter types in a menu | Completed and tested 2026-12-26; waits for the owner's look (`brio-console-report.md`) |
| Brio Connect: sources, quality, data use and connection states on one Settings page; optional Navidrome server; code from module servers is never run | Built 2026-12-26 and tested with mock servers (`brio-connect-report.md`); no real Navidrome server or add-on upgrade; waits for the owner's look |
| Performance and UI consistency: calmer console and Audio Pipeline, one set of window buttons, Settings details | Completed, tested and measured 2026-12-26 (`brio-performance-ui-report.md`); not judged by ear, no other PC |
| Jamendo | Experimental, off and hidden; waits for Jamendo's answer on donations and a credit beside the player |
| Hide volume bar: now works in every full player | Completed and tested |
| Quality upgrades: a refusing add-on is reported and rested | Completed; a real upgrade could not be tested, as all three add-ons refuse (`brio-quality-upgrades-report.md`) |

The owner uses the private installer 1.22.23, which has all of these. The fixes of the final check (26 Dec 2026) came after it, among them one crash: they are in the private installer 1.22.24.

## Before release (all done 26 Dec 2026)

1. Build the installer 1.22.24, on the owner's word. **Done 26 Dec 2026.**
2. The owner goes through the checklist in the readiness report and approves.
3. Merge into `main`, tag `v1.22.24`, GitHub checks. Each needs the owner's yes.
4. The owner publishes the release with `docs/releases/brio-v1.22.24.md`.

## 1.23.0 (in work, not released)

| Item | Status |
|---|---|
| Community fixes: music folders on several drives, Space with lyrics | Completed and tested; not on real cloud, network or USB folders |
| Listen Together: says why its server does not answer | Completed; parties cannot be tested while the server is suspended |
| Brio Studio Atmosphere: lights, middle, camera, window, full screen, presets | Built, tested and measured 27 Dec 2026 (`brio-atmosphere-report.md`); waits for the owner's look |
| Lyrical 2.0: eight presentations, 21 effects, fonts, eight more presets | Built, tested and measured 27 Dec 2026 (`brio-lyrical-2-report.md`); waits for the owner's look |
| Party server for Listen Together | Test copy online, tested with the published phone client (`brio-party-server-online.md`); Brio does not use it by default; waits for the owner's Android test |
| Private release candidate 1.23.1 | Installer built and checked 27 Dec 2026, with Lyrical 2.0 (`brio-1.23.1-checklist.md`); waits for the owner's test |

After it: Brio Android, then iOS and iPadOS.

## Deferred to later versions

- Audio fingerprints (Chromaprint and AcoustID): need a new library and a free key registered by the owner
- More RAM work: most of what is left is outside Java (`brio-performance-ui-report.md`)
- ASIO and native DSD (`brio-asio-report.md`)
- Virtual DAC (`brio-virtual-dac-plan.md`)
- Brio Analog and Brio Sync: not started, on the owner's word
- A page to browse the library of a Navidrome server
- Rust migration: not started
- Lyrics in the mini-player: a new layout, suggested, not started
- The website update: a separate phase

## Known limits

- Brio is not signed, so Windows shows an unknown publisher.
- If an update fails halfway, Brio must be installed again. Settings are kept.
- The owner's three lossless add-ons refused Brio when last checked (17 Dec).
- Some new wording is in English only.
