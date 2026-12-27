# Signing Brio for Android

Android only installs an update when it is signed with the same key as the app it replaces. So Brio needs one key, made
once, kept for good, and known only to the owner. **No key exists yet and none was made for you.** Until then every build
is signed with a throwaway test key, and a test build can never be updated to a real release: it has to be removed first.

## Make the key (once, by the owner)

Run this in the project folder. It asks for a password: choose a long one and keep it in your password manager.

```powershell
keytool -genkeypair -v -keystore brio-android.jks -alias brio -keyalg RSA -keysize 4096 -validity 10000 -storetype PKCS12
```

1. Copy `keystore.properties.example` to `keystore.properties` and fill in both passwords (the same one for this kind of file).
2. Keep a copy of `brio-android.jks` and its password in two safe places that are not this PC. If they are lost, nobody who
   has Brio can ever update it. If they leak, somebody else can make updates that look like yours.
3. Check that git does not see them. This must print both names:

```powershell
git check-ignore keystore.properties brio-android.jks
```

## Build a signed release

```powershell
./gradlew :app:assembleProdRelease "-Pbitchord.bundleWear=false"
```

The files are in `app/build/outputs/apk/prod/release`. To see who signed one, use `apksigner verify --print-certs` from the
Android build tools, and write down the SHA-256 line: it is not secret, and it proves later that a file is really yours.

## Names that can never change after the first release

- Application id: `io.github.dodzminic.brio` (test builds: `io.github.dodzminic.brio.preview`).
- The signing key.

## How updates are found

Brio for Android looks at `github.com/Dodzminic/Brio/releases` once per start. It only offers a release that is newer **and**
holds a file whose name starts with `Brio-` and ends with `.apk`, for example `Brio-1.24.0.apk`, or `Brio-1.24.0_arm64-v8a.apk`
for one kind of processor. A release with only the Windows installer is ignored. The size and SHA-256 that GitHub publishes
are checked, the application id is checked, and Android itself checks the signature.

## Not working until the owner sets it up

Backing up to Google Drive needs Brio to be registered (free) in a Google Cloud project with the application id and the
SHA-256 of the key. ReChord's registration does not count for Brio. Saving a backup to a file works without it.
