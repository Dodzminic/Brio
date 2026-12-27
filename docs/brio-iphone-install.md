# Putting the Brio trial on your iPhone 11, from Windows

Nobody has tried these steps with Brio yet. They come from the makers' own pages, read on 28 December 2026.
**Everything with an Apple account is done by you.** It costs nothing.

## Know this first

- **It stops after 7 days.** Then it has to be signed again. That is Apple's rule for free accounts.
- **Three apps per device** at most, and AltStore itself is one of them.
- **You type an Apple account into a tool that is not Apple's.** AltStore says the password goes only to Apple. I cannot check that for you, so use a **spare Apple account**, not the one with your photos and payments.
- The iPhone needs **iOS 16 or later**. See Settings > General > About.
- Your music in Brio lives inside the app. **Deleting the app deletes those copies.** Keep the originals on the PC.

## 1. Get the file

1. On GitHub, open the finished "iPhone trial" run and download `Brio-iphone-trial-unsigned`. You have to be signed in. It is kept for 14 days.
2. Unzip it. Inside are the `.ipa`, its `.sha256` and `ipa-report.txt`.
3. Compare the checksum. Both lines must show the same number:

```powershell
Get-FileHash .\Brio-iphone-trial-unsigned.ipa
```

```powershell
Get-Content .\Brio-iphone-trial-unsigned.ipa.sha256
```

## 2. Prepare the PC (once)

1. Install **iTunes from the Microsoft Store**. AltStore no longer needs iCloud.
2. Get **AltServer for Windows** from `altstore.io`, unzip it, run `Setup.exe`.
3. Start AltServer with "Run as administrator". It sits beside the clock. Allow it on **private** networks only.

## 3. Prepare the iPhone (once)

1. Connect it with a cable, unlock it, tap **Trust**.
2. In iTunes sign in with the spare account and turn on **Wi-Fi sync** for the phone.
3. Click the AltServer icon > **Install AltStore** > your iPhone. Type the spare account there.
4. On the phone: Settings > General > **VPN & Device Management** (the name differs a little per version) > your account > **Trust**.
5. Settings > Privacy & Security > **Developer Mode** > on. The phone restarts; tap **Turn On** and enter your passcode.

## 4. Install Brio

1. Send the `.ipa` to the phone, for example through iCloud Drive or the cable, so that it shows in the **Files** app.
2. Open AltStore > **My Apps** > **+** and choose the file. PC and phone must be on the same Wi-Fi with AltServer running.
3. Open Brio.

**Every week:** AltStore > My Apps > **Refresh All**, with AltServer running on the same Wi-Fi. Your music stays when you refresh in time or install over it.

**If AltStore does not work:** Sideloadly (`sideloadly.io`) does the same from the PC alone. It wants iTunes **and** iCloud from Apple's website, not from the Store, and its source is not public.

## 5. Add music

- In Brio: **Add music**, choose files. Brio makes its own copy.
- Or in the Files app: On My iPhone > **Brio**, put files there, then pull the list down in Brio.
- MP3, M4A, AAC, FLAC, WAV, AIFF and CAF.

## 6. Please try

| Try | Good if |
| --- | --- |
| Play a song, lock the phone for 10 minutes | It goes on, also into the next song |
| Lock screen: pause, next, drag the time | All work, cover is right |
| Get a call or an alarm while playing | Stops, and comes back afterwards |
| Pull out headphones or switch off Bluetooth ones | It pauses, it does not play out loud |
| Tone: bass up on a loud song | Fuller, no crackle |
| Cassette deck for 15 minutes | Smooth, turned the right way, every key works; phone warm but not hot |
| Largest text size, and VoiceOver | Everything can be read and reached |
| A FLAC and an M4A of yours | Name, artist and cover are right |

If something is wrong: the step, the song's file type, the iOS version and a screenshot are enough.

## To remove it

Delete Brio and AltStore from the phone, turn Developer Mode off, uninstall AltServer. Then change the spare account's password.

Sources: AltStore (`faq.altstore.io`: Windows install, app IDs), Apple (`developer.apple.com/support/compare-memberships`), Expo's page on Developer Mode, `sideloadly.io`.
