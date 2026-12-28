# ReadVox local narration recovery — source-only review (28 December 2026)

Base: `8e48ebff5c2798b6cbc539a85ea96d6168eb7e78` (library design/build evidence).
Independently checked the separate Cairene G2P lab handoff at `2ffcc92411deed5f67d389ac617a53b496dc1838`; not merged or activated.

## User-visible problem and fix

- A local model bootstrap could return no callback indefinitely, leaving the player waiting. It now has a 30-second deadline. If the user requested Play, it pauses and reports the failure; text remains visible.
- A local sentence render could block the serialized native executor. It now has a 45-second deadline. If still on that exact document, chapter, sentence and playback generation, the service pauses at that sentence. It will not advance unread content, switch to an unapproved voice, or upload text.
- Once the current operation has timed out, repeated retry presses cannot queue work behind that hung operation. Obsolete queued render work skips execution, and obsolete/timed-out callbacks cannot start audio. Retrying is possible after the worker actually returns; this is a UI/queue deadline, not native cancellation.
- Fixed a separate pre-existing issue: `markNeedsNetwork` sets the error, then `pauseNow` publishes a fresh `PlayState` that previously dropped the failure flag/reason. State now preserves this reason across notification/player publications. New book/play/model refresh/manual retry clears it at the appropriate boundary. Both Arabic and English details distinguish timeout from an absent narrator while explicitly keeping text on-device.
- Only local narration was changed. Explicit optional platform voice behavior remains governed by the user's choice; production cloud/phone speech is not enabled.

## Verification

- Pure Kotlin 1.9.24 executable test: `LocalNarrationWatchCheckKt`, **19/19** named checks, including duplicate/stale completion, old timer, queued supersession, blocked retry flood, late output, recovery and separate initialization/render watches.
- Existing compiled Kotlin harnesses SpeakRules, VoiceLabel and SleepTimer: **ALL PASS** each. The repository's aggregate shell driver also reports unrelated missing test dependencies (jsoup/PDFBox) as failures; these broader suites were not run.
- `python3 tests/test_local_narration_wiring.py`: **5/5** source-wiring regression checks, including the actual publish-state failure regression and UI locale mapping. This is not an Android runtime test.
- `python3 tests/copy-check.py`: ALL PASS, 318 keys per locale, 280 used in code. `git diff --check`: clean.
- No Android SDK/Gradle cache was available in the cloud workspace; full APK build, native failure injection, emulator/device screenshots and ARM G2P remain **unverified**. No GitHub Actions dispatched; all workflow triggers on this base are manual only.

Follow-up: independently build on the existing isolated Android lab, simulate slow initializer and render using a debug-only fake local voice, verify Play → timeout → exact sentence/pause → manual retry, and verify process/audio-focus cleanup. The new Egyptian model remains a research candidate: Android frontend parity, ARM profiling, long-form listening and rights/provenance review still block production activation. No model, user audio, credentials, or public binaries included.
