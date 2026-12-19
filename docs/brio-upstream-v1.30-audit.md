# Brio ← ReChord v1.30.0: upstream audit (Milestone 0)

Read-only audit, 2026-12-20. Upstream `origin/main` @ `07183d40` (release v1.30.0), 62 commits since
Brio's last sync base `dc53b481` (v1.21.2). Upstream was already fetched locally; no network used.

**License:** both GPL-3.0. Brio already credits ReChord and BitChord (`NOTICE`, installer copyright). Ported code
keeps GPL-3.0; record each port in `docs/UPSTREAM-SYNC-POLICY.md` Sync Log. Commit messages must not name the
upstream's upstream (see AGENTS.md naming rule).

**How upstream code reaches Brio:** Brio shares `:shared` and `:sharedUi` with ReChord; everything under `app/`,
`tv/`, `wearos/` is Android-only and can only be *re-implemented* on desktop, never merged.
`git apply --check` of each upstream commit's shared-module part against `main`:

| Commit | Shared-module change | Applies to Brio? |
|---|---|---|
| `576334fd` | YouTube Music Premium 256–300 kbps Opus (InnerTubeXResolver, Innertube, PoTokenGenerator) | cleanly, not yet in Brio |
| `6c0d7e3d` | Lyrics: strip "v1/v2" voice prefixes, `LyricAlignments` | cleanly |
| `ffbea874` | Direct-file quality badge rules (`Models`, `PlayerControls`) | cleanly |
| `652b215a`, `16caad41` | Online like / playlist coordinators, pending mutations | cleanly (Android-driven; desktop uses its own) |
| `e1037874` | Queue: `QueueTimeline` / `QueueWindow` 4-tier queue | cleanly (Brio's `DesktopQueue` reuses `QueueTimeline`) |
| `6cc5bcc4`, `dfbed347` | `Models` fields for multi-disc / multi-artist / sort tags | cleanly |
| `20947a7a`, `ec81bf66`, `81d54b69` | playlists / Repeat-All jump / NerdStats, LibraryEnums | conflicts: Brio diverged, port by hand |

## Implementation matrix

Status key: **Done** already implemented · **Port** applicable and recommended · **Adapt** needs desktop adaptation ·
**N/A** not applicable · **Later** deferred.

| # | Upstream improvement | Brio today (evidence) | Class | Approach | Risk | Priority |
|---|---|---|---|---|---|---|
| 05 | Failed load must not wipe playlists (`528fe271`) | **At risk.** Playlists live in registry chunks; `DesktopPreferenceChunks.write` overwrites chunk by chunk (not atomic); `playlists()` silently drops undecodable lines (`mapNotNull`), and the next `savePlaylists` (`DesktopApp.kt:1544, 1624`) persists the loss. No backup. | Adapt | Write-then-verify; keep a last-known-good copy; refuse to save a shorter list after a failed/partial load; recovery on startup | Medium (touches all playlist saves) | **P1** |
| 04 | Atomic tag writes (`63a7500a`, `5027ee60`, `b8110ded`) | No tag editor on desktop (FFmpeg read-only, `DesktopLocalTags.kt`) | Later | Nothing to protect yet; becomes a requirement of any future tag editor | — | — |
| 06 | Repeat All no longer clears Autoplay; Repeat-All reorder/jump (`e1037874`, `ec81bf66`) | `DesktopQueue` (desktop-only), reorder math checked correct. Gaps: queue + index saved as two keys; `previous()` skips `afterTransition`; duplicate songs looked up by id; shuffle undo lost on restart | Adapt | Verify Repeat/Autoplay interplay on screen; fix the four gaps in place, no rewrite | Medium (JAM follows the queue) | P2 |
| 18 | ReplayGain fix (`ffbea874`) | **Done** on desktop: `DesktopVolumeLeveling` Track/Album/fallback, peak + clipping guard, shown in Audio Pipeline. Upstream fix was Android's player path | Done | Verify with tagged files only | Low | P2 (check) |
| 07 | AIFF / AIFC / MKA / ALAC Hi-Res detection (`0365739d`, `f19e46d9`) | Library codec label comes from the **extension**: `.m4a` → "AAC" so ALAC is mislabelled; no `.mka`/`.aifc`. Real probe exists only at playback (`DesktopAudioDecoder`) | Adapt | Probe codec / rate / depth / channels with FFmpeg at scan time, cache it with the tags; add `mka`, `aifc` only if FFmpeg decodes them | Low–Medium | P3 |
| 08 | Local files don't show online quality badges / upgrades (`ffbea874`) | Library badge recognises only FLAC/ALAC/WAV; AIFF/APE/WV/DSD get none; no local Hi-Res tier | Port + Adapt | Take the shared badge rules, feed them the probed format; keep source vs output separate (Pipeline already does) | Low | P3 |
| 09 | Library 2.0: caches, sync coordinator, missing files (`ade9b688`, `f415c849`, `c1034153`) | Full tree walk every launch; tag cache by path+size+mtime; song list not persisted; no missing-file/removable-drive handling; tag cache never pruned | Adapt | Persist the library index; mark songs on an unplugged drive "missing" instead of dropping them; prune cache | Medium | P3 |
| 10 | Multi-artist, album artist, sort tags, multi-disc (`dfbed347`, `6cc5bcc4`) | Single artist string; disc folded into track number (`shortcut:` at `DesktopLocalMusic.kt:254`); albums grouped by name only | Adapt | Read album artist / disc / sort / compilation tags via FFmpeg; group albums by album artist + album | Medium | P3 |
| 11 | App-wide artwork flicker fix, unified artwork pipeline (`33bed20a`, `6cc5bcc4`) | Own LRU (`DesktopArtwork`, heap/6, 32–128 MB); no disk cache for remote art; no request de-duplication | Adapt | Add in-flight de-dup + small disk cache; measure before/after | Low–Medium | P4 |
| 12 | Unified sort menus (`0365739d`, `81d54b69`) | Local library: 10 sorts, saved per page. No sort on playlists / albums / artists | Adapt | Reuse `DesktopLibrarySort` menu; playlist sort is a view-only sort, never rewrites saved order | Low | P4 |
| 13 | In-page search (Artist "Show all") | Only Local Music has a search box | Adapt | Reuse that box on playlists, albums, artists, downloads | Low | P4 |
| 14 | Online likes + live playlist sync (`652b215a`, `635c2c87`, `16caad41`) | One shared liked-ids state passed to all views (no restart needed); liked songs stored as ids only | Adapt | Verify each player style updates; keep song details with local likes | Low–Medium | P4 |
| 15 | Auto-translate, Swap translated lyrics (`b329d8ec`) | Translation + romanization exist (`LyricsTranslation`); no "translation on top" option | Adapt | Add a display-order setting; label machine translations as such | Low | P5 |
| 15 | Strip "v1/v2" voice prefixes in lyrics (`6c0d7e3d`) | Not in Brio | Port | Shared code, applies cleanly | Low | P5 |
| 16 | Distinct Rise-and-glow vs Word-lift styles | Brio has Glow, Motion, Wave, Lift, Plain | Adapt | Compare look side by side; only change if two look alike | Low | P5 |
| 17 | Equalizer in Now Playing ⋯ menu, top of Playback settings | EQ **done** (`DesktopEqualizer`), reachable from Settings, output picker, song menu; Pipeline marks it as a bit-perfect blocker. In WASAPI Exclusive it still processes when the user turned it on | Adapt | Add Now Playing ⋯ entry + move to top of Playback settings. EQ never switches itself on | Low | P5 |
| — | YouTube Music Premium 256–300 kbps Opus (`576334fd`) | Not in Brio | Port | Shared, applies cleanly; must re-test streaming + upgrades | Medium (streaming core) | P2 |
| 19 | SMB / WebDAV libraries | None on desktop | Later | Feasibility report only (Windows already mounts SMB shares as drive letters) | — | report |
| — | Tape deck skin (`1331e471`) | Brio has its own Reel-to-Reel and Cassette | N/A | Not ported: Brio keeps its own designs | — | — |
| — | Android TV APK, launcher icons, DAP/portrait layouts, MainActivity/Settings modularisation, SAF/Scoped Storage, Cast/Watch, status bar | Android-only | N/A | — | — | — |
| — | ListenBrainz scrobbling fixes (`276d6acb`) | Not checked on desktop | Later | Check if desktop scrobbles at all | — | — |

## Proposed order

1. **Milestone 1: playlist safety** (P1). Brio has no tag editor, so atomic tag writing waits for one.
2. **Milestone 2: queue gaps + Premium Opus port + ReplayGain check.**
3. **Milestone 3: honest local formats & badges, library index, multi-disc / album artist.**
4. **Milestone 4: sort, in-page search, likes check.** 5. **Milestone 5: lyrics order + v1/v2 prefix, EQ shortcut.**
6. **Milestone 6: regression + performance pass, notes.** SMB/WebDAV: report only.

Each milestone: plan → your OK → build → tests → you try it → commit. Nothing pushed or released without approval.

## Not checked

- No real ALAC / MKA / AIFC / DSD files were tested; format claims above come from code reading.
- Repeat-All vs Autoplay behaviour on desktop was read in code, not tried on screen.
- Upstream Android behaviour was read from commits and notes, not run.

## Status after the second pass (not yet released)

| Item | Result |
| --- | --- |
| Brio exits silently from a folder with non-English letters | **Fixed.** Cause: the Java launcher finds its runtime through ANSI Windows calls, so letters outside the system code page become "?" and it exits with code 2 ("could not find Java SE Runtime Environment"). Fix: the build adds `activeCodePage UTF-8` to `Brio.exe`'s manifest (Windows SDK `mt.exe`) and builds the installers from that patched app image. Checked on a copy in `Брио 音乐\Brio`: exit 2 before, full start after. |
| Song dropped from a playlist when one entry can't be read | **Fixed.** Kept as it was and written back on the next save. |
| Queue and its position saved as two writes | **No change.** The queue is a staged write now, and a stale position is clamped on load, so the worst case is resuming one track off. |
| Multi-disc order | **Already done** (disc × 1000 + track). |
| Two albums of one name (two "Greatest Hits") merged | **Fixed** for files tagged with an album artist; untagged files still group by album name. |
| Library index / removable drives | The tag cache is the index (a rescan opens only new or changed files). Its entries unused for 30 days are pruned, by age so an unplugged drive keeps its tags. Playing a Local Music file that is gone now says so instead of searching online. |
| Artwork cache | Downloaded covers are kept on disk (200 MB cap, oldest dropped first), and one download is shared by every tile showing the same cover. "Clear image cache" clears both. |
| ListenBrainz | **Fixed.** It was sent only when a track played to its very end, stamped with the end time. It now uses the Last.fm timer (half the track or the set minutes), the start time, and counts Repeat One plays. The client name sent is "Brio". |
| Swap translated lyrics on top | **Postponed.** The lyric panels receive originals and translations separately at about eight call sites (several in `NowPlayingScreen.kt`), it needs a new setting, and translated lines have no word timings for the karaoke styles. |
| Rise-and-glow vs Word-lift | **Needs an on-screen look.** Brio's Glow and Lift are different code paths; whether they look too alike is a judgement on screen. |

## SMB / WebDAV feasibility (report only, nothing built)

- **SMB (Windows file shares) works today** with no code: map the share as a drive letter (File Explorer → This PC → Map network drive) or pick its `\\server\share` folder as the Local Music folder. Brio's scan walks it like any folder, and FFmpeg opens files by path.
- Costs to know: the first scan reads every file's header over the network (cached after that); a share that is offline at start shows as missing files, which now says so instead of searching online.
- **WebDAV** has no such path on Windows without the WebClient service (`net use` / Explorer "Add a network location"), which is slow and capped at 50 MB files by default. Native support would need an HTTP client walking `PROPFIND` listings and FFmpeg reading over `http(s)://` with credentials, plus storing the listener's password securely (Windows Credential Manager). Recommendation: document the mapped-drive route for SMB, and leave WebDAV out unless someone asks for it.
