#!/usr/bin/env bash
# Research only. Requires user-authorized private NDK and pinned archive, never commit artifacts.
set -euo pipefail
if [ "$#" -ne 4 ]; then echo "usage: $0 PRIVATE_NDK_ZIP PRIVATE_ESPEAK_ARCHIVE CMAKE NEW_PRIVATE_OUTPUT_DIR" >&2; exit 2; fi
NDK_ZIP=$(realpath "$1"); ARCHIVE=$(realpath "$2"); CMAKE=$(realpath "$3"); OUT=$(realpath -m "$4")
HERE=$(cd "$(dirname "$0")" && pwd)
test ! -e "$OUT"
printf '%s  %s\n' 22105e410cf29afcf163760cc95522b9fb981121 "$NDK_ZIP" | sha1sum -c -
printf '%s  %s\n' 601246087a682d1944e1e16dd85bc6e49560fe8b6d61255be2829178c8ed15d9 "$NDK_ZIP" | sha256sum -c -
printf '%s  %s\n' d6d1c6444acd0263b2aebcebf87fe516e3a8708fed012af8607ecb8044e9030f "$ARCHIVE" | sha256sum -c -
mkdir -p "$OUT/source"
unzip -q "$NDK_ZIP" -d "$OUT"
# Archive is the pinned official upstream source; validate extraction layout before use.
tar -xzf "$ARCHIVE" -C "$OUT/source" --strip-components=1
SRC="$OUT/source"; test -f "$SRC/CMakeLists.txt"; test -f "$SRC/src/libespeak-ng/speech.c"
patch -d "$SRC" -p1 --batch < "$HERE/allow-phoneme-input.patch"
NDK="$OUT/android-ndk-r27d"; BIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
grep -q '^Pkg.Revision = 27.3.13750724$' "$NDK/source.properties"
"$CMAKE" -S "$SRC" -B "$OUT/build" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON -DCOMPILE_INTONATIONS=OFF -DENABLE_TESTS=OFF -DBUILD_TESTING=OFF -DUSE_MBROLA=OFF -DUSE_LIBSONIC=OFF -DUSE_LIBPCAUDIO=OFF -DUSE_ASYNC=OFF
"$CMAKE" --build "$OUT/build" --target espeak-ng espeak-ng-bin -j4
LIB="$OUT/build/src/libespeak-ng"
"$BIN/aarch64-linux-android26-clang" -O2 -Wall -Wextra -Werror -DRV_RAW_PROBE -I"$SRC/src/include" "$HERE/cairene-raw.c" -L"$LIB" -lespeak-ng -Wl,-z,max-page-size=16384 -o "$OUT/raw-arm64"
"$BIN/llvm-readelf" -h -lW -d -Ws "$LIB/libespeak-ng.so" > "$OUT/lib-elf.txt"
"$BIN/llvm-readelf" -h -lW -d -Ws "$OUT/raw-arm64" > "$OUT/probe-elf.txt"
grep -q 'AArch64' "$OUT/lib-elf.txt"; grep -q '/system/bin/linker64' "$OUT/probe-elf.txt"
sha256sum "$LIB/libespeak-ng.so" "$OUT/raw-arm64"
echo "Cross-build complete. Not an ARM runtime test. Files remain in private scratch."
