#!/bin/sh
# Isolated offline PNX server for the KubixMENU network tests.
# Never point it at a production server: it enables offline auth discovery
# through a test javaagent and runs with an in-memory test economy.
# Usage: KM_ROOT=/tmp/km-recheck sh run-isolated-server.sh
set -eu
KM_ROOT="${KM_ROOT:-/tmp/km-recheck}"
JAVA="$KM_ROOT/tools/jdk4py/java-runtime/bin/java"
test -x "$JAVA"
test -f "$KM_ROOT/agent/agent.jar"
test -f "$KM_ROOT/pnx/powernukkitx.jar"
# New user+network namespace with an isolated address (10.42.0.1) so
# Werift/libjuice gather a usable ICE candidate without external traffic.
# Interface names must NOT start with veth/vmnet/tun/tap: Werift's host
# candidate selection (Chromium's ban list) silently drops those interfaces
# and the bot then offers zero ICE candidates ("no network path").
exec unshare -Urn sh -c '
 set -eu
 ip link set lo up
 ip link add nnc0 type veth peer name nnc1
 ip addr add 10.42.0.1/24 dev nnc0
 ip link set nnc0 up
 ip link set nnc1 up
 cd "$1"
 exec "$2" --add-opens=java.base/java.lang=ALL-UNNAMED \
   -javaagent:"$3" \
   -jar "$4"
' sh "$KM_ROOT/server" "$JAVA" "$KM_ROOT/agent/agent.jar" "$KM_ROOT/pnx/powernukkitx.jar"
