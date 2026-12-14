# Overnight run: what's on `next`

Everything is on the `next` branch at github.com/Dodzminic/ReChord. Nothing is merged to `main` and nothing is published.
Test installer (not uploaded anywhere): `C:\Projects\ReChord-PC\desktopApp\build\compose\binaries\main\exe\ReChord-1.21.38.exe`

## What works (tested on screen)

| # | Feature | How it was checked |
|---|---------|--------------------|
| 1 | **Music videos play their picture** (inline and fullscreen, 144p to 1080p picker, seek, pause holds the frame) | Watched several videos. Seeking jumps, fullscreen works both ways, FullHD works. When YouTube refuses a stream, it retries with another client, then NewPipe. |
| 2 | **Taskbar thumbnail buttons**: previous, play/pause, next | Simulated button clicks paused, resumed and skipped. Windows accepted the buttons. |
| 3 | **ReChord opens only once.** A second launch brings the first window back. | First window minimized, launched again: the second copy quit and the first came to the front. Unit test passes. |
| 4 | **Keyboard shortcuts.** Press `?` for the list. | Space play/pause, ←/→ seek 5 s (quick presses add up), Ctrl+←/→ previous/next, Ctrl+↑/↓ volume, Ctrl+F search, Ctrl+L like, Ctrl+, settings. While typing in search, Space and arrows stay in the text. Clicking empty space gives the keys back to the player. |
| 5 | **Drop audio files or folders on the window** to play them ("Drop to play" overlay) | The file → queue part has a unit test. **The real drag from Explorer was not tested**, because my screen control can't drag between apps. Try it once. |
| 6 | **Save your own EQ presets** (Settings → Equalizer → Manual → move a band → "Save as preset…") | Saved, applied, survived a restart, and deleted. |
| 7 | **Inter font** replaces SF Pro | Checked on screen. Apple's license doesn't allow shipping SF Pro inside a Windows app; Inter (OFL) is free to ship. License copy: `desktopApp/licenses/Inter-OFL.txt`. The phone app is unchanged. |
| 8 | **Motion:** pages settle in (180 ms fade and rise), album art zooms slightly on hover | Checked on screen. Both turn off when Windows' "Animation effects" is off. |

Version is now **1.21.38** (code 38). All desktop tests pass.

## What's not perfect / risks
- **Video:** when YouTube refuses a chunk mid-song, the picture can freeze for 1–5 s before the retry kicks in. I couldn't hear audio, so exact lip-sync isn't verified.
- **Video:** the fullscreen scrubber once showed "-0:00" remaining. It's in the shared UI and I didn't investigate.
- **Taskbar buttons:** they work when clicked, but I never saw the thumbnail preview itself in a screenshot (the taskbar auto-hides). Hover the ReChord taskbar icon once to see the three buttons.
- **Taskbar Next** pressed while paused right at the start didn't change the song once. Not investigated.
- **Page fade and hover zoom:** these are a matter of feel. If they feel slow or too much, they're one number each (`PAGE_IN_MS` in DesktopApp.kt, `1.04f` in HomeScreen.kt).
- The hover zoom lives in **sharedUi** (shared with the phone). It does nothing on touch, but I did not build the Android app to check it still compiles.

## Skipped
- From the motion list: song-change crossfade, mini player grow-in, smooth queue reorder, extra focus outlines. Several already exist in the shared player; the rest need your eye.
- Phase 2 design items, as agreed: Vinyl/Poster skin options, Best part, lyrics styles, tag editor.

## Settings I touched while testing (all restored)
EQ mode, bands and saved presets, volume (0.245), and music-video quality are back to how they were.

## To ship it
Merge `next` into `main`, then publish `ReChord-1.21.38.exe` the way you published 1.21.37.
