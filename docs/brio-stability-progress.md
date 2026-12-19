# Stability, performance and audio reliability progress

Owner brief: the 23-item stability prompt of 19 Dec 2026 (upgrade artifacts, freezes, buffering,
slow-network notice, Spotify 888/350, Performance Mode, scrollbars, DSD, ASIO). Work happens on
`main`, uncommitted, until the owner approves.

## Done (19 Dec 2026, not committed)

### Quality-upgrade swap (items 01–03)
- Cause, from the log: the swap point was a guess. Cue 2 aimed at "now + the last seek's time",
  and the real seek took 0.3–2.7 s longer or shorter, so audio repeated or skipped. The swap also
  flushed the queued audio (small skip plus click), and a 48 → 44.1 kHz change reopened the
  Exclusive device mid-song.
- Fix (`DesktopAudioEngine`: `replaceCurrent`, `spliceIfDue`, `pendingSwap`): cue 2 aims ahead
  (`CUE_LEAD_MS`). The audio thread plays the old copy up to the exact frame where the new copy
  starts, then hands over without a flush. A late copy drops the difference from its own buffer
  (`DesktopDecodeAhead.skip`), but only once it holds that plus a 2 s cushion. Otherwise the old
  copy plays on. A format change drains first, then reopens. A seek while a swap waits hands the
  seek to the new copy. Log lines: `new copy ready; handing over at`,
  `handed over at … (on the frame | caught up …)`.

### Slow-network stutter and freezes (item 05)
- Cause: when the 8 s decode-ahead ran dry, the audio thread blocked in `readSamples`. The
  Exclusive stream kept running and replayed its last buffer (the "scratched CD" loop), and
  Pause, Skip and Seek could not be handled (up to 15 s seen in the log).
- Fix: `DesktopDecodeAhead.readable()` (a mid-play dry spell refills `REBUFFER_SECONDS` = 2 s;
  a start or seek needs one block). The engine stops the output (`sink.pause`), keeps draining
  commands, and resumes when ready. Log lines: `waiting for audio of …; output stopped`,
  `audio ready after …ms; output started`.

### Spinner and slow-internet card (items 07, 09, part of 10)
- `DesktopPlaybackState.buffering` (after 400 ms) drives the existing Play-button spinner in
  every style. Reels and lyrics hold (`playerPosition.advancing`). The spinner stays clickable.
- `DesktopPlaybackState.streamStruggling` (a lossless stream ran dry mid-song) shows
  `DesktopSlowStreamCard` when Audio quality is Lossless. Switch to Opus sets Audio quality to
  Medium and re-opens through the frame-exact swap. While stalled, the swap takes over at once.
- Owner checked on screen: clean pauses on slow Wi-Fi, the card shown, Switch to Opus landed
  "on the frame".

Tests: all pass (588 before the cushion fix, re-run after it). New: `DesktopUpgradeSpliceTest`,
plus `DesktopDecodeAheadTest` skip and refill cases. The Gemini reviewer (`agy`) is not installed
on this PC, so the workflow's self-audit was done instead.

## Done in round 2 (19 Dec 2026, not committed)

- **Network retries (item 11):** a failed or busy window read is retried 3 times (waits of 0.5, 1 and 2 s) instead of ending the song early. A refusal (4xx except 429) is still final. The per-window timeout is now 45 s, slow enough for Opus on weak Wi-Fi. Test: `a busy server is retried instead of ending the file`.
- **Honest upgrade badge (item 04):** `swapStream` now finishes before the upgrade search returns, so "upgrading" stays on until the better copy is actually handed over or turned down.
- **Scrollbars (item 13):** `BrioScrollbar.kt` draws a slim, draggable bar on Home, Search, Library, Explore, Mixes, the queue, Brio's own pages and every scrolling panel. Only a press on the thumb grabs it. It is off on Android (`LocalScrollbarsEnabled`).
- **Performance mode (item 12):** Settings > Appearance > Performance mode. While it is on, glass, blur, grain, the cover glow, hover growth and animation read as off. The owner's own choices stay saved.
- **DSD (item 18):** `.dsf` and `.dff` are found by the library scan and labelled DSD, and they count as lossless. FFmpeg converts them to PCM (the pipeline panel already says so). The codec parity test proves the decoders are in the build.
- **ASIO (item 19):** report in `docs/brio-asio-report.md`. Not built. The recommendation is to try DoP over WASAPI Exclusive first.
- Spotify 888 vs 350 (items 14 to 17): the owner says it is already fixed, so it was skipped.

## Known limits
- Scrollbar length on lists with rows of different heights is an estimate, so it can shift a little while scrolling.
- Performance mode does not stop the spectrum visualizer. That has its own switch in the player style.
- Items 06, 08 and 10 (named playback states, network diagnosis, Adaptive quality) are not done as separate features. The buffering and slow-network work covers their visible part.
- A network stall during a crossfade or Automix blend can still block on the incoming deck
  (`readIncoming`).
- At playback speeds other than 1×, the splice can be a few ms off (`shortcut:` comment).
- Different recordings (Opus vs FLAC) may sit a few ms apart. Not measured.
- The card text is English in every language, like the other desktop-only strings.
- Not heard yet: a 44.1 kHz upgrade in Shared mode, and a late upgrade after the cushion fix.

## Left from the brief
- Milestone 2: honest upgrade badges (item 04: the "upgrading" badge clears when the search ends,
  before the swap), explicit playback states (06), evidence-based network diagnosis (08), Adaptive
  quality (10), timeouts, retries and backoff (11).
- Milestone 3: Spotify 888 vs 350 and imported-playlist management (14–17).
- Milestone 4: Performance Mode (12). Milestone 5: scrollbars (13).
- Milestone 6: DSD detection (18), ASIO feasibility report (19). Milestone 7: regression pass.
