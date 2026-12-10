#!/bin/sh
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")/.."
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
javac --release 21 -d "$build_dir" \
  fastedit-protected/src/main/java/fr/fastedit/math/Vec3.java \
  fastedit-protected/src/main/java/fr/fastedit/math/Region.java \
  fastedit-protected/src/main/java/fr/fastedit/session/Session.java \
  fastedit-protected/src/main/java/fr/fastedit/session/SessionManager.java \
  fastedit-protected/tests/stubs/org/powernukkitx/level/Level.java \
  fastedit-protected/tests/stubs/org/powernukkitx/Player.java \
  fastedit-protected/tests/stubs/fr/fastedit/clipboard/Clipboard.java \
  fastedit-protected/tests/stubs/fr/fastedit/edit/UndoBuffer.java \
  region-guard/src/main/java/dev/kubix/regionguard/api/SelectionProvider.java \
  region-guard/src/main/java/dev/kubix/regionguard/integration/fastedit/FastEditSelectionProvider.java \
  region-guard/tests/dev/kubix/regionguard/integration/fastedit/FastEditSelectionProviderTest.java
java -cp "$build_dir" dev.kubix.regionguard.integration.fastedit.FastEditSelectionProviderTest
