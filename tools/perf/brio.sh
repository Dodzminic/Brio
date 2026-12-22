#!/usr/bin/env bash
# Runs a copy of Brio on its own empty profile (own settings, caches and log; volume 0) and drives it for measuring.
#   brio.sh jars <dir>                    keep the jars of the current build in <dir>, to compare builds later
#   brio.sh start <dir> <profile> [java options]   start those jars; prints the process id
#   brio.sh do <profile> "<command>"...   run driver commands one after the other and print the answers (see PerfDriver.java)
#   brio.sh stop <profile>
set -e
here="$(cd "$(dirname "$0")" && pwd)"; root="$here/../.."; m() { cygpath -m "$1"; }
case "$1" in
jars) mkdir -p "$2"; cp "$root/desktopApp/build/libs/desktopApp.jar" "$root/sharedUi/build/libs/sharedUi-jvm.jar" "$root/shared/build/libs/shared-jvm.jar" "$2/"; ls -la "$2";;
start) jars="$2"; home="$3"; shift 3; mkdir -p "$home"
  if [ ! -f "$home/driver.jar" ] || [ "$here/PerfDriver.java" -nt "$home/driver.jar" ]; then rm -rf "$home/classes"; mkdir -p "$home/classes"
    javac -d "$(m "$home/classes")" "$(m "$here/PerfDriver.java")" "$(m "$here/PerfPreferences.java")"
    printf 'Premain-Class: PerfDriver\n' > "$home/manifest"; jar cfm "$(m "$home/driver.jar")" "$(m "$home/manifest")" -C "$(m "$home/classes")" .; fi
  # Every library of the build, with the three app jars taken from <dir>.
  libs="$(tr ';' '\n' < "$jars/classpath.txt" | grep -vE '(desktopApp|sharedUi-jvm|shared-jvm)\.jar$' | tr '\n' ';')"
  printf -- '-cp\n"%s"\n' "$(m "$home/driver.jar");$(m "$jars/desktopApp.jar");$(m "$jars/sharedUi-jvm.jar");$(m "$jars/shared-jvm.jar");${libs//\\//}" > "$home/cp.txt"
  opts="${BRIO_JVM:--XX:+UseG1GC -XX:G1PeriodicGCInterval=20000 -XX:G1PeriodicGCSystemLoadThreshold=0 -Xms48m -XX:MinHeapFreeRatio=15 -XX:MaxHeapFreeRatio=35 -Xmx512m}"
  : > "$home/answers"
  XDG_STATE_HOME= XDG_CACHE_HOME= nohup java "$@" $opts -Dbitchord.version=9.9.9 -Dcompose.application.configure.swing.globals=true \
    -Duser.home="$(m "$home")" -Dbrio.perf.home="$(m "$home")" -Djava.util.prefs.PreferencesFactory=PerfPreferences \
    -javaagent:"$(m "$home/driver.jar")" @"$(m "$home/cp.txt")" com.music.bitchord.desktop.MainKt > "$home/console.txt" 2>&1 < /dev/null &
  for _ in $(seq 60); do grep -q '^window' "$home/answers" && break; sleep 0.5; done; cat "$home/answers"
  jcmd -l | grep -v grep | while read -r pid name; do jcmd "$pid" VM.command_line 2>/dev/null | grep -q "brio.perf.home=$(m "$home") " && echo "$pid" > "$home/pid"; done || true
  echo "pid $(cat "$home/pid")";;
do) home="$2"; shift 2; for c in "$@"; do before=$(grep -c . "$home/commands" || true); echo "$c" >> "$home/commands"; n=$((before + 1))
    for _ in $(seq 400); do grep -q "^$n " "$home/answers" && break; sleep 0.1; done; sed -n "/^$n /,\$p" "$home/answers"; done;;
stop) echo quit >> "$2/commands"; sleep 1;;
esac
