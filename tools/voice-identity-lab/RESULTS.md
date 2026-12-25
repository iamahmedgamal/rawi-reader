# Actual offline ReadVoxa narrator identity screen (2026-12-26)

**Decision: no valid same-speaker Egyptian ↔ MSA ↔ English production route demonstrated.** Native MSA/EN Supertonic presets are a candidate. Do not stitch Tiny-Voca voices to a Supertonic preset and present them as one narrator. No model, synthesized WAV, embedding, other voice target, or private document is shipped or committed.

## Equipment and integrity

- Sherpa ONNX CPU runtime v2.0.4, Linux x86_64, one inference thread; pinned 128,774,318-byte Supertonic3 archive SHA256 82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427, all seven model assets verified.
- ERes2Net official Sherpa [public export](https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/3dspeaker_speech_eres2net_sv_en_voxceleb_16k.onnx), 26,485,264 bytes, SHA256 c4947caf150b8502fdd75bbe4089b971ab1ec42e90ee3ba547faca2cde44d9ee, 192-dimensional normalized embeddings. It is an English VoxCeleb speaker verifier, **not calibrated for Arabic, synthetic voices, or cross-language perception**. Compare within this screen only; no claims of biometric identity.
- Four small publicly available publisher-generated Tiny-Voca Egyptian demos (two female, two male, one mixed and one Arabic from each), pinned [revision 608ae27657690b44f18559a44f68b743e7c5604e](https://huggingface.co/oddadmix/tiny-voca-neural-egyptian-code-switching/tree/608ae27657690b44f18559a44f68b743e7c5604e/samples), hashes in JSON. They were used as read-only *synthetic* comparison samples, not real-person reference voices or cloning targets; no rights-uncleared sample/audio shipped. The model card has Apache-2.0 metadata, underlying training dataset/provenance separately unresolved.
- 10 official Supertonic presets (F1–F5, M1–M5), two original MSA sentences plus two English sentences each: 40 outputs, 44.1kHz, six steps, speed1. All finite, nonzero, zero clipped samples. Total 231.961s generated, 101.365s synthesis wall time, mean per-utterance RTF .439 (range .370–.529). Peak process RSS 541.4MiB including TTS and verifier and scientific runtime; **not Android runtime**. No waveform retained or exported.

## Independent speaker screen

| Comparison | Mean | Minimum | Maximum |
|---|---:|---:|---:|
| Native same Supertonic preset, AR↔EN | .539 | .397 | .671 |
| Different Supertonic presets, AR↔EN | .152 | -.066 | .442 |
| Tiny-Voca demos same female | .803 | n/a | n/a |
| Tiny-Voca demos same male | .893 | n/a | n/a |
| Tiny-Voca demo female vs male | .222 | .159 | .270 |

No calibrated threshold; ranges overlap and this is a small screen. The positive within-system same-preset margin is useful but not native-ear or word/phoneme validation. Best observed cross-engine means:

| Target demo voice | Supertonic preset | AR→EGY | EN→EGY | Average across AR and EN |
|---|---|---:|---:|---:|
| female | F2 | .421 | .199 | .310 |
| female (near alternative) | F5 | .423 | .174 | .298 |
| female (Arabic-only highest) | F3 | .464 | .073 | .268 |
| male | M4 | .483 | .294 | .388 |

These values are far below within-Tiny-Voca same-voice scores. Even the best Arabic candidate may fail English. **Matching names, sex, speed or pitch do not establish speaker identity.** Prior OpenVoice V2 experiment showed partial tone alignment at ~.9 RTF and did not verify Egyptian pronunciation/ASR; it cannot repair accent or phonemes. A third-party [supertonic3-tts style search](https://github.com/DavidValin/supertonic3-tts) uses multiple synthesis/embedding-optimization probes, not an official Egyptian voice encoder. It does not solve phoneme correctness and has not been run here; do not market as cross-dialect cloning.

## Next implementable route
1. Retain one explicitly chosen Supertonic sid per fictional role across supported MSA/EN. F1/F5/M4 score strongly for AR↔EN on this tiny objective screen; native listening still decides. Do not hardcode a winning voice from cosine.
2. Split foreign phrases only when explicit language handling is needed; native mixed-sentence versus split must be compared by ear. Prior mixed run had substantial boundary silence, so crossfade only silence and no word truncation. Language detection of Egyptian versus MSA is not deterministic in ambiguous text. User override remains necessary.
3. Optional Egyptian provider waits rights/provenance, adequate native-Egyptian hearing/word preservation, and actual Android port. Tiny-Voca prior 27MB graph plus ~42MB Egyptian dictionaries and English frontend achieved .03–.11 host RTF but its grammar frontend cold startup was >90s in full mode and publisher English recall has important omissions. No model is cleared here. No silent substitution of MSA for Egyptian.
4. For same-person all-three-language release, require jointly-trainable licensed/consented reference or proven cross-engine alignment with native accent retained. A larger desktop teacher and distillation could be investigated when genuinely free owned hardware and synthetic training rights are verified. No arbitrary public figure voices or automatic character identity claims.
5. Research-only deterministic explicit cast planner passes 8/8 tests: same role→same preset across MSA/EN, exact span preservation, unassigned role audit as narrator, no unsupported EGY or unknown script silently rendered, no unverified cross-engine identity generated. Pure prototype does not modify production engine, perform speech inference, or claim naturalness.

Next acceptance gate: ≥100 unseen native EGY/MSA/EN/mixed sentences with names/numbers/negation, word-preservation transcriptions, blinded bilingual panel scoring pronunciation/expressivity/character consistency, timing/seam listening, midrange Android thermal/memory/acoustic output tests, and verified rights. No public release or paid dependency.

Reproduce using adjacent README and identity_bench.py. Numeric JSON only: identity-bench.json. No audio or embeddings. Source checkpoint is independent from Android model and accessibility lanes.
