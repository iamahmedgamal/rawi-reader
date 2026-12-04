# Free TTS options log

## 2026-12-04 (online voice + word timings)
- **Inworld TTS (`inworld-tts-2`) is the online voice.** `POST https://api.inworld.ai/tts/v1/voice`,
  `Basic` auth with the account key, body `{text, voiceId, modelId, language, audioConfig, timestampType}`,
  audio returned base64 as OGG Opus 48 kHz / 64 kbps. Languages `ar`, `arz`, `en`. Voices tried:
  Youssef, Tarek, Mariam, Omar. The key lives only in the Worker; the app never holds it.
- **Why online:** the founder rated both on-device candidates (Supertonic, tiny-voca) "very bad" for
  Arabic, so the offline path is a fallback, not the default.
- **Hard limits measured against the API, not assumed:** 2000 UTF-16 units per request, 2 requests
  concurrently, roughly 40k characters of free credit. A request for a whole 1204-character page
  failed; five 240-character paragraphs succeeded, which is why the cache unit is a paragraph of
  about 200-250 characters and never a whole page. Text over 2000 units is refused, not split.
- **Word timings:** the same call returns `timestampInfo.wordAlignment` (`word`, `startTimeSeconds`,
  `endTimeSeconds`) when asked with `timestampType: WORD`. Stored next to the audio and served by the
  Worker, so the page view can highlight the word being spoken instead of guessing from the sentence.
- **Credit is finite**, so the Worker has a daily character ceiling (default 20000) that stops
  generation outright, plus an off switch that keeps cached audio playing.


Running log of free/open options for reading aloud. Newest first. Only things with a licence that allows a published free app.

## 2026-12-02 (from the founder's 3-model review + licence check against primary sources)
- **System TTS (Android)**: Phase 1 default for Arabic. Free, offline, background-safe. Quality depends on the user's installed voice (Google / Samsung / RHVoice).
- **Kokoro (Apache-2.0)**: planned for English, on-device via ONNX. Deferred if it complicates phase 1.
- **Audar Flash (553M, GGUF)**: licence checked clean for commercial use. Phase 2 test: Egyptian dialect quality, long-text weakness (makers say so), speed on mid-range phones. Pre-render per chapter rather than live.
- **SILMA TTS v1 (150M, F5-TTS, Apache-2.0 weights / MIT code)**: candidate for Modern Standard Arabic. Needs on-device runtime work.
- **Habibi-TTS (EGY/MSA)**: licence clean, research-grade. Test only.
- **VoiceTut-TTS**: REJECTED for shipping. Fine-tuned from OmniVoice weights which are CC-BY-NC. Listen as a quality reference only.
- **Lector** (competitor): free offline reader, but system voice only. Gap = expressive Arabic voice.

## Open questions
- Arabic PDF extraction: test on real files (reversed letters, columns). Current approach: NFKC + optional line reversal in `extract/ArabicFix.kt`.
- Audar pre-render pipeline: size of audio per chapter, storage cost on device.
