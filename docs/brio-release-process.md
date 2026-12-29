# Releasing Brio: Windows, Android, iPhone and iPad

One release on GitHub holds all three files. Nobody but the owner publishes. **Never publish a release with only one of them:** each
app looks at the releases for its own file and ignores the rest, but a listener who opens the page expects all.

| File on the release | From | Who reads the name |
| --- | --- | --- |
| `Brio-<v>-windows-x64-setup.exe` | this PC | Brio for Windows: ends in `-windows-x64-setup.exe` |
| `Brio-<v>.apk` | this PC, with the owner's key | Brio for Android: begins with `Brio-`, ends in `.apk` |
| `Brio-<v>-ios.ipa` | GitHub's Mac, unsigned | the AltStore source: ends in `-ios.ipa` |
| `Brio-<v>-SHA256.txt` | the command in step 4 | people |

`<v>` is the same for all, three numbers such as `1.24.0`; the tag is `v1.24.0`.

## 1. One number

| Platform | Where |
| --- | --- |
| Windows | `desktopVersionCode` in `desktopApp/build.gradle.kts` (see `DESKTOP_RELEASES.md`) |
| Android | `versionName` and a higher `versionCode` in `app/build.gradle.kts` |
| iPhone | `MARKETING_VERSION` in `iosApp/project.yml`; the build number is GitHub's run number |

Never change: Android's application id and key (`brio-android-signing.md`), Windows' `upgradeUuid`, and the iPhone's
`io.github.dodzminic.brio`. Another one would be another app to the phone: it would stand beside the old one, without the music
and settings. The first test builds (0.2.0, 0.3.0 up to build 11) had `.trial` at the end; `iosApp/check-ipa.sh` refuses every ID but the final one.

## 2. Build

```powershell
./gradlew :desktopApp:packageExe
```

```powershell
./gradlew :app:assembleProdRelease "-Pbitchord.bundleWear=false"
```

Then check who signed the APK: `node distribution/android/check-apk.mjs FILE.apk` ([signing](brio-android-signing.md)). Only a file it calls good goes out.

The IPA: push a tag `ios-trial-<number>` and download `Brio-iphone-trial-unsigned` from the run. Nothing is published by that.

## 3. Test these very files

Install the three files over the versions people have, not fresh. The iPhone's list is in `brio-iphone-install.md`. What was not tested is not published.

## 4. Names and checksums

Rename the files as in the table, put them in one folder, open PowerShell there and set the version in both places:

```powershell
Get-ChildItem Brio-1.24.0* -Exclude *.txt | ForEach-Object { "$((Get-FileHash $_).Hash.ToLower())  $($_.Name)" } | Set-Content Brio-1.24.0-SHA256.txt -Encoding ascii
```

## 5. Publish (owner only)

1. Merge into `main`, tag, push. The release's text is shown in AltStore too, so write it for listeners.
2. On GitHub: **Draft a new release**, choose the tag, add the four files. Look at it, then **Publish**.
3. `Desktop release (Windows)` then builds the installer again and adds it as `Brio-<v>.exe`. It is not the file you tested: delete it from the release, or switch that workflow off under Actions first.
4. `AltStore source` reads the IPA on the release, compares its checksum and writes `apps.json`. Look at it under Actions > the run > `altstore-source`.

## 6. The AltStore source

It is **not public**. When you want it to be:

1. On GitHub: Settings > Secrets and variables > Actions > **Variables** > new variable `ALTSTORE_PUBLISH` with the value `true`.
2. Actions > **AltStore source** > Run workflow > the release's tag. It makes the branch `altstore-source`. Later releases update it by themselves.
3. On the iPhone: AltStore > **Sources** > **+** and enter

```
https://raw.githubusercontent.com/Dodzminic/Brio/altstore-source/apps.json
```

4. Install Brio from there on your own phone before you tell anybody. AltStore refuses an app whose identifier, version or permissions differ from its source; Brio's are read from the IPA itself for that reason.

To withdraw it, delete the branch `altstore-source` and the variable. Installed copies go on working.

Every listener signs Brio with their own Apple account. A free one lasts 7 days, then AltStore has to refresh it.

To make the source by hand from any IPA, for example to look at it:

```powershell
node distribution/altstore/source.mjs Brio-1.24.0-ios.ipa --url https://github.com/Dodzminic/Brio/releases/download/v1.24.0/Brio-1.24.0-ios.ipa --notes notes.txt --files https://raw.githubusercontent.com/Dodzminic/Brio/altstore-source --out apps.json
```

## If something is wrong after publishing

- **Windows or Android:** remove the file from the release, then publish a higher number. Marking it as a pre-release does not help: both apps read those too.
- **iPhone:** remove the version from `apps.json` on the branch `altstore-source`. A phone never goes back to a lower version by itself.
