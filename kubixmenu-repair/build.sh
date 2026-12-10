#!/bin/sh
# Rebuild the narrow bytecode patch against the provided full PNX JAR.
set -eu
cd "$(dirname "$0")"
: "${PNX_JAR:?Set PNX_JAR to the full PNX 1.26.70 server JAR}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$(pwd)/$PNX_JAR";; esac
[ -f "$PNX_JAR" ] || { echo 'PNX JAR not found' >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT HUP INT TERM
mkdir -p build
javac --release 21 -encoding UTF-8 -cp "$PNX_JAR:original/KubixMENU.jar" -d "$tmp" \
    src/PatchKubixMenu.java src/PatchWindows.java src/ru/kubixmc/kubixmenu/*.java
java -cp "$PNX_JAR:$tmp" PatchKubixMenu original/KubixMENU.jar "$tmp/abi.jar"
java -cp "$PNX_JAR:$tmp" PatchWindows "$tmp/abi.jar" "$tmp" build/KubixMENU-patched.jar
