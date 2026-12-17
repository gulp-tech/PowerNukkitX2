#!/bin/sh
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
find src/main/java/dev/kubix/regionguard/core src/test/java -name '*.java' > "$build_dir/sources"
javac --release 21 -d "$build_dir" @"$build_dir/sources"
java -cp "$build_dir" dev.kubix.regionguard.core.ChunkRegionManagerTest

java -cp "$build_dir" dev.kubix.regionguard.core.RegionPolicyTest
java -cp "$build_dir" dev.kubix.regionguard.core.PersistentRegionManagerTest
java -cp "$build_dir" dev.kubix.regionguard.core.BlockClaimTest
