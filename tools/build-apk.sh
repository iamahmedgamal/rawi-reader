#!/usr/bin/env bash
# One build path for this app, because two hand-run gradle commands is how the same versionCode got
# used twice and the installer refused a good APK over a good APK.
#
#   tools/build-apk.sh <versionCode>        build, sign, copy to /downloads/rawi-0.1.<n>.apk
#
# The gate: it reads the versionCode of every rawi-*.apk already in /downloads and refuses to build a
# number that has shipped. Android will not install an APK whose versionCode is not higher than the
# installed one, so a repeated number is a build he cannot install over his own library.
# The upload key is not in the repository. Point RAWI_KEYSTORE_PATH at it and set RAWI_STORE_PASSWORD,
# RAWI_KEY_PASSWORD and RAWI_KEY_ALIAS; without them the script stops rather than sign with something else.
set -eu
cd "$(dirname "$0")/.."
VC=${1:?usage: tools/build-apk.sh <versionCode>}
SDK=${ANDROID_HOME:-/tmp/dl/sdk}
BT=$(ls -d "$SDK"/build-tools/* | tail -1)
export JAVA_HOME=${JAVA_HOME:-/tmp/dl/jdk-17.0.21.1+2}
GRADLE=${GRADLE:-/tmp/dl/gradle-8.10.2/bin/gradle}

used=0
for f in /downloads/rawi-*.apk; do
  [ -e "$f" ] || continue
  # only a file that verifies counts as shipped: a build killed mid-sign leaves a file that would
  # otherwise block the next version number for nothing
  "$BT/apksigner" verify "$f" >/dev/null 2>&1 || continue
  c=$("$BT/aapt" dump badging "$f" 2>/dev/null | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" | head -1)
  [ -n "$c" ] || continue
  [ "$c" -gt "$used" ] && used=$c
done
if [ "$VC" -le "$used" ]; then
  echo "REFUSED: versionCode $VC is not above $used, which has already shipped to the phone." >&2
  echo "Use $((used+1)) or higher: an equal or lower versionCode will not install over what he has." >&2
  exit 2
fi
echo "versionCode $VC is above the highest shipped ($used)"

# --no-daemon still forks a single-use daemon when the JVM arguments on the command line differ from
# the launcher's, and that forked process is what gets killed when the parent shell goes away. Put the
# same arguments in the environment instead, so the whole build stays in this process.
export GRADLE_OPTS="-Xmx1100m -Dfile.encoding=UTF-8"
"$GRADLE" :app:assembleRelease -Parm64 -Pvcode="$VC" --no-daemon --console=plain --max-workers=1 \
  -Pkotlin.compiler.execution.strategy=in-process

UNSIGNED=app/build/outputs/apk/release/app-release-unsigned.apk
OUT=/downloads/rawi-0.1.$VC.apk
: "${RAWI_KEYSTORE_PATH:?set RAWI_KEYSTORE_PATH to the upload keystore; it is not in the repository}"
: "${RAWI_STORE_PASSWORD:?set RAWI_STORE_PASSWORD}"
: "${RAWI_KEY_PASSWORD:?set RAWI_KEY_PASSWORD}"
: "${RAWI_KEY_ALIAS:?set RAWI_KEY_ALIAS}"
"$BT/apksigner" sign --ks "$RAWI_KEYSTORE_PATH" --ks-pass env:RAWI_STORE_PASSWORD \
  --key-pass env:RAWI_KEY_PASSWORD --ks-key-alias "$RAWI_KEY_ALIAS" --out "$OUT" "$UNSIGNED"
"$BT/apksigner" verify --print-certs "$OUT" | grep -E "SHA-256 digest|DN:"
ls -l "$OUT"
