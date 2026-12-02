# Free TTS options log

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
