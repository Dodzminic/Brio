# Smart downloads and library organization

25 Dec 2026, branch `brio-refined`. Local commits only. Not in the 1.22.17 installer built earlier the same day.

## What was reused

The download engine, resuming of part files, the queue's workers, tags and covers, the safe tag writer, `JsonLines` records, recording comparison (`judge`), the folder organizer's name rules, Metadata Studio, and the dialogs, rows and settings of every look. Sources, sign-in and access checks are untouched.

## Folders

```
<Windows Music folder>\Brio
    Downloads\Artist - Song.flac
    Playlists\<playlist>\Artist - Song.flac
    Playlists\<playlist>\<playlist>.m3u8
    Albums\<artist>\<album>\01 Song.flac      (1-01 when there are several discs)
```

- The Music folder is the one Windows reports, so a moved, OneDrive or other-drive folder is followed.
- Anyone who already has a folder keeps it, with single songs straight inside, until they choose another.
- A playlist is known by its id: a renamed one keeps its folder, two of one name get two ("Mix (2)").
- Names Windows cannot take are changed; whole paths stay under 240 characters.

## Storage modes

| Mode | What a playlist folder holds |
|---|---|
| Portable folders (standard) | A copy of each song |
| Storage saver | A second name (hard link) for a file in Brio's library on the same NTFS or ReFS drive; elsewhere a copy. The listener's own files are always copied |
| Single library | Only the .m3u8, pointing to one file of each recording |

Editing details in Brio writes a new file, so a linked one parts from the other by itself (tested). Another program that edits a linked file in place changes it in every folder.

## Using what is there

A file is used when it has the same id, or the same recording by title, artist, length, album and explicit mark; live, remaster and remix versions never stand in. It must open and have its whole length. It must be lossless, or already asked for at that quality from the same sources; otherwise the source is asked once, and a better offer is downloaded beside the old file. Copies are read back and compared (SHA-256).

## Moving from ReChord

Download settings, "See what is there": counts, size, free space, name clashes; then copy, keep, or another folder. The old folder is only read. Stopping keeps what was copied, and the next try goes on. Playlists, history, likes, queue and downloads follow. Removing the old copies is a second question; each is compared again and goes to the Recycle Bin.

## Tests

`DownloadsTest` and the queue tests in `DesktopLibraryDataTest`, all on temporary folders and settings with songs made on the spot. On screen: Refined, Liquid Glass, Porcelain, Original and a small window; 102 songs copied while a song played; the whole move with test files; one real download.

## Limits

- Songs in a playlist that have no match yet, and parts of a cue sheet, are left out and counted.
- With numbering on, a playlist put in another order keeps its old file numbers; the .m3u8 has the right order.
- The size of songs still to download is a guess from their length.
- A queue does not survive closing Brio, as before. Asking for the playlist again goes on from there.
- Some new wording is in English only.
- Not tried on real hardware: a USB stick, FAT or exFAT, a network folder, a drive pulled out while copying, OneDrive's online-only files, a full drive.

## Code

`downloads/` (`DownloadLayout`, `DownloadLibrary`, `SafeCopy`, `Downloads`, `Migration`), `refined/DownloadPages.kt`, `DesktopDownloadQueue.kt`, `DesktopDownloadManager.kt`. Records: `downloads.jsonl` and `download-lists.jsonl` beside the log.
