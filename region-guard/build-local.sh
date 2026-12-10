#!/bin/sh
# Incomplete experimental build; not safe for production.
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
: "${PNX_JAR:?Set PNX_JAR to the PNX 3.0.6 server JAR}"
: "${FASTEDIT_JAR:?Set FASTEDIT_JAR to the MODIFIED FastEdit JAR}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$(pwd)/$PNX_JAR";; esac
case "$FASTEDIT_JAR" in /*) ;; *) FASTEDIT_JAR="$(pwd)/$FASTEDIT_JAR";; esac
[ -f "$PNX_JAR" ] && [ -f "$FASTEDIT_JAR" ] || { echo 'Missing dependency JAR' >&2; exit 1; }
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
find src/main/java -name '*.java' > "$build_dir/sources"
mkdir -p "$build_dir/classes" build/libs
javac --release 21 -encoding UTF-8 -cp "$PNX_JAR:$FASTEDIT_JAR" -d "$build_dir/classes" @"$build_dir/sources"
cp -R src/main/resources/. "$build_dir/classes/"
jar --create --file build/libs/RegionGuard-0.1.0-experimental.jar -C "$build_dir/classes" .
echo 'Built experimental JAR; DO NOT deploy on a production server.'
