#!/usr/bin/env bash
# Superseded distribution path. ReadVoxa release distribution is Google Play only.
set -eu
echo "No direct release APK is built by this legacy script." >&2
echo "For a Play bundle use tools/build-play-bundle.sh VERSION_CODE; the release gate still applies." >&2
echo "For private engineering debug only: gradle :app:assembleDebug -Pnominify -Parm64" >&2
exit 2
