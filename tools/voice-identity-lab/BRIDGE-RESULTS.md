# OpenVoice V2 INT8 Egyptian → common official synthetic narrator, actual test

**Verdict: not release-ready.** A compact converter really shifts tone color, but the tested female and male Egyptian samples do not convincingly converge to one MSA/English preset; word-preservation screen deteriorates on several inputs and host synthesis + conversion would run at or slower than real time. No Android device/evaluation by human ears. No raw synthesized speech, publisher demo audio or embeddings distributed. Do not run this converter during user playback or advertise a unified natural narrator.

## Exact experimental setup
- Previous 40-output identity experiment established F2 as the highest female combined EGY comparison among the ten presets and M4 the highest male. These are not same narrator claims; they are candidates for a *new experiment*.
- Four public publisher-generated synthetic Tiny-Voca samples (female/male, mixed sentence/pure Egyptian sentence, exact revision/hashes from identity screen). They were used in a bounded private engineering test only; data/teacher provenance unresolved and no waveform redistributed. No real-person reference or arbitrary voice clone.
- For each role generated two official Supertonic3 synthetic reference texts, one Arabic and one English, with that preset and 6 steps, 1.0 speed. Average the two OpenVoice tone embeddings, not an identity guarantee. Original independent ERes2Net verifier compares each source and output with both synthetic references.
- MIT-labelled OpenVoiceV2 community ONNX pinned revision 1be2e319a10a88ff2d268eb1ec2977740df729f2: encoder 836,521B (SHA256 2e8b8b34c880b6f5759b31e7a8ee4ac0a5eeeca2362ec5d1270c10793703ad02), converter 32,664,984B (SHA256 17c254cb33ca437f192d80e3bdc9cfdde39620aeb995a472345352e393955b64). Both matched. [Model card](https://huggingface.co/moonbox-dev/OpenVoiceV2-ONNX), upstream [MIT](https://huggingface.co/myshell-ai/OpenVoiceV2). NumPy 1024 Hann/256 hop, reflect pad384, 22.05kHz, ORT1.23.2 CPU one thread, seed0 converter noise. Supertonic reference synthesis is stochastic (not seeded by Sherpa API), so repeated numerical identity results need not be byte-identical.
- Paired local independent Whisper Tiny multilingual quantized ASR, 103.61MB, pinned revision 65176e2deb88badc814a94058666cadccc29b61c, exact hashes in JSON. Arabic forced `ar`, transcribe task, English control `en`; default ASR tokens/sec 6 in first pass generated truncation warnings for several Arabic lines. Focused repeat of two female demos raised to 16, **no warnings**, no raw audio retained. This small English-trained speaker verifier and Tiny ASR are uncalibrated for Egyptian and cannot replace native listening or prove word deletion/retention.

## Identity and latency (full actual pass)

| Synthetic source | Target | AR reference cosine before → after | EN reference cosine before → after | Converter RTF |
|--|--|--:|--:|--:|
| EGY female mixed | F2 | .449 → .513 | .198 → .201 | .941 |
| EGY female pure | F2 | .406 → .530 | .184 → .218 | 1.084 |
| EGY male mixed | M4 | .415 → .579 | .258 → .373 | 1.065 |
| EGY male pure | M4 | .444 → .569 | .284 → .337 | 1.312 |
| same-target AR control | F2 | .841 → .754 | .410 → .273 | 1.029 |
| same-target EN control | F2 | .450 → .350 | .774 → .589 | 1.085 |

All 6 outputs finite/nonzero, zero clipping. EGY duration shift only −2.49 to −9.39ms; preserving duration **does not prove words retained**. Focused female rerun also showed partial similarity gains but weak English-reference match .237/.303 and converter RTF ~1.02/1.00. Conversion peak process RSS 725.0MiB (includes native TTS, verifier and runtime, not isolated Android memory); full with ASR 835.6MiB. Focused 712.7MiB conversion / 820.1MiB ASR peak. Android performance, energy, and thermal behavior unmeasured. Prior EGY acoustic frontend inference ~.03–.11 host RTF, so extra conversion already hurts ahead-of-playback throughput. Do not apply this to all supported voices: even same-target controls lose similarity.

## Word preservation screen (CER)
Whisper Tiny is noisy (baseline Arabic WER rises to ~.73 even before conversion) and initial default token cap sometimes truncated. Treat as risk signal—not proof that each actual word was changed.

| Source | Expected text CER before | Expected text CER after | ASR before→after CER |
|--|--:|--:|--:|
| EGY female mixed (initial) | .224 | .508 | .403 |
| EGY female pure (initial) | .197 | .303 | .214 |
| EGY male mixed (initial) | .343 | .448 | .280 |
| EGY male pure (initial) | .258 | .242 | .0185 |
| same-target AR control | .098 | .137 | .080 |
| same-target EN control | 0 | 0 | 0 |
| EGY female mixed (higher token budget repeat) | .224 | .478 | .436 |
| EGY female pure (higher token budget repeat) | .136 | .182 | .167 |

Higher budget did not recover the major discrepancy. The converter's timing and finite waveforms are engineering successes only; preserving mixed entity words and Egyptian accent is not proven. No listening, WER of actual native-heard words, MOS, expression, or 100% speaker identity claim.

See BRIDGE-PLAN.md for specific compact training route and exact primary source/data/license/size triage. The best no-paid-service route now is *one role/speaker identity trained jointly on verified same-identity Egyptian, MSA and English speech*, not assembling existing presets or applying a heavier converter blindly. A rights-cleared synthetic/consented corpus and bounded owned-GPU training are prerequisites. No production EGY model or release exists in this experiment.
