# Brio v1.22.7

Brio now opens properly on more PCs, plays smoothly on slow connections, keeps your playlists safe and brings a lighter mode for older computers.

## What's New

- **Performance mode.** Made for slower PCs: it turns off glass, blur, grain, the cover glow and animations in one switch. Turn it off and your earlier choices come back.
  - *Where to find it:* **Settings → Appearance → Performance mode**
- **Sort playlists and albums.** Put any playlist or album in order by title, artist or album, or go back to its own order. Your playlist's own order is never changed.
  - *Where to find it:* the **Sort** button next to **Play** and **Search** on a playlist or album page
- **Equalizer at a glance.** The Now Playing menu shows whether the Equalizer is off or which preset is on.
  - *Where to find it:* **Now Playing → ⋯ → Equalizer & effects**
- **Scrollbars.** Long pages, lists and your queue now show a slim scrollbar you can drag to jump through them quickly.
- **DSD files and accurate quality badges.** Brio now plays DSD music files (.dsf and .dff), and checks what is really inside each file, so an .m4a holding Apple Lossless shows as lossless and AIFF, APE and WavPack files get the right badge.
  - *Where to find it:* **Local Music**

## Improvements & Fixes

- **No more blank window on some PCs.** On computers where Windows' graphics acceleration doesn't work fully (older graphics cards or drivers, virtual machines, Remote Desktop), Brio could open to an empty dark window. It now notices, restarts once with a plain window and opens normally from then on.
- **Brio opens from any folder.** Brio now starts even when it's installed in a folder whose name uses Cyrillic, Chinese or other letters.
- **Clearer help when Brio can't start.** Instead of a "Failed to launch JVM" message, Brio now explains what happened and saves a report. Click **Open folder** and send us the file, so we can fix it quickly.
- **No more glitchy sound on slow internet.** When your connection slows down, Brio now pauses briefly with a loading spinner and carries on cleanly, instead of stuttering or repeating a moment of the song.
- **Choose what happens on a slow connection.** If a Hi-Res or Lossless stream starts to struggle, a small card in the player lets you keep the best quality or switch to a lighter stream.
  - *Where to find it:* appears in the player when needed: **Keep Lossless** or **Switch to Opus**
- **Seamless quality upgrades.** When a better version of a song becomes available, Brio switches to it without a skip or a click.
- **Fewer interrupted songs.** Brief network hiccups are retried quietly, so a song no longer ends early on a weak connection.
- **Playlists are safer.** If your PC shuts down while Brio is saving, your playlists stay as they were. Brio also keeps a backup copy before every save, and never throws away a playlist or song it can't read.
- **Albums with the same name stay apart.** Two different albums called "Greatest Hits" now show separately in Local Music when your files name the album artist.
  - *Where to find it:* **Local Music → Albums**
- **Album covers load faster.** Covers are kept on your computer, so they appear straight away next time, and each cover is downloaded only once.
- **Missing files are explained.** If a song from Local Music has been moved, deleted or is on a drive that's unplugged, Brio tells you instead of trying something else.
- **ListenBrainz counts every listen.** Songs you skip near the end now count, songs played again with Repeat One count each time, and each listen shows the time you started it.
- **Better YouTube Music sessions and lyrics.** Smoother sessions for signed-in listeners, and lyrics no longer show "v1:" or "v2:" in front of lines.

## Install

Download and run **Brio-1.22.7-windows-x64-setup.exe** to update your existing installation. Your playlists, downloads and settings are kept.
