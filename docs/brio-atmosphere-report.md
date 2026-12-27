# Brio 1.23.0 Atmosphere: development and performance report

27 Dec 2026. Branch `brio-atmosphere`, local commits only. Not pushed and not released. A private installer is built (part 9).
Plan and baseline: [brio-atmosphere-plan.md](brio-atmosphere-plan.md). Draft notes: [releases/brio-v1.23.2.md](releases/brio-v1.23.2.md).

## 1. Community reports

| Report | Cause | Now |
|---|---|---|
| Local library over several drives | One folder at a time in the picker, all or nothing when scanning, and a drive pulled out during a scan lost its songs | Several folders at once, rescan one, Stop, songs of an unplugged drive are kept, the same file under two drive letters counts once |
| (found on the way) | Reading tags made cloud folders download every file | Files that are only in the cloud are skipped and named |
| Party server 503 | The server is suspended by its operator | Brio says so in words. Creating, joining and syncing **could not be tested** |
| Spacebar and lyrics | Windows repeats a held key, and each repeat played or paused | One press counts once. After Tab, Space presses the marked button, otherwise it plays and pauses |
| (found on the way) | The full player's lyrics ignored the chosen translation language | They follow it |

Music files are only read. None is moved, changed or deleted.

## 2. What was checked on screen

In separate test copies with their own settings, muted, on one PC. The owner's Brio, music and settings were not used.

- All five workspaces, Settings, the equalizer page: open and draw; the song played on through every change.
- Atmosphere in Brio, in its own window and in full screen (F11, Esc back).
- All eight presets; own ones: save, rename, duplicate, delete, kept after a restart.
- Lyrics only, beside the middle, one line below; a Spanish translation; own color; words follow play, pause, seek and a new song.
- Songs without synced lyrics say so. With nothing playing the controls still work.
- Controls fade and come back with the mouse or a key. A picture of the scene is saved without them.
- 200 % scaling, the Original look, Efficiency mode.
- Name boxes in Brio's dialogs now take the cursor at once. Found while naming a preset: the dialog took it away from them.
- Settings written by 1.22.24: all 64 kept, only the window's place changed.

## 3. Automated tests

**1,305 tests, none failed:** 246 shared, 150 shared screens, 909 desktop.

The shared ones ran before the last two small changes, which are in the desktop part only; the desktop ones ran again after them. One of those
runs failed: the speed test of the sound effects, while the laptop was on battery and another Brio was playing. It is known to fail on battery.
On mains and alone, all 909 pass.

The project's outside reviewer is not installed on this PC, so the whole change was reviewed by its author only. That is weaker than a second reader.

## 4. Performance against 1.22.24

Muted, on mains, the same window size and tools for both. CPU is a share of **one** core.

| | 1.22.24 | Now |
|---|---|---|
| Window ready, with the measuring tools | 7.2 to 9.0 s | 7.3 to 9.4 s |
| Idle | 5.8 %, 671 MB | 6.4 %, 684 MB |
| Playing | 28 % CPU, 13 % GPU, 720 MB | 26 to 30 % CPU, 10 to 13 % GPU, 733 MB |
| **Minimized, playing** | 22.5 % CPU, 12.4 % GPU, still drawing | **9.2 % CPU, 1.0 % GPU, not drawing** |

Start time varies by more than a second between runs, so no gain or loss is claimed.

Atmosphere, window 1536 x 864:

| | CPU | GPU | Frames a second |
|---|---|---|---|
| 1.22.24's own turntable player, for comparison | 67 % | 31 % | 59 |
| Midnight Sessions | 62 % | 46 % | 58 |
| Ocean Drive | 61 % | 40 % | 60 |
| After Hours | 37 % | 35 % | 59 |
| Pure Black | 47 to 53 % | 36 % | 59 |
| Efficiency: Midnight Sessions | 40 % | 20 % | 32 |
| Efficiency: Ocean Drive | 30 % | 16 % | 32 |

- Paused, a scene costs about 2 % of a core.
- A real fault was found here: light, words and machine each kept their own beat, so the window was drawn up to three times where once was
  enough, with uneven gaps up to 35 ms. They now share one beat. In Efficiency mode the needles and speaker cones had the same fault.
- 40 quick preset changes: 776 to 777 MB.

Long runs, muted, part of the time on battery:

| | Dropouts | Errors | Memory |
|---|---|---|---|
| 16 minutes, another preset every 40 s, another song every 2 minutes | 0 | 0 | 822 to 879 MB, depending on the preset |
| 10 minutes on one preset, another song every 12 s | 0 | 0 | 770 to 804 MB, 833 at most; Java's part level |

1.22.24 went from 752 to 801 MB in its own 24-minute run, so this is no worse. An hours-long run was not made.

## 5. Sound

No code of the playing path was changed. The light reads the meters that already existed, beside the sound. Exclusive and Pure Mode were
not touched, and were not listened to again.

## 6. Known limits

- Brio with Atmosphere open takes 730 to 880 MB, up to some 150 MB more than without it.
- While a dialog dims a scene, faint dark specks can show in very dark places. They go when it closes.
- With the controls showing, the lowest line of lyrics can lie behind them. Both fade.
- Atmosphere's panel is in English only, as are the Studio gallery and the console.

## 7. Not tested

- A second screen, and pulling it out in full screen (an automated test covers where the window goes, no real screen was pulled)
- OneDrive, a network drive and a USB stick (tested with stand-ins in automated tests)
- Romanized lines with a real song; small symbols beside a word
- Listen Together: no server is running
- Listening tests of any kind, a USB DAC, Bluetooth, Windows 10, small-memory PCs

## 8. Checklist for the owner

1. Update over 1.22.24. Are your settings, presets, playlists and downloads all there?
2. **Brio Studio → Atmosphere**: try each preset with songs that have covers. Too bright, too busy, too dark?
3. Lyrics on a song you know well: do the words land when they are sung?
4. F11 and Esc; the own window; close Brio and open it again.
5. If you have a second screen: fill it, then pull the cable.
6. Listen for half an hour with Atmosphere on. Any dropout or stutter?
7. Hold the spacebar while reading lyrics.
8. **Local Music → Manage folders**: add a folder on another drive, rescan only that one, stop a scan.
9. Minimize Brio while music plays: does everything come back?
10. Play one song in WASAPI Exclusive and one in Pure Mode.

## 9. The private installer 1.23.0

`desktopApp/build/installer-1.23.0/Brio-1.23.0-windows-x64-setup.exe`, 340,263,936 bytes, unsigned, 27 Dec 2026.
SHA-256: `43366bd7205e34c27f1e121f6207c299f93130ca1b6ea7ce61cb7ce646dd61cd`. The older installers are still there.

| Check | Result |
|---|---|
| Version, and the same product line as 1.22.24, so it updates it | Yes |
| Files inside | 328, the same list as in 1.22.24 |
| Asks for permission, closes a running Brio first, keeps the folder | Same steps as in 1.22.24; the installer script has not changed |
| The packaged program, with settings from 1.22.24 | Opens, plays, Atmosphere and lyrics work, About shows 1.23.0, no errors |

**Not done:** really installing it or updating from 1.22.24. Its contents were only read.
