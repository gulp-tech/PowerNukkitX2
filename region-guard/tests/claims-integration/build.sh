#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/../../.." && pwd)
PATH="$ROOT/tools/bin:$PATH"; export PATH
: "${PNX_JAR:?Set PNX_JAR}"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
mkdir -p "$T/classes" "$ROOT/region-guard/build/libs"
javac -encoding UTF-8 -cp "$PNX_JAR:$ROOT/region-guard/build/libs/RegionGuard-0.1.0-experimental.jar" -d "$T/classes" "$ROOT/region-guard/tests/claims-integration/src/dev/kubix/claimtest/ClaimSmoke.java"
cp "$ROOT/region-guard/tests/claims-integration/plugin.yml" "$T/classes/"
jar --create --file "$ROOT/region-guard/build/libs/ClaimSmoke.jar" -C "$T/classes" .
