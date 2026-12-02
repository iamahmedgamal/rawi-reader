# Reader (working name)

Native Android (Kotlin + Jetpack Compose) read-aloud app. Free tools only, everything runs on device.

Phase 1: share/paste link/pick file (PDF, EPUB, DOCX, TXT) -> on-device text extraction -> chapters -> system TTS in a foreground service, lock-screen controls, sleep timer, resume at the exact sentence.

CI builds a debug APK on every push to main (GitHub Actions) and publishes it as the `latest` pre-release.
See docs/RESEARCH.md for TTS engine research.
