#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
PATH="$ROOT/tools/bin:$PATH"; export PATH
: "${PNX_JAR:?Set PNX_JAR to the PNX server JAR}"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT HUP INT TERM
javac --release 21 -encoding UTF-8 -cp "$PNX_JAR" -d "$T" "$ROOT/region-guard/src/main/java/dev/kubix/regionguard/BlockClaimSettings.java" "$ROOT/region-guard/tests/dev/kubix/regionguard/BlockClaimSettingsTest.java"
java -cp "$PNX_JAR:$T" dev.kubix.regionguard.BlockClaimSettingsTest "$ROOT/region-guard/src/main/resources/block-claims.yml"
