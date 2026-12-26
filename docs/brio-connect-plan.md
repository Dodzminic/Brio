# Brio Connect: architecture audit and plan

26 Dec 2026, branch `brio-refined`, base `408050a8`. Approved the same day with changes and built; what was really made is in `brio-connect-report.md`. Changed from this plan: saved module sources are kept but no longer run, and Jamendo is hidden in every normal Brio.

## 1. What exists (F = `desktopApp/src/main/kotlin/com/music/bitchord/desktop`)

| Need | Already there | Gap |
|---|---|---|
| Add-on protocol | `DesktopAddon.kt`: manifest, search, stream, settings | none; stays as it is |
| Provider interface | `SourceAdapter` in `DesktopSourceRegistry.kt` (private) | no declared capabilities |
| Saved sources | `DesktopPersistence.sourceConfigs()`, encrypted with Windows DPAPI, unreadable lists set aside | an older Brio cannot read a list holding a new kind |
| Edit, on/off, order, test | `DesktopSourceSettingsRow`, `DesktopSourceEditorDialog` in `DesktopApp.kt` | no confirmation on remove (to check), no last success or latency |
| Refusals, rate limits | `DesktopAddonRefused` rests 5 min; 429 honours Retry-After | wait is capped at 8 s; the page shows raw text, not a state |
| Fallback | race against YouTube, one failing source does not stop the rest | order inside "add-ons" is not used by the live race: first good answer wins |
| Upgrades | `DesktopQualityUpgrade`, `DesktopUpgradeAhead`; never mid-song in WASAPI Exclusive | among lossless copies, bit depth and rate are not compared |
| Real format | `DesktopAudioDecoder.measure`, `measuredPcm`, pipeline page | `take()` decides on the format the source claims, before it is measured |
| Matching | `DesktopTrackMatcher` (versions, artist, length), `resolve/` with `Certainty` | playback accepts a copy whose artist or length is not stated |
| Downloads | `allowDownloads` per add-on, asked in `adapters(forDownload)` | none |
| Diagnostics | `DesktopTrackLog.redact` / `exportDiagnostics` | no source summary |
| Metered connection | `DesktopPlayerHost.meteredConnection` is fixed to false | nothing real behind it |

**Module indexes run code.** `CUSTOM_MODULE` sources run JavaScript from their server (`DesktopModules.kt`, GraalVM). That breaks "never execute code supplied by an add-on server". Add-ons do not.

**JioSaavn and YouTube Music** are existing built-in sources, not licensed developer integrations. They stay unchanged and the page will not call them official.

## 2. Backend

None needed. Every integration is called straight from the desktop. No server, database, Brio account or cost.

## 3. Provider findings (read 26 Dec 2026)

| Provider | Facts | Verdict |
|---|---|---|
| Navidrome / OpenSubsonic | `format=raw` returns the original file; states bit depth, rate, ISRC; API key or token sign-in; free, the user's own server | Best authorised lossless route. Build |
| Jamendo | Reading needs only the Client ID, no secret. FLAC listed for streaming. Free plan 35,000 requests a month. No ISRC, no bit depth or rate. Offline access barred, caching limited, credit and a link back required | Build switched off; see below |
| TIDAL | Third-party playback only through its unmodified player; its overview says previews; mixing with other services needs written approval | Not possible |
| Qobuz | Terms of 2011 found: issued app ID, Qobuz users only, no income of any kind incl. sponsorship. Current partner terms not found | Only by agreement with Qobuz |
| Spotify | Web SDK in a browser, Premium; the page offers no raw audio | Not suitable |
| Apple Music | MusicKit page says nothing on lossless or raw audio | Not suitable on this evidence |
| Internet Archive live music | FLAC concerts, strictly non-commercial, asks third-party apps to write to LMA@archive.org; general terms not readable | Later, after asking |
| Audius | Free key, 500,000 requests a month; terms and audio quality not confirmed | Later |

**There is no free, authorised, mainstream lossless catalogue among these.** Mainstream lossless stays with the user's own add-ons or own files.

### Jamendo and donations

The terms allow non-commercial use and define commercial as directed toward "any monetary compensation". Donations are not mentioned, so this cannot be settled by reading. The owner should ask licensing@jamendo.com. The terms also say credentials must not be disclosed, and anything inside a desktop program can be read out.

So: no Client ID ships in Brio or Git. The user enters one in Brio Connect, stored with DPAPI. The provider is off until then, and stays out of a public release until Jamendo answers. The Client Secret is never asked for.

## 4. Decisions proposed

