# Brio hotfix milestone — progress report

Started 2026-12-20 while the owner was away (authorised: work, build, test on this PC; no push,
no release). Nothing here is committed or pushed; every change is in the working tree for review.

## Status

| Priority | Issue | Status |
|---|---|---|
| P0 | Pops, scratching and skipping on Opus → Lossless / Hi-Res upgrades | Fixed in code, unit-tested; needs the reporter's machine to confirm |
| P1 | Display sleep, background playback, sleep and wake | Fixed in code; powercfg check pending |
| P1 | Local playback and rendering performance | Not started |
| P1 | Recents and History not updating live | Fixed in code; on-screen check pending |
| P1 | Downloads from Queue and Autoplay | Fixed in code; on-screen check pending |

## P0 — Audio pops on quality upgrades

### Root cause (found by reading the code; not reproduced, this PC does not show it)

1. **The output was run dry while still playing.** When a better copy needs a different sample
   rate (the reporter's case: 48 kHz Opus → 44.1 kHz FLAC), Brio "drained" the old output by
   waiting until Windows' buffer was empty (`nativeDrain` polls `GetCurrentPadding() == 0`), then
   closed it. A WASAPI stream that empties while started:
   - in **Exclusive** mode replays its last buffer: the scratched-CD / skipping sound (the code
     already notes this loop in another place), and
   - in **shared** mode, steps from the last sample to zero: a click or pop.
   The same drain runs on pause with Exclusive output and at the end of a queue, so they could
   pop for the same reason.
2. **The new copy started mid-waveform.** On the same rate, the new copy's samples were queued
   straight after the old copy's. Two different encodings (Opus vs FLAC, different masters or
   encoder delay) never line up to the sample, so the waveform jumps at the join: a click whose
   size depends on the music at that instant (hence "sometimes loud"). After a rate change the
   new copy started from silence with a step to its first sample.
3. **Why it does not happen here:** on many PCs Windows' shared mixer resamples, so the device
   never changes rate and short steps are masked. On a DAC used in Exclusive mode, or a device
   whose shared format follows the stream, the run-dry replay and the rate change reach the
   speakers. This is an inference from the code, not a measurement on the reporter's hardware.

### Fix

- `DesktopAudioSink.drain()` now writes, before waiting, a 6 ms fall from the last sample to zero
  and then silence the length of the device buffer (40–120 ms). Whatever a device replays or
  steps to is now silence. The tail comes after the music and changes none of its samples, so it
  is safe on Exclusive output too.
- A better copy joining on the same output starts with a 6 ms raised-cosine offset that carries
  it on from the old waveform (`DesktopDeclick.join`); after a reopen or a seek it carries on
  from silence. Shared mixer only: Exclusive output is never altered.
- With WASAPI Exclusive, a song never changes copy mid-song: the better copy waits for the next
  song (prepared ahead on the best copy, as before). Exclusive playback stays bit-exact.
- New setting, Settings → Audio quality → **Quality upgrades**:
  Automatic (Safe, default) · Next song only · Wait for best quality (up to 8 s) · Standard
  streaming. The chosen audio quality is unchanged by any of them.
- Diagnostics: every switch logs the formats, rates, output path, and how the copies were joined.
  **Export playback diagnostics** (same place) saves the recent log to Downloads with web
  addresses and anything shaped like a key, token, signature or cookie replaced.

### Files

- `DesktopDeclick.kt` (new), `DesktopQualityUpgrade.kt` (new), `DesktopAudioSink.kt`,
  `DesktopAudioEngine.kt`, `DesktopTrackLog.kt`, `DesktopApp.kt` (one call in Audio quality),
  `DesktopDeclickTest.kt` (new).

### Tests

- Automated: see the test section below.
- Synthetic PCM: a quarter-cycle misaligned join of a 1 kHz tone (a step of ~1.1 full scale) is
  reduced below 2.5× the tone's own largest step; past 6 ms the samples are untouched; the stop
  tail ends exactly at zero with no step above 0.01.

### Still needs external verification

- The reporter's PC: please test with the build, both shared and Exclusive output.
- No USB DAC was available here; no claim is made for one.

## P1 — Display sleep and background playback

**Root cause:** Brio never asked Windows to stay awake (no `SetThreadExecutionState` or power
request anywhere). With the screen off, Windows' idle timer put the laptop to sleep and the
music stopped with it. Brio itself never pauses on minimise, focus loss or screen off.

**Fix:** `DesktopPower.kt` (new) asks Windows, through the documented
`SetThreadExecutionState` call, to keep the system awake while music plays, and the screen on
too while the player is full screen. The request is dropped the moment playback pauses or
stops, the setting is turned off, or Brio exits. No simulated input, registry or power-plan
change. Settings → Desktop playback:
- **Keep screen awake in full screen** (on)
- **Keep playing when the screen turns off** (on): stops Windows sleeping by itself while
  music plays.

The prompt's third toggle ("Continue playback when display turns off") is the same request as
the second, so they are one setting. A sleep the user asks for, a closed lid or a battery-saver
policy still wins, by design.

## P1 — Recents and History not updating live

**Root cause:** Home's Recents row is the account's history, fetched once when Home loads, and
the History page only refetched on opening. Starting a song updated only the local list, which
the screens do not show while signed in. So Recents stayed as Home first loaded it until a
restart.

**Fix:** one `notePlayed(song)` in `DesktopApp.kt`, used by both places a song starts (a
pick and a crossfade into the next song), moves it to the front of the local history, of the
account history already on screen, and of Home's Recents row, removing the earlier entry
(the same de-duplication as before). No polling or extra requests.

**Limit:** as before, a song is recorded when it starts, so one that fails to load is still
listed. The server copy replaces the local edit on the next refresh.

## P1 — Downloads from Queue and Autoplay

**Root cause:** the shared player's queue list raises a song menu through `onQueueSongMenu`,
which the desktop app never supplied. Right-click or hold on a Queue or Autoplay row did
nothing, so there was no Download to pick. The download log shows no failed attempts, which
matches: those downloads never started.

**Fix:** the desktop passes its ordinary song menu (`openMenu`), so Queue and Autoplay rows get
the same Download, cancel, saved-copy and delete actions, with the same duplicate checks, as
every other screen.

## Build and tests (2026-12-20)

- `:desktopApp:test`: **480 tests, 0 failures** (5 new in `DesktopDeclickTest`). The first run
  had one failure, a too-strict check (−0.0 vs 0.0, both silence); the test was corrected, not
  the code.
- Dev copy started for on-screen checks. Baseline idle CPU, Home visible, nothing playing:
  **2.3 % of one core, 693 MB**.
- On-screen checks were paused: the PC reported keyboard input in use, so background clicks
  were refused. Brio's dev copy is left running for inspection.

## Not done yet / needs you

- Performance work (step 5): only the idle baseline was measured. No change made.
- On-screen checks: Recents updating after a song starts; right-click a Queue/Autoplay row →
  Download; the two new toggles in Settings → Desktop playback; the Quality upgrades chips and
  Export playback diagnostics in Settings → Audio quality.
- `powercfg /requests` (needs an administrator terminal): while music plays it should list
  Brio's java process under SYSTEM (and DISPLAY in full screen); nothing after pausing.
- The pop fix needs the reporter's machine (shared and Exclusive output) to confirm.
- Nothing committed or pushed.
