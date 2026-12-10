#!/bin/sh
set -eu
PATH="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)/tools/bin:$PATH"; export PATH
cd "$(dirname "$0")"
build_dir=$(mktemp -d)
trap 'rm -rf "$build_dir"' EXIT HUP INT TERM
javac --release 21 -d "$build_dir" \
  src/main/java/fr/fastedit/math/Vec3.java \
  src/main/java/fr/fastedit/edit/EditGuard.java \
  src/main/java/fr/fastedit/edit/EditProtection.java \
  tests/stubs/org/powernukkitx/level/Level.java \
  tests/fr/fastedit/edit/EditProtectionTest.java \
  tests/stubs/fr/fastedit/clipboard/Clipboard.java \
  tests/stubs/fr/fastedit/edit/UndoBuffer.java \
  src/main/java/fr/fastedit/math/Region.java \
  src/main/java/fr/fastedit/session/Session.java \
  tests/fr/fastedit/session/SessionWorldTest.java
java -cp "$build_dir" fr.fastedit.edit.EditProtectionTest

java -cp "$build_dir" fr.fastedit.session.SessionWorldTest
