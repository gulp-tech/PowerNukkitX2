#!/bin/sh
# Command-map conflict test: FastEdit must own //fill despite the core vanilla /fill.
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
: "${PNX_JAR:?Set PNX_JAR to the PNX server JAR}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$(pwd)/$PNX_JAR";; esac
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
javac --release 21 -encoding UTF-8 -cp "$PNX_JAR" -d "$build_dir" \
  tests/fr/fastedit/command/CmdMapReplaceTest.java
java -cp "$PNX_JAR:$build_dir" fr.fastedit.command.CmdMapReplaceTest
