# Brio beta: install and update (draft, not published)

For the page that beta testers read. To fill in before use: the version, the links, and whether Google accounts are in the file.
The files come only from the releases page of `github.com/Dodzminic/Brio`. Compare the SHA-256 there if you want to be sure.

## Windows

1. Download the file that ends in `-windows-x64-setup.exe` and open it.
2. Windows may warn, because the installer has no paid certificate. Go on only if the file came from the page above.

**Update:** install the new file over the old one. Settings, playlists and music stay.

## Android

1. Download the `.apk` file and open it. Android asks once whether your browser may install apps.
2. **Did you have a test version of Brio?** Android cannot update it to this one. Save your playlists as files first, then remove it.

**Update:** Brio tells you about a new version. Do not remove the old one first.

## iPhone and iPad (iOS 16 or newer)

Apple does not let Brio be installed directly. A tool on your computer signs it with your own Apple account:

| Tool | Good to know |
| --- | --- |
| [Sideloadly](https://sideloadly.io) | Download the `-ios.ipa` file and drop it in |
| [AltStore](https://altstore.io) | Can renew Brio by itself while your computer is on the same Wi-Fi |

- With a free Apple account Brio opens for **7 days**. Then sign it again **over** the old one; your music stays.
- **Choose one tool and one Apple account, and stay with them.** Another tool or account can make a second Brio without your music.
- **Never delete Brio to update it.** That deletes the music inside it. Keep a copy of your music elsewhere.
- Give your Apple password only to a tool you trust. Brio never asks for it.

**Music:** in the Files app under "On My iPhone" > "Brio", or from your own Navidrome or OpenSubsonic server.

## What to expect

- Brio plays music that you own or host.
- YouTube on iPhone and iPad runs in YouTube's own player, only while you see it.
- "Lossless" means the file is lossless. What Bluetooth or a device does after that is shown in the Audio Pipeline as far as the system tells it.

## Reporting a fault

Say your device, its system version, Brio's version, what you pressed and what happened. Never send passwords or your server's address.
