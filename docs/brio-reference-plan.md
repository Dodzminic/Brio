# BRIO Reference: audit and plan

22 December 2026. Branch `brio-refined`. Recoverable checkpoint: `f5561e4e` (Studio finished), before any Reference code.
Spec philosophy: "Precision in every signal." Engineering before marketing.

## What was found

This PC has two outputs, Realtek speakers and an EPSON projector. **No external DAC and no ASIO driver is installed**, so nothing
that depends on them can be verified here.

| Feature | State | Where |
|---|---|---|
| WASAPI Shared and Exclusive | There, solid: rate matching, 32/24/16-bit negotiation, reroute, recovery, fall back to shared | `desktopApp/native/window/window_jni.cpp`, `exclusive_pcm.h`, `DesktopAudioSink` |
| Why Exclusive was refused | Missing: falls back without a reason | `initialize_exclusive_locked` |
| Buffer alignment retry in Exclusive | Missing: a driver answering "not aligned" is treated as refusing | same |
| Buffer setting | Missing: fixed 100 ms exclusive, 200 ms shared | same |
| Exclusive beyond stereo | Refused, plays shared | same |
| Device capabilities, per-device settings | Missing | |
| ASIO | Missing. Needs Steinberg's SDK (GPL-3.0 option) and a real driver to test | `docs/brio-asio-report.md` |
| FLAC, ALAC, WAV, AIFF/AIFC, APE, WavPack, DSF, DFF | Scanned, tagged and decoded by FFmpeg 7.1.1 | `DesktopLocalMusic`, `DesktopAudioDecoder` |
| DSD | Converted to PCM and labelled so. The rate is shown as 352.8 kHz, not DSD64 | `DesktopAudioDecoder.measure` |
| CUE sheets | Missing | |
| SACD ISO | Not planned: FFmpeg cannot read it and discs are commonly copy-protected | |
| Audio Pipeline | There, with measured formats and honest bit-perfect blockers; has a 0-100 score the spec does not want | `DesktopAudioPipeline(Ui)`, `DesktopAudioFidelity` |
| Equalizer | Tone pad, graphic bands, saved presets, balance, peak limiter | `DesktopEqualizer`, `EqualizerCurve` |
| Parametric EQ, preamp, crossfeed, convolution | Missing ("Spatial audio" is a widener, not crossfeed) | |
| ReplayGain track, album, clipping prevention; stream normalization | There. Preamp and a fallback for untagged files are missing | `DesktopVolumeLeveling` |
| Loudness (LUFS), true peak, dynamics, spectrogram, waveform | Missing | |
| Live spectrum, VU | There, from real samples | `DesktopSpectrum`, `DesktopVuMeter` |
| Gapless, declick, quality upgrade with alignment check | There, tested; only confirmed faults will be touched | `DesktopAudioEngine`, `DesktopUpgradeJoin` |
| Listening profiles, Pure Mode | Missing | |
| WebDAV, SMB, DLNA on desktop | To be inspected in phase 11 | |

## Order of work

1. **Output.** Native: buffer length as a request, alignment retry, a reason code when Exclusive is refused, a capability probe on
   its own client that never touches the playing stream. Kotlin: buffer choice (Automatic = today's values), reason shown.
2. **Formats.** DSD64/128/256 named from the measured rate. CUE sheets as tracks. A generated file of each format decoded in a test.
3. **DAC Inspector and per-device settings.** Driver-reported and proven-by-playback values kept apart. "Unknown" where Windows is silent.
4. **Pure Mode.** An override over the saved settings, never a rewrite of them, so leaving it restores everything. Volume is not raised.
5. **Audio Pipeline 2.0.** Six stages with facts and one of the spec's five states in place of the score.
6. **Parametric EQ, preamp, crossfeed, convolution**, all off by default, each shown in the pipeline. Response graph from the filters' own maths.
7. **Loudness and analysis.** BS.1770 loudness and true peak, waveform, spectrogram; only when asked for, cached.
8. **Playback integrity.** Tests for gapless and rate changes; fixes only for confirmed faults.
9. **Listening profiles.** 10. **Network feasibility.** 11. **Targeted tests, screenshots, report.**

## Held for the owner

- **ASIO**: a third-party SDK under a licence, and no driver here to test with. Not started.
- **DoP and native DSD**: Windows cannot say whether a DAC takes DoP, and one that does not plays loud noise. It must stay off until a
  person has checked it on a real DAC at low volume. Not started; DSD keeps playing as PCM and says so.

## Rules kept

No popups beyond what the spec asks. No sample is altered unless a stage says so. Volume is never raised by a mode, a profile or a device change.
New settings are new keys; nothing saved is migrated or rewritten. Music files are only read.
