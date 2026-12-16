#!/bin/sh
# EXPERIMENTAL: this builds FastEdit only, not the separate RegionGuard plugin.
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
: "${FASTEDIT_PNX_JAR:?Set FASTEDIT_PNX_JAR to the PNX 3.0.6 server jar}"
if [ ! -f "$FASTEDIT_PNX_JAR" ]; then echo "PNX jar not found" >&2; exit 1; fi
case "$FASTEDIT_PNX_JAR" in /*) ;; *) FASTEDIT_PNX_JAR="$(pwd)/$FASTEDIT_PNX_JAR";; esac
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
find src/main/java -name '*.java' > "$build_dir/sources"
mkdir -p "$build_dir/classes" build/libs
javac --release 21 -encoding UTF-8 -cp "$FASTEDIT_PNX_JAR" -d "$build_dir/classes" @"$build_dir/sources"
cp -R src/main/resources/. "$build_dir/classes/"
sed 's/${version}/1.3.2-protected-experimental/g' src/main/resources/plugin.yml > "$build_dir/classes/plugin.yml"
cp LICENSE "$build_dir/classes/FASTEDIT-LICENSE.txt"
jar --create --file build/libs/FastEdit-1.3.2-protected-experimental.jar -C "$build_dir/classes" .
echo "Built build/libs/FastEdit-1.3.2-protected-experimental.jar (experimental; do not deploy)"
