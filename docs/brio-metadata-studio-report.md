# BRIO Metadata Studio: where it stands (2026-12-23)

Built on `brio-refined`, saved locally, not pushed and not released.

## Why the car showed no artwork
Brio 1.22.10 never wrote tags. Of 81 downloads (71 FLAC, 10 WebM), 70 FLACs had no title, artist,
album or picture inside; the covers lived only in Brio's own cache. WebM files cannot hold artwork.

## What was built
- New downloads get their details and cover inside the file. A WebM download is moved, sound
  untouched, into an Ogg file, which can hold them. What could not be added is tried again later.
- Metadata Studio: open it from Downloads, Local Music, Settings > Downloads, or a song's menu
  ("Repair Metadata & Artwork", "Edit details..."). It checks, edits and repairs songs, albums, folders and USB drives.
- Formats: FLAC, MP3, M4A, Ogg/Opus, WAV, AIFF, WavPack, DSF. Others are listed as not changeable.
- Every write goes to a new file first; its sound is compared with the original before the swap.
- A name read only from the file name is accepted without asking only when title, artist and length agree with one release.
- Internet use: Cache only, Data saver (default) or Full quality. Covers measured 112-217 KB at 600 px
  and 355-801 KB at 1200 px (three samples), so estimates use 160 KB and 520 KB.
- Code: `desktopApp/.../metadata/`, `refined/RefinedMetadata.kt`.

## Checked
- Offline repair of a copy of all 81 files: 58 repaired, 23 skipped, 0 failed. The skipped ones need an online lookup.
- Online: 7 FLAC copies repaired, one of them after choosing the release by hand.
- On screen: list, single and bulk edit, review, save, repair, results, Settings, song menu; Refined, Porcelain,
  Liquid Glass and Original looks; a small window; a simulated folder drop.
- Windows' own reader shows title, artist and album for all 9 car samples; a separate reader found the cover in the 8 FLACs.

## Not checked yet
- The car unit. Samples: `C:\Users\Sarah\Documents\Brio car test` (8 FLAC, 1 Ogg).
- A real USB stick, FAT32/exFAT, a full drive. Dropping a picture on the editor. Choosing a picture file.
- A real new download in the running app. Windows Media Player itself. Atmosphere, Graphite, Frosted Wallpaper looks.
- After choosing a release, the preview now names the artwork too: compiled, not seen on screen.

## Next
1. Finish the checks above. 2. Build a personal installer numbered 1.22.12 or higher.
3. The owner tries the car samples and repairs the real files from inside Brio. 4. Push only on a new yes.
