#!/usr/bin/env bash
# The repeatable session used for before/after numbers, about three minutes, silent:
#   session.sh <jars dir> <new profile dir> <music dir> <long track dir> [java options]
here="$(cd "$(dirname "$0")" && pwd)"; cd "$here"; jars="$1"; H="$2"; music="$3"; long="$4"; shift 4
rm -rf "$H"; mkdir -p "$H"; printf '/com.music.rechord.desktop|volume=0.0\n/com.music.rechord.desktop|local_music_folders=%s\n' "$(cygpath -m "$music")" > "$H/prefs.properties"
[ -n "$BRIO_PREFS" ] && printf "$BRIO_PREFS" >> "$H/prefs.properties"
bash brio.sh start "$jars" "$H" "$@"
d() { bash brio.sh do "$H" "$@" | grep -E "FAILED" ; true; }
m() { bash brio.sh do "$H" "frames 4000" mem | cut -d'>' -f2- | cut -c1-230; bash one.sh "$H" 5 "$1" "$H/numbers.csv"; }
d "wait 12000"; m "1 Home, nothing playing"
for p in Explore Radio Library "Local Music" Settings Home Explore Library "Local Music" Library; do d "click $p" "wait 1800"; done; m "2 after ten pages"
d "play $(cygpath -m "$long")" "wait 4000"; m "3 playing, on Library"
d minimize "wait 2500"; m "4 playing, minimized"
d restore "wait 1500" "click Open the full player" "wait 4000"; m "5 full player, Classic"
for s in VINYL POSTER TURNTABLE PULSE CASSETTE REEL_TO_REEL; do d "style $s" "wait 3500"; echo "$s"; bash brio.sh do "$H" "frames 2500" | cut -d'>' -f2- | cut -c1-200; done; m "6 full player, Reel-to-Reel"
d "style CLASSIC" "play $(cygpath -m "$music")" "wait 3000"; for _ in $(seq 20); do d "key RIGHT ctrl" "wait 700"; done; m "7 after 20 skips"
d "key SPACE" "key ESCAPE" "wait 1500" "click Library" "wait 25000"; m "8 paused, settled"
bash brio.sh stop "$H"
