# Handoff: where the app stands

Written 2026-12-04 after a sandbox reset destroyed the working copy and the reconstruction from the
record. Read this first if you are picking the project up cold.

Nothing in this repo has run on a phone: the box that builds it has no device and no emulator, so every
reader feature below is compile-checked and logic-tested only. `docs/DEVICE-TEST.md` is the five-minute
checklist that closes that gap on a real phone, one item per reader feature, with what "pass" looks like.

## Read these two lines before you build anything

- **The next build is versionCode 26 / versionName 0.1.26.** versionCode 25 exists: it is the internal
  artifact `rawi-0.1.25.apk` (24,918,685 bytes, sha256 7fa7d4e2f6a431933c23bdc8468c1bd31a8ae3280fad1a7bd20ba01cad281e80)
  in the private release `reader-0.1.25`. Build 26 or higher; a lower code will not install over it.
- **The update manifest stays on versionCode 22 / 0.1.22 until Ahmed's channel says otherwise.** It points
  at `rawi-0.1.22-arm64.apk` with sha256 97350c4cf7ccc8f4f15d37c7a8b73b4796268d6c61692eeefecc5b6dcb2946af.
  Never publish anything above the code he actually holds: 0.1.24 shipped as a silent downgrade that way.

`docs/DEVICE-TEST.md` opens with the sitting that matches the newest code: five items for pile two (the
shelf, the add sheet, delete behind the row menu, the speed chip, the progress line), then four items for
pile one (a long screen-off session, a call, a kill, the notification refusal). Run the top block first.

## What is verified, and how

| Thing | State | How it was checked |
| --- | --- | --- |
| Pure logic (extraction, alignment, text pipeline, audio keys, playback plan, position) | works | `tests/TestMain.kt`, every assertion green |
| Audio cache Worker (routes, caps, timings, per-user daily cap) | works | `node --test worker/test.mjs`, 31 tests green, mock storage |
| Whole app module | compiles | local Gradle + Android SDK 35 + JDK 17, `:app:compileReleaseKotlin` (the debug variant OOMs on this box) |
| Anything on a real phone | NOT checked | no device or emulator run since the rebuild |
| Packaging (release APK, resources, dex) | works | `:app:assembleRelease` builds a 45 MB APK; re-checked after the page-view work |
| Packaging (debug variant) | NOT checked here | the debug variant runs the shrinker and needs more than this box's 1 GB of RAM |
| Sleep timer, resume, library rules | works as logic, NOT on a device | `tests/PhaseOneCheck.kt` 29 checks: `SleepTimer` (minutes, end of chapter, fires once, mode replacement), `Library` (order, continue reading, folders, resume clamp). Wired into `ReadingService`/`openDoc` |
| A whole listening session, no phone | works as logic, NOT on a device | `tests/SessionCheck.kt` 25 checks (32 when given a fixture directory) walking one session through the real pure pieces: text -> paragraphs (2 chapters, 6 sentences) -> `PlaybackPlan` points every sentence at its paragraph -> prefetch fills the window 2 of 2 -> warm cache plays without fetching -> nothing pulled from the next chapter -> 5 plays used 3 fetches, no paragraph fetched twice -> sleep timer in minutes stops at the first sentence after 120 s, fires once, turns itself off -> end-of-chapter mode does not stop inside the chapter and stops on the first sentence of the next -> after a kill, `Position` comes back with the same sentence, char offset and word index, plans the same paragraph, and plays from a warm cache; zero words lost from chapter text to paragraphs. Pointed at the fixture books (`java -cp ses.jar SessionCheckKt tests/fixtures/big`) the same session runs over a real book: 40-page scan, 5 chapters, 100 sentences, 28 paragraphs (141-260 chars), every sentence plans its own paragraph, one play per sentence, each paragraph fetched exactly once, no prefetch crossing a chapter, and a mid-book resume lands on the paragraph of the saved sentence; the phone-photo version (`big-degraded`) gives 99 sentences and 31 paragraphs, the 12-page book 60 sentences and 10 paragraphs, all passing |
| Import routing and formats | works as logic, NOT on a device | `tests/ImportCheck.kt` 42 checks: file kind, link kind (a link to a .pdf/.epub/.docx is fetched as a file, not read as an article), share-sheet text routing (headline + link, tracking params, trailing punctuation), text decoding (UTF-8, BOM, UTF-16, Windows-1256 Arabic .txt, which used to come out as replacement characters), EPUB (spine order, URL-encoded paths, fragments, long chapters), DOCX (run spacing, tabs, line breaks) |
| Page rules (watermark, Latin noise, page joins, front matter, punctuation junk) | works | `tests/PageFlowTest.kt`, 35 checks green; measured on real Tesseract output in `tests/OcrSampleCheck.kt` |
| Page lighting before OCR | works, measured | `PageImage`: word error 39.9% -> 11.8% on 12 degraded page images, unchanged (1.2%) on clean ones; `tests/PageImageCheck.kt` |
| OCR line order | works, measured | `LineOrder`: blocks on unevenly lit pages came back read out of turn; sorting lines by position takes degraded pages from 11.6% word errors to 4.7%, clean pages unchanged at 1.3%, a two-column page (clean and degraded) keeps its right column first. Wired into `Ocr.Engine.page`/`pageAndWords`; `tests/LineOrderCheck.kt` |
| OCR split words | works, measured | `OcrRepair.joinSplit`: a word broken in two by the engine is rejoined from the dictionary; degraded pages 4.7% -> 3.7%, clean pages untouched (no pair merged); `tests/OcrJoinCheck.kt` |
| OCR ياء ending | works, measured | a final يا read with an extra hamza (خاليا as خالياء) drops the hamza at low read confidence; degraded pages 3.7% -> 2.7%, no fires on clean pages; `tests/OcrJoinCheck.kt` |
| Word highlight on the page view | works, measured | `tests/HighlightCheck.kt`: 100% of spoken sentences find their words on a page on the clean 12-page book (`tests/fixtures/clean`), 98% on the degraded one; on the 40-page book (`tests/fixtures/big`, `big-degraded`) 99% clean and 100% degraded. The gap was the sentence carried over the chapter boundary, whose words sit on the page before. `WordHighlight.locate` now shows that page; what is left is sentences the OCR itself garbled |
| Reading text of a whole scanned book, chapter by chapter | works on synthetic 12-page and 40-page scans | `tests/ChapterFlowCheck.kt` (12-page): 2 chapters, the sentence cut at the page 8/9 boundary carried into chapter 2 and finished there, zero words of the book lost, paragraphs 144-237 chars; the same loop over the phone-photo-quality OCR (`tests/fixtures/degraded`) passes every check. `tests/BookScaleCheck.kt` (40-page, `tests/fixtures/big` and `big-degraded`): cover, scanned contents page, one blank page, 5 chapters, four sentences cut at chapter boundaries all carried and finished, contents page never read, no watermark line survives, zero words lost |
| Front matter is dropped from raw pages, not cleaned text | works, was a real bug | the 40-page check caught that `OcrService.work()` ran `dropFrontMatter` AFTER `cleanOcr`, and `cleanOcr` joins a contents page's short lines into one long line, so `looksLikeContents` never fired in the real flow (unit checks only saw raw text). Fixed: front matter now drops on watermark-cleaned raw pages before `Ocr.clean` |
| Paragraph tail merge | works, measured | a chapter's last sentence or two could land in a tiny tail paragraph (30-72 chars, a wasteful voice request); `Paragraphs.split` now folds a short tail into the previous paragraph when the combined size stays <= 280. 40-page clean book: 32 -> 28 paragraphs, smallest 30 -> 141 chars; every suite re-run green |
| OCR scoring and repair | measured on synthetic pages | `tests/FixtureCheck.kt` with the shipped dictionary, numbers in docs/OCR-FIXTURES.md |
| OCR quality on real books | NOT re-checked | the six test PDFs are not reachable from here; see docs/OCR-FIXTURES.md |

Nothing in this repo is deployed. There is no CI, no Actions workflow that fires on a push, and no
account was created for any of it.

## How to build and test locally

```
# once
echo "sdk.dir=/path/to/android-sdk" > local.properties     # platform 35, build-tools 35
# app
gradle :app:compileDebugKotlin      # fast check
gradle :app:assembleDebug           # real packaging check
# installable APK for a phone (release is unsigned unless the upload key is in the environment)
gradle :app:assembleRelease -x lintVitalAnalyzeRelease -x lintVitalReportRelease -x lintVitalRelease
# the upload key is never in the repository: point the four RAWI_* variables at it (see the signing note at the end)
apksigner sign --ks "$RAWI_KEYSTORE_PATH" --ks-pass env:RAWI_STORE_PASSWORD --key-pass env:RAWI_KEY_PASSWORD \
  --ks-key-alias "$RAWI_KEY_ALIAS" --out app/build/outputs/apk/release/rawi-0.1-debug-signed.apk app/build/outputs/apk/release/app-release-unsigned.apk
# 2026-12-05: 45,051,367 bytes (43 MiB), versionName 0.1.0 versionCode 1, signer CN=Reader Test, minSdk 24, targetSdk 35
# published as a prerelease on the private repo, asset rawi-0.1.0-test-d1faf55.apk, 45,051,367 bytes, sha256 ff5aa263...
# https://github.com/iamahmedgamal/rawi-reader/releases/tag/reader-0.1.0-d1faf55
# Drive route (Ahmed asked for a Drive copy on 2026-12-05): the upload path rejects files over 25 MiB
# (26,214,400 bytes), so use the arm64-only build `gradle :app:assembleRelease -Parm64 -x lintVital*`,
# sign it the same way: 24,803,997 bytes, uploads fine, private, right for the S26 Ultra and no other ABI
# release reader-0.1.0-d1faf55, Drive file id 1xK2jJ5xBW2UrVQjuaJJfM8lkvJET7EXw
# a minified build (-Pminify) would be smaller still but R8 alone runs past the 2-minute command limit here
# lintVital has to be skipped here: it alone runs past the 2-minute command limit on this 1 GB box
# pure logic suite (no Android device needed)
kotlinc <module files> AndroidStubs.kt tests/TestMain.kt -include-runtime -d t.jar && java -jar t.jar
# page rules and the chapter loop, against real Tesseract output from the samples in /tmp
kotlinc <pure extract files> tests/PageFlowTest.kt -include-runtime -d pf.jar && java -jar pf.jar
kotlinc <pure extract files> tests/OcrSampleCheck.kt -include-runtime -d os.jar && java -Dfile.encoding=UTF-8 -jar os.jar /tmp/sample
kotlinc <pure extract files> tests/ChapterFlowCheck.kt -include-runtime -d cf.jar && java -Dfile.encoding=UTF-8 -jar cf.jar /tmp/book
kotlinc extract/PageImage.kt tests/PageImageCheck.kt -include-runtime -d pic.jar && java -jar pic.jar --test
kotlinc <pure player+data files> AndroidStubs.kt tests/SessionCheck.kt -include-runtime -d ses.jar && java -Dfile.encoding=UTF-8 -cp ses.jar SessionCheckKt
# same session over a real scanned book (needs tests/Known.kt in the compile set)
kotlinc <pure player+data+extract files> AndroidStubs.kt tests/Known.kt tests/SessionCheck.kt -include-runtime -d ses.jar && java -Dfile.encoding=UTF-8 -cp ses.jar SessionCheckKt tests/fixtures/big
# sample pages: PIL renders them, tesseract reads them, a short python step applies the on-device
# confidence filter; regenerate with the snippets in docs/OCR-FIXTURES.md
# Worker
cd worker && node --test test.mjs
```

`local.properties` is gitignored; it holds a machine path, never a secret.

## Module map

`extract/` — everything between a file and speakable text, all pure except the Android-facing bits:
`Ocr` (Tesseract, text plus word boxes in one pass), `OcrScore`/`OcrRepair` (dictionary-hit scoring
and low-confidence repair), `PageFlow` (the page rules: watermarks, Latin noise, joining pages, front matter), `PageImage` (evens out the paper's lighting before OCR), `PageText` (page cleaning, repeated-edge dropping), `PageAlign` (sentence
to word boxes), `PageBoxes` (on-disk box format), `Paragraphs` (paragraph splitting and ids),
`ChapterPages` (page ranges to chapters), `Text`/`TextPrep`/`SpokenText`/`DialogueCues` (sentence
splitting and the spoken form), `ArabicFix`, `NumberWords`, `PronDict`, `LangSplit`, `Importer`,
`ImportKind`, `ReadingEstimate`, `Json`, `OcrService` (background OCR job).

`player/` — `Reader` (state plus service commands), `ReadingService` (foreground playback),
`PlaybackPlan` (which paragraph to fetch and what to prefetch), `ProviderPolicy` (online vs on-device
choice and its reasons), `ProxyThrottle` (spacing, backoff, provider switch), `ProxyClient` (app side
of the Worker), `AudioCache` (key and settings string, must match the Worker byte for byte),
`AudioFiles` (local file layout, timings, eviction), `AudioPlan` (batch generation), `WordTimings`,
`Position` (bookmarks), `SpeechEngine` (engine interface), `HttpTransport`, `AudioOutput`.

`data/` — `Store` (files plus SharedPreferences: docs, progress, page boxes, voice, theme, rate),
`Doc`, `Replacements`, `Updater`, `RemoteConfig`.

Top level — `MainActivity` (library, import, reader screen), `PageView` (PDF page with the sentence
highlighted), `VoicePicker` (system TTS voices).

`worker/` — Cloudflare Worker plus R2: `/manifest`, `/enqueue`, `/audio/...`, `/timings`, `/health`.

## Rules that shaped the code

- Local only: no CI, no deploy, no account creation, free tier only.
- Paragraphs are the cache unit (about 200-250 characters). Over 2000 units is refused, never split.
- Cache keys must match between app and Worker exactly; settings include language and model.
- Number formatting in keys is locale-free (an Arabic-locale phone would otherwise emit
  Arabic-Indic digits and break parity).
- OCR thresholds only mean anything with the 40k-word app dictionary loaded.
- Book text and fixtures never get committed; committed tests use synthetic Arabic.
- Play: `targetSdk 36` when it is bumped, SAF/MediaStore only, never `MANAGE_EXTERNAL_STORAGE`, and
  no Play upload without the founder's explicit go-ahead.

## Next, in order (rewritten 2026-12-05 15:12)

The OCR questions that used to head this list are answered and closed (two-column pages need nothing, a
scanned contents page is skipped, skew makes OCR worse). What is actually next:

1. **Device truth.** Builds 0.1.12 to 0.1.19 have never run on a phone. `docs/DEVICE-TEST.md` is the
   pass/fail list, ten items, about fifteen minutes.
2. **Phase two voice, when Ahmed opens it.** One comparison on his ear: the phone's own Arabic voice against
   one bundled neural voice. Nabra is out (no ض ط ص ظ), Piper kareem-medium was rejected three times, so
   whatever is tried next needs a new model, not a new tuning of the old one.
3. **The diacritiser**, held on purpose. It comes back only with a bundled voice and a measurement on that
   voice; the 5.42% -> 26.22% phoneme number was measured through our own phonemiser, not through a system
   engine.

## Left over from the OCR passes

Degraded pages sit at 2.7% word errors after lighting correction, line ordering, split-word
joining and the ياء fix. What is left:

1. "و وعد"-type pairs: a conjunction و read as its own confident word next to a real word. A merge
   rule gated on low confidence refused every fire (both fragments read at 93-95), and ungated it
   would glue a genuinely standalone و in real books. Left out on purpose.
2. One dropped line fragment ("فقراها مرتين" came back as "فقر"). Checked the TSV: Tesseract itself
   never emitted the rest of the words, at 87 confidence on the fragment, so no app-side filter or
   repair can recover them. One case in the 406-word sample; left as engine loss.

The whole-phone-photo path is verified end to end: the degraded OCR of the twelve sample pages is
committed at `tests/fixtures/degraded/`, and `java -jar cf.jar tests/fixtures/degraded` runs the full
chapter loop over it - two chapters, the carried sentence intact across the page 8/9 boundary, no
book word lost.

## Found, not fixed: the page render runs on the UI thread (2026-12-05 15:55)

Reading the page path after the resume fix. `MainActivity` hosts the page as an `AndroidView` whose `update`
lambda calls `PageView.showPage`, and that lambda runs on the main thread during composition. `showPage` does
three expensive things there: `PdfRenderer.openPage` + `render` into a bitmap of up to 8,000,000 pixels
(`PageTrim.fit`), an `ARGB_8888` allocation of up to 32 MB, and `inkBounds`, which walks every pixel of that
bitmap in Kotlin to find the ink box. On a phone that is the whole UI thread for the length of a page turn,
and two bitmaps exist at once while the trim copy is made. It only happens when the page actually changes, so
it is a stutter per page turn rather than a permanent freeze, and nothing he has reported points at it yet.
On a 300 dpi scan it is also the largest single allocation in the app.

