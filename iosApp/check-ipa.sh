#!/bin/bash
# check-ipa.sh <file.ipa>: on a Mac, looks inside the unsigned IPA, stops at the first thing that is wrong, writes its SHA-256 beside it.
set -euo pipefail
ipa="$1"; room="$(mktemp -d)"; trap 'rm -rf "$room"' EXIT
wrong() { echo "WRONG: $1"; exit 1; }
unzip -q "$ipa" -d "$room"
[ "$(ls "$room")" = Payload ] && [ "$(ls "$room/Payload")" = Brio.app ] || wrong "an IPA holds Payload/Brio.app and nothing else"
app="$room/Payload/Brio.app"; plist() { /usr/libexec/PlistBuddy -c "Print $1" "$app/Info.plist"; }

echo "Name        $(plist :CFBundleDisplayName) $(plist :CFBundleShortVersionString) ($(plist :CFBundleVersion)), $(plist :CFBundleIdentifier)"
[ "$(plist :CFBundleIdentifier)" = io.github.dodzminic.brio ] || wrong "to a phone this would be another app than Brio"
[ "$(plist :MinimumOSVersion)" = 16.0 ] || wrong "it has to run from iOS 16.0"
echo "Needs       iOS $(plist :MinimumOSVersion) or later"
[ "$(lipo -archs "$app/Brio")" = arm64 ] || wrong "not for arm64 alone"
echo "Processor   arm64"
plist :UIBackgroundModes:0 | grep -qx audio || wrong "music would stop in the background"
[ ! -e "$app/embedded.mobileprovision" ] && [ ! -e "$app/_CodeSignature" ] || wrong "somebody's signature is in it"
! codesign -dv "$app" 2>&1 | grep -q 'Authority\|TeamIdentifier=[A-Z0-9]' || wrong "signed with somebody's certificate"
echo "Signature   none"
google="$(plist :BrioGoogleClientID)"
[[ -z "$google" || "$google" =~ ^[0-9]+-[a-z0-9]+\.apps\.googleusercontent\.com$ ]] || wrong "that is no Google app number: $google"
echo "Google      ${google:-not set up, nobody can sign in}"

for file in fonts/inter_regular.ttf fonts/anton.ttf Inter-OFL.txt LICENSE NOTICE Assets.car signature/deck/index.txt compose-resources/composeResources/com.music.bitchord.sharedui.resources/values/strings.commonMain.cvr; do
  [ -s "$app/$file" ] || wrong "$file is missing"
done
[ ! -e "$app/signature/console" ] || wrong "the PC's console pictures are in it"
echo "Inside      fonts, licences, $(find "$app/signature" -name '*.webp' | wc -l | tr -d ' ') pictures"

echo "Links with"
otool -L "$app/Brio" | tail -n +2 | awk '{print "            " $1}'
! otool -L "$app/Brio" | tail -n +2 | grep -vE '^\s+(/System/Library/|/usr/lib/|@rpath/libswift)' || wrong "it needs a library that no iPhone has"
[ ! -d "$app/Frameworks" ] || ls "$app/Frameworks"

strings -a "$app/Brio" > "$room/words"
for word in 'Brio Test - Tone' 'music.example/rest' 'brioTestConfiguration' 'BEGIN PRIVATE KEY'; do ! grep -qF -- "$word" "$room/words" || wrong "'$word' is in the program"; done
echo "Clean       no test tones, no private key"
echo "Web names it holds"
{ grep -oE 'https?://[A-Za-z0-9.-]+' "$room/words" || true; } | sort -u | sed 's/^/            /'
echo "Size        $(du -h "$ipa" | cut -f1 | tr -d ' ') packed, $(du -sh "$app" | cut -f1 | tr -d ' ') on the phone"
(cd "$(dirname "$ipa")" && shasum -a 256 "$(basename "$ipa")" | tee "$(basename "$ipa").sha256")
