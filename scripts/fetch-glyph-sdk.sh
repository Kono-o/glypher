#!/usr/bin/env bash
# Downloads Nothing's Glyph Matrix SDK into app/libs/.
#
# The SDK is NOT part of this repository: its EULA (GlyphMatrix-Developer-Kit/LICENSE.md) forbids
# redistribution and decompilation, and requires written permission from Nothing for commercial use.
# This script fetches it from Nothing's own public repository for local/CI builds only.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST_DIR="$ROOT/app/libs"
NAME="glyph-matrix-sdk-2.0.aar"
# Pinned to the commit Glypher was built against (2026-03-10, adds Phone (4a) Pro support).
COMMIT="999b1143a6bff0dd79db11d21b92c15c56a346b1"
URL="https://raw.githubusercontent.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit/$COMMIT/$NAME"
SHA256="be00ee9cd7115f6b11984c6e31fe98e298fb726940d1555063610685ef3bbf29"

sha() { if command -v sha256sum >/dev/null; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi; }

mkdir -p "$DEST_DIR"
if [[ -s "$DEST_DIR/$NAME" && "$(sha "$DEST_DIR/$NAME")" == "$SHA256" ]]; then
  echo "$NAME already present and verified."
  exit 0
fi

echo "Downloading $NAME from Nothing's GlyphMatrix-Developer-Kit ($COMMIT)..."
tmp="$(mktemp)"
trap 'rm -f "$tmp"' EXIT
curl -fsSL --retry 3 -o "$tmp" "$URL"
actual="$(sha "$tmp")"
if [[ "$actual" != "$SHA256" ]]; then
  echo "Checksum mismatch for $NAME: expected $SHA256, got $actual" >&2
  exit 1
fi
mv "$tmp" "$DEST_DIR/$NAME"
trap - EXIT
echo "Saved to app/libs/$NAME (gitignored). Read Nothing's SDK licence before distributing builds."
