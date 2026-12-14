# Brio design plan (after 1.22.0)

Goal: Brio should feel built, not assembled. Every surface should share one set of corners, one hover,
one motion curve and one depth system. Brio pink stays the only accent. The full player stays as it is.

## 0. Foundations (do first: everything below builds on these)

1. **Design tokens in one file.** One object `BrioTokens` holds:
   - Radii: 6, 10, 14, 22.
   - Spacing: 4, 8, 12, 16, 24, 32.
   - Durations: 120 (hover), 180 (press/small), 240 (popover), 320 (panel/page).
   - The strong ease-out `CubicBezier(0.23, 1, 0.32, 1)` and an ease-in-out for things moving on screen.
   - Surface tints.

   Today these numbers are scattered: 8/10/12 dp corners are mixed, and 140/150/180 ms are used side by side.
2. **One elevation scale.** Use three levels: flat (page), raised (cards, bar), floating (menus, dialogs).
   Each level has a set shadow, border and blur, so nothing invents its own shadow again. That's how
   the uneven card shadow happened.
3. **Corner audit.** Grep every `RoundedCornerShape(` and map each one to a token. Nested corners
   follow "inner = outer − padding", so a cover inside a card never looks pinched.
4. **Hover audit.** `DesktopIndication` now covers default clickables. Find the places that draw their
   own hover (`desktopRowClickable`, sidebar items, menu rows, chips) and make them use the same
   alpha and timing.

## 1. Home

5. **Greeting header.** "Good evening" with the time-of-day gradient tinted by the last-played cover.
6. **Quick-pick grid** (Spotify's top 6–8 tiles): two rows of wide tiles (cover + title) for
   recently played albums and playlists. Each tile shows a play button on hover.
7. **Hover color, refined.**
   - Wait about 120 ms before switching, so sweeping across a shelf doesn't flicker through colors.
   - Pick the cover's most vivid color, not the average, so the tint is never muddy.
   - Limit the tint to the top 340 dp of the page, fading to the base color, as Spotify does.
8. **Shelf arrows.** Round, glass-backed and only shown on shelf hover. Scroll by whole cards with a
   gentle overshoot.
9. **Card entrance.** Cards fade in and rise 8 dp, staggered 30 ms each, but only on first load,
   never when coming back to the page.
10. **Skeleton shimmer.** One soft diagonal sheen across the loading placeholders, synced so they don't pulse out of step.

## 2. Navigation & chrome

11. **Sidebar active indicator.** A pill that slides between items (shared position animation)
    instead of a hard background swap.
12. **Collapsible sidebar.** Collapse to icons only (72 dp) with a smooth width animation;
    playlists show as covers. Remember the choice.
13. **Library with covers.** Playlists in the sidebar show 32 dp covers, with filter chips
    (Playlists / Albums / Artists) and a search-in-library field.
14. **Top bar that solidifies.** Transparent at the top of a page, fading to frosted glass and showing
    the page title once you scroll past the header.
15. **Page transitions.** Use a 12 dp shared-axis slide + fade going forward, and the reverse going back.
    Switching sidebar tabs only crossfades.
16. **Resizable panels.** Drag the sidebar and queue edges, with a highlight on hover and snap points.

## 3. Lists & rows

17. **Row hover reveals actions.** Like and ⋮ fade in on hover; the track number becomes a play icon, as in Spotify.
18. **Now-playing row.** The current song's title turns pink, with the animated bars (already built) in place of the number.
19. **Sticky column header** on playlists and albums (#, Title, Album, Added, Duration). It gets a
    hairline divider once it sticks.
20. **Multi-select.** Shift/Ctrl-click rows, then a floating action bar (Add to queue, Add to
    playlist, Download) rises from the bottom.
21. **Drag to playlist.** Drag a row onto a sidebar playlist; the target lights up pink and pulses once on drop.

## 4. Album / playlist / artist pages

22. **Hero header.** Large cover with a slight parallax on scroll, and a gradient from the cover's
    color. The title shrinks into the top bar as you scroll.
23. **Big play button** (Brio pink, 56 dp) with shuffle and ⋮ beside it. It squishes slightly on press (0.96).
24. **Artist page.** Banner image with a soft fade at the bottom, a "Popular" list of 5 with
    "See more", and the discography in filter chips.

## 5. Player bar & full player (full player layout unchanged)

25. **Progress bar.** Thin at rest; on hover it thickens and shows a thumb plus a time tooltip
    where the mouse is.
26. **Volume.** Scroll the mouse wheel over the bar to change volume; a small popover shows the percent.
27. **Like burst.** When you like a song, the heart pops (scale 1.25, then back) with a few pink particles. This is the one "delight" moment.
28. **Song change.** The title and artist slide up and crossfade when the track changes, and the cover crossfades.
29. **Liquid glass presets.** Clear / Frosted / Tinted / Solid chips above the sliders, so people
    don't have to tune four sliders.

## 6. Popups, menus, feedback

30. **Menus grow from where you clicked** (scale 0.96 to 1 from the click point, 160 ms) and fade out faster than they came in.
31. **Submenus slide** sideways inside the same menu instead of swapping instantly.
32. **Toasts.**
    - Stack at the bottom centre above the bar and swipe away.
    - "Added to queue" includes an Undo button.
33. **Tooltips** on every icon button, after a 500 ms delay. Once one tooltip has shown, the next appears instantly.
34. **Keyboard focus ring** (pink, 2 dp, rounded) when using Tab, so the app is usable without a mouse.

## 7. Texture & atmosphere

35. **Grain tuning.** Add a strength slider next to the Grain switch, and use stronger grain on the full player than on pages.
36. **Ambient player glow.** A faint glow from the cover's color behind the floating bar,
    breathing slowly with the music's loudness. It stays still when Animations is off.
37. **Accent options.** Brio pink by default; let people choose 5 presets or "From album".

## 8. Quality gates (run before each release)

- Every animation respects the Animations switch and Windows' reduce-motion setting.
- Nothing animates on keyboard shortcuts.
- Hover is never the only way to reach an action (right-click and ⋮ still work).
- Check at 100%, 125% and 150% display scaling, and in a narrow window (compact mode).
- Feel check: record the screen at 60 fps and step through the frames looking for flashes, jumps and clipping.

## Suggested order

- **1.23:** 0 (foundations), 5–9 (Home), 11, 14, 15, 17, 18, 25, 30, 33.
- **1.24:** 12, 13, 19, 22–24, 27, 28, 32, 29.
- **1.25:** 16, 20, 21, 26, 31, 34–37.
