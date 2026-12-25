# ReadVoxa — PDF Voice Reader

Native Android (Kotlin + Jetpack Compose) reading app. Open your own PDF, EPUB, DOCX, text or article link. OCR and document processing run locally. The natural narrator remains under validation; optional offline device voice is explicitly selected, never a remote speech API.

ReadVoxa is the provisional display name (same Latin spelling across all locales). The app identity, package and repository location remain unchanged. Google Play is the only intended release channel; public artifacts are blocked pending voice and device acceptance. No trademark clearance or availability claim is implied by this working name.

Builds are local. Nothing runs in CI and nothing is deployed from this repo.

```
# needs JDK 17, Gradle 8.11.1 and an Android SDK with platform 36 + build-tools 35
echo "sdk.dir=/path/to/android-sdk" > local.properties
gradle :app:assembleDebug
```

Tests are local too: the pure-module suite is `tests/TestMain.kt` (compiled with a standalone
`kotlinc` against small Android stubs), and the Worker suite is `node --test worker/test.mjs`.
See docs/HANDOFF.md for the current state and docs/RESEARCH.md for voice research.
