# BRIO Studio: what was built, measured and left open

22 December 2026. Branch `brio-refined`, commits `9852891e` and `bf11aafc`. Backed up on `fork/brio-refined`; not merged,
tagged, versioned or released.

Seven looks, chosen under Settings > Appearance > BRIO Studio, or from the palette button at the top in a Studio look.
Original and Refined are as they were, and nobody's look changes by itself.

| Look | What it is |
|---|---|
| ![](screenshots/studio/liquid-glass.jpg) | **Liquid Glass.** Clear panels with lit edges over the album's colours |
| ![](screenshots/studio/frosted-wallpaper.jpg) | **Frosted Wallpaper.** The Windows wallpaper, a picture, album art or a plain colour behind frosted panels (test picture shown) |
| ![](screenshots/studio/atmosphere.jpg) | **Atmosphere.** Deep, sandy colour from the cover under the mouse, the open album or the song playing |
| ![](screenshots/studio/graphite.jpg) | **Graphite.** Matte charcoal and satin silver |
| ![](screenshots/studio/porcelain.jpg) | **Porcelain.** Warm ivory with dark lettering |
| ![](screenshots/studio/refined.jpg) | **Refined**, unchanged |
| ![](screenshots/studio/original.jpg) | **Original**, unchanged |
| ![](screenshots/studio/gallery.jpg) | **The gallery**: live preview, one look's own settings, Apply / Cancel / Restore defaults |

## Measurements

One PC (Ryzen 5 7640HS, Radeon 760M + RTX 4050 Laptop, 15 GB, 1920x1080 at 165 Hz, 125 %), Balanced profile, volume 0, silent
local files, one four-minute session per look. Each cell: private memory in MB / CPU in percent of one core / GPU percent.
Two runs of one build differ by up to about 150 MB, so smaller differences in a single run mean little.
"Before" is Refined on the last build without Studio.

| Scenario | Before | Refined | Liquid Glass | Frosted Wallpaper | Atmosphere | Graphite | Porcelain |
|---|---|---|---|---|---|---|---|
| Home, nothing playing | 597 / 7.2 / 0 | 666 / 5.1 / 0 | 663 / 5.5 / 0 | 667 / 10.2 / 0 | 688 / 1.7 / 0 | 675 / 7.1 / 0 | 674 / 6 / 0 |
| after ten pages | 794 / 16.7 / 0.4 | 719 / 4.8 / 0 | 813 / 1.7 / 0 | 720 / 4.5 / 0 | 714 / 4 / 0 | 881 / 7 / 0 | 714 / 3.4 / 0 |
| playing, on Library | 882 / 22.3 / 8.9 | 799 / 21.6 / 10.8 | 816 / 22.2 / 4.7 | 794 / 19.5 / 6.1 | 813 / 21.7 / 8.6 | 933 / 25.6 / 3.6 | 805 / 25.3 / 4.1 |
| playing, minimized | 853 / 10.7 / 1.8 | 833 / 10.4 / 1.3 | 806 / 13.9 / 1.5 | 833 / 9.6 / 1.6 | 819 / 11 / 1.5 | 816 / 11.6 / 1.4 | 810 / 12.4 / 1.5 |
| full player, Classic | 822 / 23.6 / 9.6 | 826 / 21.8 / 8.9 | 829 / 20.3 / 6.9 | 827 / 18.4 / 6.2 | 839 / 22 / 8.4 | 834 / 14.1 / 3.8 | 832 / 17.9 / 6.5 |
| full player, Reel-to-Reel | 970 / 74.7 / 35.1 | 973 / 63.9 / 33 | 981 / 81.1 / 28.5 | 976 / 74.1 / 33.7 | 973 / 73.3 / 33.7 | 968 / 64.7 / 30.2 | 973 / 69.4 / 32 |
| after 20 skips | 1048 / 16.5 / 10.9 | 1063 / 16.5 / 10.5 | 1172 / 16.2 / 7.1 | 1050 / 14.7 / 7.5 | 1198 / 20 / 8.9 | 1055 / 11.6 / 4.6 | 1195 / 16.8 / 6.9 |
| paused, settled | 1015 / 9 / 0 | 1024 / 2 / 0 | 1151 / 1.7 / 0 | 1017 / 3.5 / 0 | 1163 / 1.4 / 0 | 1014 / 10.5 / 0 | 1147 / 0.6 / 0 |

