#!/bin/sh
# Atomic history tests: UndoBuffer pop/cancel round-trips (pure data, real classes).
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
: "${PNX_JAR:?Set PNX_JAR to the PNX server JAR}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$(pwd)/$PNX_JAR";; esac
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
javac --release 21 -encoding UTF-8 -cp "$PNX_JAR" -d "$build_dir" \
  src/main/java/fr/fastedit/math/Vec3.java \
  src/main/java/fr/fastedit/edit/BlockChange.java \
  src/main/java/fr/fastedit/edit/UndoBuffer.java \
  tests/fr/fastedit/edit/UndoBufferCancelTest.java
java -cp "$PNX_JAR:$build_dir" fr.fastedit.edit.UndoBufferCancelTest
