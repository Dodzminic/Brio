# Brio Metadata and Brio Resolve, expanded (25 Dec 2026)

On `brio-refined`, not released.

## Brio Metadata
- **Overview**: real counts and a health score that lists every point it takes off. Dates, genres and lyrics are optional and cost nothing. File kinds a car
  unit or player may refuse are named, never counted against the library (`LibraryHealth.kt`).
- **Songs**: one file or many together; per-disc numbering, lyrics, artwork, old and new side by side, and any single field can be left out before writing.
- **Duplicates**: identical files (by hash), the same sound with other tags, and "likely the same song" (names and length) are three separate groups. Brio deletes nothing.
- **Organize Files**: a pattern such as `{album artist}/{album}/[CD {disc}/][{track} ]{title}`, previewed first. Never writes over a file. Playlists, likes, history and
  listening time follow a file that moved (`Organiser.kt`, `Relocation`).
- **Undo**: the old tags are saved before a file is touched (`TagBackups.kt`), kept beside the log, and put back byte for byte from Repair History, also after Brio was cut off.
  If they cannot be saved, nothing is written.
- **Artwork**: Compatible, Portable player, High quality, Original, My own size. All are recommendations; none was tried on a real device.
- **Fixed**: an album was read wrongly when `album_artist` stands before `album` in a file.
- **Fixed**: the pages stayed empty when Brio started straight in Metadata, before Local Music had been read.

## Brio Resolve: Identify Music
- Songs from files, folders and playlists are looked up in MusicBrainz, then in Apple's public catalogue only if the answer is still open. Title, artist, length and ISRC are sent,
  never the file. Sources in `resolve/Identify.kt`, the list and its saving in `resolve/IdentifyDesk.kt`, pages in `refined/IdentifyPages.kt`.
- Strong, Possible, Ambiguous or No reliable match, with what agrees and what differs in words. **No percentages**: there is no honest number to give.
- Several equally good answers are Ambiguous on purpose. A live recording without a matching album is never Strong: another evening can be just as long.
- A confirmed match is only changed by the listener. It goes to Metadata as proposed changes; only Metadata writes.
- MusicBrainz wants a program's name **and version** (a bare "Brio" is refused with 403), at most one question a second, and is often busy (503).
  Brio waits and retries up to seven times, then pauses and keeps everything found.

## Left out, and why
- **Audio fingerprints.** The FFmpeg inside Brio has no Chromaprint, and AcoustID needs a client key registered by the owner. Nothing in Brio pretends to have them.

## Known limits
- After lyrics are edited, the player may show the old words until Brio is restarted.
- Popular songs often come back Ambiguous, because the same recording is on many albums.

