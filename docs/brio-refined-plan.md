# BRIO Refined: technical plan

Status: **approved by the owner; being built on `brio-refined`.** Audited at `a772c76d` (v1.22.10).
Paths are under `desktopApp/src/main/kotlin/com/music/bitchord/desktop/` unless stated.

## 1. What the audit found

| Area | Today |
|---|---|
| Shell | `DesktopApp.kt` (9,197 lines). `BitChordDesktopApp()` at :545 holds all app state and passes slots (`topBar`, `sidebar`, `playerBar`, `bottomBar`, `trailing`, `overlay`, `content`) to `DesktopFrame` :5615. Compiled size 25.9 KB of the JVM's 64 KB method limit. |
| Navigation | `DesktopDestination` :513 plus `navHistory` / `DesktopNavEntry` :6100 / `goBack()` :3107. Back only, no forward. |
| Theme | `desktopColorScheme()` :464, `desktopTypography()` :482 (Inter, bundled), loose colours :379-421 and `DesktopSurfaces.kt`. |
| Shared pages | Home, Explore, Radio, Library, Search come from `sharedUi/.../ui/screens/`, which Android also uses. |
| Desktop pages | History :6122, Downloads :6161, Local Music :6182, artist :5856, collection :7721, settings :6543. |
| Motion | `DesktopHover.kt`, `DesktopPopIn.kt`, `DesktopIndication.kt`, `DesktopSidePanel.kt`; durations are scattered constants. |
| Background | `DesktopPageBackdrop` :5777, `DesktopMesh`, `DesktopGrain` :5809; hover art through `LocalCardHoverArt`, release delay 160 ms, no dwell on entry. |
| Lighter mode | `DesktopAppearanceSettings.performanceMode` already turns glass, blur, grain and animation off. |

### Faults confirmed in code

1. **Local Music has no covers for Brio's own downloads.** `DesktopDownloadManager.download` saves audio
   only. `DesktopLocalArtwork.urlFor` looks for an embedded picture or a folder image, finds neither and
   returns null. The cover URL sits unused in the download record (`persistence.downloads()`, same `localPath`).
2. **Only the newest 200 downloads are remembered.** `.take(200)` at `DesktopApp.kt:2774`. Files stay on disk,
   but older ones drop off the Downloads page.
3. **Playlist counts are wrong while loading, and repeated songs vanish.** The header prints `songs.size` of the
   pages loaded so far (:7721 onward); `loadMoreCollectionSongs` drops repeats with `distinctBy(videoId)`, and
   `YtMusicRepository.pageOf` :891 does the same inside a page.
4. **Folder watching is shallower than scanning.** `WATCH_DEPTH = 4` against a scan depth of 32, and the watcher
   knows 7 of the scanner's 17 file types, so some new files wait for a manual rescan.
5. **Only one local folder can be chosen** (`KEY_LOCAL_MUSIC_FOLDER`), and an unplugged drive makes `folder()`
   return null, which silently scans Music and Downloads instead.
6. **History keeps no play times.** `Song` has no timestamp and the saved list holds 50 songs.

Not proven: missing Delete on large imported Spotify playlists. Edit buttons need `owned == true`, and
`InnertubeParser.parsePlaylistOwned` :1646 returns null when YouTube sends no recognised header. Needs a real
affected playlist to confirm before any fix.

## 2. Architecture

- `DesktopLook { ORIGINAL, REFINED }` in `DesktopAppearanceSettings` (`app_look`), switchable live.
- Original keeps its present composables. Refined composables live in new files. Both receive the same state
  and callbacks from `BitChordDesktopApp`; no playback, library or account logic is duplicated.
- Each slot becomes `if (look == REFINED) RefinedX(args) else DesktopX(...)`, with arguments bundled in holder
  classes. Track the size of `BitChordDesktopApp` each phase.
