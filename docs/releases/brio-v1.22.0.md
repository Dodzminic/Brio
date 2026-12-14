# Brio 1.22.0

A big look-and-feel update: five player styles, lyric effects in every one, a Spotify-style layout with hover colour, a Folders view for local music, better lyric matching, and a fix for the window freezing.

## What's new
- **Five player styles.** Classic, Vinyl and Poster are joined by **Turntable** (the whole record spinning, with the cover pressed into it) and **Pulse** (the poster's edge moves to your music). The picker now previews each style at a PC window's shape.
  *Where:* player **⋯ → Player style**, or **Settings → Appearance → Player style**
- **Lyrics effects, in every style.** Choose how sung words light up: **Glow**, **Motion**, **Wave**, **Lift** or **Plain**.
  *Where:* the same **Player style** window
- **Spotify-style layout.** Rounded panels, a background that takes on the colour of the album or playlist you hover (and lets go when you move away), a soft grain texture, glass sliders, and smooth rounded hover on everything clickable.
- **Playlist covers in the sidebar**, with "Playlist • N songs" under each.
- **Local Music: Folders tab.** See every folder that holds music and open just its songs. Downloads has it too.
- **Ten ways to sort local music:** title A–Z / Z–A, recently or oldest added, recently modified, artist, album (in track order), track number, file name and folder. Search also matches folder and file names.
- **More local formats:** Opus, AIFF, APE, WMA and WavPack files are now found.
- **Similar songs in search.** Searching shows songs like your top result.
- **Longer AutoPlay** (up to 25 songs) that spreads artists out instead of repeating one.
- **Equalizer and Player style open as popups** from the player menu, without leaving the player.
- **"Wrong lyrics" button.** Hides the lyrics on screen for that song and finds others; **Show hidden lyrics** undoes it. Your choice of lyrics source is remembered per song.
- **Settings redesigned.** Each section is a card you can collapse, with bigger headings, hover on every row, and a back arrow beside sub-page titles.

## Fixes
- **Fixed the window freezing** while music played. It could stop responding when a song or its audio format changed.
- **Local music: Next now works.** Clicking a song queues the list it's in.
- **Lyrics match better.** Lyrics written for a longer version of a song (live, extended) are passed over, and titles are cleaned of tags like "Official Video", "Slowed + Reverb", "sped up" and "Remaster" before searching.
- **Settings no longer cut off at the bottom.**
- **If Brio ever crashes,** it now saves the details to a `crash-<date>.txt` file and tells you where, so you can send it with a report. Nothing is uploaded.
