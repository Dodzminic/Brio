# Uninstall errors, and Equalizer APO with Peace

25 Dec 2026, on `brio-refined` after 1.22.14. Not released. The installer script had not changed since the public 1.22.10, so what was found applies to it.

## Causes

**Uninstall: an installer defect, reproduced with the real app.** `Brio.exe` runs as two processes, and the launcher has no window. Windows' Restart
Manager cannot close a program without a window (error 351) and then closes neither. Uninstalling 1.22.10 with it open or in the tray:

- reported success and removed the entry from Installed apps, but left Brio running and 141 files behind;
- logged "access denied" (error 5) on Windows Installer's own backup files, `Config.Msi\*.rbf`, and asked for a restart.

**The user's exact message (error 1926, "Could not set file security"): reproduced on a second drive, and fixed in 1.22.16 (last section).** Tested on a temporary virtual D: drive
(NTFS, default permissions). It is separate from the defect above: it happens with Brio closed, on a plain uninstall, with the released installer and with 1.22.15.

- Brio installs per user, without administrator rights. When files are removed from a drive other than C:, Windows Installer tries to change the security of its backup files
  in `D:\Config.Msi` as that user and is refused (error 5). With full rights on Brio's folder the refusal becomes 1307, "may not be assigned as the owner", so it is
  about ownership and folder permissions do not help. On C: this error does not appear.
- It comes once per file (341 for Brio), each in a box with only an OK button. That is the "stuck at zero seconds". Brio's files and its entry are already gone by then.
- An update shows the same boxes, because it removes the old version. The update itself completes.
- The backup files stay in `D:\Config.Msi`, about 450 MB each time. Whether a restart clears them was not tested.
- Uninstalled as administrator, there were no errors.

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

Throwaway products with their own names, IDs and folders on C: and on the temporary D:. The owner's Brio and settings were not touched.

| Case | Result |
|---|---|
| Install in a chosen folder; update without naming it | Same folder, one entry |
| Older version over a newer one | One entry |
| New version, in the tray: update, uninstall | Quit politely, 0 files left, no restart |
| 1.22.10-style version in the tray, updated | Works; the old copy runs until it is quit, and Windows wants a restart |
| 1.22.10-style broken uninstall, then the new version in the same folder, then uninstall | Clean; the user's own file kept |
| D:, released and new installer, normal user: uninstall, update | Works, but error 1926 for every file |
| D:, installed as administrator, removed as a normal user | Works, but error 1926 for every file |
| D:, installed as a normal user, removed as administrator (released installer; new one with a small test app) | Clean, no errors |
| D:, message box ended as in Task Manager | Brio was already removed; it installs again |
| D:, uninstall killed halfway (small test app) | Entry gone, files left; install again, then uninstall as administrator: clean |
| Update that fails halfway | **The old version is gone.** Install again; settings are kept |
| Exclusive on the Realtek speakers, seen from a second program | Held only while playing; free when paused, on Shared, after closing and after a forced end |
| Shared and Exclusive switched in mid-song | Worked both ways |
| Desktop tests | 721, no failures |

Not done: a physical second drive, clicking through Settings and Control Panel (the same
`msiexec /x` was run without windows), Equalizer APO and Peace (not installed here), a real DAC unplugged, and listening by ear.

## For a user whose uninstall failed

1. If the message box is on screen, Brio is already removed. Press OK until it stops, or end that Windows Installer window.
2. Restart the PC. Do not delete `Config.Msi` by hand.
3. To use Brio again, install 1.22.16 or later once it is out. Until then, the default folder on C: avoids the error. Playlists, settings and music are kept.

For Equalizer APO: turn WASAPI Exclusive and Pure Mode off in Brio. If it still does not work with Brio closed, Brio is not holding the device; open Equalizer APO's
Configurator and check that the output device is still ticked.

## The fix for other drives (1.22.16)

The package now asks for administrator permission (`Add-AdminPrompt` in `harden-installer.ps1`). Brio is still installed for the current user only.
Tested with the full 1.22.15 app in throwaway installs, started by a normal user with real Windows prompts:

| Case | Result |
|---|---|
| D:, 1.22.10-style version updated | Same folder, one entry, no error 1926 |
| D:, uninstalled with Brio in the tray | Quit politely, 0 files left, no error 1926, nothing left in `D:\Config.Msi` |
| C:, update, install over itself, uninstall | Clean |
| C:, silent update and uninstall without rights | Work without a prompt, as before |

- Every install, update and uninstall with a window now shows a Windows prompt, with an unknown publisher because Brio is not signed. A user without administrator rights
  needs an administrator's password.
- Answering No, tried by the owner with the finished 1.22.16 over 1.22.11: setup says it was interrupted, and 1.22.11 stays installed with all its files.
- Not tested: a standard account with someone else's password, a physical second drive,
  a silent uninstall on D: (it gets no permission, so 1926 is expected there), and a completed install of the finished 1.22.16 file.
- Someone who already has an older version on D: should update rather than uninstall: the update is clean, the old uninstaller is not.

A damaged Brio that cannot start its Java shows the launcher's own error box when the installer runs `--quit`; the uninstall waits until that box is closed.