The Refined column is commit `9852891e`; the five Studio columns are the build with the review fixes, which differs from the
final one only by a margin under the gallery's buttons.

- **Drawing on Library while playing:** 0.56-0.65 ms a frame on average in every look, worst single frame 4.8-8.7 ms.
  A settled background asks for no frames of its own.
- **After many skips** the three looks that follow the cover keep more: finished backgrounds and small covers, both with fixed
  limits. 180 skips with the player open, private MB at 0 / 20 / 60 / 120 / 180: Liquid Glass 744 / 831 / 900 / 947 / 922,
  Refined 749 / 805 / 853 / 880 / 834. Both stop growing, about 70-90 MB apart.
- **90 changes of look** in a row: private 760 at the start, then 792, 782, 792. The window's picture for the fade took 21-47 ms.
- **12 minutes of playback** in Liquid Glass (18 songs): private 745-781 MB, no growth; no dropout or exception line.
  Its seven one-second CPU samples were 42-147 % of one core, and one of the follow-up runs was high too (51 % in Liquid Glass,
  28 % in Refined, 16 % before Studio), while the PC was also in other use. Repeated on a quiet PC, 100 s of playback after
  the first minute: **16 % before Studio, 16 % Refined, 16 % Liquid Glass**, with a short peak at each song change in all three.
  What raised the earlier numbers is not proven.
- **Ten minutes of real use**: someone used the test window during the last long run, switching to Porcelain and playing online songs. CPU
  fell from 25 % to 8-14 %, private memory stayed at 867-885 MB, and the log has no error. The window was then gone, with no crash
  report from Brio or Windows, so it was most likely closed by hand. An undisturbed long run of CPU was therefore not made.
- **Start to window**, median of five: 2.32 s before Studio, 2.35 s Refined, 2.37 s Liquid Glass.

## Checked on screen

All five looks on Home, Explore, Library, Local Music, the queue drawer, a song menu and Accounts. Porcelain, the hardest one, also on
search, synced lyrics, a playlist page, Settings, Downloads, Audio output, both equalizer tabs, New playlist, a small window
and full screen. The song, the page and the scroll position survived changes of look. The full players, Hardware Mode and the mini
player keep their own dark dress. Turning off "Follow my wallpaper" keeps a copy, and the copy goes when no look uses it.

Refined matched the build before Studio pixel for pixel on Library, a song menu, Settings and Accounts. Local Music differs because
its background moves under the mouse; the old build differs from itself as much. With a song playing, Original matched except in
Settings, where the "BRIO Studio" row replaces the Look chooser.

Tests: 1,001 run (desktop 605, shared player 150, shared 246), none failed. A fresh review found 15 problems; all are fixed.
No audio file was changed.

## Limits, and what was not checked

- **Nobody listened.** Playback was silent and local. The log has no dropout line, which does not prove clean sound.
- Only this PC, one screen, 125 % scaling. No other DPI, graphics card or Windows version.
- Not seen on screen: the update dialog, the close prompt, the "Your picture" file window, the wallpaper changing while Brio is
  open, title bar mode, reduced animation, and an original wallpaper Brio cannot read (it then uses Windows' own copy).
- Maximum Visual Quality makes the backgrounds at twice the size. Its memory was not measured.
- Own colours are chosen by hue; how strong and bright they are stays with the look, so text remains readable.
- Escape does not close the Accounts panel. It was so before, and is not changed here.
- The installer was not built.

## Proposed changelog (not published)

**BRIO Studio: your music, your atmosphere**

- Five new looks: Liquid Glass, Frosted Wallpaper, Atmosphere, Graphite and Porcelain, Brio's first light look.
  *Where to find it: Settings > Appearance > BRIO Studio*
- See a look live before you apply it, and make it yours: colours, brightness, frost, transparency, grain and accent. Every look
  remembers its own settings.
- Use your Windows wallpaper or any picture as Brio's background.
- Atmosphere follows the cover under your mouse, the album you opened, the song playing, or your own three colours.
- Looks melt into each other while your music, page and place in the list stay where they are.
- Refined and Original are still here, just as you left them.
