# Brio on Android, phase 2: from the trial app to the real app

Approved by the owner on 2026-12-27. Work happens on branch `brio-mobile`. Nothing here is released.

## Rules that hold for every step

- The playback foundation of the Android app stays as it is. Looks and pages are added around it.
- Windows Brio keeps working the same. Code it shares with Android is moved, not rewritten, and all Windows tests run again.
- The default party server address, the backup format, the party protocol and the invite links do not change.
- No sound level is shown that was not measured. No output claim goes further than what Android reports.
- Credits to the projects Brio is built on stay, and Brio is named as a modified version (GPL-3.0).

## Steps

| # | Step | Done when |
|---|---|---|
| 1 | The two failing Android tests | both pass without being weakened |
| 2 | Brio name, icon, application id, own update source, signing setup | no screen offers a ReChord update; the app installs beside ReChord |
| 3 | One shared folder for lyrics, light and hardware | Windows and Android compile the same files; Windows tests pass |
| 4 | Lyrical 2.0, Atmosphere and Hardware in the real player | seen working with a real playing song on the emulator |
| 5 | Phone and tablet layouts | phone, tablet, both directions and split screen seen |
| 6 | Audio quality page, background play, interruptions | each case tried on the emulator |
| 7 | Party protocol check | an Android client and a second client share a room on a local server |
| 8 | Speed, memory, battery | measured before and after |
| 9 | All Android and Windows tests, report | results written down, open points listed |

## What an emulator cannot show

Real speed, heat and battery, real sound output, USB sound devices, Bluetooth, phone calls on a real line, and how a maker's
own Android version treats background apps. These stay open until a physical tablet or phone has been used.
