#!/usr/bin/env bash
# Writes the list of classes Brio loads while starting (DesktopStartupClasses). Run it after large updates:
#   startup-classes.sh <jars dir> <new profile dir>
set -e
here="$(cd "$(dirname "$0")" && pwd)"; H="$2"; mkdir -p "$H"
bash "$here/brio.sh" start "$1" "$H" "-Xlog:class+load=info:file=$(cygpath -m "$H")/load.log"; bash "$here/brio.sh" stop "$H"
# Generated classes have no file to load; the measuring driver's own are not Brio's.
perl -ne 'if (/\] (\S+) source: (file:|jrt:)/) { my $n = $1; print "$n\n" unless $n =~ /Lambda|\$\$|^Perf|0x|Proxy/ }' "$H/load.log" > "$here/../../desktopApp/src/main/resources/startup-classes.txt"
wc -l "$here/../../desktopApp/src/main/resources/startup-classes.txt"
