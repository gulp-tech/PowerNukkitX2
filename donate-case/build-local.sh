#!/bin/sh
# Build the DonateCase plugin against the PNX server JAR.
# Requires PNX_JAR (the PowerNukkitX server jar, classes v69).
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
: "${PNX_JAR:?Set PNX_JAR to the PowerNukkitX server jar}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$(pwd)/$PNX_JAR";; esac
[ -f "$PNX_JAR" ] || { echo "PNX jar not found: $PNX_JAR" >&2; exit 1; }
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
find src/main/java -name '*.java' > "$build_dir/sources"
mkdir -p "$build_dir/classes" build/libs
javac --release 21 -encoding UTF-8 -cp "$PNX_JAR" -d "$build_dir/classes" @"$build_dir/sources"
cp -R src/main/resources/. "$build_dir/classes/"
jar --create --file build/libs/DonateCase-1.0.0.jar -C "$build_dir/classes" .
echo "Built build/libs/DonateCase-1.0.0.jar"