Proposed fix, not applied: render and trim on a single-thread executor keyed by (file, page), keep the
generation number so a superseded render is dropped instead of published, and recycle only on that thread;
cap `maxPixels` by `ActivityManager.getMemoryClass()` instead of one constant. It changes the threading of a
View, so it wants a review pass and a device check (turn ten pages fast, watch for a blank frame or a stall),
which is why it is written down rather than done at the end of a run.

## Open items (rewritten 2026-12-05 15:12)

- **Search lands on the chapter, not the sentence** (found 2026-12-09, from the search that shipped in
  0.1.35). `SearchBook.find` returns the chapter AND the sentence, and the list shows the sentence, but the
  tap sends `Reader.ACTION_CHAPTER` with `idx` only - `goChapter(idx)` calls `loadChapter(idx, 0)`. A reader
  who searches for a word lands at the top of a long chapter and has to find it by hand, which is most of
  the work the search was supposed to do. Fix: an `intExtra("sent")` on ACTION_CHAPTER, `goChapter(idx,
  sent)` -> `loadChapter(idx, sent)`, and the search list passes `h.sentence`. Then check on a device that
  the sentence index the search computed is the one the service lands on (both use `Text.sentences`, but
  the service drops guard lines).
- **The password prompt's real window has no frame** (2026-12-09). `PdfPasswordPrompt` is split into the
  dialog and `PdfPasswordBody`; the frames draw the body in a card because a dialog is a second window this
  renderer cannot capture. What is unproven is the dialog's own size and shadow on a phone.

- **Where reading starts.** A fresh import starts at chapter 0, sentence 0 (`Store.add` writes progress
  0:0), and the reader restores the saved position of the last document and plays it, which is why a book
  reopened mid-listen shows the middle of the book. Front matter inside the first 8 pages is dropped now, and
  so is a scanned table of contents. A "start from the beginning" button sits under the chapter title.
1. **Device run.** Every build from 0.1.12 to 0.1.19 is code-complete and none has been on a phone. The APK
   is 24.9 MB and installs over earlier test builds (same throwaway key, SHA-256 5b8dd237...).
2. **The online voice is inert and stays inert in phase one.** `voiceWorkerUrl` is empty in `RemoteConfig`,
   so nothing leaves the phone and the system voice reads everything. `ProviderPolicy` and `ProxyThrottle`
   are consulted, but in a regime where the only source is the system voice; on-device coverage as a policy
   input is unwired. This is phase-two work, not a defect.
3. **The page view** highlights the spoken word when the engine reports a position and falls back to the
   sentence. Word timings from cached audio are parsed and served but unused, because no cached audio is ever
   produced now.
4. **Supertonic** stays out until its dependency and config setter names are verified (docs/BATCH-DAY.md).
5. **The sleep timer and the resume offset now persist**, and both are unverified on a device: see the device
   list below.

## What still needs a device, in order (rewritten 2026-12-05 15:12)

Short, ordered list of things no amount of local building can prove. The cached-audio items that used to be
here are gone with the online voice: nothing renders audio on this build.

1. **The voice picker's rows** at phone width: a readable name, the gender word, a star and a sample button
   on one row, and the sample actually speaking.
2. **The library, both states**: the last-read card, the rows, the bottom add actions against the keyboard,
   and a long Arabic title truncating rather than pushing the row apart.
3. **Background reading with the screen off** past a lock, and the wake lock surviving a session longer than
   ten minutes now that it renews per sentence.
4. **The sleep timer**: two minutes stopping within one sentence, end-of-chapter stopping at the next one, and
   a kill during a timed session not reading past the deadline when the app comes back.
5. **Resume from the same word** after a force-stop, and the offset being ignored when the sentence changed.
6. **The page view on a real scanned book**: right page for the sentence, boxes over the right words.
7. **Every import path**: share sheet, PDF, EPUB, DOCX, TXT, and a link to an article.
8. **A phone with no Arabic voice at all**: the picker's own sentence and the settings button, not a silent
   refusal.

### Watermark rule vs repeated real content (found 2026-12-04 evening, FIXED same night)

A mixed-content synthetic book (`tests/fixtures/mixed`: 10 pages, running header, body, per-page
footnote) through the real service path showed two edges of `PageFlow.dropWatermarks`: it ate the
repeated footnote, and it kept the running header in the last short batch of pages.

Fix: `dropWatermarks(pages, knownWords)` takes the shipped `ar_freq` dictionary (keyed via
`PageFlow.key`, loaded by `tests/Known.kt` in the harnesses and by `Ocr`/`OcrService`/`Importer`
in the app). A recurring short line is rescued (kept as content) only when ALL of these hold:

1. it sits below the top edge of the page (`where >= 2`; a repeated line at the top is a running
   header and is never rescued),
2. the dictionary is present,
3. it has at least 3 DISTINCT known words of 3+ letters, and at least half its tokens are known.

The distinct-words rule is what keeps junk out: the garbled footer "لا نانا نا نان نان..." is full
of the 3-letter dictionary word "نان" repeated, and a first version of the gate rescued it for
exactly that reason. Two real bugs hid behind it: a local class member named `lines` shadowed the
enclosing function's `lines`, so `rescued()` read the wrong list; and the first rescue rule counted
repetitions of one word as real words.

Measured after the fix, every suite green: ChapterFlowCheck clean + degraded ALL PASS;
BookScaleCheck big + big-degraded ALL PASS (zero real words lost, no watermark survives);
HighlightCheck big 99%, big-degraded 100%, clean 100%, degraded 98%; the mixed book keeps its
footnote on all 10 pages and drops the header on all 10. `tests/PageFlowTest.kt` (35 checks)
covers the footnote rescue, the header non-rescue, and the junk-footer non-rescue.

## Tools layer (scope decision, Ahmed 2026-12-04 21:06; lane G started same night)

The audio reader and a PDF/image/Arabic-text tools suite (merge, split, compress, unlock, PDF to
text, Arabic OCR, image tools, text tools) will live in ONE app and ONE website, local processing
only, free libraries only. Keep `extract/` (PDF open, OCR,
import) free of reader-specific state so a tools layer can reuse it.

Started 2026-12-04 night (lane G). What exists so far, all local and tested:

- `tools/TextTools.kt` (pure): remove tashkeel (tatweel optional), normalize alef/yaa, digits
  both ways (Latin, Arabic-Indic, Persian), number to Arabic words (reuses `extract/NumberWords`),
  Hijri <-> Gregorian (tabular arithmetic calendar, can differ a day from Umalqura, the screen must
  say so). `tests/ToolsCheck.kt` 21 checks green, including 1089 date round trips.
- `tools/PdfTools.kt` on pdfbox-android (already a dependency, Apache-2.0): merge, split by page
  ranges, unlock (empty-user-password and real password), text layer extraction (visual-order
  Arabic repaired via `ArabicFix`), images to A4 PDF, compress-light (re-deflates raw content
  streams, strips metadata; images are NOT re-encoded). Written against the aliases in
  `tools/PdfEngine.kt` so the same code compiles on JVM PDFBox in `tests/PdfToolsCheck.kt`
  (22 checks green, plus 5 range-parse checks; fat-stream fixture 1.36 MB -> 4.6 KB). Release compile
  green against pdfbox-android.
- `tools/ToolsActivity.kt`: the screens (home, Arabic text, dates, PDF). PDF ops pick files with the
  system picker and save through the system save dialog (CreateDocument), all work off the main
  thread. Entry point: a build-icon button on the library top bar (the only additive edit to
  `MainActivity`). Registered in the manifest, not exported. Compile-checked; NOT run on a device.
- `tools/OcrTool.kt`: standalone Arabic OCR (image or first 20 PDF pages in, plain text out).
  Reuses the bundled Tesseract model and the pure parts (`PageImage`, `LineOrder`, `OcrRepair`,
  `PageFlow`); the word-pass loop is the reader's, duplicated so reader files stay untouched.
  Compile-checked; Tesseract is native, so NOT proven without a device.
- `web/`: the website started. `web/js/text-tools.js` is a line-for-line port of TextTools +
  NumberWords; `web/test/text-tools.test.mjs` mirrors ToolsCheck with golden vectors generated by
  the Kotlin code (8/8 node tests, 39 vectors, 1089 date round trips). `web/index.html` is an
  Arabic-first page wiring them. Site name lives in one config value (`web/js/config.js`).
  `web/js/pdf-tools.js` (vendored pdf-lib) adds merge/split/unlock/images-to-PDF/compress-light,
  `web/js/pdf-text.js` (vendored PDF.js) adds text extraction with the ArabicFix port; 20/20 node
  tests green. Visual browser pass done (light desktop, light 390px mobile, dark): RTL correct,
  tashkeel and Hijri conversion run in a real browser, PNG embed verified there. The earlier
  "embedPng hangs" was a corrupt hand-copied base64 fixture, not pdf-lib. PDF.js cannot SAVE, so
  user-password unlock stays out of the browser scope.
  Browser OCR measured (docs/OCR-BROWSER.md): Tesseract.js 5.1.1, 0.00 % WER clean, 2.56 %
  degraded (one garbage line dropped), ~2 s per page - on par with the on-device engine.
  Multi-page scans: the app's watermark rules ported (`web/js/ocr-pages.js`) over the app's own
  36k-word list; on a 3-page scanned PDF in Chrome the running header was gone from all three
  cleaned pages and every body line kept. OCR output can be copied or saved as .txt.

- Chapter list while a scan is still being read (2026-12-05, owner lane): the list used to end at the last finished chapter with no word about the rest, so it read as a bug. It now ends with one row for the part after the last finished one: its page range, "Being read now" with the same page counter the reader and the library show and a small spinner while the OCR is on that book, or "Not read yet" when the reader is queued. The row is not clickable, because that part has nothing to speak yet. Also in this pass: the library row of the book being read carries its own progress bar and page counter, the first-run screen no longer names any voice engine, and the half-minute figure is stated for a big scanned book with the counter doing the reassuring.
- Numbers about a book must come from the real chapter list (2026-12-05, rule from Ahmed through main): every count the app shows for a book is derived from the live chapter list, never from a number written at import time, and when it cannot be derived the number is not shown at all, because a specific wrong number is believed. Applied here: `Store.list()` reads the chapter count straight out of the document for any book still being read (`ocrNext` set), and only falls back to the stored count for a finished book, whose list cannot change; the library row shows no "chapter n of m" line while the count is 0; the list is re-read whenever the OCR page counter moves, so a scanned book's total follows the real chapters instead of the placeholder blocks. Audit of the other numbers: the reader's "chapter n of m" in the notification, the chapter list, the progress bar, the page number and the OCR counter are all read from the live document or the live progress at paint time. The minutes-left figure is an estimate and says "about".
- Outside review, five defects checked against the tip (2026-12-05, 04:06): the review was written against b1f78f6, so two of its five were already fixed here and are recorded as such. (1) Preparing looked like an empty screen: already fixed, and the condition is now a tested function (`ReaderNotice.showPreparing`) with a mutation guard, so it cannot go back to `playing && sentCount == 0`. (2) The page panel showed a blank surface when the scan was missing: now three states (`PagePane.state`), the page, "no page ready to show yet", and "the original page is not available, carry on from the text" with a "show text only" button; `tests/UiCheck.kt` 12 checks ALL PASS including two mutation guards. (3) The library never said what the scan costs: already fixed earlier today (row size, one warning over 80 MB, the delete-the-scan choice). (4) The "paste text" button had an icon with no description and no visible label at all, and the favourites star said "Favourite" in both directions: the button carries its label now and the star announces add or remove. (5) Arabic was complete as keys but not in use: the two dialogs said "OK" in English inside an Arabic screen, and the empty library told him the buttons were below when they are above. New keys: `ok`, `page_gone`, `text_only`, `fav_add`, `fav_remove`; reworded `page_none` and `empty`. 122 keys in both files.
## Copy that must change when the bundled voice ships (2026-12-05)
Audited every string that mentions the voice. None of them promises a human voice or a quality the build cannot back up; the first-run line says only that the reading uses an Arabic voice and that Voice changes it. Two strings become false the moment the bundled ClArTTS voice replaces the system engine and must change in the same commit as the engine wiring: `voice_note` ("Voices come from the phone's text-to-speech engine." / "الأصوات بتيجي من محرك تحويل النص إلى كلام في الموبايل.") and `no_voice` / `open_tts`, which send him to the phone's Text-to-speech settings. After the bundled voice, the picker lists the voices we ship and the phone-settings route is only a fallback.

- The playback service's decisions are testable now (2026-12-05, owner lane): `player/SpeakRules.kt` holds what to speak next, what follows a finished utterance, whether a done callback belongs to the run that is playing, where a pause resumes inside a sentence, and where the headset next/previous buttons land. `ReadingService` calls it and keeps only the side effects. `tests/SpeakRulesCheck.kt` 25 checks ALL PASS with five mutation guards, including the two that matter most: a callback from a previous generation never moves the position, and a finished sentence always advances by exactly one. Ten suites now run in one command: copy, ui, speakrules, resume, tools, session, chaptering, import, main, chapterflow.
## A test that cannot run is a claim about your harness until you prove otherwise (2026-12-05)
Written down because it cost real time three times in one night, in this project and in another lane the
same night:
1. A design render lied about two Arabic words: the face and the size broke the glyphs, not the copy. The
   picture was evidence only after it was regenerated in the face Android uses and read cropped at 3x.
2. A guard kept passing because the failure had changed shape and the guard no longer looked at it.
3. Three suites were reported as "cannot run" because of a stale jar and two wrong file lists. Two of the
   three needed nothing but their exact file set. One of the three was genuinely blocked and was fixed by
   splitting a pure core out of an Android file.
The rule: before reporting that something cannot run, fails or is broken, prove the claim is about the code
and not about the recipe. Evidence that can come from a previous run is not evidence; delete the artifact,
name the exact inputs, and check the shape of the failure matches the shape of the code you changed.

## Arabic copy rules (2026-12-05)
`docs/ARABIC-COPY.md` is now the place for them, and `COLLAB.md` points at it: no shadda in UI copy (a shadda plus a following meem collapses into one glyph at small sizes and correct Arabic reads as broken), helper text never below 15sp, Egyptian register, digits and claim rules, and the key-parity check. Read it before writing or changing a string.

## Never seen on a screen (read this before the next build goes to him)
Nothing in this repo has run on a phone or an emulator from this build box. Everything below is compile-checked and logic-tested only, so when the voice is settled and the next build goes out, these are the first things to look at, in this order:
1. The library row: the book title, "Chapter n of m", and the new "Scan kept: 5.3 MB" line under it. Check it does not crowd the row or push the delete button off, and that it reads correctly in Arabic (RTL) and at 200 % font scale.
2. The over-80 MB dialog: it appears once, names the book and the size, and both buttons land where they say. There is no book that big in his library yet, so it needs a deliberate test (a large scanned PDF) rather than waiting for it to happen.
3. The reader's preparing block: the preparing line, the progress bar and "Reading pages: N of 645" while a scanned chapter is still being read. It must not jump or reflow as the counter moves, and it must disappear the moment the chapter has text.
4. The first-run screen: the four points and the Start button on a 6.9-inch screen, in Arabic, in the dark theme, and that it only ever appears once.

## Review passes
- Scan in the library (2026-12-05, owner lane): a scanned book's row now shows what its kept scan costs (`data/Sizes.kt`, e.g. "Scan kept: 5.3 MB"), a book whose scan is over 80 MB gets one warning with the size and a "delete the scan, keep the text" choice (`Store.scanWarned` / `markScanWarned`, so it is shown once per book and never again), and the row keeps that button afterwards so the choice is still there later. `Store.dropScan` deletes only the PDF: the chapters, the word boxes and the reading position stay, and a short confirmation says so. The reader now uses the preparing state: while the current chapter is still being read from the scan it shows the preparing line, a progress bar and "Reading pages: N of 645", whether or not he has pressed play, so a 645-page book never looks stuck. `tests/ToolsCheck.kt` 29 checks ALL PASS (8 new for the size rounding), release compile green. The layout is compile-checked only: there is no device or emulator here, so the row and the dialog still need one visual pass on his phone.
- A saved position in a book whose chapters are still being replaced (2026-12-05, owner lane): the place a scanned book saved can point into a placeholder block the OCR has since replaced, and clamping it to the last chapter resumed him in a paragraph he never reached. `openDoc` now maps it by page (`Reload.chapterAfterOcr`, placeholder blocks are 8 pages each) and lands him on the part that exists, which is the reading frontier. Next honesty pass, same class: the voice picker screen, built against the settled shape (a list of the voices we ship, one selected, no provider names, no quality claim until the voice is ear-approved).

