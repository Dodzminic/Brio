# Brio on Android, iPhone and iPad beside Brio for Windows

Reference: Brio for Windows 1.23.3. Android 1.23.5: branch `brio-mobile`. iPhone and iPad 0.3.0: branch `brio-ios`. 28 December 2026. This is the one list; keep it current instead of writing a new one.

**What the marks mean.** "Seen" is on simulated devices of mine only, never on a real phone or tablet. For the iPhone they are Apple's simulators (iPhone 11, iPad A16) on a Mac at GitHub.

**What the owner reported** from a real iPhone 11 Pro Max with iOS 27.2.1, version 0.2.0, installed with Sideloadly, 28 December 2026: it opens, plays own files, shows covers and the Lossless mark, opens Studio, changes players, and the Signature machines run smoothly; very responsive. Nothing was measured.

| Mark | Meaning |
|---|---|
| **Done** | Same function, built and seen working in the simulated phone or tablet |
| **Done, device open** | Built and seen, but only a real device can judge it (sound, heat, Bluetooth, DAC) |
| **Partly** | Works, with something of the PC missing: named in the row |
| **Missing** | On the PC only |
| **PC only** | Belongs to Windows, no sense on Android |
| **Blocked** | Waits for someone else |

Shared code means one source for all three: `brioLooks/common`, `sharedUi`, `shared`. Tests in *italics* run on every full test.

## Looks and pages

