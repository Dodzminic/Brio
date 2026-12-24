# BRIO Metadata Studio: where it stands (2026-12-24)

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
- Automated tests: 690 desktop, 150 shared screen, 246 shared; no failures. The run on 23 December never finished: screen tests
  could lock up because the test tool woke timers on a second thread. `RefinedScene.kt` now draws on one thread.
- On screen: list, single and bulk edit, review, save, repair, results, Settings, song menu; every look
  (the song menu only in Refined and Original); a small window; a simulated folder drop and picture drop, and undoing it.
- The packaged personal 1.22.12 starts on a separate profile and opens Metadata Studio.
- Windows' own reader shows title, artist and album for all 9 car samples; a separate reader found the cover in the 8 FLACs.

## Not checked yet
- The car unit. Samples: `C:\Users\Sarah\Documents\Brio car test` (8 FLAC, 1 Ogg).
- A real USB stick, FAT32/exFAT, a full drive. Choosing a picture file with the Windows file window.
- A real new download in the running app (it uses mobile data). Windows Media Player itself.

## Next
1. The owner installs the personal 1.22.12, tries the car samples, downloads one song, and repairs the real files from inside Brio.
2. Push only on a new yes. The next installer must be numbered 1.22.13 or higher.
