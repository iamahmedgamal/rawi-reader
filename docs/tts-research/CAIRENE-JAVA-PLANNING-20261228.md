# Cairene native front-end partial port, 28 December 2026

Prior packet/graph lab: 6ce3450169e328bf2384f0460ad0eb0f150d3cf3. The actual official custom text frontend was fetched at the pinned model revision 608ae27657690b44f18559a44f68b743e7c5604e. The text.py git blob hash 0baee615bec56eb62715a9760c86bdd6965d2ea4 and 16,746-byte length were verified, and its own identity fingerprint a42511df9eea08a664074c885db6a21f5db7319504b23d96e82bf79697749cf7 matched. License Apache-2.0, copied unchanged here; these two Java classes are modified ports of upstream deterministic functions. No upstream model/dictionary/voice/runtime code included.

## Actual new implementation and independent parity
- Java normalization, pause punctuation splitting, decimal/time protection, Arabic/Latin run segmentation, contextual Arabic cue string, Egyptian prefix/article handling and ordered Arabic runs.
- Exact append-only 84-symbol inventory, tokenize received custom-arz IPA with stress/gemination and original English article assimilation/optionality.
- Independent upstream source was executed only for its pure functions (no synthesis, native model, dependency calls or user data) and emitted a fixture TSV using the existing 100 original synthetic sentences, plus 20 independent IPA examples and 48 article/initial-position cases. This is not a tokenized 100-sentence corpus.
- Compiled in a private temporary workspace with JDK 21 Java 8 source/target for the logic; ran **369/369 exact comparisons**, including 100 normalization/context/phrase-run cases ×3, 20 IPA cases, 48 article cases, full symbol order. Java 8 bootclasspath was unavailable, so no Android SDK/API/runtime build claimed. Sources and expected fixtures saved before next cloud work.

Replay:
```sh
P=app/src/androidTest/java/com/iamahmedgamal/reader
mkdir -p /tmp/readvox-planning-classes
javac -source 8 -target 8 -d /tmp/readvox-planning-classes "$P/CairenePlanning.java" "$P/CaireneIpaTokenizer.java"
javac -cp /tmp/readvox-planning-classes -d /tmp/readvox-planning-classes tests/CairenePlanningCheck.java
java -cp /tmp/readvox-planning-classes CairenePlanningCheck tools/tts-research/cairene-synthetic-corpus.tsv tests/fixtures/cairene-planning-upstream-20261228.tsv
```

## Actual gap, no substitute
The official _egyptian call requires the entire contextual Arabic runs in one custom arz_frontend processing invocation, not one eSpeak call per word. Its Python lexicon, homograph, gender, sandhi and context normalization must be ported or run in a separately verified embedded runtime; its exact GPL espeak fork/compiled arz dictionary are not stock Android TTS. English _english depends on dizione with its lexicon/NPZ and rule pipeline. These backend calls are still unavailable on Android ARM; the Java IPA tokenizer takes only externally obtained exact IPA. Native dependency integration, full exact dynamic parity for five original sentences and 100 corpus, ARM measurements, private long-form voice acceptance, provenance and licensing clearance remain mandatory. No production path or fallback added.
