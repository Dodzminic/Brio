# Uninstall errors, and Equalizer APO with Peace

25 Dec 2026, on `brio-refined` after 1.22.14. Not released. The installer script had not changed since the public 1.22.10, so what was found applies to it.

## Causes

**Uninstall: an installer defect, reproduced with the real app.** `Brio.exe` runs as two processes, and the launcher has no window. Windows' Restart
Manager cannot close a program without a window (error 351) and then closes neither. Uninstalling 1.22.10 with it open or in the tray:

- reported success and removed the entry from Installed apps, but left Brio running and 141 files behind;
- logged "access denied" (error 5) on Windows Installer's own backup files, `Config.Msi\*.rbf`, and asked for a restart.

**The user's exact message (error 1926, "Could not set file security") was not reproduced.** It names the same kind of file and the same error 5, so a running Brio
is the likely cause, not a proven one. Files owned by someone else, files without rights for SYSTEM, and a file held open by another program did not cause it on C:.
It needs a try on a real second drive.

**Equalizer: no defect found.** Shared mode opens an ordinary stream, with no raw or bypass option, and Brio writes no Windows audio or Equalizer APO setting.
In Exclusive mode Windows' effects are bypassed and other apps are silent while Brio plays, which looks like a broken equalizer. The app did not say so.

## Changes

- `Brio.exe --quit` asks the running copy to quit as the tray's Quit does, waits up to 10 seconds, and only then ends it. It touches only its own `Brio.exe`.
- The installer runs it before an update or uninstall (`Add-QuitFirst` in `harden-installer.ps1`), from this version on.
- The Exclusive explanation is under WASAPI Exclusive in Audio output, in Pure Mode while it plays that way, and as "System-wide effects" in the Audio Pipeline
  ("Bypassed" or "May apply"). Brio does not say that it found an equalizer.

Tried and rejected: removing the old version inside the update's own transaction, so a failed update could undo itself. Windows brought the files back but not
the entry in Installed apps, and later uninstalls left files behind. `REINSTALLMODE` in the package makes Windows refuse a per-user install.

## Tests

Throwaway products with their own names, IDs and folders on C:. The owner's Brio and settings were not touched.

| Case | Result |
|---|---|
| Install in a chosen folder; update without naming it | Same folder, one entry |
| Older version over a newer one | One entry |
| New version, in the tray: update, uninstall | Quit politely, 0 files left, no restart |
| 1.22.10-style version in the tray, updated | Works; the old copy runs until it is quit, and Windows wants a restart |
| 1.22.10-style broken uninstall, then the new version in the same folder, then uninstall | Clean; the user's own file kept |
| Update that fails halfway | **The old version is gone.** Install again; settings are kept |
| Exclusive on the Realtek speakers, seen from a second program | Held only while playing; free when paused, on Shared, after closing and after a forced end |
| Shared and Exclusive switched in mid-song | Worked both ways |
| Desktop tests | 721, no failures |

Not done: a real D: drive, an administrator install, an uninstall cut off by ending Windows Installer, clicking through Settings and Control Panel (the same
`msiexec /x` was run without windows), Equalizer APO and Peace (not installed here), a real DAC unplugged, and listening by ear.

## For a user whose uninstall failed

1. Restart the PC. That lets Windows finish and remove its own `Config.Msi` files. Do not delete that folder by hand.
2. Install the newest Brio in the same folder as before, for example `D:\Brio`.
3. To remove it, quit Brio from the tray first, then uninstall. Playlists, settings and music are kept.
4. If the error returns, run `msiexec /x <path to the .msi> /l*v "%TEMP%\brio.log"` and send the log. The setup file is an .exe, so ask for the .msi.

For Equalizer APO: turn WASAPI Exclusive and Pure Mode off in Brio. If it still does not work with Brio closed, Brio is not holding the device; open Equalizer APO's
Configurator and check that the output device is still ticked.
