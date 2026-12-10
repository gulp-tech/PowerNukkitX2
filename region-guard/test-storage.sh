#!/bin/sh
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
: "${PNX_JAR:?Set PNX_JAR to the PowerNukkitX 3.0.6 server jar}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$(pwd)/$PNX_JAR";; esac
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
find src/main/java/dev/kubix/regionguard/core -name '*.java' > "$build_dir/sources"
printf '%s\n' src/main/java/dev/kubix/regionguard/storage/RegionFile.java src/main/java/dev/kubix/regionguard/storage/OrderedRegionWriter.java tests/dev/kubix/regionguard/storage/RegionFileTest.java >> "$build_dir/sources"
javac --release 21 -cp "$PNX_JAR" -d "$build_dir" @"$build_dir/sources"
java -cp "$PNX_JAR:$build_dir" dev.kubix.regionguard.storage.RegionFileTest
