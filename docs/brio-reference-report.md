# BRIO Reference: what was built, checked and left open

22 December 2026. Branch `brio-refined`, after `f5561e4e`. Backed up to the fork. Not merged, tagged, versioned or released.
The audit and the plan are in `brio-reference-plan.md`. "Precision in every signal."

Everything new is off, or set to what Brio did before, until someone changes it.

| | |
|---|---|
| ![](screenshots/reference/pipeline.jpg) | ![](screenshots/reference/parametric.jpg) |
| ![](screenshots/reference/device.jpg) | ![](screenshots/reference/analysis.jpg) |

## What is new

| Feature | Where to find it | State |
|---|---|---|
| **Output choices**: buffer length, settings remembered per device, the reason when Exclusive is refused | Settings > Audio > Audio output, Advanced audio settings | Implemented and verified on this PC's Realtek output |
| **Device information** (DAC Inspector) | Settings > Audio > Device information, or from the audio pipeline | Implemented and verified on Realtek. A USB DAC has not been tried |
| **Pure Mode**: Exclusive, the file's own rate, every effect left out; your settings return afterwards | Settings > Audio > Pure Mode | Implemented and verified |
| **A question before the sound gets louder** | Appears by itself for Pure Mode, Exclusive, a device or a profile | Implemented and verified for Pure Mode; the other three use the same question and were not each seen on screen |
| **Audio pipeline**: six steps side by side on one line, and a Fidelity score with the reason for every point. 100 only when it is proven | The quality badge in the full player, or Audio output > Fidelity & audio pipeline | Implemented and verified |
| **Parametric equalizer**: 20 filters, a graph to drag, import and export, saved tunings | Equalizer > Parametric | Curve and sound verified by tests, page on screen. The file windows were not clicked through |
| **Crossfeed and impulse response** | Settings > Audio > Equalizer and DSP | Verified by tests; not judged by ear |
| **ReplayGain**: preamp, and a choice for songs without gain tags | Settings > Audio > ReplayGain and loudness | Implemented and verified |
| **Measure my music**: loudness of every local file, in the background | Same place | Implemented and verified (120 short files) |
| **Audio analysis**: live spectrum, peaks and loudness; waveform to click, spectrogram and figures of the song | Settings > Audio > Audio analysis, or from the pipeline | Implemented and verified. Whole-song part is for files on this PC, not streams |
| **Listening profiles**, with five examples | Settings > Audio > Listening profiles | Implemented and verified; tying one to a device that is then unplugged is not tried |
| **Cue sheets** as separate songs; DSD named DSD64, DSD128 and so on; lengths for WAV and AIFF | Local Music | Verified by tests with generated files |
| **Gapless playback** of local music, sample for sample | Automatic | Verified by tests; not judged by ear |

## Faults found and fixed on the way

- **Automix measured songs at the wrong rate.** The analyser asks for 11,025 samples a second and was given the file's own 44,100
  or 48,000, so its beat and mix points were wrong. It now gets what it asks for. Automix may choose different mix points than before.
- **Up to 20 ms of silence after an AAC (M4A) song**, which left a small gap on continuous albums.
- **WAV files showed "PCM_S16LE"** with the lossy symbol. They now show Lossless; Monkey's Audio and WavPack too.
- The pipeline page could show the previous output for a while. It is now read twice a second while it is open.

## Audio compatibility

| | |
|---|---|
| FLAC, ALAC, WAV, WavPack, MP3, AAC, DSF | Decoded in tests with generated files |
| AIFF, AIFC | Length and quality are read in tests; playing one was not checked |
| Monkey's Audio, DFF | The decoder is present; no file was available to try |
| DSD (DSF, DFF) | Converted to PCM unless DoP is turned on, and says so. Never called native |
| DoP | Built later, off by default, not verified with a DAC: `docs/brio-dsd-report.md` |
| Native DSD | Not built: `docs/brio-asio-report.md` |
| SACD ISO | **Unsupported.** FFmpeg has no reader |
| WASAPI Shared, WASAPI Exclusive | Working. Realtek here reports 16 and 24-bit from 44.1 to 192 kHz |
| ASIO | **Deferred.** Needs Steinberg's SDK and its licence, and a real driver to test with |

