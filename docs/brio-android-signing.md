# Signing Brio for Android

Android only installs an update when it is signed with the same key as the app it replaces. So Brio needs one key, made
once, kept for good, and known only to the owner. **No key exists yet and none was made for you.** Until then every build
is signed with a throwaway test key, and a test build can never be updated to a real release: it has to be removed first.

## Make the key (once, by the owner)

The key lives in a folder of its own, outside the project, so that no clean-up of the project can take it along. Three steps:

```powershell
New-Item -ItemType Directory -Force "$HOME\Documents\Brio-key"
```

```powershell
keytool -genkeypair -keystore "$HOME\Documents\Brio-key\brio-android.jks" -alias brio -keyalg RSA -keysize 4096 -validity 10000 -storetype PKCS12 -dname "CN=Brio"
```

It asks for a password: choose a long one and keep it in your password manager. Nothing is shown while you type. `CN=Brio` is the name
that everybody can read in the app; leave it, so that your own name does not stand there.

```powershell
Copy-Item keystore.properties.example keystore.properties; notepad keystore.properties
```

1. In that file write the whole path of the key behind `storeFile=`, **with `/` and not `\`**, and the same password in both places. Do this in the folder that the Android release is built from.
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

The files are in `app/build/outputs/apk/prod/release`. **Check every one before it is published:**

```powershell
node distribution/android/check-apk.mjs app/build/outputs/apk/prod/release/FILE.apk
```

It refuses a file that is unsigned, signed with Android's test key, a test build, or not Brio. The first good one prints the SHA-256 of
your key. That line is not secret: write it into `distribution/android/key-sha256.txt`, and any other key is refused from then on.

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
