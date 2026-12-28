# Cairene prepared-token bridge — December 28, 2026

Base: [8b37a3f](https://github.com/iamahmedgamal/rawi-reader/commit/8b37a3f3249f3a0c0ec25d9059543c32c4f504db) (local timeout and library design). Selectively restored research-only graph sources/fixtures from [2ffcc924](https://github.com/iamahmedgamal/rawi-reader/commit/2ffcc92411deed5f67d389ac617a53b496dc1838). No main, runtime voice selector, production or model changes.

## This step closes the preparation-to-graph boundary, not dynamic G2P

The Android test-only Java packet validates and serializes exact-text SHA256, pinned model SHA256, frontend fingerprint, token/stress arrays (max 150, known 84 symbols, no unknown/PAD, valid boundaries), checksum and maximum 438-byte packet. It rejects obsolete text, model, fingerprint and corrupted packets, and exposes immutable copies. Raw text is not stored; its hash is not a privacy/anonymization guarantee. The packet's checksum detects corruption, not malicious forgery; only accept trusted local research frontend results. Voice/speed belong to graph inference, not preprocessing cache. No network/fallback or production activation.

The actual graph lab now roundtrips every golden prepared sentence before passing its arrays into ONNX. Original five exact synthetic source texts and ten voice-specific fixtures retained. The Python exporter produces the identical packet format; optional private official frontend mode expects the author's verified source, exact compiled espeak-arz/dizione dependencies and fingerprint, exports 100 additional authored synthetic cases with unknown/out-of-range inputs explicitly marked unsupported. That mode was not executed; no claim of 100/100 frontend parity. Use a new empty private output directory.

## Observed validation prior to executor interruption

- The pure Java class compiled using JDK 21 compiler module with Java 8 source/target. CLI test **100 checks passed** on 10 exact fixture rows, including round-trip parity, 5 deterministic packet keys, token/stress bounds, truncated/oversize/version mismatch, unknown tokens and malformed Unicode.
- Python golden-only mode emitted byte-identical packets for all five exact source texts; no real book or external synthesis was used.
- Pulled pinned public graph privately and verified SHA256 f3099dc042bfb9c66d0f61802c23e11c0f601102c618a751deb3dee4e8716a64 (27,285,164 bytes). Actual Java ONNX Runtime 1.22.0 jar SHA256 41bb3b51b6a2e489cd39f538d5a1c74e4333845ab1ccad63e752b6f19ebeee45. Graph compiled and reran through the new prepared packet boundary: **10/10 exact frame counts and expected peaks, finite PCM**. Desktop CPU init 0.411s, graph RTF 0.0178–0.0328. Second run was started but completion not observed before executor reset. No actual ARM/device test.
- Executor became unavailable before archival; the listed source is recovered from the already executed source commands and the original GitHub fixtures, not a post-recovery fresh build. Re-run commands below against the saved commit to verify exact recovery. Private upstream source fetch/build did not complete. No candidate weights, generated packets/PCM, upstream archive, user data or keys committed.

## Replay packet verification without model or network

```sh
P=app/src/androidTest/java/com/iamahmedgamal/reader
mkdir -p /tmp/readvox-packet-classes /tmp/readvox-packet-java /tmp/readvox-packet-python
javac -source 8 -target 8 -d /tmp/readvox-packet-classes "$P/CairenePreparedSentence.java" "$P/CaireneGoldenText.java"
javac -cp /tmp/readvox-packet-classes -d /tmp/readvox-packet-classes tests/CairenePreparedCheck.java
java -cp /tmp/readvox-packet-classes CairenePreparedCheck app/src/androidTest/assets/tiny-voca-neural-golden.tsv /tmp/readvox-packet-java
python3 tools/tts-research/export-cairene-prepared.py --goldens --out /tmp/readvox-packet-python
for f in /tmp/readvox-packet-java/*.cairene; do cmp "$f" "/tmp/readvox-packet-python/${f##*/}"; done
```

If javac binary is absent but JDK compiler module installed, replace javac with java --module jdk.compiler/com.sun.tools.javac.Main. To run private graph proof, compile TinyVocaNeuralGraphLab.java against the verified 1.22.0 ORT jar and new packet classes, then run its documented main with exact model, TSV and private output directory. To produce new dynamic golden inputs, see original [handoff](https://github.com/iamahmedgamal/rawi-reader/blob/2ffcc92411deed5f67d389ac617a53b496dc1838/docs/tts-research/ANDROID-CAIRENE-G2P-HANDOFF-20261227.md) and run exporter --official-root with a verified local upstream checkout. Compare tokens/stress against original five before mobile port; export alone is not parity or clearance.

Remaining: official native Cairene G2P itself, semantic/context parity, real ARM session, long reading quality, permission/provenance review. Research-only HOLD; no user-book speech activation.
