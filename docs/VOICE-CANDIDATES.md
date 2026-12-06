# Voice candidates: licence matrix, measurements, and what is still unverified (2026-12-06)

The bar, set by Ahmed and not negotiable: it must sound like a person reading, it must cost nothing, and it
must run offline. Pace is measurable. Expression and naturalness are his listening judgment, not mine, and
nothing in this file claims them.

## Licence, in layers, because a voice is not one licence

| Layer | Candidate | Terms | Primary source |
| --- | --- | --- | --- |
| Weights | KemeTone `Rabe3/kemetone` (Egyptian Arabic, 82M, 24 kHz, female) | Apache-2.0 | https://huggingface.co/Rabe3/kemetone (card frontmatter) |
| Base weights | `oddadmix/Nabra-82M-v0.1` | Apache-2.0 | https://huggingface.co/oddadmix/Nabra-82M-v0.1 (card metadata) |
| Runtime | Kokoro (`hexgrad/kokoro`) | Apache-2.0 | https://github.com/hexgrad/kokoro (GitHub API) |
| G2P | misaki (`hexgrad/misaki`) | Apache-2.0 | https://github.com/hexgrad/misaki (GitHub API) |
| Inference | onnxruntime 1.23.2 | MIT | installed package metadata (`pip show onnxruntime`), https://onnxruntime.ai |
| Weights | `ar_JO-clartts-medium` | CC BY 4.0 | https://huggingface.co/rhasspy/piper-voices/blob/main/ar/ar_JO/clartts/medium/MODEL_CARD |
| Dataset | CLArTTS | card states Attribution 4.0 International; **unverified from a primary source** because `https://www.clartts.com/` did not respond | same model card |
| Weights | `ar_JO-kareem-low`, `ar_JO-kareem-medium` | **unresolved**: "License: See URL" and that repo has no licence file (`license.spdx_id` null) | model cards; https://github.com/AliMokhammad/arabicttstrain |
| Runtime | `piper-tts` 1.9.0 | **GPL-3.0-or-later** | `pip show piper-tts`; https://github.com/OHF-Voice/piper1-gpl |
| Weights | `facebook/mms-tts-ara` | `cc-by-nc-4.0`, non-commercial | Hugging Face model card API |
| Weights | Replica | licence forbids commercial use, too big for a phone (2026-12-04 round) | reader workstream notes |
| Runtime | the phone's own TTS | refused by this repo at configuration time for release builds | `app/build.gradle.kts` |

### The cross-cutting finding: every Arabic route found so far needs espeak-ng

- The CLArTTS ONNX graph cannot be fed by onnxruntime alone: its config requires espeak voice `ar` and a
  166-symbol `phoneme_id_map`, so the input is espeak phoneme IDs. Running it under a permissive runtime
  still needs an espeak-compatible phonemiser.
- KemeTone's own quick start says it plainly: "You also need **espeak-ng** available to the phonemiser".
  Its `EgyptianG2P` is the component that produces the IPA the model expects.
- espeak-ng is **GPL-3.0** (GitHub API on `espeak-ng/espeak-ng`).

So the licence question that decides this is not the weights and not the inference runtime; it is the
phonemiser. Linked into an Android app as a native library, a GPL-3 phonemiser is a combined work and pulls
the app's own distribution terms with it. Kept as a separate program talking over a pipe, the GPL FAQ reads
it differently. That distinction is an engineering and legal decision, not a measurement, and this file
does not pretend to settle it.

## Measured on this host (one core, no phone involved)

Same paragraph, 32 words:

| Voice | audio | pace | synthesis (two runs) | model file |
| --- | --- | --- | --- | --- |
| `ar_JO-clartts-medium`, card settings | 13.31 s | 2.41 words/s | 1.29 s, 1.20 s | 63,221,984 bytes |
| `ar_JO-kareem-low` | 19.42 s | 1.65 words/s | 1.33 s, 1.37 s | 63,201,294 bytes |
| `ar_JO-kareem-medium` | 20.22 s | 1.58 words/s | 1.72 s, 1.94 s | 63,201,294 bytes |
| KemeTone | not yet rendered | — | — | — |

**Words verified against the paragraph**: the transcript of the CLArTTS render, read back through the
transcription tool, matches the source text word for word; the only differences are diacritics and
punctuation, which is what a transcript of correct speech looks like.

Host numbers only. Packaging, on-device speed and APK size are untested, and no build size is claimed.

## Next, in order

1. Install CPU PyTorch and the Kokoro runtime (the box has 491 GB free, so the install is affordable), render
   KemeTone with the same paragraph, and verify its words the same way.
2. Confirm from Kokoro's own card whether it carries Arabic natively, so the KemeTone route is not the only
   Kokoro-family option.
3. One consolidated audio set with the matrix, and the phonemiser question stated as the decision it is.

## KemeTone: the phonemiser is not the fault (Dec 6, 11:14)

Piper's own bundled espeak bridge (`EspeakPhonemizer().phonemize("ar", …)`) produced a different IPA
string from the one espeakng-loader gave, and KemeTone rendered it to 5.12 s of audio. Transcription of
that render: "No speech detected" — the same result as the loader's IPA. The vendor's own `example.py`
run on this box fails the same way, while the vendor's published sample transcribes word for word.
So the fault is in the local runtime path, not in the phoneme string. KemeTone stays not shippable.

## Offline sweep, licence first (Dec 6, 11:27)

Gate: a render that does not transcribe back word for word is out, whatever it sounds like.

| model | licence | size | ran here | transcript |
|---|---|---|---|---|
| oddadmix/micro-voca-arabic | Apache-2.0 | 12 MB ONNX, 2.3M params, 24 kHz, 8 voices | yes, all 8 voices | word for word |
| GhaythMahadin/tiny-voca-arabic-v2.1 | Apache-2.0 | 21 MB ONNX, 4.5M params, same 8 voices | yes, sm3 and am6 | word for word |
| oddadmix/Nabra-82M-v0.1 | Apache-2.0 | 312 MB torch | no | - |
| abdullah/tiny-voca-ar-v2 | Apache-2.0 | 20 MB ONNX + separate vocos | no, own front end and vocoder | - |
| silma-ai/silma-tts | Apache-2.0 | torch, GB-scale | no | - |
| sherif1313/3arab-TTS-500M-v2 | Apache-2.0 | 500M, voice design step | no | - |
| AliAbdallah/egyptian-arabic-tts-chatterbox | Apache-2.0 | ~2 GB repo, GPU-shaped | no | - |
| nineninesix/kani-tts-400m-ar | "other" | 400M | out on licence | - |
| KemeTone | Apache-2.0 | 82M | yes, earlier | no speech detected |

Note on like-for-like: the voca front end wants diacritized text and its CATT diacritizer was not
installed, so the sentence was supplied with harakat by hand; CLArTTS read it undiacritized. Same
words, different input form. Its phonemizer is a 49-symbol MSA set with no GPL component.
