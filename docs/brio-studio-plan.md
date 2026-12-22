# BRIO Studio: technical plan

Status: the owner asked for all nine phases without approval stops (22 Dec 2026). Baseline and checkpoint: `15a7e33b`
(pushed to the owner's fork as a backup). Paths are under `desktopApp/src/main/kotlin/com/music/bitchord/desktop/`.

## What the audit found

- `refined/BrioTokens.kt` already feeds every Refined component through `LocalBrioTokens`, but nothing provides another value.
- `look == REFINED` decides the layout in about 20 places. Studio uses the same layout, so these become `look.refined`.
- Fixed white and grey (`DesktopSecondary`, `Color.White`, card fills) remain in the older panels: settings pages, song menu,
  playlist, account, equalizer, sources. Fine on dark, unreadable on Porcelain.
- `RefinedAtmosphere` has the hover wait and blend. `DesktopLiquidGlass` blurs live (Haze). The full player paints itself.
- The app chooses its look in one place: `DesktopApp.kt`, the `MaterialTheme` around `DesktopFrame`.

## Design

| Piece | File | Does |
|---|---|---|
| `DesktopLook` | `DesktopAppearanceSettings.kt` | Seven looks; `refined` = everything but Original, `studio` = the five new ones |
| `StudioStyle`, `StudioAppearance` | `refined/StudioAppearance.kt` | One look's settings, saved per look as JSON under `studio_style_<LOOK>`; applying a look |
| `studioTokens` | `refined/StudioTokens.kt` | Look + settings + cover accent to `BrioTokens`, with material, sheet opacity and rim |
| `StudioImages` | `refined/StudioImages.kt` | Reads, shrinks, blurs and tones a background once, off the UI thread; bounded cache |
| `StudioScene`, `StudioBackdrop`, `studioPane` | `refined/StudioBackdrop.kt` | Draws the finished picture, cross-fades to the next, and shows its frosted copy behind panes |
| `brioSurface` | `refined/StudioSurface.kt` | The one surface for menus, dialogs, notices and the player bar |
| `StudioWallpaper` | `refined/StudioWallpaper.kt` | Asks Windows for the wallpaper's file; never captures the screen |
| `AppearanceFade` | `refined/AppearanceFade.kt` | Takes one picture of the window, switches, fades the picture out |
| `StudioGallery` | `refined/StudioGallery.kt` | Settings > Appearance > BRIO Studio |
| `DesktopInk` | `DesktopInk.kt` | Replaces fixed white and grey; its defaults are exactly today's colours |

Rules: a settled background is one image draw and no animation. Only surfaces over moving content blur live. The scrim over a
picture is computed so that the dimmest text keeps 4.5:1. The full player, Hardware Mode and the floating mini player keep
their own dark dress in every look. Original and Refined keep their tokens and code paths. No audio file is touched.

Efficiency profile and "Reduce dynamic blur" give solid surfaces; no grain or fades under Efficiency.

## Phases

1 audit, checkpoint, baseline. 2 looks, saving, gallery. 3 Liquid Glass. 4 Frosted Wallpaper. 5 Atmosphere. 6 Graphite, Porcelain.
7 every screen, menu, drawer, player. 8 measurements, long switching test, full suites, fresh review. 9 report, screenshots, changelog.

## Gap audit

1. Callers: every `DesktopLook.REFINED` comparison, `desktopColorScheme`, `MaterialTheme` hosts (close prompt, shortcuts, mini player).
2. Modes: signed in or out, nothing playing, local covers, missing cover, missing wallpaper or custom picture.
3. Offline and caches: a failed picture is not remembered; "Clear image cache" also empties Studio's.
4. Saved data: only new keys; a look an older Brio does not know falls back to Refined there. Desktop has no settings backup.
5. Safety: bounded caches, picture size limit, no screen capture, no new popups. Compiled size of the root composable checked.
