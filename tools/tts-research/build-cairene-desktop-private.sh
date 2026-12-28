#!/usr/bin/env bash
# Run with CWD equal to the private verified source folder. No installation or audio output.
set -euo pipefail
if [ -e .git ]; then echo "Refusing to build inside a Git checkout" >&2; exit 1; fi
: "${CMAKE_BIN:=cmake}"
echo 'd6d1c6444acd0263b2aebcebf87fe516e3a8708fed012af8607ecb8044e9030f  espeak-ng-arz.tar.gz' | sha256sum -c -
if [ -e espeak-arz ]; then echo "Use a new private extraction directory for the first build" >&2; exit 1; fi
python3 - <<'PY'
import tarfile,pathlib
with tarfile.open("espeak-ng-arz.tar.gz") as archive:
    for m in archive.getmembers():
        p=pathlib.PurePosixPath(m.name)
        if p.is_absolute() or ".." in p.parts or m.ischr() or m.isblk() or m.isfifo():
            raise ValueError("Unsafe archive member")
    archive.extractall("espeak-arz",filter="data")
PY
export XDG_CACHE_HOME="$PWD/private-cache"
export OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 MKL_NUM_THREADS=1
"$CMAKE_BIN" -S espeak-arz -B espeak-arz/build -DCMAKE_BUILD_TYPE=Release \
  -DUSE_LIBPCAUDIO=OFF -DUSE_LIBSONIC=OFF -DUSE_MBROLA=OFF -DENABLE_TESTS=OFF \
  -DFETCHCONTENT_FULLY_DISCONNECTED=ON
"$CMAKE_BIN" --build espeak-arz/build --parallel 3
test -x espeak-arz/build/src/espeak-ng
test -f espeak-arz/build/espeak-ng-data/arz_dict
ESPEAK_DATA_PATH="$PWD/espeak-arz/build" espeak-arz/build/src/espeak-ng --voices | grep -E '(^| )arz( |$)'
sha256sum espeak-arz/build/src/espeak-ng espeak-arz/build/espeak-ng-data/arz_dict
wc -c espeak-arz/build/src/espeak-ng espeak-arz/build/espeak-ng-data/arz_dict
