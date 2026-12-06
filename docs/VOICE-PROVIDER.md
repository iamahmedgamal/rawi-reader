# The voice is a provider, not the reading path

> Chosen voice and licence record: docs/VOICE-CHOICE.md (Nabra-82M, `apache-2.0`).

The reader no longer has "a voice". It has a seam: `SpeechEngine` (player/SpeechEngine.kt), and
everything that reads asks the same questions of whatever implements it.

## What exists now

- **`PiperEngine`** (player/PiperEngine.kt) wraps a bundled model and implements `SpeechEngine`.
  Its `id` is part of every audio cache key, so one engine can never play another's audio, and a
  better model is a new `id`, not a new reading path.
- **`PiperVoice`** (player/PiperVoice.kt) is the part that can be checked without a phone: Arabic
  text -> the phoneme ids the model was trained on -> 16-bit samples. It is plain Kotlin with the
  ONNX session injected as a `Runner`.
- **`ArabicG2P`** (voice/ArabicG2P.kt) produces the phonemes, clean-room, Apache-2.0. This is what
  keeps espeak-ng (GPL-3.0) out of the app entirely.
- **`VoiceCatalog`** (player/PiperAndroid.kt) loads `assets/voices/clartts/` and returns the engine,
  or null when no voice is installed. Null is the old behaviour: whatever else may speak does.
- **`ReadingService`** asks `ProviderPolicy.sourceFor` as before. When the answer is `ON_DEVICE` it
  renders the sentence on a background thread, writes it once under the voice cache, and plays it
  through the same player cached clips use. A render that produces nothing falls back for that
  sentence only and cannot loop.

## Why the seam exists

The seam exists because of the phonemes. `ArabicG2P` is a clean-room, Apache-2.0 Arabic
grapheme-to-phoneme written to match the symbol inventory the Piper Arabic models were trained on.
That is what keeps espeak-ng (GPL-3.0) out of the app: before it, every Piper voice was
unshippable however good it sounded, because the phonemiser was the licence problem, not the
weights. With the phonemes ours, any future model that speaks IPA drops in behind the same seam
without touching playback, and the GPL never comes back in through a dependency.

## What ships, and where the voice comes from

`app/src/main/assets/piper/` needs two files that are **not in the repository** (63 MB of weights):

- `ar_JO-clartts-medium.onnx` — the CLArTTS Piper voice, CC BY 4.0 (model card).
- `ar_JO-clartts-medium.onnx.json` — its config: `phoneme_id_map`, `audio.sample_rate`, `inference.*`.

`tools/fetch-model.sh` fetches both from `rhasspy/piper-voices` and refuses a file whose SHA-256 has
moved (model `51b34b7b…bc8a09`, config `45a33261…b189bd`). A **release** build fails loudly when they
are absent; a **debug** build proceeds without them and reads with no bundled voice, which is the
behaviour before any of this existed. Nobody ships a silent reader by accident.

## What is checked, and what is not

- `tests/PiperCheck.kt` (`SUITES=piper tests/run-jvm.sh`) checks the id path against the ids the
  piper library itself produced for the same phonemes, plus sample scaling, silence, clipping and
  the order of the scales.
- Not checked: the ONNX call on a device, how fast a render is on a phone, and how it sounds.
  Those are device facts.

## The asset must be stored, not deflated (found 6 Dec 12:16)

First APK with the voice inside had `assets/piper/ar_JO-clartts-medium.onnx` **Defl:N**. A compressed
asset has no file descriptor, so `assets.openFd()` throws, `OrtRunner` fails, `VoiceCatalog.engine`
returns null, and the app reads with no voice at all — the silent reader, arriving as a shrug rather
than an error. Two fixes, both in:

- `androidResources { noCompress += listOf("onnx") }` so the model is **Stored** and has a descriptor.
- `OrtRunner` no longer trusts `openFd`: if it throws, a copy larger than 1 MB is accepted as complete.

Verified in the built APK: `63221984 Stored assets/piper/ar_JO-clartts-medium.onnx`.