1. **Module indexes** (changed by the owner): entries are kept, their code is never run, and the page explains it.
2. **Quality choices**: Highest available, Prefer Lossless (CD quality first, less data), High, Medium, Data Saver. "Highest" and "Prefer Hi-Res" would do the same thing, so they are one. Medium stays because it is in use now. Saved choices carry over: Lossless becomes Highest.
3. **Priority**: the first song still starts on the first good answer, so starting stays fast. The search ahead for the next song hears everyone: same recording, then quality, then the user's order.
4. **Remote http:// add-ons** keep working with a "not encrypted" note; https is tried first for a new address typed without either.
5. **New source kinds** (Navidrome, Jamendo) are saved under their own encrypted key, so going back to an older Brio cannot lose the add-on list.

## 5. Build steps

Each ends with focused tests and a local commit.

**A. The page (Phases 1, 2, 10).** New `F/connect/ConnectPage.kt`; `SettingsTab.CONNECT` between `AUDIO` and `PLAYBACK` in `refined/RefinedSettings.kt`, taking `DesktopSettingsSection.SOURCES`; the source row and editor move out of `DesktopApp.kt`. A shortcut row stays in Audio. The Original look keeps its Sources group, with the same rows. Five groups as specified, `BrioMenu` for menus, up/down for order by mouse and keyboard, remove asks first. Personal Music Sources shows local folders (link) and Navidrome.

**B. Health (Phase 7).** `F/connect/SourceHealth.kt`: a state per source (connected, sign-in needed, refused, rate limited, unavailable, no matching recording, not checked), latency and last success, filled from the calls already made in `DesktopAddonClient.body` / `note`. Test one, test all (three at a time). Test never overrides a refusal's rest unless the user presses Retry, once. A Retry-After longer than 8 s is kept in full and the source skipped, not waited for. Diagnostics export: names, states and codes only, no address or key.

**C. Quality and matching (Phases 5, 6).** New rungs and migration in `DesktopAudioQuality.stored`; `betterOf` compares lossless, bit depth, rate, then order. A copy claimed lossless is measured when opened and dropped if it is not, and that source's claims rank last for the session. Playback skips a copy when its artist or length is missing and more than one fits. The existing `Certainty` words are shown, no percentages. The quality page says: FLAC does not prove where the master came from.

**D. Data (Phase 8).** Windows' own connection cost (`INetworkCostManager`) through the existing native library, read on change. Switches: lossless upgrades on/off, none on metered connections, highest quality on metered. If Windows does not say, the page says "not known"; Wi-Fi, cable and mobile are not told apart. Data per hour is calculated from the bitrate and labelled an estimate.

**E. Provider interface and Navidrome (Phase 3).** `SourceAdapter` becomes `F/connect/MusicProvider.kt` with declared abilities (search, identify, formats, streaming, downloads, sign-in). Existing adapters are wrapped, not rewritten. `F/connect/NavidromeProvider.kt`: API key or token sign-in, search, `format=raw`; wrong passwords are never retried by themselves.

**F. Jamendo (Phase 4).** `F/connect/JamendoProvider.kt`: `/tracks` with FLAC, artist, licence and link shown with the song, no downloads and no saving to the media cache, a request counter with a stop before the monthly limit, 404 as "no matching recording".

**G. Delivery (Phases 11, 12).** Whole flow on screen in an isolated copy, one full test run, roadmap, report, release notes.

## 6. Tests

Mock servers on this computer and made-up audio only: old lists of every form migrate unchanged; order survives a restart; the add-on tests in place now stay as they are; 401, 403, 429 with long waits, 5xx, timeout; two equal copies; an MP3 that claims FLAC; metered on, off and unknown; no key in log, export or saved text; sources changed while a song plays; scaling, keyboard, reduced motion.

## 7. Cannot be verified here

- A real add-on upgrade: all three of the owner's add-ons refused when last checked.
- Jamendo for real, without the owner's Client ID; Navidrome for real, without a server.
- Whether Jamendo accepts donations.

## Sources

[Jamendo tracks](https://developer.jamendo.com/v3.0/tracks) · [Jamendo authentication](https://developer.jamendo.com/v3.0/authentication) · [Jamendo terms](https://devportal.jamendo.com/api_terms_of_use) · [Navidrome](https://www.navidrome.org/docs/developers/subsonic-api) · [OpenSubsonic stream](https://opensubsonic.github.io/docs/endpoints/stream/) · [TIDAL guidelines](https://developer.tidal.com/documentation/guidelines/guidelines-developer-guidelines) · [TIDAL SDK](https://developer.tidal.com/documentation/api-sdk/api-sdk-overview) · [Qobuz terms, 2011](https://static.qobuz.com/apps/api/QobuzAPI-TermsofUse.pdf) · [Spotify](https://developer.spotify.com/documentation/web-playback-sdk) · [Apple](https://developer.apple.com/musickit/) · [Live Music Archive](https://help.archive.org/help/live-music-archive-etree-org/) · [Audius](https://docs.audius.org/api)
