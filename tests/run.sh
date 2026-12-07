#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
SRC=app/src/main/java/com/jonamarti/infrapulselab
javac --release 8 -encoding UTF-8 -d "$OUT" "$SRC/Nec.java" "$SRC/IrSignal.java" "$SRC/TvProtocols.java" "$SRC/TvProfiles.java" tests/ProtocolTest.java tests/TvProtocolTest.java
java -cp "$OUT" ProtocolTest
java -cp "$OUT" TvProtocolTest
