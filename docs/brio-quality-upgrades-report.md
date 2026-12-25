# Why songs stopped upgrading to lossless

25 Dec 2026, branch `brio-refined`, commit `2870c59f`. Not in the 1.22.17 installer.

## Cause

Not a change in Brio. The upgrade code is the same as in 1.22.10. The log of 17 to 25 December shows that all three of the owner's lossless add-ons refuse Brio:

| Add-on | Answer | Since |
|---|---|---|
| Muzo Data | HTTP 401 (not allowed) | 17 Dec |
| palv addon | HTTP 401; probably a link that ran out | 19 Dec |
| Resonance | HTTP 502, then 403 | 25 Dec |

So a song starts as Opus from YouTube and nothing better answers. **To get upgrades back, the owner needs new add-on links** (Settings, "Sources"). Brio does not try to get round a refusal.

Also by design: with WASAPI Exclusive a playing song is not swapped halfway; the next song starts in the better quality if it was found in time.

## Weak points in Brio, fixed

- A refusing add-on was asked again for every song. It is now reported and rested.
- A search that nobody answered was shown as "best quality found". It no longer is.

## Checked

Automated tests with made-up add-ons, and the full test suite. Switching styles, machines or workspaces does not touch the upgrade: it runs in the audio engine's own scope and none of those settings call the engine (read in the code; on screen, one song played on without a restart through all seven styles).

**Not checked:** a real upgrade from a real add-on. None answers today.
