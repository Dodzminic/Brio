# Brio 1.22.1

A fix-and-polish update: Spotify sign-in works again, full screen really fills the screen, the audio pipeline tells you honestly whether playback is bit-perfect, Brio uses far less memory with videos, and the window now opens the way you left it.

## What's new
- **"Bit-perfect: Yes or No", with every reason.** The audio pipeline now has a plain answer at the top, listing everything that changes the sound on its way to your speakers or DAC: Windows mixing (shared mode), Brio's own volume below 100%, resampling, conversion to your device's bit depth, the equalizer, spatial audio, volume leveling and Bluetooth. On Windows Brio plays through the shared mixer, so the honest answer is always **No**. A lossy source (like Opus from YouTube) is noted separately.
  *Where:* speaker icon in the player → **Fidelity & audio pipeline**
- **A signal that flows.** The pipeline now shows one smooth pulse travelling from Source through every stage to Output, lighting each stage as it passes. It stays still if you have reduced motion on.
- **USB DACs and Bluetooth recognised properly.** Brio now asks Windows how the output is connected, so a USB DAC shows as **USB Audio** and Bluetooth headphones are scored as Bluetooth, even when Windows names them just "Speakers" or "Headphones".
- **The window remembers itself.** The first start opens maximized. After that, Brio opens at the size and place you left it, maximized or not. A place on a monitor you've since unplugged is ignored.
- **Window buttons in the corner.** With panels on, the top bar sits above the page like Spotify's, and minimize, maximize and close sit flush in the window's corner.
- **Local Music: Rescan and Full scan.** Rescan picks up new and changed files; Full scan also re-reads every file's tags. While scanning, the page shows how many files it has read, and afterwards lists any folder or file it had to skip, and why. Your music files are only read, never changed.
  *Where:* **Local Music**
- **Show in folder.** Opens Explorer with a local or downloaded song's file selected. If the file was moved or deleted, the row says **File missing**.
  *Where:* a song's **⋯** menu

## Fixes
- **Spotify sign-in works again.** Spotify retired the key Brio used, so every sign-in ended in "Spotify sign-in expired". Brio now gets access the same way Spotify's own web player does, and your session is stored encrypted with Windows' built-in protection. If it ever expires, a **Sign in again** button appears in the Library. Facebook login doesn't work inside Brio; use your Spotify email, Google or Apple.
- **Full screen fixed.**
  - **F11** now works wherever you click, and **Esc** leaves full screen.
  - Full screen now covers the whole screen, taskbar included, with no window buttons and no gaps.
- **The window no longer opens bigger than the screen** on displays scaled above 100%.
- **Much less memory with music videos.** Video frames are freed as soon as they are replaced, and the graphics cache is capped. Measured with a music video playing: about 1.1–1.3 GB instead of peaks near 2.9 GB.
- **No more freezing when headphones are unplugged** or the output's format changes in Windows. If there's nowhere to play, playback pauses and tells you; press play to try again.
- **Switching versions no longer goes silent or skips.** Upgrade quality and Revert to original keep the current copy playing until the new one actually makes sound.
- **Picking a new song quickly no longer shows a false error** from the song you skipped.
- **Local Music finds more songs:** it now searches the whole folder tree, skips folders it can't open instead of dropping everything, and finds your real Music and Downloads folders even when Windows has moved them (for example to OneDrive).
- **Safer YouTube sign-in renewal.** Brio no longer reads Chrome, Edge, Brave or Vivaldi cookie stores. An expired session is renewed only from the browser you imported it from. This also removes a likely reason antivirus tools flagged Brio.

## Install
1. Download **Brio-1.22.1.exe**.
2. Run it. It replaces your current Brio.
3. Your songs, playlists, settings and sign-ins are kept.

## Known limits
- Brio plays through Windows' shared mixer, so playback is never bit-perfect on Windows yet.
- Spotify sign-in uses Spotify's web player, not an official Spotify connection, so a change on Spotify's side could break it again.
- Facebook login for Spotify isn't supported inside Brio.
