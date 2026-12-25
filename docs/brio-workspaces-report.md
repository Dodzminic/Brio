# BRIO Workspaces: where it stands (2026-12-24)

Built on `brio-refined`, backed up to the fork, not released.

## What was built
- **The logo is the switcher.** Brio, Brio Studio, Brio Metadata and Brio Resolve open from a list under it. Mouse, arrow keys,
  Enter and Escape work. The collapse button stays separate. Collapsed sidebar and small window: the emblem is the switcher.
- **Wordmarks.** The emblem, "brio" and "studio" are cut from the owner's own artwork. "metadata" and "resolve" were traced from
  the owner's picture into vector outlines. All four have one height. A very narrow sidebar puts the light word under "brio".
- **Brio Studio** adds Appearances and Player style above the usual pages. Its first visit opens the looks.
- **Brio Metadata**: Overview, Songs, Albums, Folders, External Drives, Repair History. It is the existing Metadata Studio in pages.
  Outside this workspace the studio still opens in its window.
- **Brio Resolve**: Resolve, Source Matches, Downloads (the same page), Resolve History. It reads one song's public details from a
  YouTube, Spotify, Apple Music or Deezer link, an ISRC, or typed words, then asks the listener's own sources which copies they have.
- **Settings > Appearance > Open Brio in**: last used, or always one workspace.

## Rules Resolve keeps
- "This recording" needs title, artist, version and length (within 2 seconds) to agree. Anything unknown goes under "Check before you
  choose"; live, acoustic, remix, karaoke and others go under "Other versions". Those play only when that row is clicked.
- Quality is written as the source's claim until "Check the quality" asks it, or until the song plays and the player measures it.
- Download shows only for add-ons that say their songs may be saved.

## The animated switcher and Brio Reference (25 Dec 2026)
- **The list** (`refined/WorkspaceMenu.kt`) unfolds from the logo on a spring and folds back in 180 ms; its rows follow each other within 290 ms.
  Both clocks are read only while drawing. Reduced motion, Efficiency and "Reduce animation" make every change instant, and without blur the glass is a solid panel.
- **Manage Workspaces** is behind the list: order by dragging or Alt + arrows, and a switch for each. Brio cannot be hidden. Hiding the
  open workspace goes to Brio; hiding the one Brio starts in goes back to "Last used". Saved as `workspace_order` and `workspace_hidden`.
- **The page crossfades** through a picture of the old one (`PictureFade`, shared with the change of look). Of several quick choices only the last is made.
- **Brio Reference** (`refined/ReferencePages.kt`): Audio pipeline, Sound, Equalizer, Audio output, Audio analysis, Device information. They are
  the screens Settings and the player already open, with the same settings; Reference stores nothing and has no audio code. Spatial audio and
  output precision stay in Settings, which its Sound page links to, because the window itself holds those two.
- The "reference" lettering is traced from the owner's own artwork.

## How it is one app
- Switching changes only the page, its way back and its search (`WorkspaceSlot` in `DesktopApp.kt`). The player, queue, downloads and
  repairs are never told of it. The last workspace is kept after a restart; the exact page inside it is not.
- A search or an artist opened from Metadata or Resolve goes over to the last listening workspace.
- Code: `desktop/workspace/`, `desktop/resolve/`, `refined/WorkspaceSwitcher.kt`, `MetadataPages.kt`, `ResolvePages.kt`.

## Checked
- Tests: 706 desktop, 150 shared screen, 246 shared. One desktop test fails: `the heaviest shape still leaves the audio thread far ahead`
  (limit 60% of a core, measured 64-71% alone). The laptop was on battery at about 55% of its base speed. A build from before Workspaces
  measured the same there (61-63%, against 62-63%), so this work did not cause it. Run it again on mains power; the limit is unchanged.
- On screen, on separate silent profiles: Liquid Glass, Graphite, Porcelain, Refined and Original; collapsed sidebar; 900 px window; 125% scaling.
- 16 fast switches with a song playing: it moved 46 seconds in 47 seconds of real time, and each workspace came back as it was left.
- Resolve with a real Deezer link: 1 right copy and 21 others, told apart; quality check and playing worked.
- The packaged 1.22.13 starts on a separate profile, in the workspace it was last in, and opens all four.
- One real edit on copies of songs: written, and listed in Repair History.

## Not checked yet
- Spotify and Apple Music links inside the running app (the services answered, and their reading is tested on sample answers).
- A Resolve download: it needs an add-on that allows downloads, and none is set up in the test profile.
- WASAPI Exclusive and a DAC while switching, by ear. Switching does not touch the audio code.
- A real USB drive in External Drives. External hard disks call themselves fixed, so they are reached with "Check another folder".
- Frosted Wallpaper and Atmosphere with the new pages; 100%, 150% and 200% scaling.

## Next
1. The owner reviews it on screen. The personal installer is numbered 1.22.13; the next must be 1.22.14 or higher.
2. Push only on a new yes.
