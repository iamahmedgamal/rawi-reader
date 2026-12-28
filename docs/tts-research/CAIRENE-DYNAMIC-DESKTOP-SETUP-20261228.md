# Private dynamic Cairene desktop lab

Base: aa7e1c9eabce8f685683c8dcd2f1d27a134c341d. Exact custom-source desktop build succeeded as a private technical research step, not a production license clearance or Android integration.

## Observed setup
- Verified 50 public pinned source/phonemizer files against the Hugging Face tree at 608ae27657690b44f18559a44f68b743e7c5604e. No speech graph/model weights or audio samples retrieved or used; only the exact required English phonemizer NPZ was staged privately.
- Verified official portable CMake 3.31.6 release checksum, installed GCC/G++ on this cloud computer; CMake was not previously present. CMake was used from a private /tmp folder, no system install. Exact custom espeak source archive SHA d6d1c6444acd0263b2aebcebf87fe516e3a8708fed012af8607ecb8044e9030f.
- Configuration used Release, libpcaudio/libsonic/MBROLA/test builds OFF and FetchContent disconnected, no installation or playback. 100% native desktop build passed. The real binary reports `arz Egyptian_Arabic`. Executable 633,344 bytes SHA256 aab4b3028b74dfe173f24f2c72ffa95132f9ccb213f3046a7888a58f3d0794f5; compiled arz dictionary 40,952,486 bytes SHA256 eb56dfe1f29e96f9f0db7b93beb9e3d5d0b8b757b697e50e6065b86de1f39eb8. Rebuilt binaries may differ by host/toolchain; revalidate exact source and dynamic golden outputs.
- This source checkpoint does not yet assert dynamic output parity. The independent verifier is prepared to require all five original exact token/stress vectors and deterministic output across 100 synthetic corpus inputs, fresh private context (no stale fallback), no speech audio.

## Reproduce privately
Use Python 3.12 with NumPy (no model/ORT required), GCC/G++, make and CMake. If CMake missing, use the free pinned 3.31.6 official Linux portable archive from Kitware's official GitHub release, verify checksum against its `cmake-3.31.6-SHA-256.txt`; never install system-wide on user's device.

```sh
repo=/path/to/checked-out/readvox-review
private=/tmp/readvox-cairene-private
mkdir -p "$private" && cd "$private"
python3 "$repo/tools/tts-research/fetch-cairene-public-private.py"
CMAKE_BIN=/path/to/verified/cmake bash "$repo/tools/tts-research/build-cairene-desktop-private.sh"
OMP_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1 MKL_NUM_THREADS=1 \
python3 "$repo/tools/tts-research/verify-cairene-dynamic.py" \
  --official-root "$private" --out "$private/dynamic-results.json"
```

Use fresh private output and context-cache paths; no user books or external speech. No upstream archives, binaries, dictionary, model/NPZ, context cache or audio committed. The custom eSpeak fork is GPL; upstream teacher/data provenance remains unresolved. A desktop G2P success does not clear distribution or solve ARM native integration.