| Feature | Android | iPhone and iPad | Android code | Checks and notes |
|---|---|---|---|---|
| Seven looks: Refined, Original, Liquid Glass, Frosted Wallpaper, Cover Color, Graphite, Porcelain | Done | Done | `DesktopLook.kt` (shared), `Theme.kt`, `BrioTheme.kt` | All seen on the tablet. Saved as `app_look`, in the backup. *HueTest, Studio tests* |
| Light, dark, black | Done | Done | `Theme.kt` | Light on phone and tablet; true black set, seen in Studio's choice only |
| Colours from the cover, own colours, strength, brightness | Done | Done | `StudioAppearance.kt` (shared), `LookRoom.kt` | |
| Your own picture behind the pages | Partly | Partly. Through Apple's photo picker; not tried with a real photo | `LookRoom.kt` | The choice is there; picking a real photo was not tried |
| Side bar | Done, tablets | Done, wide screens. `Parts.kt` | `BrioRail.kt` | Narrow upright, wide lying down. Cannot be folded or rearranged. *TabletLayoutTest* |
| Bottom bar | Phones | Done: the floating bar with Android's four tabs and the floating mini player. Nearly solid, no live blur, to stay smooth. `Parts.kt` | `MainActivity.kt` | One hand, moves beside the mini player when lying down |
| Home, Library | Done | Done. `Pages.kt`; Home, fact cards and compact places are the shared ones. "Songs heard" stands in place of the minutes, which the iPhone does not count | `BrioPages.kt`, `HomeScreen.kt`, `LibraryScreen.kt` (shared), `LibraryPhoneParts.kt` | Laid out as on the PC: heading at the left, fact cards, compact places. The Original look keeps the old pages. "Recently played" needs an account, as on the PC; seen with made-up songs only. *BrioPagesTest* |
| Explore, Radio, Search | Partly | Search **done** (own files, private server, YouTube's official search). Popular music in place of Explore. Radio **missing**: no official access | `ui/screens` | Brio's type, colours and surfaces; their layout is still the phone app's own |
| History | Done | Done. `Shelf.kt` | `PlayedHere.kt`, `HistoryScreen.kt` | Without an account it now shows what was played on the device, as on the PC. No headings per day yet. *PlayedHereTest* |
| Local Music: albums, artists, album artists, genres, years, folders | Done | Done, with Hi-Res, Years, Recently Added, Recently Played, Most Played. Artists go by the album artist, so there is one place for both | `LocalMusicHub.kt`, `LocalFolder.kt`, `DetailScreen.kt` | Heading, counts, compact places and the newest songs at once, as on the PC |
| Song table with sorting by its headings | Done, tablets | **Missing**. Sorting by title, artist, album, newest | `BrioSongTable.kt` | Title, album, genre, year, quality, time, as room allows. The PC has 18 columns that can be moved, resized and hidden |
| Selecting several songs | Done | Done | `DetailScreen.kt` | Playlist, queue, more |
| Five workspaces and their switcher | PC only | PC only | none | Their pages are reached from the strip, Studio and Settings instead |

## Players

| Feature | Android | iPhone and iPad | Android code | Checks and notes |
|---|---|---|---|---|
| Classic, Modern, Poster, Vinyl, Turntable, Cassette, Reel-to-Reel | Done | Done, same code | `BrioHost.kt`, `BrioNowPlaying.kt` | Upright and lying, phone and tablet. Modern has its own edge-to-edge cover both ways since 1.23.5. The three analog ones are Signature only |
| Change of style while a song plays | Done | Done. Its simulator test is still open | same | Seven changes in a row: the song's place never moved by more than 0.2 s, same queue |
| Player gallery with live previews | Done | Done, same code | `BrioStudio.kt`, `StudioPictures.kt`, `BrioStudioHost.kt` | |
| Quick Controls in every player | Done | Done, same code | `BrioQuick.kt` | Sheet on a phone, side panel on a lying tablet |
| Poster with centred words | Done | Done, same code | shared | |
| Artist and album open their pages | Done | Done | `PlayerPages.kt` | Own files and online |
| Queue and lyrics beside the player | Done, tablets | Done, iPad | `NowPlayingScreen.kt` | |
| Quality mark and Audio Pipeline | Done | Done. `Pipeline.kt`: the same drawing, with what iOS reports | `AudioPipelineDialog.kt`, `AudioFidelity.kt`, `BrioPipeline.kt`, `PipelineParts.kt` (shared) | Drawn as on the PC since 1.23.5: 1 column on a phone, 2 or 3 on a tablet. See Sound |

## Machines

| Feature | Android | iPhone and iPad | Android code | Checks and notes |
|---|---|---|---|---|
| Signature Cassette Deck, Reel-to-Reel, Turntable, Boombox | Done | Done, same code | `brioLooks/common`, `BrioStage.kt` | All four seen upright and lying |
| The other looks of those machines (Original, Classic cassette, Studio, Heritage, Master Deck, Reference) | PC only | PC only | `signatureOnly` in `BrioLooks.kt` | The owner's choice, 1.23.5. An older choice, also from a backup, becomes Signature; its finish stays. *LooksTest* |
| Finishes, cassette shells, reels, cover glass, speakers, lights, sounds, reset | Done | Done, same code | `DesktopSignatureStore.kt`, `DesktopHardwareDrawer.kt` (shared) | Picture cards and swatches |
| Turning, tape moving from reel to reel, tonearm | Done, device open | Done, device open | `DesktopTapeSimulation.kt`, `DesktopReelGeometry.kt` (shared) | Follows the song's real place, so it cannot drift. Paces itself to 60, 90, 120 and 144 Hz. *Reel, Signature, MotionPace tests* |
| Needles, speaker cones | Done, device open | Done, device open | `DesktopVuMeter.kt`, `DesktopSignatureSpeakers.kt` (shared) | Real levels only; at rest when nothing plays |
| Eject and door, seeking, buttons, knob | Done | Done, same code | shared | Pressing Play closes the door |
| Opens as the whole machine | Done | Done | setting per player | Turns a phone on its side and back |

## Atmosphere and lyrics

| Feature | Android | iPhone and iPad | Android code | Checks and notes |
|---|---|---|---|---|
| 16 scenes, light, motion, view, centre machine | Done | Done, same code | `atmosphere` (shared) | |
| Own scenes: save, rename, copy, delete | Done | Done, same code | shared, kept in the app's settings | Seen, still there after a restart |
| Full screen, controls that hide | Done | Done, device open | `BrioStage.kt` | Rests when paused, hidden or the screen is off |
| Lyrical 2.0: presentations, effects, fonts, colours, own presets | Done | Done, same code | shared | *Lyric tests* |
| Word, line and plain lyrics, translation, romanized, offset | Done | Partly. Romanized by the device itself; **no translation** | `BrioStudioHost.kt`, `LyricsOffsetSheet` | Never invents word timing |
| Lyrics sources and order | Done | Partly. The file's own words, an `.lrc` beside it, then LRCLIB; online can be switched off | same | |
| Own font files | Partly | Partly. Not tried | shared | Choice is there; adding a real file was not tried |

## Sound

| Feature | Android | iPhone and iPad | Android code | Checks and notes |
|---|---|---|---|---|
| Simple tone and tone pad | Done, device open | Done, device open. Apple's filters with Brio's values; not measured | `ToneControl` (shared) | |
| Equalizer by hand, factory presets, own presets | Partly | Partly. The parametric one takes its place | `EqualizerScreen.kt` | The PC's fader console and its fader motion are missing |
| Parametric equalizer: curve, filters, own tunings, import, export | Done, device open | Done, device open. Same filter code as Android | `BrioFilters.kt`, `BrioParametric.kt` | Same filter arithmetic as Windows. Saved, exported, read back: nine of nine filters. *BrioFiltersInChainTest* |
| Protection against clipping | Done | Done, same code | same | Turns down by the loudest boost |
| Crossfeed | Done, device open | Done, device open | same | |
| Impulse response (convolution) | **Missing** | **Missing** | | `DesktopConvolver` would need measuring on a phone first |
| Listening profiles | **Missing** | **Missing** | | Own tunings cover the equalizer part of them |
| Fidelity score | Done | Done. Never bit-perfect: iOS does not let an app prove it | `AudioFidelity.kt` | 99 at most on the normal path, with the reason: Android mixes after Brio. 100 only when proven |
| USB DAC, direct | Done, device open | iOS decides. Named in the pipeline; device open | ReChord's own | Never claimed bit-perfect without proof |
| DSD | Done, device open | **Missing**. iOS cannot open the files | ReChord's own | Converted to normal sound. DoP missing |
| WASAPI, ASIO, Exclusive | PC only | PC only | | |
| Crossfade, gapless, levelling, sleep timer, speed | Done, device open | Gapless **done** (same rate and channels), sleep timer **done**. No crossfade, levelling or speed | ReChord's own | |

## Lock screen and notification

| Feature | State | Notes |
|---|---|---|
| Cover, title, progress, previous, play, next | Done, device open | Media3, the system's own panel. Nothing drawn over the lock screen, no new permission |
| Like and Repeat | Done | Android 13 and newer have room for two keys of the app; which ones can be set in Settings |
| Sharper cover, colours from the cover | Done, device open | Android or the maker picks the colours |
| Headset keys | Done, device open | Sent as key presses, not with real Bluetooth |
| Choosing the output | The system's own button | An app cannot replace it |

**iPhone and iPad:** cover, title, album, progress, dragging the time, play, pause, next, previous and headset keys go through Apple's own lock screen and Control Center. Done, device open. No Like or Repeat there.

**By maker:** Android 12 and older show up to five keys. Samsung, Xiaomi and Honor draw the panel in their own way and may hide the colours, the extra keys or the progress. Honor's MagicOS was not seen.

## Library, sources, downloads, parties

| Feature | Android | iPhone and iPad | Android code | Checks and notes |
|---|---|---|---|---|
| Folders to read, folders to skip, several places, memory card | Done, device open | Files are copied into Brio's folder; whole folders too | `LocalFolderPickerDialog.kt` | Through Android's own folder window. A real card was not tried |
| File details and tag editor for one song | Done | Details in the pipeline. No tag editor | `LocalSongInfoSheet.kt`, `LocalTagEditorDialog.kt` | ReChord's own. Android asks before a file is changed |
| Metadata Studio: whole library, duplicates, organizing, repair history | **Missing** | PC only | | Changes many files; should be its own job with its own backup rules |
| Resolve and song identification | **Missing** | PC only | | Identification also waits for an AcoustID key |
| Send to a device or drive | **Missing** | PC only | | An app cannot write freely to other devices; a memory card is possible |
| Playlists: make, order, import, export | Done | Done. Import and export as M3U; only songs that are on the device | ReChord's own | |
| Add-ons, WebDAV, SMB, order of sources | Done | **Missing** | `SourcesScreen.kt` | |
| Your own music server (Navidrome, Subsonic) | Partly | Done, device open. `PrivateServer.kt`. **Only tried with a made-up server.** Since 29 December a song is heard while it still arrives, goes on after a lost connection and is converted by the server where Apple cannot open it: tests on the PC passed, **not yet run on an iPhone or simulator** | `NavidromeSource.kt` | Search, original files, permission to download, sign-in kept out of the log. **Only tried with a made-up server.** No covers. The public build needs https. *NavidromeSourceTest* |
| Source diagnostics, data limits | **Missing** | **Missing** | | |
| Jamendo | Blocked | Blocked | | Off everywhere until the licence question is answered |
| Downloads: folder, quality, playlists kept in step, waiting for Wi-Fi | Done | Songs of the own server, where it allows saving | `Downloads.kt` | "Downloads" on the tablet now opens your saved songs, under the same heading as Local Music |
| Listen Together, own server, room codes | Done, device open | Done, device open. Own copies follow the party; an iPhone cannot add songs of its own | `ListenTogether.kt` | The standard server is unchanged |
| Google accounts: add, choose, switch, sign out | Done, device open | Built, **not tried**: the owner's Google app number is set for the next build. Official sign-in, read only. `Accounts.kt`, `AccountPages.kt` | unchanged | Android uses a web page inside the app and YouTube Music's private interface. *YouTubeAccountTest*. See [brio-google-signin.md](brio-google-signin.md) |
| YouTube: playlists, liked, search, playing | Done, device open. As music, in the background | Partly, **not tried**. YouTube's own player with picture, only in sight | unchanged | YouTube's rules for apps allow no more |

## How it was measured

See [brio-android-parity-report.md](brio-android-parity-report.md): tests, speed, pictures, limits and the list for the real tablet.