- `sharedUi` screens stay unchanged, so Android and the Original look are unaffected. Refined pages read the same `UiState`.
- New package `desktop/refined/`:
  - `BrioTokens.kt` colours, type, spacing, radii, icon sizes, density, `LocalBrioTokens` (Studio's future entry point)
  - `BrioMotion.kt` the brief's durations and easings; everything snaps under `LocalReduceMotion`
  - `BrioComponents.kt` buttons, tabs, chips, fields, toggles, tooltips, empty / loading / error states
  - `BrioMenu.kt` one menu and dropdown component, used by every list
  - `BrioTrackTable.kt` lazy table with sticky header, columns that hide by width, compact / comfortable rows
  - `RefinedShell.kt`, `RefinedAtmosphere.kt`, and one file per page
- Audio files (`DesktopAudio*`, `DesktopDecode*`, `DesktopUpgrade*`, `DesktopPlayback.kt`) are not touched.

### Tokens

Obsidian `#111419`, Graphite `#1B1E24`, Elevated `#292E35`, Platinum `#E8ECF1`, Satin `#B8BDC5`, Steel `#98A6B8`.
8 dp grid, radii 8-12, gutters 24-32, rows 48 / 56. Inter stays. Platinum and Steel are the accent; no purple.

### Menus and dropdowns

`BrioMenu`: grows from its button's corner (150-200 ms), short item fade, hover highlight that glides between
rows, animated tick, submenus, arrow keys / Enter / Esc / type-to-jump, kept inside the window, scrolls when
long, fades out on close. Replaces the 7 `DropdownMenu` call sites and restyles the 6 `AlertDialog`s in Refined.
Only the menu surface and the hovered row animate, never every row of a long list.

## 3. Phases

**1 Foundation.** Baseline: start time, memory, idle and scrolling CPU, frame times. Tokens, motion, look setting.
Tests: look and tokens persist; motion snaps when reduced.

**2 Shell.** Top bar: back, forward (new `navForward`, cleared on a new visit), search with Ctrl+K beside Ctrl+F,
profile, window buttons outside the drag area. Sidebar: resizable 180-320 dp, icon-only mode, sliding selection,
playlists with New playlist, right-click menus, hide / restore kept; width saved. The separate Search row goes once the top search
opens the same page. Atmosphere: 180-250 ms dwell, 600-900 ms blend, palette cached by URL, last hover wins.

**3 Home, Explore, Radio, Search.** Home keeps every existing section and its order. Explore keeps every category; gradient where no
artwork exists. Radio keeps the real mixes; the old "R" mark on tiles becomes Brio's. Search: top result, tabs,
recent searches, and results tied to the current query.

**4 Library, History, Downloads, Local Music.**
- Library stats from `DesktopListeningStats` only: time this week and change from per-day totals, top song, likes.
- History: `playedAt` in a separate store keyed by play, so old saves still load; 500 plays. Older entries go under
  "Earlier", with no time shown. YouTube's own day groups are used for account history if its response states them.
- Downloads: remove the 200 cap; on Rescan offer to list files found in the download folder that have no record.
  Size and quality read from the file. Pause / resume uses the existing `.part` resume; segmented downloads restart
  instead, and the row says so. Folder can be changed; existing files stay put and keep working. Default stays `Music\ReChord`.
- Show in Folder: select the file, or say it is missing. No fallback folder.
- Local Music: `local_music_folders` list, migrated from the single folder; native Windows picker; Manage Folders;
  drive offline shown as "Unavailable", its songs kept. Drop on the Local Music page adds; drop elsewhere still plays.
  Watcher shares the scanner's depth and types.
- Covers: embedded, then download record matched by exact path, then album cache matched by album id, then folder
  image, then placeholder. The record's image is saved to the local-art cache, so it works offline. Online lookup
  only through "Refresh missing artwork".
- New FLAC / M4A / MP3 downloads get cover and tags by stream copy to a temporary file; swapped in only if the decoded audio
  matches. On any failure the plain file is kept. Existing files are never rewritten.

**5 Album, artist, playlist.** Shared header and track table. Playlist identity becomes `setVideoId ?: videoId`;
the header shows YouTube's stated total, or "120+ songs" while loading. Edit actions only when `owned == true`.
`pageOf` is shared with Android: only playlist pages change, with tests. Quality appears only where known.

**6 Mini player, queue, lyrics.** Centred transport, fixed-width quality slot, existing Wave Motion icons,
floating option kept. Queue / lyrics drawer with tabs. Player skins and Hardware Mode are not redesigned.

**7 Settings and dialogs.** Category rail over the existing 16 `DesktopSettingsSection` groups, same rows and saved keys, search kept.
All menus, dialogs and notices move to the shared components.

**8 Checks.** Compare with the baseline. 1280x720, 1366x768, 1920x1080, 2560x1440 and 100 / 125 / 150 % where this PC allows;
minimum window 900x600; keyboard only; Performance Mode; 1,000+ song playlist; 5,000+ file folder of generated test files.

## 4. Gap audit

1. Callers: both looks, compact window, tray and floating mini player use the same callbacks.
2. Modes: online, downloaded, local, signed out, Spotify-unmatched rows each get a table state.
3. Offline: failed artwork or network calls are not cached as "none"; pages retry after reconnect.
4. Saved data: only new keys are added, so 1.22.10 can still open the data. New strings use `DesktopStrings` with English fallback.
5. Safety: file paths are never passed through a shell; `sharedUi` and audio code stay untouched. Compose layouts get
   a `ui-layout-reviewer` pass each phase. `agy` is not installed here, so the pre-commit review is a self-audit.

## 5. Verification

Per phase: `:desktopApp:test`; also `:shared:jvmTest :sharedUi:jvmTest` when shared code changes. The app is launched and
screenshotted each phase, and each report separates what was run from what was not. Needs the owner's ears or hardware:
WASAPI Exclusive, pops and gaps, external drive removal, other monitors.

Recommended coding effort: High.
