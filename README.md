# Reader (working name)

Native Android (Kotlin + Jetpack Compose) read-aloud app. Free tools only, everything runs on device.

Phase 1: share/paste link/pick file (PDF, EPUB, DOCX, TXT) -> on-device text extraction -> chapters -> system TTS in a foreground service, lock-screen controls, sleep timer, resume at the exact sentence.

Builds are local. Nothing runs in CI and nothing is deployed from this repo.

```
# needs JDK 17, Gradle 8.11.1 and an Android SDK with platform 36 + build-tools 35
echo "sdk.dir=/path/to/android-sdk" > local.properties
gradle :app:assembleDebug
```

Tests are local too: the pure-module suite is `tests/TestMain.kt` (compiled with a standalone
`kotlinc` against small Android stubs), and the Worker suite is `node --test worker/test.mjs`.
See docs/HANDOFF.md for the current state and docs/RESEARCH.md for voice research.
