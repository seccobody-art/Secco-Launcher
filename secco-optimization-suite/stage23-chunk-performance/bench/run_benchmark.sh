#!/usr/bin/env bash
# Stage 23 JVM harness runner. Run from secco-optimization-suite/.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
HERE="$ROOT/stage23-chunk-performance/bench"
cd "$ROOT"

./gradlew -q :versions:v1_21_11:build -I "$HERE/printTestClasspath.gradle" --console=plain >/dev/null
./gradlew -q :versions:v1_21_11:printStage23Classpath -I "$HERE/printTestClasspath.gradle" --console=plain \
  > "$HERE/cp_raw.txt"
CP="$(sed -n 's/.*STAGE23_CP_START:\(.*\):STAGE23_CP_END.*/\1/p' "$HERE/cp_raw.txt")"
rm -f "$HERE/cp_raw.txt"

mkdir -p "$HERE/harness-classes"
javac -proc:none -cp "$CP" -d "$HERE/harness-classes" "$HERE/ChunkOcclusionBenchmark.java"
java -cp "$HERE/harness-classes:$CP" ChunkOcclusionBenchmark "${1:-200}" "${2:-1200}" "${3:-5}"
