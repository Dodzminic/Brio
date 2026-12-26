# Brio v1.22.24

A whole new look, five workspaces in one app, music machines that really play, folders for your downloads, and much deeper control of your sound.

## Please read before you update

- **Windows now asks for permission** when you install, update or uninstall Brio, and shows an unknown publisher. That is expected: without it, removing Brio from a drive other than C: could end in hundreds of error messages.
- **Quit Brio first**, from its icon beside the clock.
- **Is Brio on another drive, such as D:?** Update it. Do not uninstall the old version first.
- **Module sources no longer work.** They sent program code to your PC to run, and Brio no longer runs code from any server. Your entry stays in the list until you remove it. Add-ons are not affected.

## New

- **A new look.** Refined is a calmer, tidier Brio, from Home to the smallest menu. The Original look is still there.
  - *Where to find it:* **Settings → Appearance → Brio Studio**
- **Five more looks.** Liquid Glass, Frosted Wallpaper, Atmosphere, Graphite and Porcelain, Brio's first light look. See one live before you choose it.
  - *Where to find it:* **Settings → Appearance → Brio Studio**
- **Five workspaces.** Click the Brio logo to switch between Brio, Studio, Metadata, Resolve and Reference. Your music keeps playing. **Manage Workspaces** in the same list changes their order or hides the ones you do not use.
  - *Where to find it:* the logo at the top of the sidebar
- **Signature machines.** A cassette deck, a reel-to-reel, a turntable and a boombox, with parts that turn while your music plays. Choose the machine, its finish and the skin of your tape or record.
  - *Where to find it:* **Settings → Appearance → Player style**
- **Covers and details inside your downloads.** New downloads carry their title, artist, album and cover in the file itself, so other players can show them.
- **Folders for your downloads.** Playlists and albums get a folder of their own, with a playlist file other players can open. Choose complete folders, or save space by keeping each song once. Songs you already have are used instead of downloaded again.
  - *Where to find it:* **Settings → Downloads**
- **Look after your music files.** Brio Metadata shows how healthy your library is, repairs missing details and covers, edits whole albums and lyrics, finds duplicates and tidies files into folders. You see every change first and can undo it afterwards.
  - *Where to find it:* click the logo, then **Brio Metadata**
- **Find the right copy of a song.** Paste a link into Brio Resolve, and it shows which of your sources have that recording.
  - *Where to find it:* click the logo, then **Brio Resolve**
- **Know exactly which recording you have.** Brio looks up your songs, tells studio, live, acoustic and other versions apart, and explains why it thinks so. You decide what is right.
  - *Where to find it:* click the logo, then **Brio Resolve → Identify Music**
- **Brio Connect.** All your music sources in one place: see which ones answer, test them, change their order, and read in plain words what is wrong when one does not work.
  - *Where to find it:* **Settings → Brio Connect**
- **Your own music server (new, optional).** If you run Navidrome, or another server that speaks OpenSubsonic, Brio can play your original files from it.
  - *Where to find it:* **Settings → Brio Connect → Personal music sources**
- **Brio Reference.** The audio pipeline, equalizer, output, analysis and device details together in one place.
  - *Where to find it:* click the logo, then **Brio Reference**
- **Three equalizers to look at.** Modern, Analog, and the Signature Console with meters, faders and a spectrum measured from your music. Use ten bands or up to 20 filters of your own, compare two settings with A and B, or bring in an AutoEq tuning.
  - *Where to find it:* click the logo, then **Brio Reference → Equalizer**
- **Presets and profiles.** 15 ready-made presets, your own, and profiles that change all your sound settings at once.
  - *Where to find it:* **Brio Reference → Equalizer**, or **Brio Reference → Sound**
- **Pure Mode.** Leaves out the equalizer and every other effect. Your settings come back when you turn it off.
  - *Where to find it:* **Settings → Audio → Pure Mode**
- **See what happens to your sound.** Follow it step by step from the file to your device, with a Fidelity score that explains itself.
  - *Where to find it:* the quality badge in the full player
- **Crossfeed for headphones**, and your own impulse responses.
  - *Where to find it:* **Settings → Audio → Equalizer and DSP**
- **Audio analysis.** Live spectrum and levels, plus the waveform and loudness of songs on your PC.
  - *Where to find it:* **Settings → Audio → Audio analysis**
- **Albums without gaps** for the music on your PC, and cue sheets shown as separate songs.
  - *Where to find it:* **Local Music**
- **Use less data.** Prefer CD quality to Hi-Res, stop looking for better copies, or set a lower quality for connections that Windows counts as metered.
  - *Where to find it:* **Settings → Brio Connect**

## Improvements & Fixes

- **DSD128 and higher now play.** Brio turns DSD into PCM at a rate your device accepts, and tells you which one.
- **Lighter and quicker.** In our tests Brio opened about half a second sooner than 1.22.10 and used far less of the processor. You can also choose how much it animates.
  - *Where to find it:* **Settings → Appearance → Performance**
- **A better copy is checked first.** Brio opens it and measures its real quality before changing to it.
- **Sources that refuse are left in peace**, and Brio carries on with the others.
- **Picking a song just as another ends** now always plays the song you picked.
- **Hide volume bar** now works in every full player.
- **Menus in the queue** open beside the song you clicked.
- **Uninstalling and updating work properly.** From this version on, Brio closes itself first, even from the tray, and leaves no program files behind.
- **WASAPI Exclusive explains itself.** It bypasses Windows' own effects, including Equalizer APO and Peace. Use Shared mode if you want to keep them.
- **Albums are named correctly** when a file lists its album artist first.
- **Better mixes from Automix**, which now measures songs correctly.
- **Large playlists** can be deleted without Brio freezing.
- **Your saved sources are safer**, and covers are not downloaded twice when your music is scanned again.
- **Audio quality and your sources** moved from Audio to Brio Connect. Your choices are kept.

## Experimental

- **DSD over PCM (DoP)** is off by default and **not yet verified with a real DAC**. Only turn it on if your DAC's manual says it supports DoP, and turn your volume down first: a device that does not read it plays loud hiss.
  - *Where to find it:* **Settings → Audio → Advanced audio settings → DSD output**
- **Your own music server** (Navidrome and others that speak OpenSubsonic) is new, and has so far only been tried with test servers, not a real one.
- **Custom add-ons** depend on whoever runs them. A server can refuse Brio or go offline; Brio then says so and plays from your other sources.

## Not tested yet

This version was tested on one Windows 11 PC. These have not been verified yet, so please report what you find:

- USB DACs: bit-perfect output, WASAPI Exclusive above 48 kHz, and DSD
- Bluetooth headphones and speakers
- Windows 10, and PCs with 4 or 8 GB of memory
- Brio together with Equalizer APO or Peace

## Install

Download and run **Brio-1.22.24-windows-x64-setup.exe** to update your existing installation. Your playlists, downloads and settings are kept. To check your download, compare it with **Brio-1.22.24-SHA256.txt**.
