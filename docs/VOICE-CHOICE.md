# The voice: chosen, with its licence written down

> **Correction, 13 December 2026 — read this before the rest.** What ships in the APK is
> `GhaythMahadin/tiny-voca-arabic-v2.1` (Apache-2.0), not CLArTTS and not Nabra. CLArTTS was removed
> from the build on 9 December after Ahmed rejected it by ear, and Nabra never shipped: its ONNX export
> died on this box and it has never run on a phone. The asset is the truth:
> `app/src/main/assets/voice/tinyvoca/model.onnx` with `model.json` beside it - 4.5M parameters,
> 21 MB ONNX, 24 kHz mono, two voices (ids 7001 and 7003), Modern Standard Arabic only
> (`PiperEngine.covers` returns true for Arabic alone), front end `ArabicG2P` phonemes plus
> `ArabicVowelGuess` harakat in piper's id order, engine id `piper-<name>-v1`.
> Measured prosody on the same sentence, semitone spread of the F0 track: Nabra 3.41, micro-voca 2.55,
> tiny-voca 2.23. So the shipped voice is the least expressive of the three, and it is in the class
> Ahmed has already rejected. Everything below is the 6 December record and is kept as history, not as
> a description of the build.

Ahmed, 6 Dec 12:0x: «ممكن تفكر في موضوع الرخصة وتشتغل ... احنا مش بنبيع يعني فبعد اذنك اشتغل زي
ما انت عايز.» He also said he will not grade samples; the choice is ours. So: one voice, chosen here,
recorded with the exact licence as written, and kept behind `SpeechEngine` so replacing it is one file.

## Chosen: Nabra-82M (`oddadmix/Nabra-82M-v0.1`), voice `af_msa`

Why, in short: it is the only candidate that is both a large-model neural voice (82M, StyleTTS2 with a
PL-BERT prosody predictor, fine-tuned from Kokoro-82M) and passes the word-for-word transcription gate
on two sentences, and its phoneme inventory is the espeak-ng `ar` set our clean-room `ArabicG2P`
already emits, so it drops behind the seam with no GPL component in the app.

| | |
|---|---|
| Parameters | ~82M |
| Architecture | StyleTTS2 / ISTFTNet (Kokoro-82M fine-tune) |
| Sample rate | 24 kHz mono |
| Voices | one: `af_msa`, female, MSA |
| Input | diacritized Arabic (tashkeel) |
| Speed | vendor: RTF < 1 on CPU; measured here: 2.5 s of audio rendered in well under a second of compute on 1 vCPU |
| Front end | normalize -> diacritize (camel-tools or CATT) -> espeak-ng `ar` IPA -> clean (drop syllable dots, keep ʕ/ħ) |

