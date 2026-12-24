# BRIO Reference: DSD playback and DoP

24 Dec 2026, on `brio-refined` after 1.22.13. Not released. ASIO and native DSD: `docs/brio-asio-report.md`.

## Bugs fixed

- **DSD128, DSD256 and DSD512 did not play** at the old default setting. They became PCM at 705.6 kHz or more, Windows
  refused that, and the Java fallback claimed to take it and then failed. Public version 1.22.10 has this bug.
- **Exclusive did not step down.** A DSD rate the device lacks now becomes the next one it takes, and stays in Exclusive.
- **Java Sound is no longer given rates above 192 kHz.** Any song that high now steps down by halves instead of failing.
- **DST-compressed DFF was shown as lossy.** It is lossless and now says so.
- **DSD's hover and Discord name** was FFmpeg's (`DSD_LSBF_PLANAR`); it is now DSD64, DSD128 and so on.
- **Settings said Windows would convert a rate that is too high.** It does not; the wording is corrected.

## What is new

- **DSD to PCM rate** (Settings, Audio, Advanced audio settings): Automatic, Full rate, 176.4 kHz, 88.2 kHz. The page says
  what the chosen device will get, and why, when that is not what was asked for.
  - Automatic in Exclusive: the highest rate of the file's own family that the device takes, up to 176.4 kHz (192 kHz for the 48 kHz family).
  - Automatic in Shared: no more than Windows' own mixing rate needs, and at least 88.2 kHz.
- **The rate follows the device.** Changing device or mode in the middle of a DSD song opens it again at the right rate, from the same place.
- **Audio Pipeline** shows source, conversion, output, transport and "Bit-perfect" apart. The quality badge still names the source;
  pointing at it says what comes out, such as "Playing as PCM · 24-bit · 176.4 kHz · WASAPI Exclusive".
- **DSD output: DoP**, off by default, kept for each device. Not verified with a real DAC, and the app says so.

## How DoP is kept safe

- Only for a device chosen by name, after a question the owner has to confirm. Never for "System default".
- Only in WASAPI Exclusive, stereo, up to the DSD rate confirmed, when the driver takes 24-bit at the rate DoP needs.
- Brio's volume must be at 100% and the speed normal. Moving either goes back to PCM at the same place. Back at 100%, DoP returns with the next song.
- No equalizer, leveling, effects, crossfade or resampling. The level meters rest, as DSD has no levels to read.
- The native code checks every frame. Anything that is not DoP, and everything while the volume is not 100%, becomes DSD silence.
- It is never sent to Windows' mixer or to another device. If the device refuses or disappears, the song goes on as PCM and says why.
- 200 ms of DSD silence comes before the music, so a DAC can switch over.

There are two choices, "DSD to PCM" and "DoP up to…", not three: an "Automatic" that picked DoP by itself would be a guess, and one that never did would be the same as PCM.

## Test results

Full suites: desktop 720, shared interface 150, shared code 246, no failures. The audio speed test that failed on battery on 24 Dec passes on mains power.

Checked by software:

- Rate choice for devices up to 96, 192 and 768 kHz, 48 kHz-only devices, silent drivers, and shared mixers at 48 and 192 kHz.
- DSD64, 128, 256 and 512 as DSF and uncompressed DFF, at all four settings, with generated files.
- DoP frames compared byte for byte with the file (DSD64, 128 and 256; DSF and DFF; from the start and after a seek).
- The native DoP check: all 65,536 values in each of the three formats a DAC may ask for.
- The real engine on a stand-in output: every effect on, volume moved, refused DoP, DAC pulled out, device changed, seek, pause, DSD to FLAC.
- The existing tests for gapless play, crossfade, FLAC, Opus, Hi-Res and Seamless Quality Upgrade.

Checked on this PC's Realtek output, silently:

- Shared: 705.6 kHz and 2.8 MHz now open at 352.8 kHz. Exclusive: 44.1 and 176.4 kHz open as asked.
- A DoP stream opens at 176.4 kHz and ran for one second with DSD silence only. DSD128's 352.8 kHz is refused, and so is a missing device.
- The files inside the 1.22.14 installer play DSD128 on default settings. In a separate copy of the app at volume 0: DSD128 and DSD64 play on default settings; Shared to Exclusive in mid-song went from
  88.2 to 176.4 kHz at the same place; settings, question, pipeline and badge.

## Remaining limits

- **DoP is unproven until a real DAC shows "DSD".** No sound was judged by ear either.
- DST-compressed DFF: the decoder is present, but no real file was available to try. DST never goes out as DoP.
- DoP covers DSD64 to DSD256. Mono and multichannel DSD play as PCM.
- A rate change in "DSD to PCM rate" starts with the next song.
- A real cable was not pulled; the loss of a device was simulated.
- No ASIO, no native DSD.

## Needs a real DAC

Start with the amplifier or headphones turned down.

1. Choose the DAC by name, turn on WASAPI Exclusive, set Brio's volume to 100%, then DSD output to the DAC's limit from its manual.
2. Play DSD64, then DSD128 (and DSD256). The DAC's display or light must show DSD, at that rate.
3. Listen for clicks or hiss at start, pause, resume, seek, skip, and between a DSD song and a FLAC one.
4. Move Brio's volume in mid-song: the music goes on, and the DAC shows PCM.
5. Pull the cable in mid-song, then plug it back in.
6. Check whether Windows' volume changes the DAC's level. If the DAC's driver scales the samples, DoP turns to hiss.

## Release readiness

The DSD fixes and the new readouts are ready to release once the owner has looked at them. DoP can ship with them, off and marked unverified, or wait for a DAC test:
the owner decides. Nothing was published.
