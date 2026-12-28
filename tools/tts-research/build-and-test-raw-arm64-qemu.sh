#!/usr/bin/env bash
# Private ARM64 user-mode experiment, no Android device, no system install.
set -euo pipefail
ulimit -c 0
if [ "$#" -ne 6 ]; then echo "usage: $0 PRIVATE_NDK_DIR PATCHED_SOURCE PRIVATE_QEMU_DEB CMAKE VERIFIED_OFFICIAL_ROOT NEW_PRIVATE_OUTPUT" >&2; exit 2; fi
NDK=$(realpath "$1"); SRC=$(realpath "$2"); DEB=$(realpath "$3"); CMAKE=$(realpath "$4"); ROOT=$(realpath "$5"); OUT=$(realpath -m "$6")
HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
test ! -e "$OUT"; mkdir -p "$OUT/qemu"
printf '%s  %s\n' ca6ede739327a20ae5a3498230c8a3a9a072c586e131bc6bcc1201eb1725e336 "$DEB" | sha256sum -c -
grep -q '^Pkg.Revision = 27.3.13750724$' "$NDK/source.properties"
grep -q 'Explicit direct-C-API phoneme input' "$SRC/src/libespeak-ng/speech.c"
dpkg-deb --fsys-tarfile "$DEB" | tar -xf - -C "$OUT/qemu" ./usr/bin/qemu-aarch64
QEMU="$OUT/qemu/usr/bin/qemu-aarch64"
"$QEMU" --version
"$CMAKE" -S "$SRC" -B "$OUT/build" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DCOMPILE_INTONATIONS=OFF -DENABLE_TESTS=OFF -DBUILD_TESTING=OFF -DUSE_MBROLA=OFF -DUSE_LIBSONIC=OFF -DUSE_LIBPCAUDIO=OFF -DUSE_ASYNC=OFF
"$CMAKE" --build "$OUT/build" --target espeak-ng -j4
BIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"; SP="$OUT/build/src"
"$BIN/aarch64-linux-android26-clang" -O2 -Wall -Wextra -Werror -DRV_RAW_PROBE -I"$SRC/src/include" -c "$HERE/cairene-raw.c" -o "$OUT/raw.o"
"$BIN/aarch64-linux-android26-clang" -O2 -fno-emulated-tls -c "$HERE/bionic-tls-align.c" -o "$OUT/tls.o"
"$BIN/aarch64-linux-android26-clang++" -static "$OUT/raw.o" "$OUT/tls.o" "$SP/libespeak-ng/libespeak-ng.a" "$SP/speechPlayer/libspeechPlayer.a" "$SP/ucd-tools/libucd.a" -lm -Wl,-z,max-page-size=16384 -Wl,--undefined=rv_static_bionic_tls_alignment -o "$OUT/raw-arm64-bionic"
"$BIN/llvm-readelf" -h -lW -d "$OUT/raw-arm64-bionic" | tee "$OUT/elf.txt"
grep -q AArch64 "$OUT/elf.txt"; grep -E 'TLS +.* 0x40$' "$OUT/elf.txt"
printf '#!/bin/bash\nexec %q %q "$@"\n' "$QEMU" "$OUT/raw-arm64-bionic" > "$OUT/probe"
chmod 700 "$OUT/probe"
python "$HERE/check-raw.py" "$ROOT" "$REPO/tools/tts-research/verify-cairene-dynamic.py" "$OUT/probe"
sha256sum "$OUT/raw-arm64-bionic" "$QEMU"