**Licence as written:** the repository card's metadata field is `license: apache-2.0`
(https://huggingface.co/oddadmix/Nabra-82M-v0.1). There is **no separate LICENSE file** in that repo:
the card's frontmatter is the whole record. The card states it follows Kokoro-82M (Apache-2.0) and
StyleTTS2 (MIT), and that diacritization uses camel-tools / CATT (Apache-2.0).

**Reproduced here (6 Dec, this box):** both sentences transcribe back word for word through the same
transcription check that rejected KemeTone:
- «ثُمَّ جَاءَ الصَّبَاحُ كَمَا جَاءَ غَيْرُهُ.» -> ثم جاء الصباح كما جاء غيره.
- «وَكَانَ يَجْلِسُ كُلَّ مَسَاءٍ عَلَى الْمَقْعَدِ نَفْسِهِ، يَنْتَظِرُ أَنْ يَمُرَّ بِهِ أَحَدٌ فَيَسْأَلَهُ عَنْ يَوْمِهِ.» -> transcript identical apart from the comma.

Audio: `/downloads/nabra-af_msa.wav`, `/downloads/nabra-long.wav` (24 kHz mono).

A note on one trap: the upstream `kokoro` package renders this model as **noise** (constant RMS,
"no speech detected"). It needs the fork `Oddadmix/kokoro`, which carries the Arabic config and the
`ʕ`->7 / `ħ`->8 embedding slots. That is a deployment fact, not a detail: the Android port must use the
same vocab mapping, or it will produce noise that looks like a model problem.

## The runner-up, and why it is not the pick

`oddadmix/micro-voca-arabic` and `GhaythMahadin/tiny-voca-arabic-v2.1` (both Apache-2.0, 12 MB and
21 MB ONNX, eight voices, 24 kHz) also pass the transcription gate and are far cheaper to ship. They
are 2.3M and 4.5M parameter source-filter models; the vendor's own DNSMOS P.808 is 3.73 and 3.76.
They stay in the repo as the fallback if an 82M model proves too heavy for a phone. Measured pitch
movement on the same sentence (semitone spread of the F0 track, a proxy only, and the voices differ in
gender): Nabra 3.41 st, micro-voca sm3 2.55 st, tiny-voca sm3 2.23 st.

## Licence record, per candidate

The licence as written, where it is written, and whether it was run here.

| model | licence field as written | where | LICENSE file in repo | ran here | transcription |
|---|---|---|---|---|---|
| oddadmix/Nabra-82M-v0.1 | `apache-2.0` | https://huggingface.co/oddadmix/Nabra-82M-v0.1 | no (card metadata only) | yes | word for word |
| oddadmix/micro-voca-arabic | `apache-2.0` | https://huggingface.co/oddadmix/micro-voca-arabic | yes | yes | word for word |
| GhaythMahadin/tiny-voca-arabic-v2.1 | `apache-2.0` | https://huggingface.co/GhaythMahadin/tiny-voca-arabic-v2.1 | yes | yes | word for word |
| abdullah/tiny-voca-ar-v2 | `apache-2.0` | https://huggingface.co/abdullah/tiny-voca-ar-v2 | yes | no (own vocoder + front end) | - |
| oddadmix/Nabra-82M-MLX | `apache-2.0` | https://huggingface.co/oddadmix/Nabra-82M-MLX | - | no (MLX, Apple only) | - |
| Rabe3/kemetone | Apache-2.0 | https://huggingface.co/Rabe3/kemetone | - | yes | no speech detected |
| nineninesix/kani-tts-400m-ar | `other` | https://huggingface.co/nineninesix/kani-tts-400m-ar | - | no (400M, voice-clone shaped) | - |
| facebook/mms-tts-ara | `cc-by-nc-4.0` | https://huggingface.co/facebook/mms-tts-ara | - | no | - |
| rhasspy piper ar_JO clartts medium | card: dataset "Attribution 4.0 International" | https://huggingface.co/rhasspy/piper-voices | - | yes (previous lane) | word for word |

Ahmed's ruling removes the licence gate for choosing. It does not remove the record: this table is what
we would point at if the voice ever had to be replaced.

**The licence test, as Ahmed set it (6 Dec 12:08):** «سيب قصه البرو ... طالما الحاجه مش بدفع لها انا
فلوس او تمنع الحاجه ان هي تنزل على جوجل بلاي كمل شغل عادي.» Two tests only: it costs him nothing, and
it does not stop the app going on Google Play. A "Pro" tier is not a factor and the non-commercial
caveat is withdrawn as a blocker. Nabra is Apache-2.0 and passes both outright.

## The seam, and the rule that protects it

`SpeechEngine` (player/SpeechEngine.kt) is the only place a voice is named. `PiperEngine` is the one
implementation today; `NabraEngine` will be the next. Its `id` is part of every audio cache key, so a
swap never replays another engine's audio. No model id, voice id or file name appears anywhere outside
`VoiceCatalog` and the engine itself: adding a voice is one new file plus one line in the catalog.

## What was tried for the phone and parked (6 Dec, 12:08)

The ONNX export of Nabra-82M does not fit this 2 GB box: the dynamic-shape export and a fixed
48-token export were both killed with exit 137 (out of memory). An export that needs a bigger machine
is a scheduling problem, not a design one: it runs on any box with 8 GB, and the graph is a plain
StyleTTS2 with `disable_complex=True`, so it is exportable. Until then Nabra runs on the host through
PyTorch, and the app keeps CLArTTS behind the seam.

## The picker pass (6 Dec 13:0x): no list, and the seam unchanged

The rule: **no list of voices is shown.** The bundled voice is the voice; the phone voices are not
offered beside it. `VoiceCatalog.installed()` is a cheap asset check, and when it is true the reading
screen's voice line states «صوت راوي، يقرأ بدون إنترنت» instead of a button, and the bar loses its
voice icon. A build with no bundled model (a debug build without the fetch step) keeps the picker,
because that build has nothing else to read with. Both states are frames:
`voice-line-bundled.png`, `voice-line-picker.png`.

What ships today and what is next, in one place:

| | shipped voice | upgrade voice |
|---|---|---|
| model | **tiny-voca-arabic-v2.1** (what actually ships since 9 Dec; this row said CLArTTS until 13 Dec) | Nabra-82M (`oddadmix/Nabra-82M-v0.1`), voice `af_msa` |
| licence as written | model card: dataset "Attribution 4.0 International" (CC BY 4.0) | repository card metadata `license: apache-2.0` |
| where | https://huggingface.co/rhasspy/piper-voices (ar/ar_JO/clartts/medium), dataset https://www.clartts.com/ | https://huggingface.co/oddadmix/Nabra-82M-v0.1 |
| LICENSE file in repo | n/a (model card) | **none**; the card frontmatter is the whole record |
| runs on a phone today | yes: bundled ONNX, `PiperEngine`, 63 MB | not yet: PyTorch only, ONNX export needs more than 2 GB |
| needs a diacritizer | no | yes (CATT, 93 MB, sized in docs/DIACRITIZER.md) |

**Why it sounds human, in the only terms I can honestly offer.** I do not hear. For CLArTTS the render
of a passage was compared with the human recording of the same passage from the dataset: duration 13.21 s
against 13.31 s, pitch spread 2.13 against 2.16 semitones, loudness variation 0.73 against 0.74. The
synthetic voice carries the human recording's timing and prosody almost exactly, which is the closest
thing to "sounds human" that a measurement can say, and it is not the same as hearing it. The ear
verdict is Ahmed's.

**The future constraint, written down so it is not rediscovered:** a non-commercial licence stops being
fine the day Pro ships for money. Ahmed's ruling today is that the test is only whether it costs him
nothing and whether it can go on Google Play, so this is not a blocker for either voice above. It is a
constraint on any voice added later, and the seam is what keeps that a one-file change: `SpeechEngine`
plus one line in `VoiceCatalog`.
