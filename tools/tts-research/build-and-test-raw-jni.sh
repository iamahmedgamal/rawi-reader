#!/usr/bin/env bash
# Private research JNI component compile/test, not app integration or distribution.
set -euo pipefail
if [ "$#" -ne 5 ]; then echo "usage: $0 VERIFIED_OFFICIAL_ROOT PATCHED_HOST_SOURCE NDK_DIR ARM_SHARED_BUILD NEW_PRIVATE_OUT" >&2; exit 2; fi
ROOT=$(realpath "$1"); SRC=$(realpath "$2"); NDK=$(realpath "$3"); ARM=$(realpath "$4"); OUT=$(realpath -m "$5")
HERE=$(cd "$(dirname "$0")" && pwd); REPO=$(cd "$HERE/../.." && pwd); JAVA="$REPO/app/src/androidTest/java/com/iamahmedgamal/reader"
test ! -e "$OUT"; mkdir -p "$OUT/host" "$OUT/arm64" "$OUT/classes"
BIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
grep -q '^Pkg.Revision = 27.3.13750724$' "$NDK/source.properties"
grep -q 'Explicit direct-C-API phoneme input' "$SRC/src/libespeak-ng/speech.c"
# VM-neutral JNI header only; using full Android sysroot include paths for host GCC is invalid.
cp "$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/include/jni.h" "$OUT/host/jni.h"
gcc -O2 -fPIC -Wall -Wextra -Werror -I"$OUT/host" -I"$SRC/src/include" -c "$HERE/cairene-raw-jni.c" -o "$OUT/host/jni.o"
gcc -O2 -fPIC -Wall -Wextra -Werror -I"$SRC/src/include" -c "$HERE/cairene-raw.c" -o "$OUT/host/raw.o"
HOSTLIB="$SRC/build/src"
g++ -shared "$OUT/host/jni.o" "$OUT/host/raw.o" "$HOSTLIB/libespeak-ng/libespeak-ng.a" "$HOSTLIB/speechPlayer/libspeechPlayer.a" "$HOSTLIB/ucd-tools/libucd.a" -lm -pthread -o "$OUT/host/libcairene_raw_jni.so"
"$BIN/aarch64-linux-android26-clang" -O2 -Wall -Wextra -Werror -fPIC -shared -I"$SRC/src/include" "$HERE/cairene-raw-jni.c" "$HERE/cairene-raw.c" -L"$ARM/src/libespeak-ng" -lespeak-ng -Wl,-z,max-page-size=16384 -o "$OUT/arm64/libcairene_raw_jni.so"
"$BIN/llvm-readelf" -h -lW -d -Ws "$OUT/arm64/libcairene_raw_jni.so" > "$OUT/arm64-elf.txt"
grep -q AArch64 "$OUT/arm64-elf.txt"; grep -q CaireneRawJni_nativeOpen "$OUT/arm64-elf.txt"; grep -q CaireneRawJni_nativeIpa "$OUT/arm64-elf.txt"; grep -q CaireneRawJni_nativeClose "$OUT/arm64-elf.txt"
java --module jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -d "$OUT/classes" "$JAVA/CaireneRawJni.java" "$HERE/CaireneRawJniCheck.java"
python "$HERE/export-raw-jni-private.py" "$ROOT" "$HERE/verify-cairene-dynamic.py" "$OUT/private-fixtures"
MANIFEST="$OUT/private-fixtures/data-manifest.tsv"
MSHA=$(sha256sum "$MANIFEST" | cut -d' ' -f1)
printf '#!/bin/bash\nexec java -Djava.library.path=%q -cp %q com.iamahmedgamal.reader.CaireneRawJniCheck "$1" %q %q 2>%q\n' "$OUT/host" "$OUT/classes" "$MANIFEST" "$MSHA" "$OUT/jni-check-stderr.txt" > "$OUT/probe"
chmod 700 "$OUT/probe"
python "$HERE/check-raw.py" "$ROOT" "$HERE/verify-cairene-dynamic.py" "$OUT/probe"
cat "$OUT/jni-check-stderr.txt"
sha256sum "$OUT/arm64/libcairene_raw_jni.so"
