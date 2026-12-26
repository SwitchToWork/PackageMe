#!/usr/bin/env bash
# Tests for the scanner core (no Android SDK needed): ClamAV database reader + APK scanner.
set -e
P="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$(mktemp -d)"
javac -d "$OUT" "$P/src/com/packageme/installer/ClamCvd.java" "$P/src/com/packageme/installer/ApkScan.java" "$P/src/com/packageme/installer/HashFeed.java" \
      "$P/tests/com/packageme/installer/ClamTest.java"
java -cp "$OUT" com.packageme.installer.ClamTest
rm -rf "$OUT"
