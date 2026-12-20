#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
SRC=app/src/main/java/com/jonamarti/infrapulselab
javac --release 8 -encoding UTF-8 -d "$OUT" "$SRC/Nec.java" "$SRC/IrSignal.java" "$SRC/TvProtocols.java" "$SRC/TvProfiles.java" "$SRC/CustomRemoteLibrary.java" "$SRC/CustomRemoteStore.java" "$SRC/CustomRemoteFileBlob.java" tests/ProtocolTest.java tests/TvProtocolTest.java tests/CustomRemoteTest.java tests/CustomRemoteStoreTest.java tests/CustomRemoteFileBlobTest.java
java -cp "$OUT" ProtocolTest
java -cp "$OUT" TvProtocolTest
java -cp "$OUT" CustomRemoteTest
java -cp "$OUT" CustomRemoteStoreTest
java -cp "$OUT" CustomRemoteFileBlobTest
