#!/bin/sh
# Build the isolated-server smoke plugin (ServerSmoke) against the two plugin JARs.
# Requires PNX_JAR (new core, v69 classes); the plugin JARs default to the
# local build outputs and may be overridden with FASTEDIT_JAR / REGIONGUARD_JAR.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/../../.." && pwd)
PATH="$ROOT/tools/bin:$PATH"; export PATH
cd "$ROOT"
: "${PNX_JAR:?Set PNX_JAR to the PNX server JAR}"
case "$PNX_JAR" in /*) ;; *) PNX_JAR="$ROOT/$PNX_JAR";; esac
FE="${FASTEDIT_JAR:-$ROOT/fastedit-protected/build/libs/FastEdit-1.3.2-protected-experimental.jar}"
RG="${REGIONGUARD_JAR:-$ROOT/region-guard/build/libs/RegionGuard-0.1.0-experimental.jar}"
case "$FE" in /*) ;; *) FE="$ROOT/$FE";; esac
case "$RG" in /*) ;; *) RG="$ROOT/$RG";; esac
[ -f "$PNX_JAR" ] && [ -f "$FE" ] && [ -f "$RG" ] || {
  echo "Missing dependency JAR (build FastEdit/RegionGuard first)" >&2; exit 1; }
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
mkdir -p "$build_dir/classes"
find region-guard/tests/integration/src -name '*.java' > "$build_dir/sources"
javac -encoding UTF-8 -cp "$PNX_JAR:$FE:$RG" -d "$build_dir/classes" @"$build_dir/sources"
cp region-guard/tests/integration/plugin.yml "$build_dir/classes/"
mkdir -p region-guard/build/libs
jar --create --file region-guard/build/libs/RegionGuardSmoke.jar -C "$build_dir/classes" .
echo 'Built region-guard/build/libs/RegionGuardSmoke.jar'
