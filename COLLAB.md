# Collaborating on Rawi

For an outside contributor working through GitHub. Short version: take the UI, leave the reading engine
alone, and deliver a patch or a branch. The owner of this branch builds and tests everything before it
lands, because nothing here can run on a phone in the build box.

## The split, as it stands (2026-12-05)

The reader is a two-lane job now. Stay in your lane; the two lanes do not edit the same files.

**Dot's lane: the reader UI and Arabic localisation.** Screens, layout, typography, dark mode, RTL,
accessibility, and every user-visible Arabic string. Concretely: `MainActivity.kt` (the composables
only, the library and reader screens), `VoicePicker.kt`, `values-ar/strings.xml`, `values/strings.xml`,
and new screens you add for onboarding or settings. If a screen needs something from the engine that is
not in `PlayState` yet, ask for the field instead of reaching into the service.

**The engine lane (owner of this branch): import, OCR, chaptering, the playback service, resume,
background playback, the sleep timer.** Concretely: `player/` (`ReadingService.kt`, `PlaybackPlan.kt`,
`SleepTimer.kt`, `Position.kt`, `Resume.kt`, `WordHighlight.kt`, `Reader.kt`), `extract/` (`Importer.kt`,
`Ocr.kt`, `OcrService.kt`, `PageFlow.kt`, `PageImage.kt`, `Chaptering.kt`, `Text.kt`), `data/Store.kt`,
`build.gradle.kts`, the manifest, signing, and everything under `tests/` that covers those.

**Engine actions the UI lane can call (2026-12-05).** A scanned book keeps its PDF now, because the
page view reads it. The engine exposes two calls so the UI can be honest about the cost:
`Store.scanBytes(id)` (bytes the kept scan takes, 0 when there is none) and `Store.dropScan(id)` (deletes
only the PDF, keeps the chapters and the word boxes). What the UI lane is asked to do with them: show the
scan size on the book row, and above 80 MB warn once and offer a "delete the scan, keep the text" button
that calls `dropScan`. A scan is never deleted silently, and never deleted except with the book itself.

**Preparing state, asked for by the engine lane (2026-12-05).** A scanned book's current chapter is empty until its 8 pages are read, so on a big book the reader can look stuck for the first half minute. `PlayState` now carries `preparing`, `preparingDone` and `preparingTotal`; what the screen shows while `preparing` is true, and the wording, are Dot's lane. The `ocr_waiting` string already in both strings files came from before the split: keep, reword or extend it as Dot sees fit.

**Delivery for both lanes: patches only, never builds.** Nobody but the branch owner builds, packages or
publishes an APK. That includes Dot: no Gradle, no signing, no releases. Send a patch against
`reconstruct/2026-12-04` or a `collab/<topic>` branch, one purpose per commit.

## What is open, and safe to take without colliding

Each of these is a separate job with its own files, so two people can work at once.

| Area | Files | Notes |
| --- | --- | --- |
| Library screen polish | `app/src/main/java/com/iamahmedgamal/reader/MainActivity.kt`, library section around lines 150-215 | Book rows, progress, empty state, sorting, folders |
| Reading screen visual design | same file, `ReaderScreen` around lines 230-310 | Type scale, spacing, dark mode, the page view frame |
| Onboarding | new screen plus `strings.xml` | First-run: how to import, why the voice needs a download, why battery limits matter |
| Settings screen | new screen, `data/Store.kt` read-only for new keys | Voice, rate, theme, OCR quality |
| Arabic copy | `app/src/main/res/values-ar/strings.xml` | Every key must exist in both `values` and `values-ar`, none empty. Egyptian colloquial, the way the app already speaks |
| Accessibility | `MainActivity.kt`, `VoicePicker.kt` | Labels on icon buttons, focus order, RTL correctness, font scaling at 200 % |
| Unit tests | `tests/` | Pure JVM harnesses, no device. Follow the existing pattern: a `main()` that prints PASS/FAIL and ends with `ALL PASS` |
| Docs | `docs/` | Setup, OCR numbers, the device checklist |

## What stays with the owner of this branch

Please do not change these without asking first; they are the parts where a small edit breaks reading
silently:

- `player/` reading engine: `ReadingService.kt`, `PlaybackPlan.kt`, `SleepTimer.kt`, `Position.kt`, `WordHighlight.kt`
- `extract/`: `Importer.kt`, `Ocr.kt`, `OcrService.kt`, `PageFlow.kt`, `PageImage.kt`, `Text.kt`
- voice wiring: `VoicePicker.kt`, `ProviderPolicy.kt`, `data/RemoteConfig.kt`, the Worker
- `data/Store.kt` schema for existing keys, `build.gradle.kts`, the manifest, anything signing related

## How to deliver

1. Branch from `reconstruct/2026-12-04`, name it `collab/<topic>` (for example `collab/library-polish`).
   Never push to `main` or to `reconstruct/2026-12-04` itself.
2. A patch file against `reconstruct/2026-12-04` is just as good as a branch, and easier to review.
3. One purpose per commit, a plain sentence for the message, no reformatting of untouched code.
4. Do not bump `versionCode` or `versionName`, do not touch the signing config, do not add dependencies
   without asking, and do not run builds: the owner builds, tests and merges.
5. UI text goes in both strings files. Kotlin stays plain and readable, matching the file you are in.
6. If a change needs engine support, open an issue describing the behaviour you need instead of editing
   the engine.

## What happens to your work

Every delivery gets built and run through the JVM harnesses (`tests/`), and UI work gets a visual check
before it merges. Expect comments on anything that changes reading behaviour or adds a dependency.