## Where this run stopped (2026-12-05, 04:14 EET)
Five review defects fixed and pushed (a73250e), the three proposed screens are design-only in ed6c539 with a render (8eb1f39 corrected the render's Arabic face and size), the Arabic copy rules are written in docs/ARABIC-COPY.md and applied to all 122 strings (9b54c23, a0700e9), the voice strings that must change with the bundled engine are noted (c3f5016), and `tests/run-jvm.sh` runs every JVM suite with its exact file set and refuses a stale jar. It now runs all nine: copy, ui, resume, tools, session, chaptering, import, main, chapterflow, ALL PASS (d1ef075). Two of the three suites I had called unbuildable (SessionCheck, TestMain) needed nothing but their exact file set plus jsoup from the Gradle cache; the third claim was mine, not the code's. The two pure splits that were genuinely needed are `data/ReplacementRules` and `extract/ImportException`. Note the stale-jar lesson: a green line from a jar that was never rebuilt is not evidence. Next, in order: (1) the remaining real gap: no JVM suite mirrors `ReadingService` itself. Now that every other suite runs in one command, the next step is a small seam around the service's decision points (what to speak next, when to pause, what to publish) so those can be exercised without a phone; (2) wire the three design screens in Compose when Ahmed approves them; (3) the voice picker against the bundled-voice shape, changing `voice_note`, `no_voice` and `open_tts` in the same commit as the engine wiring. No APK until the voice is settled.

## Earlier stop (2026-12-05, 04:08 EET)
The five defects from the outside review are fixed and pushed (a73250e) and the three proposed screens are design-only in ed6c539 with a render. Next, in order: (1) wire the three screens in Compose as their own commit, reusing the render and the spec in docs/DESIGN-2026-12-05.md, and add the fifteen strings it lists; (2) the voice picker against the settled bundled-voice shape, no provider names, no quality claim until it is ear-approved; (3) the four things in "Never seen on a screen" when the next build goes to him. No APK until the voice is settled.

## Earlier stop (2026-12-05, 02:22 EET)
Pushed and green: one lane owns the app; scan size on the row, the over-80 MB warn-once dialog and the delete-the-scan button; the preparing state in `PlayState` and on the reader screen; the library row's own progress while its book is read; the chapter list's "being read now / not read yet" footer row with the page counter; the first-run screen; the chapter count derived from the real list. Next, in order: (1) the same honesty pass over the reading position ("sentence k of j" and the page number) for a book whose chapters are still being replaced; (2) the voice picker screen, which is the last UI that still assumes a system voice, once the voice lane's model choice is in; (3) the four things in "Never seen on a screen" when the next build goes to him. No APK until the voice is settled.

## Lane change (2026-12-05, from Ahmed through main)
The two-lane split is over. **The Dot collaboration is closed as stalled (2026-12-06): nothing arrived since 18:32 on 2026-12-05, no patch, no file, no line of text, so no part of this work waits on Dot any more.** Dot does design, ideas and independent review only: no code anywhere, no strings files, no builds. The owner of this branch owns the whole app now, the reader UI and every user-visible string included, so the requests in the entries below that were addressed to the UI lane are now the owner's own work list. `COLLAB.md` carries the new split.
- Preparing state for a scanned book (2026-12-05, engine side): `PlayState` gained `preparing`, `preparingDone`, `preparingTotal`, and `ReadingService.publishState()` fills them from `Ocr.progress` while the current chapter is still being read from the scan (`waitingForOcr`). No strings and no layout were written here; that is the owner's work now. **Request (the owner's, not Dot's):** when `preparing` is true the reader should show a visible preparing state that names the page progress (`preparingDone` of `preparingTotal`) instead of a screen that looks stuck. The wording is the owner's call. A string for this already exists in both strings files from before the lane split (`ocr_waiting`, "Preparing this part of the book…" / "جاري تجهيز الجزء ده من الكتاب…") and the reader already shows it when `sentCount == 0`; whether to keep it, reword it, or add a page-counter line is the owner's decision.
  Numbers for the 645-page scan (only its first 120 pages are in the build box): one chapter is 8 pages, and the first chapter took 18.0 s of render + OCR here (2.25 s/page, 1 vCPU, 1600 px render width, bundled ara model), so the whole book is about 24 min of OCR on this box. The phone is faster per core, but nothing here can measure it (no device, no emulator), so the phone figure stays an estimate until Ahmed's next run. While it runs the library shows "Reading pages: N of 645" with the minutes-left line; the reader shows the preparing state above. OCR is its own foreground service with an 8-hour wake lock, so leaving the reader screen or the app does not stop it, and `MainActivity` restarts OCR for any book still pending on the next launch; a chapter that lands while he is on another screen is spoken when the 3 s poll sees it.
- Chapter list shrinking under the reader (2026-12-05, found while measuring the 645-page book): a scanned import starts as 8-page placeholder blocks, and the first OCR batch clears them and appends the real chapters, so the list gets far shorter while the service is holding a chapter index he picked ahead of the reader. `loadChapter` indexed the list with no bound check, so the 3 s OCR poll would have thrown `IndexOutOfBoundsException` in the service and left the reader looking stuck forever. It now clamps the index and, when the list is replaced, maps it by page (`Reload.chapterAfterOcr`: the last new chapter starting at or before the page he was on, first chapter if none has reached it yet). `tests/ResumeCheck.kt` 33 checks ALL PASS (6 new), release compile green.

- Scans as real books (2026-12-05): `extract/Chaptering.kt` splits a scanned book at its heading lines (الفصل/الباب/الجزء/المقدمة) and falls back to 8-page blocks where a stretch has none; every chapter keeps its first page (`Chapter.pageStart`, stored as "p"), and `ChapterPages.pageFromStarts` maps a sentence to its page from those starts, so the page view survives a heading split. `Chaptering.join` carries a page that ends mid-sentence into the next page with a space instead of a line break. The OCR service saves each page's cleaned text (`Store.savePageText`), clears the import's placeholder blocks on the first batch, and appends chapters with page starts; `Store.rebuildChaptersFromPages` re-derives the chapter list from those saved pages, so a chaptering fix needs no new OCR, and `openDoc` runs it once for a book that has saved pages but no page starts. `tests/ChapteringCheck.kt` 34 checks ALL PASS, and it can run over real OCR pages: `java -cp chap.jar ChapteringCheckKt /tmp/heads/B`. Measured: the 91 dpi book has no heading in its first 24 pages (3 blocks), the 52 dpi book opens "الفصل السابع" on page 4 (2 chapters in its first 22 pages). The source PDF is kept now; `Store.scanBytes`/`Store.dropScan` are the engine calls for the size warning and the "delete the scan, keep the text" button, which is the owner's work.
- Android 17 / One UI pass (2026-12-05, for Ahmed's Galaxy S26 Ultra): Android 17's background-audio rule (developer.android.com/about/versions/17/changes/bg-audio) allows playback only from a visible activity or a foreground service that is not `SHORT_SERVICE`, which the media-playback service satisfies; the stricter while-in-use requirement applies only to apps targeting API 37 and this app targets 35. The sleep timer is a `Handler` timer inside that service, not an `AlarmManager` alarm, so no exact-alarm permission is involved anywhere in the app. What One UI really does is put a sideloaded app to sleep and take the service with it, so the reader screen now shows a one-tap button to the battery setting ("allow Rawi to run without battery limits") whenever the app is still battery-limited, in English and Arabic.
- Review pass 4 (UI, no device): deleting a book was one tap with no undo, which throws away the imported text, the OCR word boxes and the reading position; it now asks first, naming the book, in English and Arabic. The play/pause button, the control that matters most, had no accessibility label; it now announces play or pause. Everything else checked and already right: all 96 strings exist in both `values` and `values-ar` with none empty, every other icon button carries a label, the library has an empty state, and the sleep timer and voice controls are plain labelled buttons rather than unlabelled sliders.
- Playback review pass 3 (no device): the playback notification now carries a Stop action (the shade could pause but not close the book) and shows where the reader is, chapter n of m and sentence k of j, so progress is readable without opening the app. Strings added in both English and Arabic.
- Playback review pass 2 (no device): `ReadingService` now pauses when headphones are unplugged (`ACTION_AUDIO_BECOMING_NOISY`, receiver registered not-exported and unregistered in `onDestroy`), so the book does not start reading out loud on a bus; and a `START_STICKY` restart with no intent and no document loaded calls `stopSelf()` instead of leaving an idle notification in the shade forever.
- Playback review pass (no device): two device-only bugs fixed in `ReadingService`. (1) With `queueAhead` the next sentence starts speaking before the engine reports the previous one done, so the word highlight was pointing into the sentence that had already been read; `onStart` now adopts the utterance that is actually speaking. (2) A phone call (`AUDIOFOCUS_LOSS_TRANSIENT`) paused playback but kept the partial wake lock held for up to six hours; it is released on the loss and re-acquired on `AUDIOFOCUS_GAIN`. Checked and already correct: manifest has `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`, `POST_NOTIFICATIONS`, the service declares `foregroundServiceType="mediaPlayback"`, `MediaButtonReceiver` is registered, the notification channel is `IMPORTANCE_LOW` with prev/play/next, `POST_NOTIFICATIONS` is requested on 13+, and `setLanguage` reports `LANG_MISSING_DATA`/`LANG_NOT_SUPPORTED` into `voiceMissing`.

## Defects from the first real device run (2026-12-05, S26 Ultra, Android 17)

Both are closed. This section used to describe them as open, and a wrong list sends the next run chasing
ghosts, so it now says what the code actually does.

1. **Pause/resume appeared to restart: FIXED in 0.1.5.** Two causes, both in `player/ReadingService.kt`.
   (a) the OCR poll reloaded the chapter at sentence 0 every 3 s while the chapter was still empty; it now
   passes `sIdx` (`loadChapter(chIdx, sIdx)`). (b) resume was per sentence, not per word; `onRange` now keeps
   the character offset (`lastChar`), `SpeakRules.resumeOffset` turns it into a start offset, `spokenFrom`
   carries it into the highlight mapping, and `player/Resume.kt` holds the word-boundary maths with harness
   checks. Unverified on a phone: whether the resume lands on the word he actually heard.
2. **The voice is bad: DECIDED, not a code defect.** Phase one reads with the phone's own TTS engine. A
   bundled voice was tried (Piper kareem-medium) and rejected on his ear three times, and the Nabra model is
   out because it cannot pronounce ض ط ص ظ and has no slot for them. 0.1.11 to 0.1.16 make the system-voice
   path honest: readable voice names, a sample before choosing, a plain sentence when the phone has no Arabic
   voice at all with the install path next to it, and no engine id anywhere. The online voice is still off
   (`voiceWorkerUrl` empty in `RemoteConfig`) and `speechEngine` is still null.

## Import quality pass (2026-12-05, later)

Measured EPUB import on real public Arabic books from the Internet Archive (3 books, 250-1638 spine
files) because no EPUB or Word file of Ahmed's exists yet; his two real files are PDFs. Fixed and
shipped in 474e389: producer front matter (Internet Archive notice page, "estimated to be only N%
accurate" banners, "Page N" labels, Gutenberg markers and licence block) is no longer read aloud;
untitled spine files are grouped to ~4000 chars so a page-per-file scan is not one chapter per page
(1637 -> 564, 242 -> 50, 33 -> 10); chapter titles come from the book's own TOC (EPUB3 nav, EPUB2
NCX) before headings; nested paragraphs (p in blockquote/li) are read once; bare-div chapters are no
longer lost; Windows-1256 XHTML decodes; shelf titles lose a "pdf " file-name prefix. Word: Heading
styles now define chapters, text-box paragraphs are read once. ImportCheck is 41 -> 58 checks.
5f3ebca fixes a check that did not fail when the grouping was removed; all eight fixes now have a
mutation check.

Still owed: the same measurement on a real EPUB or Word file of Ahmed's (needs the file in
/downloads), and the device items in docs/DEVICE-TEST.md, which need the APK on his phone.

## Delivery and the new reading surface (2026-12-05, 11:00)

0.1.4 (versionCode 4) was built from tip 652e0ce, all 11 suites green, and delivered by Google Drive
link at Ahmed's request, shared anyone-with-link, because he asked for Drive and not GitHub for this:
https://drive.google.com/file/d/17EEnpeBWXx2USMr7MXfS0SLbmONdkt4k/view

He now wants the reading surface to be the rendered page itself with a marker moving over the spoken
word, not floating text. Nothing was built for that yet (parent's instruction). What exists already:
PageView renders a PDF page with PdfRenderer and draws word rectangles from the stored OCR boxes
(PageAlign.Word / PageBoxes), and MainActivity shows it above the sentence text. The change is
arrangement, not new dependencies: no new library and no added APK size. The open question is EPUB
and Word, which have no page image and would need our own pagination.

## 2026-12-05 11:22 - defect batch for 0.1.5

Built, not published: /downloads/rawi-0.1.5.apk, versionCode 5, 24,853,149 bytes, signed with the one
key that was then committed at `app/keys/test.jks` (cert SHA-256 5b8dd237...ef6056, the same as 0.1.2-0.1.4).
That key is gone: removed from the repository and rotated on 2026-12-15, see the signing note at the end.

Why 0.1.4 would not install over yesterday's build: not the key. Yesterday's APK (/downloads/rawi-4-arm64.apk,
Dec 4 13:51) is versionCode 4 / 0.1.4 and today's 0.1.4 was also versionCode 4, so Android refused the
upgrade. tools/build-apk.sh now refuses any versionCode that has already shipped and always signs with
the one keystore. Build with: ANDROID_HOME=/tmp/dl/sdk ./tools/build-apk.sh <versionCode>

In this build:
- voice: ReadingService.applyVoice() runs on every onInit, not only when the pref was empty (0.1.4
  applied the saved voice once and then let the engine default win). ACTION_VOICE re-applies it when the
  picker changes it, and the picker no longer sets a language on its throwaway engine.
- language: no stored choice follows the phone (Arabic phone -> Arabic, else English); settings dialog
  row offers phone / Arabic / English, stored in prefs "ui"/"ui_lang", applied by LocaleChoice.wrap in
  attachBaseContext of MainActivity, ToolsActivity and ReadingService. ui/Titles.kt + ui/LangTag.kt are
  pure and covered by tests/BidiCheck.kt (16 checks).
- paste text pill: three buttons shared one Row with no weights, so the third was squeezed to a sliver
  and wrapped one letter per line; it now has its own full-width row and every label is maxLines = 1.
- title bidi: the title is a file name ("k-أيام-مع-الباشا") laid out inside an RTL paragraph, so its
  parts were reordered; Titles.display isolates it (U+2068 ... U+2069) at the two places it is drawn.

Not in this build: Piper wiring (model not chosen by Ahmed yet), folio rule, text-layer PDF boxes,
the visual redesign (its own pass; see docs/PROPOSAL-2026-12-06.md).

## 2026-12-05 11:35 - Piper, half wired

Landed (bba4b2d): player/PiperModel.kt with the model/.json resolution, the 22050 Hz constant and the
five status states, the Phonemiser seam, and tests/PiperCheck.kt (10 checks). The fp32 model is
downloaded and verified at /downloads/piper/ar_JO-clartts-medium.onnx (63,221,984 bytes, 166 symbols,
22050 Hz) with its .json beside it.

Next, in order, nothing blocking:
1. app/build.gradle: implementation("com.microsoft.onnxruntime:onnxruntime-android:1.23.2"), keep the
   arm64 abiFilter (the AAR carries four ABIs) and add an R8 keep rule for com.microsoft.onnxruntime.**.
2. player/PiperEngine.kt implementing SpeechEngine: id "piper-ar-clartts-medium", queueAhead = false
   (it pre-renders), covers AR only, and it reports PiperModel.Status rather than falling back silently.
3. The AudioTrack writer pinned to PiperModel.SAMPLE_RATE. A wrong rate is silent, with no error.
4. Read VoiceMap/SingleVoiceMap before implementing `voices`; it is the one shape not yet read.

Blocked on the voice lane: ArabicG2P, as source or as a call contract. Do not write a second Arabic G2P.
Also owed from that lane: whether tashkeel and waqf run per sentence or per paragraph.

0.1.5 stays unpublished at /downloads/rawi-0.1.5.apk (versionCode 5, 24,853,149 bytes).

## 2026-12-05 11:38 - engine done, service wiring is the next change (not started)

In the tree: PiperEngine (onnxruntime arm64, model's own ids, 22050 AudioTrack, states not silence),
PiperPhonemiser, SpeechRoute (mixed runs), WordTimings.estimate, PiperInstall, the RawiPiper log line.
0.1.6 built with the model in place: 102,673,386 bytes. Engine NOT yet used by the reading path:
ReadingService still holds speechEngine = null, so 0.1.6 reads with the phone's voice.

How to wire it, from reading speakCurrent() (ReadingService.kt:327):
1. In speakCurrent(), after the cached-clip check and before `val engine = tts ?: return`, try the
   on-device path for the sentence: same replacements (Replacements.apply -> spoken()), same resume
   offset (SpeakRules.resumeOffset), render, then play.
2. When it plays, it must do what the system path does on start: set spokenText, spokenFrom, lastChar=0,
   curSentence=sIdx, wordIdx=-1, save(), publish(), and call onUtteranceDone("$gen:$sIdx") when the
   track finishes, so sIdx advances and queueAhead behaves as it does now.
3. THE TRAP, found before writing it: pauseNow()/stopAll() stop the engine with tts.stop(). An AudioTrack
   created inside PiperEngine.play() cannot be stopped from outside, so pause would not stop the voice.
   PiperEngine.play must hand the live AudioTrack back (or take an onTrack callback) and the service must
   hold it in a field and stop/release it in pauseNow() and stopAll(). Without that, pause is broken.
4. Pass the service-start timestamp into play(..., startedAtMs = ...) so the RawiPiper line answers
   cold start on the first install.
5. Word highlight: WordTimings.estimate(full.substring(from), pcm) gives the words; feed them where the
   provider timings go. Not wired yet.

Also owed: int8 model comparison for the voice lane (45 MB saved) once the voice question settles; do not
switch models unasked.

## 2026-12-05 12:00 - engine in the reading path

Head 51ac0b7. 0.1.8 built: /downloads/rawi-0.1.8.apk, 102,689,770 bytes, versionCode 8, unpublished.

Done since the last note: PiperEngine.start() hands the live AudioTrack back and the service stops it in
interrupt(), so pause really pauses; tryOnDevice() routes Arabic sentences to the model with the
service's own replacements/resume/save/done rules; startPiper() opens the model off the main thread;
queue-ahead renders the next sentence into a three-entry cache keyed by rendered text (one back too, so
a seek backwards does not re-render); the highlight is driven by WordTimings.estimate through wordIdx;
a mixed sentence (Latin word or link) is NOT handed to the model, because it would say nothing for those
parts, so it stays on the phone voice until run splicing lands.

Log lines to read on a device (tag RawiPiper):
  firstPcmMs=<n> samples=<n> rate=22050      once, on the first sentence after a service start
  sentence=<i> renderMs=<n> cached=<bool> gapMs=<n>   per sentence; gapMs is the silence between sentences

Next, in order: (1) real gap and cold-start numbers from one install; (2) run splicing so a mixed
sentence uses both voices instead of falling back whole; (3) int8 model comparison when the voice lane
settles the model question (45 MB saved, do not switch unasked).

Branch note: lane/voice-wiring is at f1310ef (my re-application of the voice lane's stress rule, since
its e80bc96 never left its sandbox). Its copy of ArabicG2P.kt differs in bytes from the repo's
(9ac627de vs 106031bc) even though the content overlapped; check that before the next patch from it.

## 2026-12-05 12:06 - phase one on the phone's own voice (Piper removed)

Piper is out of phase one by direction (three clips rejected, ceiling is the model). The engine, the
onnxruntime dependency, the 63 MB model and the service wiring are removed from this branch; the code
stays in git history (commits 5c649ef..952c610) if phase two revives it. Build 0.1.9 is 24,869,533
bytes, 78 MB smaller than 0.1.8, no onnx in it at all.

Added: player/VoiceGuard.kt + tests/VoiceGuardCheck.kt (12 checks). Arabic is only read when three
things agree: setLanguage returns non-negative, the Voice actually selected has locale language "ar",
and a probe synthesis of one short Arabic sentence wrote a file of at least 4 KB. Otherwise the reader
sets voiceMissing, the UI shows no_voice and the "open voice settings" button, and no Arabic is spoken
with a voice that is not Arabic. The probe logs one line, tag RawiVoice: "probe bytes=<n> state=<s>".
The manifest already declared the TTS_SERVICE query, verified in the built APK.

Not claimed anywhere: that diacritising text improves the engine's Arabic. Unmeasured.

Next: a device run. Read RawiVoice probe line, then RawiPiper is gone (no longer emitted). What is
still device-only and unproven: the file picker, lock-screen playback, notification controls,
tap-to-play, and the whole no-Arabic-voice path, which cannot be exercised without a phone that lacks
the voice.

## 2026-12-05 12:12 - 0.1.10, text prep on, diacritiser held

Build: /downloads/rawi-0.1.10.apk, 24,869,533 bytes, versionCode 10, head 9470bdf.

In: ArabicTextPrep (the voice lane's file, unmodified) applied to the sentence before speak(), behind
TEXT_PREP_ON = true. 12 checks, 0 failed. It is not the diacritiser and must never be called one: on text
with no harakat it changes nothing. No UI or notes claim it improves the voice; that is unmeasured on a
system engine.

Fixed before shipping: the Arabic-voice probe ran in onCreate, before the engine is initialised, so
VoiceGuard would have answered WRONG_LOCALE on every phone and refused all Arabic. It runs in onInit now.

Held, decision with main: ArabicDiacritiser.kt + rawi_v3.int8.onnx + rawi_v2.vocab.json +
reference_python.py are in /downloads, NOT in the tree. onnxruntime-android is not a dependency (it left
with Piper; Kokoro English is the online path, off). Wiring them costs one gradle line, 2.4 MB of assets
and the arm64 .so. The vocab must be rawi_v2, never rawi: the wrong one produces fluent garbage with
doubled marks and raises no error.

Log line for a device: tag RawiVoice, "probe bytes=<n> state=<s>".

Note for phase two: if Nabra ships, ONNX arrives with the voice anyway, and the diacritiser then costs
2.4 MB of assets and no new runtime. That is the moment to revisit it, not before. The files are in
/downloads (ArabicDiacritiser-1da9e592.kt, rawi_v3.int8-c15d78c7.onnx, rawi_v2.vocab-159425f7.json,
reference_python-d5a5aaa2.py) and are deliberately not in the tree.

## 2026-12-05 12:48 - the voice picker speaks to a person (0.1.11)

Build: /downloads/rawi-0.1.11.apk, 24,869,533 bytes, versionCode 11.

The picker no longer shows an engine id anywhere. Each row reads "فصحى" when the voice declares no
country, "عربية (مصر)" when it declares one, and the quality word after it. A play button says one short
sentence in that voice on the picker's throwaway engine before choosing it. player/VoiceLabel.kt holds the
rule (pure, 11 checks in VoiceLabelCheck). A voice that is not Arabic says so in its row, and if one is
selected the reader refuses Arabic text with voice_not_arabic rather than no_voice, because "the voice you
picked is not Arabic" is a different sentence from "there is no voice installed".

Unverified without a phone: that a row lays out at phone width with a play button and a star, that the
sample actually speaks, and what Google's engine reports for country on his phone. No pixels were seen.

## 2026-12-05 12:55 - one label rule for both screens (0.1.12)

Build: /downloads/rawi-0.1.12.apk, 24,869,533 bytes, versionCode 12.

The reader screen still had its own idea of a voice name: `ReadingService` published `voiceName = store.voice`,
which is the engine id, so the screen under the title could show `ar-xa-x-arc-local` while the picker showed
"فصحى". Now both read the same rule. `VoiceLabel.label(tag, localeDisplayName, fusha, regional)` takes the
words as arguments (the picker reads them from resources, the service from `getString`), so no screen can
build a second version of the rule. `ReadingService.readableVoiceName()` reads the voice the engine actually
has after `onInit`, not the stored setting: if the phone ignored the pick, the screen says what is really
speaking. 16 checks in VoiceLabelCheck (5 new: regional label, fusha label, other-language label, label with
no region, and the reader/picker agreement case).

The rule is the same one 0.1.11 shipped: no declared country = فصحى, a country = عربية (<country>), anything
not Arabic keeps its own name and its row says it cannot read Arabic. Nothing calls a voice natural or better.

Unverified without a phone: row layout at phone width (star + play button), that the sample speaks, whether
the reader screen's voice line truncates at long labels, and what country Google's engine reports.

## 2026-12-05 13:25 - the library is a screen of its own (0.1.13)

Build: /downloads/rawi-0.1.13.apk, 24,898,205 bytes, versionCode 13.

The home screen was a toolbar of three buttons over a bare ListItem list. It is now one screen with two
states, in its own file (`LibraryScreen.kt`):

- **Books present.** The last book he read is a card on top: title, format, live position, a progress bar,
  the last-read time, and one button ("كمل من مكانك", or "ابدأ القراءة" if he never started it). The rest
  follow as rows with format, position and a state word. Adding a book is at the bottom: pick a file as the
  primary action, paste a link and paste text under it, always visible rather than behind a menu.
- **No books yet.** "ابدأ بأول كتاب", one line saying the library is empty, the same three add actions with
  choosing a file as the primary one, and the one honest sentence about a scan: a photographed book has its
  text prepared before it can be read.

What a row says is derived, never guessed: `ui/LibraryView.kt` holds the rules (kind, status, position) and
15 checks in `tests/LibraryViewCheck.kt` (suite `libview`, registered in run-jvm.sh). The file type is
recorded once at import (`Store.setKind`, written by the Importer for pdf, epub, docx, text and link); a book
imported before this build has no recorded type and its row says nothing about the type rather than calling
it a PDF. The position is the page the reading service last reached (`Store.savePage`, written from
`publishState`), and when a book has no page number it is the chapter; when neither is known the row shows
no number at all.

The voice picker gained the one thing the redesign asked for that the engine can actually back up: two
voices that share a label are told apart by what the voice itself declares about its gender
(`VoiceLabel.detail`, 6 checks). Download size is NOT shown, because Android's TTS API does not report a
voice's size; showing a number there would be invented. A voice that needs the network says so through the
quality word the engine gives, not through a byte count.

Unverified without a phone: every pixel of both states, the bottom action block against the keyboard, the
last-read card at 320 dp, and whether the card plus rows scroll as one list on a small screen. No pixels were
seen.

## 2026-12-05 13:32 - the picker cannot print an engine string, in any state (0.1.14)

Build: /downloads/rawi-0.1.14.apk, 24,898,205 bytes, versionCode 14.

The acceptance test is now "no engine string in any state", and one state was still wrong: when the phone's
TTS engine failed to initialise, `ready` stayed false for ever and the screen said "loading" in a loop. A
person reads that as a hang, and it is exactly the state where the old build had surfaced a raw engine name.
The init callback now records the failure (`failed`), and the screen says in plain words that the phone's
voices are not reachable right now and that reading will use the default voice. Nothing else changed in the
picker.

States, and what each says now:
- loading: one line, no id.
- engine failed to start: one line saying so, and that the default voice will read.
- no Arabic voice installed: `voice_none`, plus the picker's own note.
- an English voice chosen: the guard sentence sits inside that voice's own row and the reader refuses Arabic
  text with `voice_not_arabic`; sampling an English voice is allowed, which is what the spec asked for.
- a voice that dies mid-sentence: the service's `onError` path keeps the position and re-picks; the screen
  keeps the readable name it already published, never the id.

Copy check green at 153 keys in both files. Suites copy, ui, libview, voicelabel, voiceguard pass.

## 2026-12-05 13:39 - the refusal offers the fix inside the app (0.1.15)

Build: /downloads/rawi-0.1.15.apk, 24,898,205 bytes, versionCode 15. Published the same way as every
build since 0.1.14: a GitHub release tagged `reader-<version>` pinned to the commit, with the APK attached
as `rawi-<version>-arm64.apk`.

When the reading screen refused Arabic text it offered one way out, the phone's own TTS settings, which sends
a person out of the app to fix something the app can fix itself. The refusal now sits with two buttons:
"اختار صوت عربي", which opens the in-app picker, and the system settings button for the case where the
engine has no Arabic voice installed at all. The sentence itself is unchanged, and the picker still never
prints an engine id.

## 2026-12-05 13:47 - hear the current voice without pressing play (0.1.16, code only)

The reading screen now carries one control that speaks a short sample in whatever voice is selected
(`VoiceSample.kt`), on its own throwaway engine, so the sample never interrupts playback or moves his
position. It sits above the voice line, which still opens the picker. No engine string is shown in any state:
if the engine cannot start, the control says so in plain words.

NOT BUILT YET: the Kotlin compiles (`:app:compileReleaseKotlin` green for vcode 16) but the APK build was
still running when the run ended, so `/downloads/rawi-0.1.16.apk` does not exist and nothing is committed
under that version. 0.1.15 stays the build to install. Next run: `./tools/build-apk.sh 16`, commit, and only
publish if the behaviour change is worth a release.

## 2026-12-05 14:19 - 0.1.16: system voices only, and an honest empty state

Build: /downloads/rawi-0.1.16.apk, 24,898,205 bytes, versionCode 16.

Two changes on top of 0.1.15, both about the same thing: the reader reads with the phone's own voices and
says so when the phone has none.

1. The picker's empty state. "لا يوجد صوت مطابق" was the right sentence for a search that found nothing and
   the wrong one for a phone with no Arabic voice at all. With the Arabic filter on and nothing found, the
   picker now says that no Arabic voice is installed, in plain words, and puts the phone's voice-install
   settings one tap away.
2. The reading screen can speak the selected voice without starting the book (`VoiceSample.kt`, one control
   above the voice line, its own throwaway engine, so it never interrupts playback or moves the position).

There is no bundled voice in this build and none in the picker: the picker has only ever listed
`TextToSpeech.voices` from the phone's engine, and `speechEngine` is null in the service. The parent's
"remove our voice from the picker" needed no code change; what was left of the Piper lane is
`PiperModel.SAMPLE_RATE`, a constant `WordTimings` uses, not a selectable voice.

## 2026-12-05 15:04 - the wake lock covers one sentence, not six hours (0.1.17)

Build: /downloads/rawi-0.1.17.apk, 24,898,205 bytes, versionCode 17.

`playNow` took one PARTIAL_WAKE_LOCK for six hours and never renewed it, so a screen-off session longer than
that lost the CPU guarantee in the middle of a book. `keepAwake()` now renews a ten-minute lock at the start
of every sentence (`speakCurrent`, only while playing). The lock is not reference counted, so acquiring again
just moves the expiry forward; there is no release/re-acquire gap.

Background playback, the sleep timer and resume, as the code stands after this build, and what is still only
a phone question:
- Background, screen off: foreground service (mediaPlayback) + renewed wake lock + MediaSession with a
  MediaStyle notification (previous, play/pause, next, stop) + audio focus + becoming-noisy receiver. Not run
  on a phone.
- Sleep timer: minutes (one-shot postDelayed) and end-of-chapter. It lives in memory only, so a process kill
  during a timed session loses the timer and the reading carries on. That is a real defect, still open.
- Resume: same sentence, from the engine's character offset through `SpeakRules.resumeOffset` and
  `spokenFrom`. A force-stop resume lands on the same sentence, not the same word, because the offset is not
  persisted with the position. Still open.

## 2026-12-05 15:08 - the sleep timer survives a kill (0.1.18)

Build: /downloads/rawi-0.1.18.apk, 24,898,205 bytes, versionCode 18.

The timer lived only in the service's memory, so a process kill during a timed session lost it and the
reading carried on, which is the app's fault and not the phone's. The deadline is now persisted as wall-clock
time (`Store.timerEndAt`, plus `timerEndChapter` for the end-of-chapter mode), and `restoreTimer()` puts it
back when the service starts: a timer still in the future is restored with the minutes it actually has left
(`SleepTimer.restoreDeadline`), a timer that ran out while the app was dead is cleared so nothing plays on its
own, and `stopAll` clears both because a timer he stopped is spent. 7 checks in the new `sleeptimer` suite.

Still open on this path: nothing has run on a phone, so "kill the app during a two-minute timer, reopen, it
must not read past the deadline" is the device test, not a fact yet.

## 2026-12-05 15:12 - resume continues from the word, not the sentence start (0.1.19)

Build: /downloads/rawi-0.1.19.apk, 24,898,205 bytes, versionCode 19.

The position was saved per sentence, not per word, so a force-stop or a kill resumed at the first word of
the sentence he had already half heard. `Store.saveProgress` now stores the character offset too
(`chapter:sentence:char`, and `savedChar` reads it), `save()` writes the live offset from `onRange`, and
`openDoc` restores it together with the sentence index so `SpeakRules.resumeOffset` turns it into a start
offset. A position saved by an older build has no third field and reads as offset 0, which is the old
behaviour rather than a wrong jump.

## 2026-12-05 15:16 - the marker cannot land on the wrong word (0.1.20)

Build: /downloads/rawi-0.1.20.apk, 24,898,205 bytes, versionCode 20.

The page marker took the engine's word number and looked it up on the page. That is only sound when the
text handed to the engine has the same words as the sentence on the page, and it does not always: numbers
become words, and a replacement can rewrite a phrase into a different number of words (ﷺ expands to four).
`WordHighlight.alignsWithPage` compares the two word counts, the reading state now carries the exact text the
engine was handed (`PlayState.spoken`), and when the counts differ the marker falls back to the whole sentence
instead of pointing at a word he is not hearing. 6 checks in the wordtiming suite, which now compiles
WordHighlight and PageAlign with it.

A number becoming one word does not change the count, which is why the old code was right for most pages and
wrong only where a replacement rewrites a phrase.

## 2026-12-05 15:20 - the page view cannot run out of memory on a scan (0.1.21)

Build: /downloads/rawi-0.1.21.apk, 24,898,205 bytes, versionCode 21.

`PageView.showPage` rendered every page at twice its own width with no ceiling. A 300 dpi A4 scan is
2480 x 3508 points, so twice the width is 4960 x 7016 pixels, which is 139 MB of ARGB for one page: an
out-of-memory crash on exactly the books that are scans, and the page view is the reading surface for them.
`PageTrim.fit` now returns the bitmap size: twice the width for a normal page, and for a large one the largest
size that keeps the aspect inside 8 million pixels (about 32 MB). 5 checks in the pagecheck suite.

Unverified without a phone: the actual memory headroom on the S26, and whether the capped page is still sharp
enough to read at his font size.

## 2026-12-05 15:26 - the build for his phone (0.1.22)

Build: /downloads/rawi-0.1.22.apk, 24,898,205 bytes, versionCode 22. One release, carrying everything from
today: the marker fix (0.1.20), the page bitmap cap (0.1.21), the per-sentence wake lock (0.1.17), the sleep
timer that survives a kill (0.1.18), the word-level resume (0.1.19), the picker and library work (0.1.12 to
0.1.16), and one more fix found in this pass: an end-of-chapter stop left its marker in the saved state, so
the next launch would have restored a timer he had already used and stopped him again at the next chapter.

What he is asked to try, four things: does the sample speak, does it keep reading with the screen off past a
lock, does a two-minute timer stop it, does it come back to the right word.

## 2026-12-05 15:37 - the three things he reported, in the tree, no build

No APK, no release: the parent holds the only one he gets today (0.1.22).

1. **The update prompt on every launch.** The reader does have an in-app updater (`data/Updater.kt`, manifest
   at github.com/iamahmedgamal/reader-updates), so this was not only Rafeeq's. Two faults: "later" only closed
   the dialog for that session, and nothing remembered the version he dismissed. `Store.skippedUpdate` now
   holds the versionCode, `check` is filtered by it, and "later" writes it, so one prompt per version.
2. **A speed change restarted the sentence.** `setRate` interrupted the utterance and called `speakCurrent`,
   which resumed from `lastChar` only when the engine had reported a position; engines that never report one
   (some Samsung builds do not) started the sentence again. The offset is now captured across the interrupt,
   and when none was ever reported `Resume.estimateOffset` estimates how far in the voice probably is from the
   time spent and the rate, deliberately under-estimating (repeating a word is better than skipping one). 6
   checks in the resume suite.
3. **A 15-minute floor on the sleep timer.** The list was 15/30/45/60/90 plus off and end-of-chapter; it is now
   1/5/10/15/30/45/60/90 plus the same two.

## 2026-12-05 15:42 - the update path (manifest only), and a text path that was two

**The update path was offering him older code than he has.** The reader's manifest
(`data/Updater.kt`: github.com/iamahmedgamal/reader-updates, `releases/latest/download/version.json`) served
versionCode 24 / 0.1.24, pointing at an `app.apk` of 18,710,241 bytes. That APK is from the 0.1.2/0.1.3 era:
its dex has `OcrService`, `Updater`, `Titles` and none of `SleepTimer`, `VoicePicker`, `WordHighlight`,
`SpeechEngine`, `ProviderPolicy`, `VoiceLabel`. It is signed with the same test key as everything else
(CN=Reader Test), so Android would have installed it over 0.1.22 without complaint and he would have lost
every fix since 0.1.2 with nothing on screen to say so.

The release in reader-updates (tag `latest`) now carries exactly two assets: `rawi-0.1.22-arm64.apk` and
`version.json`. `app.apk` is deleted, so no URL in that repo hands out the old code. The APK is byte-identical
to the `reader-0.1.22` asset on the private repo (both sha256 97350c4c...), not a copy of unknown origin.

Verified the way the app does it, anonymously: fetched the manifest URL, read `apkUrl` from the body,
downloaded that URL (24,898,205 bytes), matched its sha256 against the manifest string, parsed the
downloaded APK's own binary manifest (versionCode 22, versionName 0.1.22, package com.iamahmedgamal.reader),
confirmed its dex has today's code and lacks the two commits made after the build, and checked the signer
against the key already on his phone. `releases/download/latest/app.apk` returns 404.

Consequence worth remembering: the check is `versionCode > installedCode`, and he is on 22, so the prompt
stops entirely rather than moving to a "0.1.22 available" one. The once-per-version memory in commit 215841e
is not in his APK, so the moment anything publishes above 22 the every-launch prompt comes back until that
build reaches him. Nothing publishes above 22 until the once-per-version code is in the build he gets.

**The first sentence was prepared and the rest were not.** `ReadingService` built the spoken text in two
places: the sentence that started a run went through `Replacements` -> `NumberWords` -> `ArabicTextPrep`,
and every sentence queued behind it (the prefetch path, `onStart` for a queued sentence, `onDone` picking up
a queued one) went through only the first two. So the pause marks, the safe text layer, applied to sentence
one of a session and nothing after it: the voice changed character a sentence in. All four call sites now go
through one `spokenFor(s)`, so what he hears does not depend on whether a sentence was queued.

Compile green (`:app:compileReleaseKotlin`), all seventeen JVM suites green including textprep (12 checks),
speakrules, resume and wordtiming. No build, no release: this is in the tree for the next APK, not in 0.1.22.

## 2026-12-05 15:50 - paused time was counted as speaking time

Found reading the playback path after the manifest work, and it is the same family as the speed-change
defect, on a phone that behaves slightly differently.

`Resume.estimateOffset` exists for engines that never report a character position (some Samsung builds).
`speakCurrent` fed it `System.currentTimeMillis() - spokenAt`, and `spokenAt` was only ever set when an
utterance started. Nothing subtracted the time spent paused. So on those phones: pause mid-sentence, put
the phone down for ten minutes, press play, and the estimate said the voice had been talking for ten
minutes, clamped to 90% of the sentence, so the sentence resumed near its last words and the rest of it was
never read. Same after a phone call, since the interruption path goes through the same clock. The longer he
was away, the more of the sentence he lost, which is the worst shape for a defect: it looks like the app
forgetting where he was.

`Resume.speakingMs(accumulated, startedAt, now)` folds the clock when playback is interrupted and adds the
running part while it plays, so only real speaking time reaches the estimate. `interrupt()` does the fold,
`speakCurrent` reads it and restarts the clock, and a queued sentence now starts its own clock when it
actually begins rather than inheriting the previous sentence's start.

Checks in the resume suite: an hour paused is one second spoken, a stopped clock adds nothing, an already
folded amount is kept, a clock that went backwards does not subtract, and the sentence paused for an hour
resumes near where it stopped instead of at its end. Compile green, all suites re-run green.

Not on a phone: whether the estimate's 13 chars/second is close for his voice at his rate. It is a
documented estimate that under-shoots on purpose, and this fix does not change that constant.

## 2026-12-05 18:20 - the review's first pile: playback lifecycle, a watchdog, and the notification refusal

Codex's review landed as two piles. This is the first one, in the tree, no build yet.

**The keep-awake lock is held for the reading, not for a number of minutes.** 0.1.17 renewed a ten-minute
acquire at every sentence, which was a guarantee with an expiry: a long session could lose the CPU between
two sentences and the reading stalled with the screen off. `holdAwake()` now takes the lock without a
timeout and holds it while a document is open, and it is released in exactly three places: a user pause, a
stop, and `onDestroy`. The lock is not reference counted (`setReferenceCounted(false)`), so re-acquiring
would only move an expiry; the `isHeld` check makes the calls idempotent.

**The audio focus is deliberately asymmetric.** A transient loss (a call, another app taking the speaker)
does not release the lock any more: the reading resumes by itself when the call ends, and with the screen
off that resume is the moment the CPU is needed. Releasing on transient loss was the shape of the leak that
looked like a fix. Only a user pause or a stop gives the lock back.

**A restart after a kill puts the reading back, once.** The document only ever lived in memory, so a
restarted service has nothing to read. It now resumes from the saved document and the saved sentence when
it was actually reading, and stays stopped when he had paused or stopped, when nothing is saved, or when
this phone has already killed it again within a minute (`Restart.decide`, six checks in the resume suite).
`Store.wasPlaying` is written when playback starts and cleared on a pause or a stop; the transient focus
loss does not clear it, because that pause is the app's, not his. `Store.lastAutoResumeAt` is the loop
guard: one automatic resume, and a phone that kills it again inside a minute is left alone rather than
fought. The service returns `START_NOT_STICKY` from that restart so there is no second automatic one. The
null-intent branch never resumes without a saved document.

**An utterance has a deadline.** `onStart` and `onDone` were both single points of failure: a voice that
never loads answers nothing, and a lost `onDone` leaves the reading silent while the UI says it is playing.
`UtteranceWatch` holds the two decisions as plain functions (a start deadline of 4 s plus 120 ms per
character at rate 1, capped at 30 s; a done deadline three times that, capped at 90 s; one re-issue, then
skip). `armWatch` posts a deadline per utterance, `onUtteranceStart` moves it to the done deadline,
`onUtteranceDone` clears it, and a pause or a skip clears it through `interrupt()`. The skip path goes
through the same `onUtteranceDone`, so the chapter end and the queued-sentence cases behave as before.
Nine checks in the resume suite cover the deadlines and the re-issue-then-skip rule.

**A refused notification permission is said out loud.** The launcher's callback was empty. On 13+ the
permission is checked at launch and the system prompt is still asked for; on older versions the channel
itself is checked through `NotificationManagerCompat`. When it is off, the reading screen shows one line:
the stop button will not appear outside the app, and reading still works. It is a sentence, not a dialog:
the app is usable either way.

**Small visible ones.** The reader's back arrow is `Icons.AutoMirrored.Filled.ArrowBack` now, so it points
the right way in Arabic. Two other items in the review were already true in this tree and are not changes:
the error dialog's button comes from `R.string.ok`, which is "تمام" in Arabic and not the Latin "OK"; and
all three import buttons on the library screen carry visible labels (`lib_add`, `paste_link`, `paste_text`)
with icons that are decorative, so nothing there is icon-only. The dark scheme the review asked for also
exists: `darkColorScheme` with a warm near-black background (0xFF17130F, 0xFF000000 for AMOLED), warm
off-white text (0xFFE9E1D6) and a terracotta family primary (0xFFE8A07A, a tint of the light scheme's
0xFFB4532A for contrast on near-black), selected from the system when the setting is "follow system".
Filling out the palette beyond the six slots is in the second pile and was not touched.

Compile green (`:app:compileReleaseKotlin`), resume/ui/speakrules/copy green.

## 2026-12-05 18:34 - pile two, first half: one speed chip, progress at the top, and a library with one action

The concepts were approved with three notes, which are in the images. This is the code for the parts that
do not need a device to be wrong about: the two controls on the reading screen, and the library's add flow.

**Reading screen.** The eleven-chip speed strip is gone. One outlined chip shows the speed he is on and
opens a picker with the same eleven values as radio rows; `SpeedChoice` holds the list and the label, so the
chip reads "١٫٠×" with Arabic-Indic digits and the Arabic decimal separator instead of "1.0x". The progress
bar moved from beside the controls to the top of the screen, a 3 dp line above the chapter title, because
where he is in the book is the one thing he glances at. Six checks in the resume suite cover the label
(whole numbers, half steps, two real decimals, below one) and the list.

**Library.** Three add buttons became one: a full-width "أضف كتاب" opens a sheet with three rows - من ملف
(PDF أو EPUB أو وورد), من رابط (صفحة أو مقال من النت), نص ملصوق (الكلام اللي في الحافظة) - each row a tap
target of its own with an icon, a name and one line of what it takes. Delete moved off the row and into a
⋮ menu, so nothing destructive is one tap away. The empty state has the same single action. "لسه ما
اتقراش" is now "لم تبدأ", the wording from the approved library concept.

**The shelf is covers now.** The library is a three-column grid. Each book is a cover drawn from its title
and id - one of six warm gradients from the app's own family, the title on it in white - with the title and
the state under it ("لم تبدأ" for a book he has not opened, the page or the chapter for one he has), and the
actions behind a small ⋮ on the row: delete, and "سيب الصور" when the stored scan is over 80 MB, which used
to be a text button under every such row. The continue card carries the same cover, so the card and the
shelf read as the same book. A real cover image is not in the app and this does not pretend to be one; it is
the same face every time he sees that book.

**Not done, and why.** The reading screen's text column (the sentence in the top third with the two previous
sentences dimmed above it) is not in the tree. The first is a change to how a row is drawn, the second is
`TextPageSurface` and `PageRender`, which the page tests are built around; both are the next run's work and
neither is a guess: the images are the spec.

Compile green (`:app:compileReleaseKotlin`), resume/ui/speakrules/copy green, copy-check 166 keys in both
files.

## 2026-12-05 19:49 - the palette in full, and the reading surface is the column

**The palette.** `ui/Palette.kt` is now the only place the colours live, and it names every slot a surface,
an outline, an inverse or an error can land on, in both themes, from the app's own warm family:
`surfaceVariant`/`onSurfaceVariant`, `surfaceContainerLowest/Low/Container/High/Highest`,
`outline`/`outlineVariant`, `surfaceTint`, the inverse pair, the secondary and tertiary sets, the error set,
`scrim`, `surfaceBright`, `surfaceDim`. The theme used to set six slots and leave the rest at Material's
defaults, which are lavender and a cool purple-grey; the only place it showed was the library's "last read"
card, which is why it survived this long. The screenshot harness uses the same object, so a frame shows the
palette the app actually ships. Dark keeps the AMOLED switch: true black surfaces in that mode.

**The reading surface.** `SentenceColumn` replaces `TextPageSurface` for a book with no page image: the
sentence being read sits in the top third, the two sentences before it are dimmed above it, and the word the
voice is on is in the terracotta. The lower two thirds stay empty on purpose. A scanned book still shows its
own page through `PageView`; the column is for text that has no page to show. The arithmetic of the window is
`ui/ReadingWindow` (how many above, where the sentence sits, whitespace-insensitive matching), with nine
checks in the ui suite - a sentence that is not in the list gives an empty window rather than the wrong
paragraph above the voice.

`TextPageSurface.kt` and `TextPageView` are now unused by the reader. They are left in place for the moment
because `PagePane.kt` is still compiled by the ui suite; deleting them is a separate, small cleanup.

## The screenshot harness, which is how anything visual gets checked from here

`docs/harness/` holds the Roborazzi test and the build patches; `.github/workflows/screenshots.yml` applies
them on a runner and uploads the PNGs as artifacts, one job per ref (`before-0.1.22` at 35a497d, `current` at
the branch head). Each ref renders with the harness of its own palette, because 0.1.22 has no `Palette`
object and its frames must show the colours that build shipped. Native graphics mode is required: the legacy
path draws text as blocks. It cannot run on the build box (no KVM, 2 GB, Robolectric's setup alone does not
finish), which is why it runs on a runner.

## 2026-12-05 20:05 - the picker as a pure composable, and the column at the sizes that break layouts

**The picker can be rendered.** `VoicePicker` needed a `TextToSpeech` engine and a `Store`, so it could not
appear in a frame at all. Its list is now `ui/VoicePickerBody` over a `VoiceRow` (label, detail, quality,
foreign, favourite, chosen) and every action is a callback; `VoicePicker` is the thin wrapper that owns the
engine, the store and the preview. The wrapper's first version did not compile - `stringResource` inside a
`remember` calculation - and the local ui suite did not catch it because that suite compiles a subset of the
module. The real compile is `:app:compileReleaseKotlin`, and on a runner it is the harness job.

**Two frames found one real defect.** In the picker, the current voice was marked with a filled star at the
end of the row while the favourite is a filled star at the start: two stars meaning two things, in the same
row. The chosen marker is a check now (`voice_in_use`), in the default row too.

**The column at the small end.** `reading-column-small` is 320dp wide at font scale 2: the dimmed pair takes
the top half, the sentence being read sits below it, the word is still the only coloured thing on the screen.
It does not look broken, which was the worry. `reading-column-long` is a sentence long enough to run to six
lines: the highlighted word is on the fifth, above the fold. Still not rendered: a long sentence *and* the
largest font together, where the word could fall below the fold; the column scrolls, so the next step if that
frame shows it is to scroll the word into view rather than the top of the sentence.

### The picker row, after main read the frame (2026-12-05 20:06)

Three things the frame showed, all fixed in `358b29e`:
- The "voices that are not Arabic cannot read Arabic" sentence appeared twice: once inside the English row
  and once as the footer. It is a rule about all of them, so it stays the footer; the row carries the short
  marker `voice_no_arabic_row` ("لا يقرأ العربية") instead.
- Every row ended in a bare number - the engine's quality, 100 to 500 with no unit. It is off the row
  entirely; `voice_quality` is gone from both string files. A row says the name, the accent, the gender and
  whether it reads Arabic.
- "افتراضي النظام" was a translation, not Arabic. It is "صوت الهاتف الافتراضي" now, and the English is
  "The phone's default voice".

## 2026-12-05 20:10 - the silent-states review

`docs/REVIEW-SILENT-STATES.md` is a first pass at what is silent and what feels dead, done by reading the
tree: loading (bars with no words, `LibraryScreen.kt:86`/`:230`, `MainActivity.kt:442`), failure (the import
and voice paths have words; the mid-scan failure and the update failure are NOT settled and say so), losing
your place (the resume-after-kill is handled; the clamp that moves a person past the end is silent), a
chapter ending (`advanceChapter` at `ReadingService.kt:633` moves on with no seam, and what the last chapter
does is not settled), and motion (**there is none anywhere in `app/src/main`** - no animation API is used at
all). It is not built from: main routes it to Codex for the second read first. The parts it did not read are
listed at the end of it so the next pass does not redo this one.

**A resource failure worth remembering (2026-12-05 20:12).** `358b29e` failed on the runner in
`:app:mergeReleaseResources`: "Invalid unicode escape sequence in string" for `voice_default`, because I wrote
"The phone's default voice" with a bare apostrophe. AAPT needs `\'` in a values string, and the apostrophe
only fails at resource compile - not in the Kotlin compile and not in `copy-check.py`, which both passed.
Fixed in the commit after it. The lesson joins the earlier one: the suites compile a subset, so anything that
touches resources is only proved by a real build, which on this box means the runner. A fast local check
exists and is now the habit: `/tmp/dl/sdk/build-tools/35.0.0/aapt2 compile app/src/main/res/values/strings.xml -o /tmp/v.zip`
(and the same for `values-ar`) catches exactly this class of failure in under a second.

## 2026-12-05 20:32 - Codex's verdict on the silent-states review, and two facts read out of the code

Main routed the review to Codex. The verdict, in its own order, and this is what gets built next:
1. **The resume clamp first.** Keep the old place, offer the nearest valid one, one line with the reason in
   the same message. Codex's wording: «مكانك اتغيّر لأن الملف اتحدّث، رجعناك لأول الفصل».
2. **Page-read failure and update failure.** One sentence plus one action that resumes from the failed page.
   Codex's wording: «بنجهّز الصفحة»، «بنجهّز الصوت»، «القراءة وقفت عند الصفحة ٤٢. تكمّل من هنا؟».
3. **The chapter seam**, spoken at a chapter boundary and at the last chapter.
4. **Motion only in three places**: the progress line, the play control, and the word highlight if one
   exists. Everything else stays instant. The lock-screen player stays the biggest sign of life.
Loading states (1) and the rest of the failure copy are taken; the RTL pass is still unread.

### What `advanceChapter` actually does at the last chapter - read, not guessed

`ReadingService.kt:633`:
```
if (chIdx + 1 < d.chapters.size) { ...loadChapter(chIdx + 1, 0)... }
else { pauseNow(); loadChapter(0, 0) }
```
So finishing the last chapter **pauses and rewinds the book to chapter 0, sentence 0**, and that is what gets
saved. A person who reaches the end of a book finds it open at the beginning next time, with no word said
about it. That is not a missing feature, it is the end of the book silently erasing the end of the book. The
fix belongs with the chapter seam: say the end, and keep the saved position where the person stopped.

### The clamp, exactly

`data/Library.kt:24-28`: the chapter is coerced into range, and if the chapter had to move the sentence goes
to 0; otherwise the sentence is coerced into that chapter's count. Nothing tells the caller it fired, so the
caller cannot say anything. The fix is to return whether it moved and from where, and let the library row say
it once.

### The toolchain is gone with the workspace reset

The box reset twice at 20:16 and 20:30; `/tmp/dl` (JDK 17, SDK 35, Gradle 8.10.2) went with it, so this run
cannot compile or run a suite locally. Until it is fetched again, the runner's harness job is the only
compile - which is also the only thing that catches a values-string escape. Rebuild it before starting the
Codex work, or the first mistake costs a six-minute cycle.

## 2026-12-05 20:35 - the picker row as main decided, the clamp says why, and the last chapter stops

`2c1d27c`, compiled green on the runner (`current` job of run 47554188733), frame `voice-picker.png` from
that run inspected:

- **The picker row.** The play arrow is the only trailing control; the current voice is the row tint plus
  «الحالي» in the subtitle after the gender (so it is not colour alone); the default row carries the same word
  as its supporting line. No check icon, no bare number, the Arabic rule only in the footer.
- **`Library.clampWithReason`.** Returns `Moved.NO / CHAPTER / SENTENCE` and the position it came from, so a
  screen can say it once. `clamp` keeps its old signature for the existing checks. Four new checks in
  `tests/PhaseOneCheck.kt` name the cases (nothing moved / chapter past the end / sentence past the end /
  empty book).
- **The end of the book no longer rewinds it.** `advanceChapter` at the last chapter now pauses and publishes
  and leaves the saved position alone, instead of `loadChapter(0, 0)`.

**Not done yet, in Codex's order:** the clamp reason is not yet shown anywhere - the service computes it and
the library row does not say it; the book has no finished flag and the library does not offer «إعادة من
البداية»; the chapter seam is not spoken; the page-read and update failure sentences are not in; the
lock-screen player is untouched.

**The tests are written but not run.** The workspace reset took the JDK with it, so `tests/run-jvm.sh` cannot
run here, and the runner's harness job compiles the app module but not `tests/`. The four new clamp checks
are the first thing to run when the toolchain is back - they are pure and need nothing else.

## 2026-12-05 20:40 - Codex's verdicts on the library and picker frames, in the order main set

Work order: **the clamp line, the finished flag, the chapter seam and the failure sentences come first**, then
these, and a frame goes out after each group.

### Library
1. **Real covers.** The first page of the PDF, or a per-book type treatment. Flat swatches go. (So
   `Palette.coverShades` and the `Cover` gradient drawing are on the way out; do not extend them.) The purple
   is not a palette issue - skip recolouring, which means `27ae4a1`'s warm-brown swap is cosmetic and can be
   reverted with the swatches.
2. **«أضف كتاب» quieter on a populated shelf**, loud only in the empty state.
3. **One digit system, Latin** like the rest of the product (no Arabic-Indic digits mixed in).
4. **The resume card shows time left**, «فاضل ١٢ دقيقة» style, in the same digits.
5. **Dark:** lift the resume card a step so the card and its button read as one object; the status line under
   a cover uses secondary ink, not the muted one.

### Empty state
- Keep «لو الكتاب صور، راوي هيجهز النص الأول» verbatim.
- Either the button opens the sheet (file, link, text) or the sentence promises one way - pick one and make
  the screen say what the button does.
- Add the app name on this screen.

### Picker
1. **One shape for names:** «العربية، مصر» / «العربية، السعودية» / «العربية، فصحى» - plain comma, no dash.
2. **Show only the voices that can read the open book**; the rest sit behind «كل الأصوات».
3. **The preview reads the first line of the actual book**, not a generic sample.
4. Star means favourite only; the row tint plus «الحالي» mark the current voice (already true in `2c1d27c`).
5. No speed control here - it stays on the reading screen.

### Still owed before this batch
The clamp line in the library row, the finished flag with «إعادة من البداية», the spoken chapter seam, the
page-read and update failure sentences, and the lock-screen player. None of them are written yet.

## 2026-12-05 21:08 - the batch, with the exact shape of each change

The toolchain is local and warm: `JAVA_HOME=/tmp/dl/jdk-17.0.21.1+2`, `ANDROID_HOME=/tmp/dl/sdk`,
`/tmp/dl/gradle-8.10.2/bin/gradle --offline --daemon --configuration-cache :app:compileReleaseKotlin`.
The first compile needs more than one command's worth of time on this box (1 CPU, 2 GB); once the task has
completed, the same command returns in about 9 seconds. `aapt2 compile` on both string files is the
one-second check for a values-string escape. No push may start a workflow: `screenshots` is dispatch-only now.

### 1. The clamp line (do this first)
- `data/Store.kt`: two functions next to `markScanWarned`, same shape -
  `fun clampNote(id: String): String? = prefs.getString("cn_$id", null)` and
  `fun setClampNote(id: String, note: String?)` writing or removing `cn_$id`.
- `player/ReadingService.kt:308`: use `Library.clampWithReason(...)` instead of `clamp(...)`; when
  `moved == CHAPTER` write `store.setClampNote(id, ctx.getString(R.string.clamp_moved_chapter))`, when
  `SENTENCE` the other string, when `NO` clear it.
- `LibRow` gains `note: String?` - and `docs/harness/ScreenShots.kt.txt` builds `LibRow(...)` with positional
  arguments, so add the field at the end with a default (`= null`) and the harness needs no edit.
- `LibraryScreen.kt` state line: when `note != null`, print it under the position line in the secondary ink.
- Strings (both files): `clamp_moved_chapter` = «مكانك اتغيّر لأن الملف اتحدّث، رجعناك لأول الفصل»,
  `clamp_moved_sentence` = «مكانك اتغيّر لأن الصفحة اتقصرت، رجعناك لأول جملة فيها».
- Test in `tests/PhaseOneCheck.kt`: the four `clampWithReason` checks are already written; add one that the
  note text is chosen by `Moved` and not by anything else.

### 2. The finished flag
- `Store`: `fun finished(id: String): Boolean = prefs.getBoolean("fin_$id", false)` and `setFinished`.
- `advanceChapter`, last-chapter branch (already changed to pause and keep the place): also
  `store.setFinished(d.id, true)`.
- Opening a book clears the flag (`setFinished(id, false)`) unless the open is the "start again" action.
- Library row: a finished book shows «خلصته» and its action becomes «إعادة من البداية», which opens at
  chapter 0 and clears the flag.

### 3. The chapter seam
- `advanceChapter`, when it moves to the next chapter: speak `«الفصل « + (idx+1)` before the chapter's first
  sentence. The service speaks sentences from the document, so the seam needs one extra utterance that is not
  in the document: the cheapest honest way is a `seam: String?` field on the service that `speakCurrent()`
  emits first and clears, rather than a fake sentence pushed into the text.
- Last chapter: speak the end line (Codex's wording: the end of the book) and keep the finished flag.

### 4. Page-read and update failure
- Page read: the OCR path has no sentence for "this page could not be read". One string
  «القراءة وقفت عند الصفحة %1$d. تكمّل من هنا؟» with one action that resumes from that page.
- Update: `update_downloading` exists; a failed download needs one sentence and one retry action.
- Progress wording while preparing: «بنجهّز الصفحة» / «بنجهّز الصوت» above the two bars that currently carry
  no words (`LibraryScreen.kt:86`, `:230`, `MainActivity.kt:442`).

## 2026-12-05 22:28 - frames are local now, and the failure states are in

**The camera works without GitHub.** Roborazzi runs on this box after all, if it is given one test at a
time:

```
git apply docs/harness/build-changes.patch
cp docs/harness/ScreenShots.kt.txt app/src/test/java/com/iamahmedgamal/reader/ScreenShots.kt
JAVA_HOME=/tmp/dl/jdk-17.0.21.1+2 ANDROID_HOME=/tmp/dl/sdk /tmp/dl/gradle-8.10.2/bin/gradle --no-daemon \
  -Dorg.gradle.workers.max=1 -Dorg.gradle.jvmargs="-Xmx1100m -XX:MaxMetaspaceSize=256m" \
  :app:testReleaseUnitTest --tests "com.iamahmedgamal.reader.ScreenShots.libraryWithBooks" -Pscreens=true
```

One test per invocation, about 40 s each. All seven in one invocation is killed at exit 137 (OOM) after three
frames, and the daemon variant dies too. Revert the two harness files before committing anything else
(`git checkout app/build.gradle.kts app/src/main/AndroidManifest.xml && rm -rf app/src/test`).

**What the frames caught, twice, and both were real:** the clamp/OCR note rendered only on the resume card,
so most books would never have shown it; and on a shelf cell it was clipped to one line mid-word, losing the
page number and the question. Both fixed in `42f5788` - the note is the cell's state line now, two lines when
there is a note, one when there is not.

**The page-read failure.** One unreadable page used to take the whole import down: the per-page call was
inside the same try as the document load. Now the page call has its own catch, records the page in
`Store.ocrNote`, leaves `ocrNext` at that page so the existing continue action resumes there, and the shelf
says «القراءة وقفت عند الصفحة ٤٢. تكمل من هنا؟». Not verified: that a real OCR failure lands there - the catch
is around the call and I could not make a real page fail on this box.

**Still owed:** the update-failure sentence; the library batch (real covers instead of swatches, quieter add
button, Latin digits, time left on the resume card, the dark card lift, empty-state copy and app name); the
picker batch (comma names, only voices that can read the open book, preview reads the book's first line, «كل
الأصوات»). And the review file for Codex is delivered; its verdicts are not in yet.

## 22:37 — covers and digits (8c96578), and what the first cover frame showed

**Done and pushed (8c96578).** Covers are page 1 of the scan, rendered once into `filesDir/covers/<id>.jpg`
(not the cache: Android empties caches and a shelf that loses its covers is worse than one that never had
them). `Covers.missing` picks the books with a scan and no cover, `Covers.PER_LAUNCH = 4` per launch, rendered
on `Dispatchers.IO` in a `LaunchedEffect` that runs after the import has already finished, so import speed is
untouched; the drawn cover stands in until each one lands. `Store.delete` takes the cover with the book.
Digits: one place, `LocaleChoice.wrap`, asks for the locale with `-u-nu-latn`, so 42 is 42 in both languages;
language and RTL untouched.

**The frame (lane-covers-display-8c96578.png) proves the display path and not the renderer.** Robolectric has
no `PdfRenderer` — `Covers.render` on a real PDF in the harness returned `made=null`, recorded in the test's
`COVER-RENDER` line. So the cover image in that frame came from `pdftoppm` on the same PDF, and the frame
shows what the shelf does with a real page-1 image: **a white rectangle.** The page is a title page, mostly
paper, and a 2:3 crop of it at cell size is indistinguishable from a cover that has not loaded. That is a
defect the drawn cover does not have, and it is the thing to fix next, not the renderer.

**Next, in order.**
1. Covers: a real page 1 needs to read as a cover. Cheapest honest options: keep a thin edge and a very light
   tint so a white page still has a boundary, and lay the title over the image bottom when the page is
   mostly paper (measure: mean luminance of the rendered bitmap, pure arithmetic in `Covers`, tested). Choose
   one, then re-render `libraryWithCovers`.
2. The renderer itself is unproven until a phone: add it to DEVICE-TEST.md as an item ("import a PDF, force
   stop, reopen, the cover is there and survives a cache wipe").
3. Then the rest of the library lane: quieter «أضف كتاب» on a populated shelf, time left on the card, dark
   card lift, secondary-ink status line, empty-state fixes.

**Harness.** `libraryWithCovers` now reads `app/build/cover-test.jpg` (put it there with
`pdftoppm -f 1 -l 1 -r 60 -jpeg <pdf> app/build/cover-p1 && cp app/build/cover-p1-1.jpg app/build/cover-test.jpg`)
and sets `coverPath` on the first three rows. One test per Gradle invocation; seven in one dies with exit 137.

## 22:41 — a cover can no longer be an empty box (working tree, not yet committed)

The white rectangle is fixed the way main asked: the drawn cover (gradient and title) is painted first and
always, and the page image goes on top of it, so a blank page or a failed render falls back to the cover the
book already had instead of to white. On top of that: a 1 dp hairline edge, and a title band over the bottom
of the image when the page is mostly paper, under a short white scrim so it does not cut a line of text in
half. `Covers.tone(samples)` and `Covers.mostlyPaper(tone)` are the arithmetic; the composable samples a 20×20
grid of the decoded bitmap.

Two bugs the probe found before the frame did, both now fixed: `Bitmap.getPixels` needs `stride >= width` (a
stride of 1 threw, `runCatching` swallowed it, and every cover silently fell back to the gradient), and the
tone was measured from the last sampled row only, which called a title page blank. The harness now prints
`PROBE` lines with the decoded size and tone so the next agent can see what the frame is made of.

Frame `lane-covers-real-<hash>.png` (real render, ar-rEG, light): «حكايات مصرية» shows a real page with the
title band over it and «مقدمة ابن خلدون» shows a mostly-paper page with the same band, both reading as covers
rather than white boxes.

Still unproven: `PdfRenderer` itself. It cannot run under Robolectric (`COVER-RENDER made=null`), so the page
images in these frames come from `pdftoppm` on the same real PDFs. The renderer needs a phone — device-test
item: import a PDF, force stop, reopen, the cover is there, and it survives clearing the app's cache.

Next after this: quieter «أضف كتاب» on a populated shelf, time left on the card, dark card lift, secondary-ink
status line, empty-state fixes.

## 22:44 — the tone was measuring the left margin

Main was right that cell three was still a white box. The cause was not the branch: the sampler read a narrow
strip at `x = 0`, so every page was measured by its left margin and every page scored 255. Fixed by reading the
full row and thinning it (`stepX`), so samples spread across the page; `PROBE` now prints tone and style per
cover and the numbers match `pdftoppm`'s (243 for a title page with ink, 255 for a blank one).

`Covers.style(tone)` now has three answers, not two: `DRAWN` at 250 and above (a white page is not a cover, so
the drawn one is the honest fallback), `IMAGE_WITH_TITLE` from 216 to 250 (title page: page shows, title band
over it), `IMAGE` below that. Frame: «حكايات مصرية» shows a real page with the band, «مقدمة ابن خلدون» falls
back to its drawn cover instead of a white rectangle.

## 22:46 — the three small library items

1. On a populated shelf, adding a book is a text button with the same words and the same 48 dp target, not a
   filled bar competing with the covers.
2. The top card lifts one step in dark (`CardDefaults.cardElevation` 4 dp when the surface luminance is under
   0.5, 1 dp otherwise); same shape, same contents, same action.
3. The card's support line («PDF · فصل ٣ · بدأته») is secondary ink, so the title and the note read first.

Frames: dark `library-books-dark` shows the lift and the quiet add. Note the harness rows carry literal
Arabic-Indic strings, so a harness frame cannot prove the Latin-digit change; that one is proven by
`LocaleChoice.wrap` and needs a device or a real build to see.

**Time left on the card — design decided by main, not built.** Show it only once there is a measured pace:
words left at the pace measured on that book, nothing until roughly five minutes of real listening, and the
string says it is an estimate. Plumbing needed: `ReadingService.save()` is the one place a sentence is
finished, so it should add that sentence's words and the wall time it took to `Store.addListening(id, words,
seconds)`, and `Library` gets `minutesLeft(wordsLeft, wordsSpoken, secondsListened): Int?` returning null
under the five-minute floor. Both are pure and testable; do them in a run that starts with more time than the
end of a window.

## 00:03 — time left, from a measured pace only

Built the way main set it. `ReadingService` records a sentence only when it finishes on its own (a skip, a
pause or a stop never reaches that line): words heard and the wall time they took, into
`Store.addListening(id, words, ms)`. `Library.minutesLeft(wordsLeft, wordsHeard, listenedMs)` returns null
under the five-minute floor (`PACE_FLOOR_MS`), under 40 words heard, or with nothing left; otherwise words left
over the measured words-per-minute. `MainActivity.timeLeftFor(id)` counts the words actually left (from the
saved sentence, so the rest of the current chapter is counted from there) and composes «فاضل حوالي %1$d دقيقة»,
which is the estimate said in the string itself, not in a tooltip. Only the card's book gets one.

Checks in `libview`: no pace means no number, 39 words heard means no number, nothing left means no number,
900 words in five minutes is 180 wpm so 9,000 left is 50 minutes, half the pace is twice the time, a minute
left still says one, and the floor is the five-minute default. Frame `libraryWithBooks` shows the line under
the note on the card.

Not verified: the recording path itself needs a real engine — `onUtteranceDone` is only reached by a TTS
engine finishing a sentence, which no test here can do. Device test: read a chapter for five minutes, reopen
the library, the card says «فاضل حوالي …».

## 00:05 — the empty state says whose it is

`FirstBook` now leads with the app's own name, quiet, in primary ink with letter spacing, above «ابدأ بأول كتاب».
The button already opened the add sheet and the hint is untouched and verbatim: «لو الكتاب صور، راوي هيجهز النص
الأول.» Frame `libraryEmpty` shows all four.

One thing for main to settle, because it is the product's name and not mine to choose: `app_name` is «القارئ»
while the copy, the repo and everything else call the app «راوي». The empty state now shows both names four
lines apart, which is exactly the kind of thing a user notices on first launch.

## 00:06 — picker: comma names and a preview of the real book

`voice_regional_name` is «العربية، مصر» now, not «عربية (مصر)»: the label is a list of what the voice declares,
so a comma reads as a list and parentheses read as a remark. English is «Arabic, Egypt».

The preview reads the open book's first sentence (`store.lastDocId` → first non-blank chapter → first
sentence), falling back to the sample string when no book is open. The only question a preview can answer is
what this voice sounds like reading this text.

The star only ever toggles a favourite (`store.favVoices`); picking a voice is the row tap, and neither the star
nor the sort picks anything on its own — checked in `VoicePicker.kt`, no change needed.

**Open, needs one line from main:** «كل الأصوات» behind the chip. The lane item says only voices that can read
the open book should be behind it, but that chip exists so a phone with no Arabic voice can still be told what
it has. Reading it as "hide voices that cannot read this book" removes the one path that tells him to install an
Arabic voice, so I have left the filter alone until main says which of the two it means.

## 00:07 — all voices stays the full list, marked not hidden

Main's rule, built: `VoiceRow.readsBook` is false for a voice whose language is not the book's, and that row
shows «مش بيقرا الكتاب ده» in place of the Arabic note. Nothing is filtered out of «كل الأصوات»; the install
route stays where it was. Frame `voice-picker` shows the four rows with comma names and the marked English
voice at the bottom.

That closes the picker lane. The one thing left in the whole lane list is the app's name, which is Ahmed's to
settle: `app_name` says «القارئ», the copy says «راوي». Strings are untouched until he answers, per main.

## 00:16 — a resume offset belongs to its own sentence

`Library.resumeChar(savedChar, moved)` and one line in `ReadingService`: the saved character offset is restored
only when the place did not move. Before this, a book whose chapter the OCR had replaced restored the offset
into a different sentence, so a resume skipped words he had never heard. Four checks in `libview`.

## 00:18 — a scan that will not render is not retried for ever

`Library.coversToRender(ids, hasScan, hasCover, failed, limit)` decides which books get a cover this launch;
`Store.coverFailed` / `markCoverFailed` remember a scan whose render returned nothing, so a corrupt PDF is
attempted once and then left to its drawn cover instead of costing four attempts on every launch. Three checks
in `libview`.

Also recorded from Ahmed, 00:17, standing: no GitHub build at all, ever, until native is finished and reviewed
twenty times; the one GitHub build is the last one; the Play AAB is made after that, from a native build without
«بيتك», «أسرتك» and health. Every build here is local and no push has fired a workflow (runs still 65).

## 00:19 — the notification says where he is in words, not in slashes

`NotificationText.where(...)` is the new pure seam: it returns null for an impossible place and otherwise hands
the four numbers to the caller's words. The notification's sub-text used to be `"3/12 · 45/120"`, which is two
bare slashed fractions in a right-to-left shade, and bidi is free to draw `3/12` as `12/3`. It now reads
«فصل 3 من 12 · جملة 45 من 120». New `notiftext` suite, seven checks.

First slice of the reading-service seam: the service had no JVM coverage at all; the rule that was hidden inside
`notification()` now has a home and a suite. Next slices in the same shape: `publishState`'s timer field, and the
`advanceChapter` order.

## 00:26 — two more seams out of the reading service

`SleepTimer.deadlineFor(endOfChapter, remainingMs, now)` is the field the reader screen reads: -1 while the
timer is end-of-chapter, 0 when there is none, the moment otherwise. `SpeakRules.chapterEnd(hasNext,
stopBeforeNext)` is the end of a chapter: `FINISH` for the last chapter (never rewind, never stop silently),
`ADVANCE_PAUSE` when the timer asked to stop at the seam, `ADVANCE_PLAY` otherwise. `advanceChapter` is now that
decision and two branches instead of three nested ifs, and it only asks the timer when there is a next chapter,
so the end of a book cannot clear a timer that has nothing to do there. Three checks in `sleeptimer`, four in
`speakrules`.

## 00:32 — the reading screen shows the page, not just the sentence

Ahmed's new scope: the page visible while it reads, with a marker moving over the text. The mapping already
existed and was tested - `PageBoxes` (per-page OCR word boxes on disk), `WordHighlight.locate/pick/hold/indexAtMs`,
`PageView` drawing the highlight on a scanned page - and the reader screen already used all of it **for scanned
books**. What was never wired is the text-book path: `TextPageSurface` had no call site, so an EPUB or a text
PDF showed `SentenceColumn` (the sentence as text) and no page.

Now wired: a chapter with text goes to `TextPageSurface` (paginated with the same paint the boxes were measured
with, the page holding the spoken sentence, the word being spoken marked), and `SentenceColumn` stays only for a
chapter that cannot be paginated at all. Frame `reading-page` shows it: five lines of Arabic with «جاء» marked.

Two visual gaps the frame shows, both for main to rule on before I spend time on them: the page does not read as
a page (no paper edge, no page number, and a short chapter leaves the bottom half of the surface empty), and the
marker is a pale filled box rather than a marked word. Both are cosmetic next to the wiring, and both are the
kind of thing that should be looked at before it is polished.

## 00:34 — the page is dressed as a page

One pass, as main asked, and nothing renamed or restructured: the wiring in `46ea434` is untouched. The surface
is now a paper panel with a hairline edge, real margins and the page number at the foot (Latin digits — the view
used to convert them to Arabic-Indic, which contradicted the one-digit-system rule). The marker is a soft rule
under the word instead of a filled box, so the letters stay readable at any size. A short chapter ends where its
text ends; nothing is stretched to fill the surface. Frame `reading-page`.

Next: the audio-driven advance — timings where the cached-audio path has them, the character offset where it does
not, and nothing that moves on a timer.

## 00:35 — the advance rule has a suite

`wordhighlight`: eleven checks on the marker's advance — a character offset at the start of a sentence, inside
a word, at the start of a word, at the end and past it; an empty sentence; spaces not counting as words; the
spoken form and the page form having to agree before a word number means anything; no timings; an empty page.
The rule itself was already audio-driven on both paths — `onRange` from the engine's own character reports, and
`indexAtMs` against the audio clock for cached paragraphs — so nothing in the service changed. What was missing
was a way to state that, which is what this suite is.

## 01:01 — the multi-voice split, as a rule the engine lane can receive

`player/VoiceCast.kt`: `segments(sentence)` splits a sentence into narration and quoted spans using
`DialogueCues.quotes`, covering it with no gaps; `castFor(speaker, narrator, male, female)` sends a segment to the
character's voice when the speaker is known and a voice exists for it, and to the narrator otherwise - an unknown
speaker is never guessed into a character voice, because a wrong voice is more noticeable than one narrator.
`needsCast` answers whether a sentence needs more than the narrator at all.

Suite `voicecast`, fourteen checks: no-quote sentences, a sentence with a quote, coverage with no gaps, the
woman's line resolved as a woman's, and the cast rule's four cases including a missing voice and a missing
narrator. This is the shape the voice lane's engine will receive; nothing in the player calls it yet, on purpose:
wiring a per-segment voice into the service before the engine lane has voices would be untestable.

## 01:29 — the test APK exists, and how it gets to the phone

**Variant `devicetts`** (initWith debug): applicationId `com.iamahmedgamal.reader.test`, versionName ends `-test`,
artifact `rawi-test-devicetts-devicetts.apk`, signed with the throwaway key that was then at `app/keys/test.jks`
(removed and rotated 2026-12-15). `BuildConfig.DEVICE_TTS`
is true only here; `ReadingService.startForeground` returns before it constructs `TextToSpeech` when it is false, so
debug and release have no voice rather than a robotic one.

**The gate is a configuration-time failure.** `gradle :app:assembleRelease -PdeviceTts` stops before any task runs:
`deviceTts is a test-only flag: the phone's own TTS must never be in a release build`. Verified 01:24.

**Two build settings exist only so the file fits Drive's 25 MiB upload cap** (`tools google-drive upload` refuses
anything over 26,214,400 bytes):
- `ndk { abiFilters += "arm64-v8a" }` — the test phone is arm64; the x86 system images and 32-bit libs were dead weight.
- `packaging { jniLibs { useLegacyPackaging = true } }` — libs packed compressed; the platform unpacks them at install.
- `assets/tessdata/eng.traineddata` deleted from the repo: `extract/Ocr.kt` and `tools/OcrTool.kt` only ever call
  `init(..., "ara")`. It was 4.1 MB of an asset nothing loads.

**Sizes**: 27,000,244 bytes straight out of AGP; re-zipped at `-9`, aligned with `zipalign -p 4` and signed with
`apksigner` + the throwaway key that was then at `app/keys/test.jks` → **21,626,901 bytes**, `apksigner verify` clean. That is the file on Drive:
`rawi-test-devicetts-878e66d-arm64.apk`, id `1E1G7t6BnmZPhOdKSIIHWti3N0pskmUX0`.

**Not done**: nothing has been installed, opened or photographed. There is no phone and no emulator on this box.
`assembleRelease` reaches `mergeExtDexRelease` and then the Gradle daemon is killed — this machine has 2 GB of RAM and
1 core, and R8 (`-Pminify`) is killed the same way. Release is compiled and dexed, never packaged here.

**Next**: get the APK onto Ahmed's phone, then the one thing only a device can answer — does a real PDF open and read.

## 01:32 — the Drive link, verified

`tools google-drive upload` caps a file at 25 MiB, which is why the APK is arm64-only with compressed libs.

**The account identity, because it looked wrong at first**: `list-accounts` says the connected Drive is
`iamahmedgamal.ag@gmail.com`; the uploaded file's owner comes back as `ahmedgamalhq@gmail.com`. They are the same
Google account, with the `.ag` address as an alias: sharing the file to `iamahmedgamal.ag@gmail.com` returned
`shared:true` and created no second permission, because Drive no-ops a self-share. The link was then opened in a
separate cloud-browser session signed in as Ahmed Gamal / `ahmedgamalhq@gmail.com` and the file page loaded with its
name and a Download button. The file is not public: no anyone-with-link permission, `shared` stays false.

Link: `https://drive.google.com/file/d/1E1G7t6BnmZPhOdKSIIHWti3N0pskmUX0/view`

Not testable from here: a session signed into a *different* Google account, so "opens for an account that is not the
owner" is unproven. If the phone uses another address, share to that address specifically.

`assembleRelease` is left where it stands by the parent's decision: release compiles and dexes on this box and cannot be
packaged here (2 GB RAM, 1 core; the daemon is killed at mergeExtDexRelease, and R8 the same way).

## 01:38 — Arabic text out of a real PDF: the normalisation is in the extract path

The voice lane's finding, and it is the app's problem too: raw extraction of a real Arabic PDF hands back
presentation forms (U+FE70-FEFF, U+FB50-FDFF), Farsi letters where Arabic has ه and ي, punctuation at the *start*
of a line, and quote marks the wrong way round. Unfixed, sentence and quote splitting break and the voice reads
the wrong letters.

`extract/ArabicFix.kt` now does the whole job, and it is called where PDF text enters the app
(`tools/PdfTools.kt:105` for the reading screen, `extract/Importer.kt:110` for imports, `extract/OcrService.kt:69`):
1. NFKC folds presentation forms back to letters.
2. A letter map folds the Farsi/Urdu variants: ک ڪ → ك, ی ے ۓ → ي, ہ ۀ ۂ ە ھ → ه, ۃ → ة, ٱ → ا.
3. Line breaks repaired: a line that opens with ، ؛ ؟ ! : . , gives that punctuation to the end of the line above
   (or to its own end when it is the first line).
4. Quote marks turned around when a line opens with a closing quote (» ” ’), left alone when it opens with an opener.
5. Visual-order files still get the per-line reversal, with Latin/digit runs re-reversed so they read correctly.

**Evidence** (`tests/ArabicFixCheck.kt`, suite `arabicfix`, 16 checks, 0 failed): the fixture
`tests/fixtures/ar-broken-raw.txt` is the raw text layer of a PDF built from real Arabic prose by a generator that
stores Arabic as presentation forms in visual order - 674 presentation-form characters in 6 lines, 5 of the 6 opening
with punctuation, quotes reversed. After `fix`: 0 presentation forms, 0 Farsi variants, 0 lines opening with
punctuation, quotes the right way round, 100% of Arabic letters kept, second pass changes nothing, clean text
untouched. `phaseone`, `session`, `import` and `compileReleaseKotlin` all still pass.

**Not verified here**: the app's own PdfBox-Android extractor on a device. Its resource loading is Android-only, so
the JVM harness cannot run it; what is proven is that the function called at that seam cleans the real messy text.

## 01:39 — and the honest correction: PdfBox was already clean

Running the app's own extractor (PdfTools.extractText, which is PdfBox-Android's PDFTextStripper with
sortByPosition) on that same PDF: 1778 characters, **0 presentation forms, 0 Farsi variants, 0 lines opening with
punctuation, quotes balanced**. PdfBox-Android folds presentation forms to base letters itself, and sorting by
position fixes the line order, so the app's PDF path was never showing the defect the voice lane hit in PyMuPDF.

The normalisation is still right to have: it is a no-op on clean PdfBox output (1778 characters in, 1778 out, same
counts), it guards the paths that do hand back raw text (OCR, `OcrService.kt`), and it means a future extractor
cannot reintroduce the fault. It is a guard, not a fix for a defect this app had.

`app/src/test/java/com/iamahmedgamal/reader/ArabicPdfCheck.kt` (Robolectric, `app/src/test/resources/ar-broken.pdf`)
now runs that comparison every time the unit tests run: it prints the raw and fixed numbers and asserts the fixed
text carries no presentation forms, no Farsi variants and no line-opening punctuation.

## 01:40 — the real fixture, and the two rules that changed

The voice lane sent raw PyMuPDF text from an actual Arabic novel PDF, and it corrected two things I had wrong.

**Rule c changed**: a line that starts with punctuation gives it to the end of **its own** line, not the previous
one. The PDF stores a line's final punctuation first, so moving it back a line puts sentence breaks in the wrong
place. **Rule d changed**: quote marks are paired and alternated (first quote in a line opens, second closes)
rather than swapped wholesale. Rules a, b and e are as they described: NFKC, then the code-point map for ه ي ك,
then join lines with a space, collapse whitespace, split after . ؟ !

**Automatic visual-order reversal is gone.** It used to trigger on presentation forms, and the real novel's raw
text has 1,811 of them *and reads in the right order* - so that trigger would have reversed correct text. Reversal
now happens only when a caller asks for it (`fix(raw, forceReverse = true)`), which is what the user toggle does.

**Fixtures** (both keep a header saying they are short excerpts of a third-party PDF, kept only as test fixtures):
- `tests/fixtures/ar-broken-raw.txt` - pages 7-8, 3,572 characters, 1,811 presentation forms, 32 Farsi letters,
  9 lines opening with punctuation, quotes flipped. After `fix`: 0 / 0 / 0, quotes open then close, every Arabic
  letter kept, second pass a no-op. Suite `arabicfix`: **22 checks, 0 failed**.
- `tests/fixtures/ar-garbage-page.txt` - page 2, a title page whose font has no Unicode map (IPA and private-use
  letters). `ArabicFix.looksUnreadable` catches it; real story text and clean Arabic are not caught.

**Unreadable pages are skipped, not spoken**: `Importer.fromPdf` drops a page that `looksUnreadable` and throws
"this PDF has no readable text" when nothing readable is left. `phaseone`, `session`, `import` and
`compileReleaseKotlin` still pass.

## 01:44 — release packaging requirement (durable), and what a machine without a phone can prove

### To package a release APK somewhere else
- Machine: about 4 GB of RAM to finish, 8 GB to be comfortable, and 2 cores so it is not an hour. This box has
  2 GB and one core, and the OOM killer takes the Gradle daemon at `mergeExtDexRelease`; R8 (`-Pminify`) dies the
  same way. Disk is not a constraint (492 GB free here).
- Toolchain: JDK 17, Android SDK platform 35 with build-tools 35, Gradle 8.10.2.
- Command: `gradle :app:assembleRelease` with **no** `-Pminify`. Output: `app/build/outputs/apk/release/*.apk`,
  unsigned; sign it with the upload key from the environment (`RAWI_KEYSTORE_PATH` plus the store and key
  passwords and alias - see the signing note at the end of this file).
- Nothing in the project needs changing for that to work: the same commit compiles and dexes here.

### The test APK, verified without a phone
- `rawi-test-devicetts-878e66d-arm64.apk` (21,626,901 bytes): package `com.iamahmedgamal.reader.test`,
  versionName `0.1.0-test`, versionCode 1, minSdk 24, targetSdk 35, label «القارئ», launcher `MainActivity`,
  arm64-v8a only, signed with the throwaway key, `BuildConfig.DEVICE_TTS = true`.
- `ReaderPipelineCheck` (Robolectric) runs the app's own path on a real Arabic PDF: extract 1,778 characters,
  chapterize to 1 chapter of 1,774, split to 16 Arabic sentences, no presentation forms in any of them.
- What only a phone can prove, and is still unproven: that the file installs, that the launcher opens, that an
  Android TTS engine exists and speaks Arabic, that sound comes out, and that a page renders on screen.

## 01:53 — five things the app knew and did not say

1. **Import failures now give a reason, not an exception.** `extract/ImportReason.kt` maps every message the
   import path throws to one plain reason, and anything unrecognised to "something went wrong and we cannot tell
   why". The dialog reads «مقدرناش نستورد الملف: <السبب>»: مفيش نت / الملف مش مدعوم / اللينك مش مقال / مفيش نص
   مقروء في الملف / الملف فاضي / مقدرناش نفتح الملف. Suite `importreason`: 15 checks, 0 failed, including a
   network error wrapped inside another exception.
2. **The voice is checked at import, not at play.** `player/VoiceCheck.kt` asks the phone's engine whether any
   installed voice declares Arabic; if none does, the reading screen opens the picker and says «مفيش صوت عربي على
   الموبايل. اختار صوت من القائمة عشان الكتاب يتقرا.» An engine that never answers counts as present: a warning he
   cannot act on is worse than none.
3. **The import sheet says what happens to the file**: «الملف بيفضل على الموبايل، والكتب الممسوحة بتاخد وقت في
   التعرف على النص.» at 15sp under the three rows.
4. **The update prompt carries what changed.** `update_whats_new` heads the notes when the manifest has them, and
   when it does not the prompt says so («مفيش تفاصيل عن الجديد في التحديث ده.») instead of asking for trust.
5. **Resume says itself**: when a book opens where he stopped, the reading screen shows «هتكمل من آخر مكان» until
   the first play, then it goes away for the rest of that book.

Copy rules held: 192 keys in each strings file, all used, unvocalized Arabic, 15sp helper text. Not rendered this
pass - the new lines are single Text rows in existing layouts, and no frame was captured for them.

## 02:06 — frames for both new lines, and where the night ends

- `ReaderHead.kt` holds the reader's header (chapter title, resume line, voice notice, «من البداية») as one
  composable; `AddSheetBody` in `LibraryScreen.kt` does the same for the import sheet. Both exist so a frame
  can render the real layout without a service. Screens keep state; composables keep layout.
- Frames rendered and inspected at native size (Robolectric/Roborazzi, ar-EG, light): `library-add-sheet`
  (the file-stays-on-the-phone line wraps to two right-aligned lines, clear of the rows) and `reader-resume`
  (progress, chapter, «هتكمل من آخر مكان» in primary, «من البداية» below - nothing crowds).
- **Still unverified by construction, both needing the APK on his phone:** the resume line's behaviour over
  time (shows once per book, hides on first play) and the voice check at import. State over time and a real
  TTS engine are not things this box has.
- Branch `reconstruct/2026-12-04` ends the night clean and pushed at `f86cb72`; nine commits, no workflow
  fired (Actions run count 65 throughout).

## 02:49 — the redesign lands commit by commit, and the frame rule is written down

**The frame rule, for whoever shoots the next one:** a frame is named with a commit only after confirming
the test run that produced it contains that commit. A stale frame in a review is worse than no frame,
because it gets cited later. Frames are real renders (Robolectric/Roborazzi, ar-EG, stated theme), never
drawings; every frame is inspected at native resolution before it is evidence.

Redesign so far, from the approved concept images (docs/concepts/gen.py), in the concept's order:
- `397dfae` reading bar: chapter under the title, progress at the far end.
- `c7814a8` chip row: the sleep timer moved from the bar to the ghost chip «قبل النوم»; the percentage
  moved into the title line (a percentage among icons reads as a control); the page footer's number fixed
  to the copy rule's digits (ui/Digits) - the old comment claimed the app was Latin-everywhere, never true.
- This commit, the library: filled «أضف كتاب» under the bar (a new user cannot find a text button at the
  shelf's bottom), «بتقرأ دلوقتي» over the now-card (only a started, unfinished book earns it), the card's
  action as the concept's small tonal chip «كمل», «كل الكتب» over the shelf. The bar's title ellipsizes:
  the real file name أيام-مع-الباشا-kutub-pdf.net.pdf was hard-clipped mid-extension with no marker.

Deviations from the renders, all ruled: digits follow docs/ARABIC-COPY.md (Arabic-Indic in Arabic copy),
not the render; «كمل» has no shadda (the no-vocalization copy rule), though the render shows one; search
is not painted (no search feature exists); chapters and voice stay in the reading bar.

Still owed: the import sheet as a real bottom sheet with handle and icon tiles. And the standing two:
resume behaviour and the voice check at import need the APK on his phone.

## 2026-12-06 03:05 - the 200% page, the shelf's one status, and what the rust rule is

**What the rust-coloured rule under a word is** (asked for by name, so it belongs next to the frames): it
is the word-position marker, `TextPageView.mark`. It is drawn from the same word box the layout measured
and the voice is reading, so it marks the word being spoken - never a divider, never an underline. In the
reading frames it sits under «جاء».

**The shelf cell shows one status** (`3a8f296`): finished beats a note and a place, then preparing, then
the note that explains the position, then the plain position, then "not started", decided by
`LibraryView.cellOf` and checked over all 48 combinations of the four inputs. The line keeps 8dp clear of
the card's far edge and clamps to two lines, so a long status cannot read as the next card's; the cell
uses its own short form of the page note and the card keeps the sentence.

**The page follows the phone's text size** (`69fefb2`): the body paints at `BODY_SP * density * fontScale`,
the leading and the lines per page follow it, and pagination is measured again at the new size. The page
number is derived from the sentence (`PageLayout.pageOf`), not kept as a number, which is what puts the
reader back on the same sentence - and the same word - after re-pagination. `tests/PageCheck.kt` holds the
arithmetic (6 pages become 20, the sentence's page 4 becomes 12, the word's box present on its page in
both); `lane-reader-anchor-100-69fefb2.png` and `lane-reader-anchor-200-69fefb2.png` are the same chapter
at 100% and 200% - page ١ and page ٤, the same word marked in both. What a frame cannot show is the system
setting itself; that is item 5 of docs/DEVICE-TEST.md.

## 2026-12-06 03:44 - lines end at a space, the update prompt can be seen, and what CI actually does

**A cut line ends at a space** (`f59d76c`): `ui/WordFit.fit` drops whole words until the rest fits with the
marker after it, and `ui/FitText` measures against the width its parent gives it - never against its own
result, which would shrink the line, cut more, and shrink again. The bar title (one line) and the shelf
status (two lines) both use it. The measured cuts at 360dp: the long title stops at character 25 of 42,
the twelve-word boundary case at 20 of 59; at 430dp, 33 and 30. `tests/WordFitCheck.kt` holds the rule;
the frames write their own numbers to `build/screenshots/title-fit.txt`.

**The update prompt can be looked at** (`38b78f6`): it was inline in MainActivity, which is why nothing
could render it. `UpdatePrompt.kt` holds it now, and `lane-update-prompt-light/dark-38b78f6.png` are frames
of it - labelled renders, because the alert is its own window and the shipped build cannot reach the state
at all. The gap stands: either the reader gets an update feed or the dialog comes out of the build.

**CI, measured** (`2ba9cbb` reverted by `c7ad100`): every workflow in this repo is `workflow_dispatch`
only, so a push tests nothing. The push trigger went in, fired once, and came back out on instruction
while the cost was decided. That one run - the same job a dispatch runs - took **3 min 8 s** wall
(`run_duration_ms` 188000) and reported **0 ms billable** on UBUNTU; December so far is 66 runs and 341
minutes of wall clock. The billing endpoint needs a user-scoped token this one does not have, so the
month's remaining is unknown rather than zero. `test.yml` now has a `jvm` job that compiles the app and
runs nine emulator-free suites, with the emulator job behind a dispatch input, default off.

## Signing, and why a debug APK can go straight over the installed one

Written 2026-12-06. The next person to touch this will ask, so: every APK this project has published was
built by the workflow as `:app:assembleDebug` with `-Parm64 -Pvcode`, so every one of them is signed with
the throwaway key that was then committed at `app/keys/test.jks` (alias `test`; removed and rotated
2026-12-15, see the signing note at the end), under the package
`com.iamahmedgamal.reader`. Certificate SHA-256 `5b8dd2375af7ee406f57b9a7924d0023aaff604c3bbd600f2d4c2d77a3ef6056`,
checked on both the published `rawi-0.1.23-arm64.apk` and a locally built 0.1.26.

That means a locally built debug APK **installs straight over the published one: no uninstall, no data
loss**, provided its versionCode is equal to or higher than what is installed. The release build type has
no signingConfig at all, so `assembleRelease` is unsigned; there is no release-signed artifact anywhere. A
build signed with any other key would need an uninstall and would lose local data.

Local builds: `gradle :app:assembleDebug -Pnominify -Pvcode=<n> -Parm64=true`. `-Pnominify` exists because
R8 alone runs longer than one command slice on the 2 GB box; it costs about 80 KB against the published
shrunk file (24.99 MB against 24.91 MB), so a local build is a fair stand-in for install testing and is not
the artifact to publish.

## Test build 0.1.27 (6 Dec 12:23)

- Built locally on the box, never on GitHub: `-Pnominify -Pvcode=27 -Parm64=true`.
- Published as a GitHub release, because the Drive upload tool refuses anything over 25 MB:
  https://github.com/iamahmedgamal/rawi-reader/releases/tag/v0.1.27-test
- Asset `rawi-0.1.27-debug-arm64.apk`, 95,416,429 bytes,
  sha256 `a2ea9c771330184d7f9ae08291743da6e429e10d375fa2159f65b0f7725989ba`, verified by downloading it back.
- Contents: the app plus the bundled CLArTTS voice (63 MB, Stored not deflated) and onnxruntime 1.18 MB of
  arm64 libs. Debug signing with the throwaway test key. Repo is private, so downloading needs a GitHub session.
- Purpose: the twelve device checks in docs/DEVICE-TEST.md. Word highlighting during the bundled voice is
  not in this build.
- The tag and the release created no Actions run; all workflows are workflow_dispatch only.

## Two copy decisions, so they read as decisions

- **Arabic-Indic digits** (٤٢، ٣، ٥٠) stay in the reader, even though Rafeeq went Latin digits on Ahmed's
  instruction. The reason he gave for Latin was a font-spacing problem in Rafeeq, and for a reading app
  the Arabic-Indic forms look native. Recorded here as a choice, not an oversight.
- **voice_foreign_note** now reads «الأصوات غير العربية لا تنطق النص العربي، ولا يستخدمها في النص العربي.»
  (was «... والبرنامج لا يستخدمها فيه.»). The «تأني» reported from the rendered frame is not in the
  source: `values-ar/strings.xml` has «تأتي», and the re-rendered frame at 12:32 shows «تأتي».

## Frames on this box: run them in batches (6 Dec)

The full `ScreenShots` class OOM-kills the test JVM here at 29 frames (`exit value 137`) even with the
stated 640m heap; the box has 2 GB in total. Run by name, one or two tests at a time, e.g.
`--tests "*ScreenShots.settingsSheet*"`. A bigger machine can use `-PtestHeap=2g`. Details and the
current frame list: `docs/SCREENSHOTS.md`.

## 2026-12-15 — the upload key is rotated and out of the repository

The release upload key is no longer in this repository. The throwaway key that was committed at
`app/keys/test.jks` (cert SHA-256 `5b8dd2375af7ee406f57b9a7924d0023aaff604c3bbd600f2d4c2d77a3ef6056`) sat in the
public history next to its password, so it is treated as compromised and has been replaced. The file is deleted
from the tree and the password is gone from every doc and script here.

- New upload key: alias `rawi-upload-2026-12`, RSA 2048, PKCS#12, valid 2026-12-15 to 2052-12-18.
  Certificate SHA-256 `2D:C4:B0:FC:C7:3E:B8:F5:C0:77:53:C8:9D:6D:DB:78:C2:97:43:6D:49:F4:9B:67:8E:78:40:1C:A4:8A:3C:63`.
- Where it lives: the user's vault, plus four GitHub Actions secrets on this repository —
  `RAWI_KEYSTORE_B64` (base64 of the `.jks`), `RAWI_STORE_PASSWORD`, `RAWI_KEY_PASSWORD`, `RAWI_KEY_ALIAS`.
- How a build signs: `app/build.gradle.kts` reads those four names from the environment. `RAWI_KEYSTORE_B64` is
  decoded to a temp file, or `RAWI_KEYSTORE_PATH` points at the `.jks`. With none of them set there is no upload
  signing config at all: `assembleRelease` stays unsigned and a debug build falls back to the machine's own debug
  keystore. No key path is hard-coded in the build.
- `tools/build-apk.sh` stops unless the four variables are set, and `.github/workflows/release.yml` decodes the
  secret and prints `apksigner verify --print-certs`, so the certificate a build actually carries is in the run log.
- Every APK published before 2026-12-15 is signed with the old key, so a new-key build cannot install over one of
  them: a device that installed an older build needs one uninstall.
- Still to do: purge the old key from this repository's git history (rewrite and force-push, and take down the
  public releases signed with it), and send the first new-key build somewhere private before any public release.
