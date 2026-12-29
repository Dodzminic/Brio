# Putting Brio on your iPhone 11, from Windows

**Sideloadly worked:** the owner installed 0.2.0 with it on an iPhone 11 Pro Max with iOS 27.2.1 on 28 December 2026. The AltStore steps come from its makers' pages and were not tried with Brio yet.
**Everything with an Apple account is done by you.** It costs nothing.

## Know this first

- **It stops after 7 days.** Then it has to be signed again. That is Apple's rule for free accounts.
- **Three apps per device** at most, and AltStore itself is one of them.
- **You type an Apple account into a tool that is not Apple's.** AltStore says the password goes only to Apple. I cannot check that for you, so use a **spare Apple account**, not the one with your photos and payments.
- The iPhone needs **iOS 16 or later**. See Settings > General > About.
- Your music in Brio lives inside the app. **Deleting the app deletes those copies.** Keep the originals on the PC.

## 1. Get the file

On this PC the version that works on your iPhone is kept in `Brio-ios/iosApp/build/keep-0.2.0`; go to step 3. Elsewhere:

1. On GitHub, open [the finished run](https://github.com/Dodzminic/Brio/actions/runs/52286729396) and download `Brio-iphone-trial-unsigned`. You have to be signed in. It is kept for 14 days.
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

**From 0.2.0 or 0.3.0 (11) to a later one:** see "Moving to the final app" below. Later versions install over each other and keep the music.

**Every week:** AltStore > My Apps > **Refresh All**, with AltServer running on the same Wi-Fi. Your music stays when you refresh in time or install over it.

**If AltStore does not work:** Sideloadly (`sideloadly.io`) does the same from the PC alone. It wants iTunes **and** iCloud from Apple's website, not from the Store, and its source is not public.

### Moving to the final app

The builds up to 0.3.0 (11) carry the ID `io.github.dodzminic.brio.trial`. From the next build on it is `io.github.dodzminic.brio`, for good. To the iPhone that is **another app**: it stands beside the old one, with the same name and icon, and starts empty.

1. **Leave the old app where it is.** Deleting it deletes the music inside it.
2. In the old app, save each playlist as a file: open it and press the share key ("Save as a playlist file"). 0.2.0 does not have that key; install 0.3.0 (11) over it first.
3. Install the new one with the **same tool and the same Apple account** as before. For a while Brio takes two of your three places.
4. In the Files app the two folders are both called Brio. Copy your music and the playlist files from the one that has them to the empty one. Copy, do not move.
5. Open the new Brio, wait until the songs are there, then import the playlists.
6. Set up again: private server, Google account, equalizer, Studio, own scenes. Favourites and history do not come along.
7. Compare the number of songs in both. Only then delete the old app.

**Way back:** the old app goes on working beside the new one as long as it is signed again every week.

## 5. Add music

- In Brio: **Local Music**, then **+** for songs or the folder key for a whole folder. Brio makes its own copies.
- Or in the Files app: On My iPhone > **Brio**, put files there. Brio finds them when it opens.
- MP3, M4A, AAC, FLAC, WAV, AIFF and CAF. Lyrics in the file, or an `.lrc` of the same name beside it, are read too.
- **Your own Navidrome server:** Library > Private server. Only `https://` addresses.
- **Playlists of another player:** Library > Import playlist, an `.m3u` or `.m3u8` file. The songs have to be on the iPhone.
- **Google account:** needs a one-time step of yours first, see [brio-google-signin.md](brio-google-signin.md).

## 6. Please try

| Try | Good if |
| --- | --- |
| Play a song, lock the phone for 10 minutes | It goes on, also into the next song |
| Two songs of one record that run into each other | No gap between them |
| Lock screen: pause, next, drag the time | All work, cover is right |
| Get a call or an alarm while playing | Stops, and comes back afterwards |
| Pull out headphones or switch off Bluetooth ones | It pauses, it does not play out loud |
| Close Brio and open it again | Same song, same queue, waiting for Play |
| Bass up on a loud song; then your own tuning in Parametric | Fuller, no crackle, no click when it changes |
| Change the player several times while a song plays | The music never stops or jumps |
| Each of the four whole machines for 5 minutes | Smooth, every key works; phone warm but not hot |
| Atmosphere, full screen, 15 minutes | Smooth; look at the battery before and after |
| Lyrics of a song you know, with word timing | Words light up when they are sung |
| The quality mark in the player | The six steps say what you know about the file and your headphones |
| A USB DAC, if you have one | It plays; the pipeline names it and claims nothing more |
| Listen together with Brio on the PC | Same song in step. Both need the song: iPhone from its own files |
| Turn the phone on its side on every page | Nothing under the notch or cut off |
| Largest text size, and VoiceOver | Everything can be read and reached |
| A FLAC and an M4A of yours | Name, artist and cover are right |

If something is wrong: the step, the song's file type, the iOS version and a screenshot are enough.

## To remove it

Delete Brio and AltStore from the phone, turn Developer Mode off, uninstall AltServer. Then change the spare account's password.

Sources: AltStore (`faq.altstore.io`: Windows install, app IDs), Apple (`developer.apple.com/support/compare-memberships`), Expo's page on Developer Mode, `sideloadly.io`.
