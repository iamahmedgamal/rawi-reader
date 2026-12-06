# The voice is a provider, not the reading path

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

## What ships, and what is not in the repo

`app/src/main/assets/voices/clartts/` needs two files that are not committed (61 MB binary):

- `model.onnx` — the CLArTTS Piper voice, CC BY 4.0 (model card).
- `config.json` — its config, including `phoneme_id_map`, `audio.sample_rate`, `inference.*`.

Without them the app builds and runs exactly as before: `VoiceCatalog.engine` returns null.

## What is checked, and what is not

- `tests/PiperCheck.kt` (`SUITES=piper tests/run-jvm.sh`) checks the id path against the ids the
  piper library itself produced for the same phonemes, plus sample scaling, silence, clipping and
  the order of the scales.
- Not checked: the ONNX call on a device, how fast a render is on a phone, and how it sounds.
  Those are device facts.
