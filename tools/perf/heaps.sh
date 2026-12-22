#!/usr/bin/env bash
# Development only: builds the heap reporter, loads it into a running Brio and prints the report. Use: tools/perf/heaps.sh <pid>
set -e
here="$(cd "$(dirname "$0")" && pwd)"; out="${TMPDIR:-/tmp}/brio-heaps"; mkdir -p "$out"
jna="$(find ~/.gradle/caches/modules-2 -name 'jna-5.1*.jar' | head -1)"
if [ ! -f "$out/report-agent.jar" ] || [ "$here/NativeHeapReport.java" -nt "$out/report-agent.jar" ]; then
  rm -rf "$out/classes"; mkdir -p "$out/classes"
  javac -d "$(cygpath -w "$out/classes")" -cp "$(cygpath -w "$jna")" "$(cygpath -w "$here/NativeHeapReport.java")"
  echo 'Agent-Class: NativeHeapReport' > "$out/manifest"
  jar cfm "$(cygpath -w "$out/report-agent.jar")" "$(cygpath -w "$out/manifest")" -C "$(cygpath -w "$out/classes")" .
fi
report="$out/report-$1.txt"; rm -f "$report"
jcmd "$1" JVMTI.agent_load "$(cygpath -m "$out/report-agent.jar")" "$(cygpath -m "$report")" > "$out/load.txt" 2>&1 || cat "$out/load.txt"
for _ in $(seq 16); do grep -q '^done' "$report" 2>/dev/null && break; sleep 0.5; done
cat "$report" || cat "$out/load.txt"
