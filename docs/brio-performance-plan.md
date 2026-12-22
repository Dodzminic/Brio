# BRIO Performance: plan and findings

Branch `brio-refined`, on top of `52fa74e2`. Local commits only: no push, tag, version bump or release.
Spec: the owner's "BRIO Performance" message, 2026-12-22. Measuring kit: `tools/perf` (see `session.sh`).

## Baseline (unchanged build, isolated profile, silent files, Ryzen 5 7640HS, 165 Hz, 125 %)

CPU is percent of one core. Private is Windows' private bytes.

| Session step | CPU | GPU | Private MB | Window fps |
|---|---|---|---|---|
| 1 Home, signed out, nothing playing | 40.5 | 49 | 673 | 87 |
| 2 After ten pages, idle | 2.2 | 0 | 866 | 0 |
| 3 Playing, Library | 39.3 | 28.3 | 910 | 67 |
| 4 Playing, minimized | 29.1 | 7.8 | 972 | 9 main + 85 mini player |
| 6 Full player, Reel-to-Reel | 109.1 | 35.7 | 1067 | 76 |
| 7 After 20 skips, full player | 48.9 | 26.2 | 1316 | 74 |
| 8 Paused, settled | 2.3 | 0 | 1259 | 0 |

## Causes, with evidence

1. **Quality icon wave runs at the screen's full rate.** With it off: 67 → 12 fps on Library, 85 → 4 in the mini player.
2. **Signed-out Home banner** redraws a blurred mesh for ever: 87 fps with nothing playing.
3. **The root screen reads the playhead**, so everything recomposes about 4 times a second, also minimized.
4. **Covers are decoded at full size**, for thumbnails too, and local covers have no size to ask for. After 20 skips
   our cache holds 83 MB and Coil a second 76 MB; the Windows heap goes 249 → 445 MB.
5. **Analog looks draw at the screen's rate**, and a 60 Hz movement looks the same.
6. **Listening statistics are encoded and written to the registry on the UI thread** every 5 s while playing (7-13 ms each).
7. **Java keeps memory it no longer needs**: about 55 MB live, 180-360 MB reserved.

No leak is confirmed: steps 7-8 stay flat at the caches' limits. Phase 7 checks this over 100 skips.

## Phases

- **2 Lifecycle.** `DesktopApp.kt` root collects `DesktopPlaybackState.withoutPlayhead()`; bar, top bar and effects read the
  playhead where they need it (`playerPosition`, `engine.state.value`). The playhead shown is not published while the window
  is away, and is refreshed on return. Mini player: progress read in its own scope; nothing collected while not shown.
  Statistics recorded on `Dispatchers.IO`, in order.
- **3 Artwork and animation.** `DesktopArtworkCache.load(url, px)`: decode, shrink to a size step, close the full picture, one
  cache entry per step; small covers of local files saved on disk. Coil gets its own limit. Colours read from a 120 px copy and
  remembered. Shared `LocalMotionPace` (sharedUi; default is today's behaviour, so the phone is unchanged): decoration ~30-40 fps,
  mechanical movement ~60 fps.
- **4 Library, search, network.** Check scan, search debounce/cancel, page jobs, network use; fix only what measuring shows.
- **5 Audio and streaming.** Read and measure only, unless something is shown to be held needlessly. No buffer, output or decoder change.
- **6 Performance Mode 2.0.** `DesktopPerformanceProfile` EFFICIENCY / BALANCED / MAXIMUM, key `performance_profile`; without it,
  `performance_mode` on → Efficiency, off → Balanced. The old key is kept in step so an older Brio still reads it. Efficiency = today's
  Performance mode plus smaller caches and slower pace. Maximum = finer covers and full-rate movement. Settings row with the text
  "Performance profiles affect visual effects and resource usage, not audio quality."
- **7 Java options, startup, long sessions.** Options chosen by `session.sh` comparison; 100 skips; one hour of playback.
- **8** All tests, a fresh reviewer, the before/after report in `docs/brio-performance-report.md`, launch for the owner.

Adaptive quality: only what is certain (window hidden, minimized, covered). Frame-time guessing is rejected: it would change
the look by itself. Everything reusable for BRIO Studio: the profile, the pace, sized covers and their budgets.

Gap Audit: passed (5/5 checks): callers of the root playback state, local/online covers, caches cleared by "Clear image cache",
settings backup carries the new key, English strings go through `DesktopStrings` with a fallback.
