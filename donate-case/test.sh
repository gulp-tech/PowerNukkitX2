#!/bin/sh
# Core tests for DonateCase: repository, picker, history (no server needed).
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
: "${PNX_JAR:?Set PNX_JAR to the PowerNukkitX server jar}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$(pwd)/$PNX_JAR";; esac
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
find src/main/java/dev/kubix/donatecase/core tests -name '*.java' > "$build_dir/sources"
javac --release 21 -encoding UTF-8 -cp "$PNX_JAR" -d "$build_dir" @"$build_dir/sources"
java -cp "$PNX_JAR:$build_dir" dev.kubix.donatecase.core.CaseCoreTest
