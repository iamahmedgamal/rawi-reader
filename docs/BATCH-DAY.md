# Batch day: first compile of the uncompiled Android layer

Everything below was written and reviewed by reading, never compiled (no builds allowed while
working). This is the single list to run through when a build machine is allowed: what to add,
what to compile, what to expect to break, and what to smoke-test on a device afterwards.

Nothing here needs GitHub, Vercel or Firebase. `./gradlew` runs locally; the only network it uses
is Gradle's dependency download.

## 1. Before the first build

- JDK 17, Android SDK 36 (compileSdk/targetSdk are already 36, minSdk 24).
- One new dependency, for the offline engine only. If the on-device path is being skipped for now,
  skip this and delete `SupertonicTts.kt` + the `onDevice`/`speakOnDevice` calls in
  `ReadingService.kt`; everything else compiles without it.
  - `settings.gradle.kts`, jitpack block: widen the group filter to
    `includeGroupByRegex("com\\.github\\.(adaptech-cz|k2-fsa).*")`.
  - `app/build.gradle.kts`: `implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5")`.
- The model itself (Supertonic 3 int8, ~120 MB) is not in the APK. It belongs in
  `filesDir/tts/supertonic/`, which `SupertonicTts` resolves by filename pattern, so the exact
  tarball layout does not matter. Without it, `load()` returns false and the policy falls back to
  system TTS. That is the designed behaviour, not a bug.

## 2. Files that have never been compiled

Compile in this order; each group only depends on the ones above it.

1. Pure/data: `Json.kt`, `PronDict.kt`, `Paragraphs.kt`, `PageAlign.kt`, `PageBoxes.kt`,
   `ChapterPages.kt`, `AudioCache.kt`, `AudioFiles.kt`, `PlaybackPlan.kt`, `ProxyClient.kt`,
   `ProxyThrottle.kt`, `ProviderPolicy.kt`, `OcrScore.kt`, `OcrRepair.kt`, `PositionCodec.kt`,
   `BookmarkCodec.kt`.
   These have local test suites (19 of them, kotlinc harness, all green). They are the most
   likely to compile clean.
2. Android service layer: `ReadingService.kt`, `AudioOutput.kt`, `HttpTransport.kt`,
   `SupertonicTts.kt`, `OcrService.kt`, `Ocr.kt`, `Store.kt` (new getters/setters).
3. UI: `PageView.kt`, `MainActivity.kt` (page view, speed chips, skip/pause chips, chapter list).
4. Resources: `strings.xml` (page_view, speed, chapters, skip_sentences, pause_between,
   ocr_progress, ocr_no_text, importing, ocr_waiting, no_voice, open_tts, timer_off).

## 3. Expected failures, in the order they will show up

- **sherpa-onnx setter names** (`SupertonicTts.kt`). Written against the documented API
  (`OfflineTtsSupertonicModelConfig.builder().setDurationPredictor/…`, `GenerationConfig`
  setters, `generateWithConfigAndCallback`). The Supertonic-specific setter names are the one
  part not verified against a real jar; if they differ, the fix is local to `load()` and
  `synthesize()` and nothing else changes.
- **Tesseract iterator calls** (`Ocr.kt`): `resultIterator`, `getUTF8Text(level)`,
  `getBoundingBox(level)`, `confidence(level)`, `delete()`. If a method is missing, the page-text
  fallback (`getUTF8Text()` alone) still works; only word boxes stop being produced, and the page
  view then renders without highlights.
- **R8 (debug builds are minified here).** Add keep rules before the first `assembleDebug`:
  `-keep class com.k2fsa.sherpa.onnx.** { *; }`, `-keep class com.googlecode.tesseract.** { *; }`,
  `-keep class com.tom_roush.** { *; }`. Native `.so` files come from the AARs; check the APK
  contains `lib/arm64-v8a/` for both engines.
- **`androidx.media` MediaStyle**: `androidx.media.app.NotificationCompat.MediaStyle` is already a
  dependency (androidx.media:media 1.7.0). If it is not resolved, the notification builder
  compiles without the style by deleting the `.setStyle(...)` line.

