#!/usr/bin/env bash
# One line of numbers for the copy in <profile>: one.sh <profile> <seconds> "<label>" <csv>
here="$(cd "$(dirname "$0")" && pwd)"
powershell -NoProfile -ExecutionPolicy Bypass -File "$(cygpath -w "$here/measure.ps1")" -ProcessId "$(cat "$1/pid")" -Seconds "$2" -Label "$3" -Csv "$(cygpath -w "$4")" | grep -vE "^\s*$|Time |Seconds" | awk -F: '{gsub(/ +/,"",$1); gsub(/^ /,"",$2); printf "%s=%s; ",$1,$2} END{print ""}'
