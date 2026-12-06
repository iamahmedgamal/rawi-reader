# Voice candidates: what is measured, what is verified, what is not (2026-12-06)

The bar, set by Ahmed and not negotiable: it must sound like a person reading, it must cost nothing, and
it must run offline. This file keeps the three kinds of statement apart, because mixing them is how a
guess becomes a claim.

## Measured on this host (one core, no phone involved)

Piper, voice `ar_JO-kareem-medium`, ONNX, run locally:

- model file 63,201,294 bytes, config 5,024 bytes, 22,050 Hz mono output;
- synthesis of 32 words: 1.75 s and 1.93 s over two runs, model load 0.63 s;
- audio produced: 20.5 s, which is 1.56 words/s, slow for a person reading Arabic aloud.

These are host numbers. Nothing here is a phone number. How a model this size packages into an APK, how
fast it runs on a phone, and whether it fits a sharing limit are all **untested**, and no build size is
claimed until one is built.

## Licence, source-backed

- `ar_JO-kareem-medium`: its MODEL_CARD says "License: See URL", and that URL
  (`github.com/AliMokhammad/arabicttstrain`) returns a repository with no licence file at all
  (`license.spdx_id` is null in the GitHub API). Unresolved, therefore not shippable, whatever it sounds
  like.
- `facebook/mms-tts-ara`: the Hugging Face model card reports `cc-by-nc-4.0`. Non-commercial, so out for an
  app he may publish.
- Replica: the 2026-12-04 round recorded that its licence forbids commercial use and that it is too big for
  a phone. Out.
- The phone's own TTS: this repo refuses the device-TTS flag at configuration time for release builds. Out.

## Still to qualify and render

Piper ships three Arabic voices in total: `ar_JO-kareem-low`, `ar_JO-kareem-medium` (rendered),
`ar_JO-clartts-medium`. The CLArTTS voice is the one to look at next, because its training set is published
with its own terms, which is more than the kareem voice offers. Beyond Piper: KemeTone (Apache, Egyptian,
needs a PyTorch install of about 800 MB on the box, so it is its own run), and Kokoro, where no Arabic voice
has been found yet and the absence needs confirming rather than assuming.

## How the comparison gets decided

Not by me. I narrow on the measurable half (licence, offline, size, speed) and render the same paragraph
through every survivor. The files go back together, with their numbers, and the ear that decides is
Ahmed's.