## 4. Permissions and console items (no spend)

- Already declared: INTERNET, FOREGROUND_SERVICE (+ mediaPlayback, dataSync), POST_NOTIFICATIONS,
  WAKE_LOCK, REQUEST_INSTALL_PACKAGES.
- Do not add MANAGE_EXTERNAL_STORAGE. Imports go through SAF / MediaStore only.
- The Cloudflare Worker is a separate folder (`worker/`). Deploying it needs a Cloudflare account
  and is free-tier only (Workers 100k requests/day, R2 10 GB / 10M reads per month). Until it is
  deployed, leave the app's Worker URL blank: `onlineConfigured()` is false and playback uses
  system TTS.
- Play upload needs a signed AAB and Ahmed's explicit go. Not part of this day.

## 5. Device smoke tests, per feature

Run on a real phone with a mix of one Arabic text PDF and one scanned Arabic PDF.

| # | Test | Expected |
|---|------|----------|
| 1 | Share a text PDF into the app, open it, press play | Chapters appear; system TTS reads the first sentence; progress bar moves |
| 2 | Kill the app mid-sentence, reopen, play | Resumes at the sentence it was reading |
| 3 | Share a scanned PDF | "Scanned book" notice; chapters fill in 8 pages at a time; play works on finished chapters |
| 4 | Page view toggle on a scanned book | Page renders; the sentence being read is highlighted; toggling repeatedly does not flicker or leak (watch memory) |
| 5 | Chapter list | Opens, current chapter marked, tapping jumps and keeps playing |
| 6 | Speed chips | Rate changes mid-sentence, survives app restart, and is remembered per book |
| 7 | Skip chips (1/3/5) + headset next/prev | Jumps that many sentences; chapters advance at the end |
| 8 | Pause-between-sentences chips | 0/300/600 ms of extra air is audible |
| 9 | Sleep timer | Stops at the chosen minute; the countdown in the reader matches |
| 10 | Lock screen / notification | Title, chapter, play-pause-prev-next all work |
| 11 | Phone call during playback | Pauses; resumes when the call ends |
| 12 | Swipe the app away while playing | Reading continues (foreground service) |
| 13 | Cached voice, Worker URL set | First paragraph plays from cache if present, otherwise TTS starts immediately while the mp3 downloads; the second play of the same paragraph comes from disk (no network) |
| 14 | Airplane mode with cached audio | Cached paragraphs still play; uncached ones fall back to system TTS without a stall |
| 15 | On-device engine (model copied in) | Reads with no network; first sentence takes a few seconds; a failure falls back to system TTS rather than silence |
| 16 | Storage budget | Downloading past the budget trims oldest audio, never the chapter being read |
| 17 | Arabic-locale phone | Cache keys still match (no Arabic-Indic digits in keys); the speed label shows Latin digits |

## 6. Known limitations to leave as they are for now

- Page view maps sentence to page as `chapter * 8 + offset`, which is exact for scanned imports
  (fixed 8-page chapters) and approximate for text-layer books. Acceptable: the page view is a
  scanned-book feature.
- `MediaPlayer.prepare()` and the `PageView` page render both run on the main thread. Short enough
  for a local file and one page; move to a worker only if a device shows jank.
- On-device synthesis cannot be cancelled mid-run; a stop bumps a generation counter so its
  output is discarded instead of played.
- `VoicePicker` shows system voices only; the online voice id is set in settings, per the spec
  (fixed before bulk generation).

## 7. Parked on purpose (2026-12-04)

- **Offline Supertonic engine is not in the build.** The file needs the sherpa-onnx dependency and
  the exact config-setter names, neither of which is verified yet, and shipping code that cannot be
  compiled is worse than not shipping it. When it comes back: add the dependency, verify the setter
  names against the tarball or jar, then re-add the file. Until then the offline fallback is the
  system voice, and the online voice is Inworld.
