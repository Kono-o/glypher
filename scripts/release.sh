#!/usr/bin/env bash
# Publishes the version in gradle.properties: tests, builds, checks the signing key, tags, uploads.
# The key lives outside the repository; keystore.properties (gitignored) says where.
#   ./scripts/release.sh --sync-readme  # after bumping glypherVersion, before committing
#   ./scripts/release.sh            # build and check only
#   ./scripts/release.sh --publish  # and publish on GitHub
set -euo pipefail
cd "$(dirname "$0")/.."

version=$(sed -n 's/^glypherVersion=//p' gradle.properties)
# Give each release its own badge URL so GitHub cannot serve a cached older version.
sync_readme() {
  sed -E "/badge\/release-v|href=\"#install\"/s/v[0-9]+\.[0-9]+\.[0-9]+/v$version/g" README.md
}
if [[ "${1:-}" == "--sync-readme" ]]; then
  updated=$(sync_readme)
  printf '%s\n' "$updated" > README.md
  exit 0
fi
if [[ "${1:-}" == "--publish" ]] && ! sync_readme | cmp -s - README.md; then
  echo "Run scripts/release.sh --sync-readme and commit README.md before publishing."
  exit 1
fi
notes=$(awk -v v="## $version " 'index($0, v) == 1 {on = 1; next} /^## / {on = 0} on' CHANGELOG.md)
want=$(grep -oiE '([0-9a-f]{2}:){31}[0-9a-f]{2}' SECURITY.md | tr -d ':' | tr 'A-F' 'a-f')
[[ -n "$notes" ]] || { echo "CHANGELOG.md has nothing about $version"; exit 1; }
[[ -f keystore.properties || -n "${GLYPHER_KEYSTORE:-}" ]] || { echo "No signing key: create keystore.properties"; exit 1; }

nice ./gradlew --no-daemon --max-workers=1 test testDebugUnitTest lintDebug
nice ./gradlew --no-daemon --max-workers=1 :app:assembleRelease

apk="build/glypher-$version.apk"
mkdir -p build
cp app/build/outputs/apk/release/app-release.apk "$apk"
signer=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/*/apksigner | sort -V | tail -1)
got=$("$signer" verify --print-certs "$apk" | sed -n 's/.*SHA-256 digest: //p' | head -1)
# A release signed with another key could never update an installed copy.
[[ "$got" == "$want" ]] || { echo "Signed with the wrong key: $got"; exit 1; }
echo "$apk is ready"

if [[ "${1:-}" == "--publish" ]]; then
  [[ -z "$(git status --porcelain)" ]] || { echo "Commit your changes first"; exit 1; }
  git tag -a "v$version" -m "Glypher $version"
  git push origin HEAD "v$version"
  gh release create "v$version" "$apk" --title "Glypher $version" --notes "$notes"
fi
