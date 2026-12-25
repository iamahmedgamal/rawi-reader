#!/usr/bin/env bash
# ReadVoxa owner-local Play bundle only. No network publishing or key replacement. The release guard is authoritative.
set -euo pipefail
cd "$(dirname "$0")/.."
VC=${1:?usage: tools/build-play-bundle.sh OWNER_CONFIRMED_VERSION_CODE}
[[ "$VC" =~ ^[1-9][0-9]*$ ]] || { echo "A positive Play versionCode is required" >&2; exit 2; }
echo "Owner must confirm versionCode $VC is higher than every version already submitted in Play."
: "${RAWI_KEYSTORE_PATH:?set RAWI_KEYSTORE_PATH to the existing upload key}"
: "${RAWI_STORE_PASSWORD:?set RAWI_STORE_PASSWORD}"
: "${RAWI_KEY_PASSWORD:?set RAWI_KEY_PASSWORD}"
: "${RAWI_KEY_ALIAS:?set RAWI_KEY_ALIAS}"
test -r "$RAWI_KEYSTORE_PATH"
GRADLE=${GRADLE:-gradle}
"$GRADLE" :app:bundleRelease -Pvcode="$VC" --no-daemon --console=plain --max-workers=1
AAB=$(find app/build/outputs/bundle/release -maxdepth 1 -name '*.aab' -print -quit)
test -f "$AAB"
LC_ALL=C jarsigner -verify "$AAB" | grep -F 'jar verified'
sha256sum "$AAB"
echo "ReadVoxa owner-local signed AAB: $AAB"