## Checks

- Full test suites: desktop 644, shared interface 150, shared code 246, no failures. The desktop suite was run again on the finished code
- Loudness against FFmpeg's own meter on one file: both say -17.2 LUFS, 7.3 LU range, -3.4 dBFS sample peak, -3.1 dBTP true peak.
  The EBU's standard test signals also come out within their tolerance.
- Heaviest sound processing (3 second response and 20 filters at 192 kHz): about 34 % of one processor core.
- On screen, in a separate copy at volume 0 or with silent files: Pure Mode on Realtek reads "Unmodified within BRIO's verified path"; two halves
  of one recording followed each other gaplessly; the new pages in Refined, and the main ones in Original and Porcelain. The other four looks were not opened.

## Network audio

| | Finding |
|---|---|
| **SMB (network shares, NAS)** | **Works already.** Windows opens shares like folders: choose `\\server\music` in Local Music > Add folder. Listing and playing were checked over a share of this PC to itself; a real NAS and a dropped connection were not |
| **WebDAV** | Works only through a drive letter or folder mapped in Windows, which was not tried. Brio's own client exists for Android and could be moved over: medium work, no new dependency |
| **UPnP / DLNA** (playing on another device) | Brio would have to serve the music itself and control the other device. That is a new part of the app, and it bypasses the whole sound path described above. Recommendation: leave it out unless you own such a device |

## Needs you or other hardware

1. Listen: crossfeed, parametric equalizer, a continuous album, Pure Mode on and off.
2. A USB DAC: exclusive formats, unplugging while playing, a profile tied to it.
3. Your decision on ASIO, and on DoP. Both are pause points in the spec.

## Known limits

- The live meters run a buffer's length ahead of what is heard.
- A song without tags uses its measured level from the next play, never halfway through.
- Exclusive stays stereo; anything with more channels goes through Windows.
- The review tool named in the project rules is not installed on this PC, so the changes were checked by the author only.
- The new wording is in English only.

## Important files

All in `desktopApp/src/main/kotlin/com/music/bitchord/desktop/`: `DesktopSoundShaper`, `DesktopParametricEq(Ui)`, `DesktopCrossfeed`,
`DesktopConvolver`, `DesktopPureMode`, `DesktopLouderGate`, `DesktopLoudness`, `DesktopSoundReport`, `DesktopAnalysisUi`,
`DesktopListeningProfiles`, `DesktopDeviceInfoUi`, `DesktopAudioSettingsUi`, `DesktopOutputSettings`, `DesktopCueSheet`, `DesktopDsd`.
Changed: `DesktopAudioEngine`, `DesktopAudioDecoder`, `DesktopAudioPipeline(Ui)`, `DesktopVolumeLeveling`, `DesktopApp`, and the Windows
bridge in `desktopApp/native/window`. Credits are in `NOTICE`.

## Proposed changelog

- **Pure Mode** plays your music untouched, straight to your device. *Settings > Audio > Pure Mode*
- **See exactly what happens to your sound**, step by step, with a Fidelity score that explains itself. *Audio output > Fidelity & audio pipeline*
- **Parametric equalizer** with a graph you can drag, and AutoEq import. *Equalizer > Parametric*
- **Crossfeed** for headphones, and impulse responses. *Settings > Audio > Equalizer and DSP*
- **Audio analysis**: live spectrum, waveform, spectrogram and loudness. *Settings > Audio > Audio analysis*
- **Listening profiles** switch all your sound settings at once. *Settings > Audio > Listening profiles*
- **Know your device**: formats, driver and what is in use now. *Settings > Audio > Device information*
- **ReplayGain** has a preamp and can measure songs without tags. *Settings > Audio > ReplayGain and loudness*
- **Continuous albums** play without a gap, and cue sheets show as separate songs. *Local Music*
- Automix measures songs correctly.
