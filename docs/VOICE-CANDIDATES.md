# Voice candidates: licence matrix, measurements, and what is still unverified (2026-12-06)

The bar, set by Ahmed and not negotiable: it must sound like a person reading, it must cost nothing, and it
must run offline. Pace is measurable. Expression and naturalness are his listening judgment, not mine, and
nothing in this file claims them.

## Licence, in three layers, because they are three different questions

A voice is not one licence. What ships in an APK is a model, a runtime and a training set, and each has its
own terms.

| Layer | Candidate | Terms | Source |
| --- | --- | --- | --- |
| Model weights | `ar_JO-clartts-medium` | Attribution 4.0 International (CC BY 4.0) | model card: https://huggingface.co/rhasspy/piper-voices/blob/main/ar/ar_JO/clartts/medium/MODEL_CARD |
| Training set | CLArTTS | card states "Attribution 4.0 International"; the dataset site `https://www.clartts.com/` did not respond when checked, so the attribution text still needs a second source | same model card |
| Runtime | `piper-tts` 1.9.0 (the package installed here) | **GPL-3.0-or-later**, home page `http://github.com/OHF-voice/piper1-gpl` | `pip show piper-tts`, and https://github.com/OHF-Voice/piper1-gpl |
| Runtime | onnxruntime | not yet verified from a primary source | — |
| Model weights | `ar_JO-kareem-low`, `ar_JO-kareem-medium` | **unresolved**: card says "License: See URL", and that URL (`github.com/AliMokhammad/arabicttstrain`) has no licence file (`license.spdx_id` null via the GitHub API). Research only until this resolves. | model cards |
| Model weights | `facebook/mms-tts-ara` | `cc-by-nc-4.0`, non-commercial | Hugging Face model card API |
| Model weights | Replica | licence forbids commercial use, and too big for a phone (2026-12-04 round) | earlier research, recorded in the reader workstream |
| Runtime | the phone's own TTS | refused by this repo at configuration time for release builds | `app/build.gradle.kts` |

**The finding that matters most: the runtime is GPL-3.0.** A model under CC BY 4.0 does not make the stack
shippable if the engine that runs it is copyleft. That question is open and it is bigger than the voice
choice, so it comes before more renders.

## Measured on this host (one core, no phone involved)

Same paragraph, 32 words, for all three Piper Arabic voices:

| Voice | audio | pace | synthesis (two runs) | model file |
| --- | --- | --- | --- | --- |
| `ar_JO-clartts-medium`, card settings | 13.31 s | 2.41 words/s | 1.29 s, 1.20 s | 63,221,984 bytes |
| `ar_JO-kareem-low` | 19.42 s | 1.65 words/s | 1.33 s, 1.37 s | 63,201,294 bytes |
| `ar_JO-kareem-medium` | 20.22 s | 1.58 words/s | 1.72 s, 1.94 s | 63,201,294 bytes |

The CLArTTS render uses the settings its card recommends (`noise_scale` 0.5, `noise_w_scale` 0.333); the
first render at Piper's defaults is superseded.

**Words verified against the paragraph**, not assumed: the transcript of the CLArTTS render, read back
through the transcription tool, matches the source text word for word; the only differences are diacritics
and punctuation, which is what a transcript of correct speech looks like.

These are host numbers. Nothing here is a phone number. Packaging, on-device speed and APK size are
**untested**, and no build size is claimed until one is built.

## Still to qualify

- KemeTone (Apache, Egyptian): needs a PyTorch install of roughly 800 MB; the box has 491 GB free, so the
  install is affordable, and it is its own run.
- Kokoro: no Arabic voice found so far; the absence needs confirming from its own model card, not assumed.
- onnxruntime's own licence, from a primary source.

## How the decision gets made

I narrow on the measurable half: licence at all three layers, offline, size, speed, and words actually
spoken. The surviving files go back in one set with their numbers, and the ear that decides is Ahmed's.
