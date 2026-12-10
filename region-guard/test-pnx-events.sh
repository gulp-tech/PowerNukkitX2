#!/bin/sh
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
: "${PNX_JAR:?Set PNX_JAR to the PNX 3.0.6 server jar}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$(pwd)/$PNX_JAR";; esac
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
find src/main/java/dev/kubix/regionguard/core src/main/java/dev/kubix/regionguard/api/event -name '*.java' > "$build_dir/sources"
printf '%s\n' src/main/java/dev/kubix/regionguard/protection/RegionMovementListener.java tests/dev/kubix/regionguard/protection/RegionMovementListenerTest.java >> "$build_dir/sources"
printf '%s\n' src/main/java/dev/kubix/regionguard/protection/PlayerProtectionListener.java src/main/java/dev/kubix/regionguard/protection/EnvironmentProtectionListener.java src/main/java/dev/kubix/regionguard/protection/HopperProtectionListener.java tests/dev/kubix/regionguard/protection/PlayerProtectionListenerTest.java tests/dev/kubix/regionguard/protection/EnvironmentProtectionListenerTest.java tests/dev/kubix/regionguard/protection/HopperProtectionListenerTest.java >> "$build_dir/sources"
javac --release 21 -cp "$PNX_JAR" -d "$build_dir" @"$build_dir/sources"
(cd "$build_dir" && java -cp "$PNX_JAR:$build_dir" dev.kubix.regionguard.protection.PlayerProtectionListenerTest)

(cd "$build_dir" && java -cp "$PNX_JAR:$build_dir" dev.kubix.regionguard.protection.EnvironmentProtectionListenerTest)
(cd "$build_dir" && java -cp "$PNX_JAR:$build_dir" dev.kubix.regionguard.protection.HopperProtectionListenerTest)
(cd "$build_dir" && java -cp "$PNX_JAR:$build_dir" dev.kubix.regionguard.protection.RegionMovementListenerTest)
