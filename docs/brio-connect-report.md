# Brio Connect: implementation report

26 Dec 2026, branch `brio-refined`, built on `408050a8`. Plan and provider research: `brio-connect-plan.md`. Saved locally only: no installer, no push, no release.

*Where it is:* **Settings → Brio Connect**, between Audio and Playback. The first row of Settings → Audio leads there. In the Original look the same groups stand in its one long list.

## What was there and is reused

The add-on protocol, the encrypted source list, the race for a fast start, the upgrade search, the decoder's own measuring, `DesktopTrackMatcher`, and Brio's menus, switches and dialogs. Add-ons speak exactly the protocol they did.

## What is new

| Part | Files (`desktopApp/src/main/kotlin/.../desktop`) |
|---|---|
| The page: built-in sources, add-ons, personal sources, quality, data use, diagnostics | `connect/ConnectPage.kt`, `refined/RefinedSettings.kt` |
| A state for every source, answer time, last answer, report without private data | `connect/SourceHealth.kt` |
| One interface for every kind of source, with declared abilities | `connect/MusicProvider.kt`, `DesktopSourceRegistry.kt` |
| Navidrome and other OpenSubsonic servers | `connect/NavidromeProvider.kt`, `connect/ServerProvider.kt` |
| Jamendo, experimental | `connect/JamendoProvider.kt` |
| Opening and measuring a copy before it counts | `connect/FormatCheck.kt` |
| Windows' metered state, upgrade switches, a limit, estimates | `connect/DataPreferences.kt` |

## How it behaves

- **Starting a song** is as fast as before: all sources that are on are asked at once and the first good answer plays.
- **Better copies:** real lossless first, then bit depth and sample rate (or CD quality first with Prefer Lossless), then the order of the list. Before an automatic change Brio opens the copy and measures it. A source that passes off compressed audio as lossless is not taken at its word again until Brio restarts.
- **"Best quality found"** is never shown when a source did not answer or upgrades are off.
- **WASAPI Exclusive** is unchanged: no change of copy in the middle of a song.
- **Matching:** a copy that names neither artist nor length, or several that disagree, is left alone.
- **Refusals:** a source that refuses is rested for 5 minutes, then twice as long each time, up to over 5 hours. A wrong Navidrome sign-in is not tried again until the user does. A "wait" from a server is kept in full, and songs do not wait for it.
- **Highest available and Prefer Hi-Res are one choice**, because they would do the same thing.

## Providers

| Provider | Finds songs | Best quality | Saving songs | Sign-in | State |
|---|---|---|---|---|---|
| Add-ons | yes | what the add-on offers, measured | if the add-on allows it | in its address | As before |
| JioSaavn, YouTube Music | yes | compressed | as before | none / Google | As before. Not licensed developer integrations |
| Navidrome | yes | the original file | if the server allows the account | password or API key | New, optional |
| Jamendo | yes | FLAC | never | the user's own Client ID | Off, and hidden in every normal Brio |
| Module sources | – | – | – | – | Kept in the list, never run |

Jamendo only appears when Brio is started with `-Dbrio.experimental=true`. Before it can be public: an answer from licensing@jamendo.com about an app that accepts donations, and the artist's credit beside the player (now it is on the source's row in Brio Connect).

## Compatibility

- Add-ons, names, order, on/off and quality choices are read as they were saved. Checked with a list in the old form, on screen and in tests.
- Module entries are kept word for word with an explanation. The 600 lines that ran server code and the library for it (GraalVM) are gone.
- Navidrome and Jamendo are saved apart, encrypted, so an older Brio can still read the add-on list.
- Songs in playlists that came from a module source are now looked up in the other sources.

## Checked

- Automated: 1,273 tests, none failed: 877 desktop, 246 shared and 150 shared UI (26 December 2026)
- On screen, in separate test copies: Refined, Original at 200%, Porcelain in a small window; menus and dialogs by mouse and keyboard; adding, saving and testing an add-on and a Navidrome server (both mock servers on this PC).
- A mock add-on that claimed 24-bit/192 kHz for a 16-bit/44.1 kHz file: the player said Lossless, not Hi-Res, and the output opened at 44.1 kHz. Turning that source off during the song did not interrupt it.
- Windows' metered state reads "not metered" on this PC.
- Real providers: YouTube Music played. Nothing else real was tried.

## Performance

Starting a song asks the same questions as before. Measuring a better copy opens its first part once more, only when a better copy is offered. Settings tests a source only when nothing is known about it, three at a time. Metered state is read at most every 15 seconds, and only if a limit is set. The installer should become smaller without GraalVM (its libraries are about 61 MB on this PC); not measured, as none was built.

## Not verified

- A real Navidrome server, a real Jamendo Client ID, a real upgrade from an add-on (all three of the owner's add-ons refused Brio when last checked)
- A connection that really is metered
- Listening, and any USB DAC

## Known limits

- Measuring shows what a file is, not whether the recording was compressed once before.
- Navidrome covers are not shown: their address would carry the sign-in into saved songs.
- Personal sources are used for matching, playing, saving and Brio Resolve. There is no page to browse a server's library.
- The new wording is in English only.
- Limits for metered connections are not applied when Windows does not say.
