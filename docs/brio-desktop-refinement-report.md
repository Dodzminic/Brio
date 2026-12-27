# Brio 1.23.2: desktop refinement

27 December 2026. Branch `brio-atmosphere`, local commits only. Private; nothing was pushed or released.

## 1. What is better

| Part | Before (1.23.1) | Now |
|---|---|---|
| **Lyrics in the players** | Five effects. The moving words of Lyrical 2.0 lived only in Atmosphere | Classic, Vinyl, Poster, Modern and the side panel can use them too, on the same engine and the same playback clock |
| **Lyric settings** | One row | **Player style → Lyrics**: live preview, position, size, translation or romanized line, presets, motion, fonts (your own too), colors, restore defaults |
| **For one player only** | Not possible | Choose for all players, one player, or the side panel |
| **Poster** | The lyric hung under the title, a light rectangle lit up behind it, and the space below stayed empty | It stands in the middle between title and controls; Higher and Lower are there too. No rectangle |
| **Modern** | Opening the lyrics took the title and the play buttons away | Title and controls stay. The lyrics open between them. Icons stand in line |
| **Artist and album** | Artist only, in some places | "Artist / Album" in every player, the bar, the mini player, Atmosphere and the machines' displays. Each opens its own page and the song plays on |
| **Quality and output** | Text | The quality label opens the audio pipeline, the output label opens the outputs |

The effect you had chosen stays. Atmosphere keeps its own scenes and presets. Hardware Mode looks and works as before; only the credits on its displays can be clicked.

**A name is only clickable when Brio knows the page.** It never guesses, and pointing at a name asks nothing from the internet.
In small places the album becomes a small record icon, and is left out when it has no page.

## 2. Before and after

Left 1.23.1, right 1.23.2. Test songs with drawn covers and made-up words.

| | |
|---|---|
| Lyric settings | ![](screenshots/1.23.2/settings-before-after.jpg) |
| Modern | ![](screenshots/1.23.2/modern-before-after.jpg) |
| Modern, lyrics open | ![](screenshots/1.23.2/modern-lyrics-before-after.jpg) |
| Poster | ![](screenshots/1.23.2/poster-before-after.jpg) |
| Lyrical words in Modern and Poster (both new) | ![](screenshots/1.23.2/lyrical-modern-poster.jpg) |
| Credits on the turntable's display (new) | ![](screenshots/1.23.2/turntable-links.jpg) |

## 3. Faults found and fixed on the way

| Fault | Where it came from |
|---|---|
| **Brio could close by itself during an online song.** When a server sent another part of the song than the one asked for, the error went through the decoder's native code. A test copy closed this way; a test repeats that kind of fault and now passes | Older |
| Esc closed the audio pipeline and the player together, and did nothing after a click on an empty place | Older |
| In a window about 1000 wide, the button for the full player was pushed out of the bar | Older |
| Letters became tiny in very low windows; the widest lyric touched the window's edge | New code |

The crash fix touches only how a stream is read. The rest of the sound path was not changed.

## 4. Tests

**The complete suite: 1,320 tests, 0 failed** (246 shared, 150 shared screens, 924 desktop). New: 4 for keeping old lyric settings, one player's own choice, damaged
settings and sizes; 3 for which page a name opens and when it is only text; 3 for servers that answer oddly.

On screen, in a muted copy with its own settings and test music:

| Checked | Result |
|---|---|
| Windows of 800 x 1000, 900 x 600, 1000 wide, 1536 x 560, 1600 x 900 | No overlaps |
| Windows scaling 100, 125, 150 and 200 % | Right |
| Links in Modern, Classic, Vinyl, Poster, turntable, Atmosphere, mini player, bar, and in the Original look | The right page, the song plays on |
| Pause | Not one of 238,464 checked points changes in 2 seconds |
| Jump while paused | The words follow at once |
| Word times, line times, no times | Word by word, line by line, plain list. Nothing is made up |
| Japanese, Korean, Russian, Arabic, Vietnamese, French | Readable |
| Tab, Enter, Esc, Space held down | Right; Space counts once |
| Changing player style 24 times | Memory in use 69 MB before, 64 MB after: no leak |
| Minimized | The main window draws once a second |
| Sound | 52 starts without one gap. 12 gaps in one run where skip silence raced through very quiet test songs on purpose |

## 5. Speed against 1.23.1

Same PC, song, effect (Glow) and window, muted, on mains, in turns. CPU is a share of **one** core.

**After it has settled (20 seconds):**

| | 1.23.1 | 1.23.2 |
|---|---|---|
| Modern | 47 and 50 % CPU, 41 % GPU, 755 MB | 50 and 49 %, 43 %, 750 MB |
| Modern, lyrics open | 46 %, 49 %, 753 MB | 50 %, 48 %, 756 MB |

