# Brio: plan after 1.21.40

Written 2026-12-14. Brio's base is ReChord as of 2026-12-13; ReChord v1.21.2 (dc53b481) has 25 commits Brio doesn't have.

## 1. Bring in ReChord v1.21.2 (Brio 1.21.41)

Merge `origin/main` into `next`, then port the phone-only parts to the desktop.

| ReChord 1.21.2 item | On PC | Work |
| --- | --- | --- |
| Stricter song matching (a downloaded/cached song playing another song's audio) | Yes, shared code (`TrackMatcher`) | Comes with the merge. **Most important.** |
| Album covers on Discord for local files, Discord in Local-only mode | Yes, Brio has Discord | Shared RPC code comes with the merge; wire the "Album artwork source" choice (Auto / Apple Music / Deezer / YouTube Music / Off) into Brio's Discord settings |
| Radio on Home | Yes | Shared Home data comes with the merge; add the Radio row under Explore on Brio's Home |
| Sort by track number | Yes | Add `TRACK_NUMBER` to `DesktopLibrarySort` (disc, then track; untagged last) for Local Music and Downloads |
| Cover flicker fixes, light theme readability | Partly (shared UI) | Comes with the merge; check on screen |
| Credits / GPL-3.0 page | Brio already has a Licenses link | Point it at the new Credits page |
| Google Drive backup and Replay sync | Possible, larger | Step 1: "Export / Import settings and Replay" to a file (no account needed). Step 2, later: Google Drive, same format |
| Direct USB DAC engine, Android 14–16 fixes, MediaStore/SMB tags | No (Android only) | Skip. Brio already reads tags with FFmpeg |

Check after merging: all tests, the phone app still compiles, the M3 check, play a local file with Discord open.

## 2. Liquid glass, Apple style (Brio 1.22)

Brio already uses Haze (real background blur) in the full player. The plan is to use the same blur on the main window:

- **Player bar:** frosted glass over the page scrolling under it, with a thin light rim on top and the cover's color tinting the glass.
- **Sidebar and top bar:** the same glass, lighter.
- **Popups and menus:** glass cards instead of solid grey.
- **Full player:** the existing artwork-colored background, with the buttons as glass discs (already partly so).

Blur costs GPU time. It stays off when Windows' "Transparency effects" is off, and it falls back to solid on weak graphics.

## 3. Appearance settings (Settings → Appearance), all on/off or sliders

| Setting | Default |
| --- | --- |
| Glass effect: Off / Subtle / Liquid | Subtle |
| Blur strength (slider) | medium |
| Tint glass with the cover's color | On |
| Animations: Full / Reduced / Off | Follows Windows |
| Hover effects on buttons | On |
| Player bar style: Glass / Solid / Compact | Glass |
| Rounded corners: Small / Medium / Large | Medium |
| Accent color: From cover / pick a color | From cover |
| Show audio quality badge (Opus · 48 kHz) | On |
| Show the Pipeline score in the output menu | On |

Each setting goes into the existing Java Preferences node with its own key, so old installs keep their look until changed.

## Order

1. 1.21.41: the ReChord merge (bug fixes first).
2. 1.22: glass plus the Appearance page, shipped together so glass can be turned off from day one.
3. Later: Google Drive backup.
