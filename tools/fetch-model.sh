#!/usr/bin/env bash
# The bundled voice is not in git: 63 MB of weights do not belong in a repository, and they change
# rarely. This fetches them into the assets directory and refuses a file whose checksum has moved, so a
# build either gets the voice that was tested or stops here.
set -euo pipefail
DIR="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/assets/piper"
BASE="https://huggingface.co/rhasspy/piper-voices/resolve/main/ar/ar_JO/clartts/medium"
MODEL="ar_JO-clartts-medium.onnx"
CONFIG="ar_JO-clartts-medium.onnx.json"
MODEL_SHA="51b34b7b88800a6c76ec6e7ea9a6f968b7c8a76803ca7cf4410b0fc801bc8a09"
CONFIG_SHA="45a33261eefcb92547bda8a2dd3b3071dc3be1b55a9bdaed266a0dd2deb189bd"

mkdir -p "$DIR"
get() { # get <file> <sha256>
  local f="$1" want="$2"
  if [ -f "$DIR/$f" ] && echo "$want  $DIR/$f" | sha256sum -c --status -; then
    echo "$f: already here, checksum matches"; return
  fi
  curl -sSL --fail -o "$DIR/$f.part" "$BASE/$f"
  if ! echo "$want  $DIR/$f.part" | sha256sum -c --status -; then
    rm -f "$DIR/$f.part"
    echo "$f: checksum mismatch, refusing it" >&2; exit 1
  fi
  mv "$DIR/$f.part" "$DIR/$f"
  echo "$f: fetched, checksum matches"
}

get "$MODEL" "$MODEL_SHA"
get "$CONFIG" "$CONFIG_SHA"