**In the first seconds after opening** (two rounds each):

| | 1.23.1 | 1.23.2 |
|---|---|---|
| Modern | 47 and 58 % | 65 and 67 % |
| Modern, lyrics open | 60 and 72 % | 112 and 81 % |
| Poster | 46 and 57 % | 62 and 65 % |
| Poster, lyrics open | 53 and 48 % | 52 and 58 % |

- **1.23.2 costs more in the first seconds.** That is gone once it has settled. GPU, memory (737 to 809 MB in both) and smoothness (55 to 62 frames a second) are alike.
- **With Lyrical words** (Gothic Cathedral): 46 to 59 % CPU, 39 to 46 % GPU, 741 to 809 MB.
- **Efficiency mode:** 41 to 64 % CPU, 22 to 36 % GPU, about 40 frames a second.

## 6. Known limits

- **A blank window, in tests only.** A test copy that a script moved outside every screen in its first seconds sometimes stayed blank until it was started again. 1.23.1 does
  the same. On the visible screen it drew in 15 of 15 starts: 4 ordinary ones, 4 with a remembered place on a screen that is gone (Brio moves itself back), and 7 with the window
  resized, maximized or minimized at once. **The cause is not known and it is not fixed.** Pulling out a screen while Brio runs was not tested; look at this again before a public release.
- **Seen once, not explained.** In one run of the packaged app, with animations off, the Player style window still showed about two seconds after **Apply**, and the next click left no trace in
  the picture. 18 further tries closed at once, 3 of them with the very same steps and settings. It may be the test tool or a picture not drawn anew. Please tell if you ever see it.
- In Modern the lyrics button moves down when the lyrics open. A second click on the same spot lands near the progress line.
- Poster and Vinyl still show no play buttons while the full lyrics are open, as before.
- With the side panel open in a window about 1000 wide, the bar has no room for the title. Older.
- The preview on the **Player** tab draws the layout with plain words; the one on the **Lyrics** tab shows the real thing.
- The new lyric settings are in English only.

## 7. The installer

`desktopApp/build/installer-1.23.2/Brio-1.23.2-windows-x64-setup.exe`, 326 MB, SHA-256 `6df3d1c7a79544cd10752c61f8ea3e7696126ac75bf55ecb44f0a2660ee5acb9`. The ten older installers are unchanged.

The packaged app was started 16 times on the settings a 1.23.1 copy had left behind: the lyric effect stayed, new choices were still there after a restart,
**Restore lyric defaults** works, animations off works (59 frames a second), no error and no sound gap in its log. **The installer itself was not run**: installing over your own Brio is yours to do.

## 8. Left for you

- [ ] Your own songs: do the words sit on the voice?
- [ ] Listen for a while. All tests were muted, so nothing here says anything about how it sounds.
- [ ] Click an artist and an album of an online song you are signed in for.
- [ ] A real translation and romanized line.
- [ ] A second screen, and unplugging it while Brio runs.
- [ ] USB DAC, Bluetooth, Windows 10, a PC with little memory.

## 9. What the phone and tablet app can use

| Part | On mobile |
|---|---|
| Player screens, clickable credits, the places for lyrics (`sharedUi`) | Already shared. The Android app builds with them; without a desktop's settings they show what they always did |
| Where a word is at a moment (`LyricMotion.kt`) | Plain arithmetic. Can move to the shared part as it is |
| Lyric choices and presets (`LyricsLooks`, `WordsLook`) | Can move; the saving needs a phone's own storage |
| Drawing the words (`LyricStage.kt`, `WordInk.kt`) | Uses a drawing library of the desktop. iPhone has the same one; **Android needs its own drawing part** |
| Settings page | The content yes, the layout no: a phone needs its own |
| Player style dialog, mini player, bar, machines | Desktop only for now |

## 10. Main files

- **Shared:** `LyricPresentation.kt` and `PlayerLinks.kt` (new), `LandscapePlayer.kt`, `PlayerControls.kt`, `PlayerLyrics.kt`, `PosterExpressiveLyrics.kt`, `AlternateNowPlaying.kt`, `NowPlayingScreen.kt`
- **Desktop:** `DesktopLyricsLooks.kt`, `DesktopLyricsSettings.kt`, `DesktopPlayerLinks.kt` (new), `DesktopPlayerStyleDialog.kt`, `DesktopApp.kt`, the bar, mini player and machine displays, and `atmosphere/LyricStage.kt`
- **Crash fix:** `DesktopRangeStream.kt`, `DesktopAudioDecoder.kt`, `DesktopCanvasDecoder.kt`
