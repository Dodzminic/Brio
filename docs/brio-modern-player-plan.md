# Brio Modern Player

Status: built and approved on screen by the owner (2026-12-20). Replaces the first "floating
cover" draft, which the owner turned down in favour of a reference screenshot of a tablet player.

## What it looks like

- The window splits into two regions: the cover region takes the left 48%, the controls the
  right 52%. Modern is not held to the 1100dp centred band the other landscape styles use.
- The cover runs full height down the left, 56% of the window wide, cropped to fill, and from 60%
  of its width fades into the blurred album backdrop, so it melts under the controls' margin.
- The right region is one control column, 5.5% of the window in from each side, centred
  vertically: playing from, title and artist with star and ⋯, lyric line, seek bar and times,
  previous / play / next, volume, then the lyrics / output / queue row with the device name.
- The controls keep their normal size (`PLAYER_MAX_WIDTH`, 560dp) and sit centred in the column.
  A zoom-to-fit version was tried and the owner asked for the normal size.
- Lyrics and the queue open in the right column; the lyrics / output / queue row stays under them
  so the page can be switched back. The cover stays.
- Next / Previous: the new cover fades in from a slight zoom over the old one; Reduce animation
  turns it off.

Playback, audio quality, WASAPI, JAM and the other styles are untouched.

## How it is built

- `PlayerLookOverride.landscapeHeroArt` (sharedUi, `NowPlayingLayoutPicker.kt`): a look can ask
  for the hero cover. Null everywhere else, so the phone and every other style are unchanged.
- `LandscapePlayerLayout` (`LandscapePlayer.kt`) takes `heroArt` and `heroOpen`. With a hero
  cover it draws it above the background, faded with a `DstIn` gradient inside its own
  `saveLayer` (an offscreen graphics layer under the player's blur source cut the backdrop too),
  and hides the square sleeve while the player is open (`alpha = 1 - heroOpen`). As the player
  docks into the mini player the hero fades out and the sleeve fades in.
- `LandscapeHeroColumn` lays out the right region: the main pane plus the action row, or the
  lyric sheet / queue with the action row under it.
- `rememberLandscapeHeroArt(art, video)` builds the hero from the sleeve's own image request;
  null for a music video. `NowPlayingScreen` passes it with `heroOpen = dockT`.
- Desktop: `DesktopPlayerStyle.MODERN` = Classic's layout with `heroArt = true`, saved by name.
- The player sheet is a second blur source above the page (`hazeSource(zIndex = 1f)` in
  `DesktopPlayerSheet`), so the glass ⋯ menu frosts the player, not the library behind it.

Tests: `DesktopModernPlayerTest` (Modern uses Classic with the hero cover; no other style does).

## Not covered

- A window too narrow or tall for two columns uses the portrait player, which has no hero cover.
- Window sizes other than the owner's screen, and other Windows display scaling, not checked.
- Phone/Android: no Modern style there.
