#!/usr/bin/env bash
# The voice model is not in git: 63 MB of weights do not belong in a repository, and the build box can
# fetch it in under a second. This script puts it where the build expects it, and checks it against the
# exact file that was measured (166 symbols, 22050 Hz, the sha256 below). Free, no account.
set -eu
cd "$(dirname "$0")/.."
DEST=app/src/main/assets/piper
MODEL=ar_JO-clartts-medium.onnx
CONFIG=$MODEL.json
BASE=https://huggingface.co/rhasspy/piper-voices/resolve/main/ar/ar_JO/clartts/medium
MODEL_SHA=51b34b7b88800a6c76ec6e7ea9a6f968b7c8a76803ca7cf4410b0fc801bc8a09
CONFIG_SHA=45a33261eefcb92547bda8a2dd3b3071dc3be1b55a9bdaed266a0dd2deb189bd
mkdir -p "$DEST"
fetch() { # fetch <file> <expected sha256>
  if [ -f "$DEST/$1" ] && [ "$(sha256sum "$DEST/$1" | cut -d' ' -f1)" = "$2" ]; then
    echo "$1 already present and matches"; return
  fi
  curl -sSL -o "$DEST/$1" "$BASE/$1"
  got=$(sha256sum "$DEST/$1" | cut -d' ' -f1)
  if [ "$got" != "$2" ]; then
    echo "REFUSED: $1 sha256 $got does not match $2" >&2; rm -f "$DEST/$1"; exit 2
  fi
  echo "$1 fetched, sha256 ok"
}
fetch "$MODEL" "$MODEL_SHA"
fetch "$CONFIG" "$CONFIG_SHA"
