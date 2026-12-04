# Handoff: where the app stands

Written 2026-12-04 after a sandbox reset destroyed the working copy and the reconstruction from the
record. Read this first if you are picking the project up cold.

## What is verified, and how

| Thing | State | How it was checked |
| --- | --- | --- |
| Pure logic (extraction, alignment, text pipeline, audio keys, playback plan, position) | works | `tests/TestMain.kt`, every assertion green |
| Audio cache Worker (routes, caps, timings) | works | `node --test worker/test.mjs`, 24 tests green, mock storage |
| Whole app module | compiles | local Gradle + Android SDK 35 + JDK 17, `:app:compileReleaseKotlin` (the debug variant OOMs on this box) |
| Anything on a real phone | NOT checked | no device or emulator run since the rebuild |
| Packaging (release APK, resources, dex) | works | `:app:assembleRelease` builds a 45 MB APK; re-checked after the page-view work |
| Packaging (debug variant) | NOT checked here | the debug variant runs the shrinker and needs more than this box's 1 GB of RAM |
| Sleep timer, resume, library rules | works as logic, NOT on a device | `tests/PhaseOneCheck.kt` 29 checks: `SleepTimer` (minutes, end of chapter, fires once, mode replacement), `Library` (order, continue reading, folders, resume clamp). Wired into `ReadingService`/`openDoc` |
| Import routing and formats | works as logic, NOT on a device | `tests/ImportCheck.kt` 42 checks: file kind, link kind (a link to a .pdf/.epub/.docx is fetched as a file, not read as an article), share-sheet text routing (headline + link, tracking params, trailing punctuation), text decoding (UTF-8, BOM, UTF-16, Windows-1256 Arabic .txt, which used to come out as replacement characters), EPUB (spine order, URL-encoded paths, fragments, long chapters), DOCX (run spacing, tabs, line breaks) |
| Page rules (watermark, Latin noise, page joins, front matter, punctuation junk) | works | `tests/PageFlowTest.kt`, 32 checks green; measured on real Tesseract output in `tests/OcrSampleCheck.kt` |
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
# pure logic suite (no Android device needed)
kotlinc <module files> AndroidStubs.kt tests/TestMain.kt -include-runtime -d t.jar && java -jar t.jar
# page rules and the chapter loop, against real Tesseract output from the samples in /tmp
kotlinc <pure extract files> tests/PageFlowTest.kt -include-runtime -d pf.jar && java -jar pf.jar
kotlinc <pure extract files> tests/OcrSampleCheck.kt -include-runtime -d os.jar && java -Dfile.encoding=UTF-8 -jar os.jar /tmp/sample
kotlinc <pure extract files> tests/ChapterFlowCheck.kt -include-runtime -d cf.jar && java -Dfile.encoding=UTF-8 -jar cf.jar /tmp/book
kotlinc extract/PageImage.kt tests/PageImageCheck.kt -include-runtime -d pic.jar && java -jar pic.jar --test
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

## Next, in order

1. Two-column pages: measured on a two-column Arabic page, and Tesseract's own page segmentation
   already reads the right column first, then the left, in order, exactly as Arabic reads. Cropping
   the columns apart gave the same text with more junk, so nothing is needed here. `OcrScore.gutterOf`
   stays unused.
2. Skip a scanned table of contents at the start: done. `PageFlow.looksLikeContents` flags a page
   whose lines are mostly short entries ending in a page number, or mostly chapter entries when the
   numbers were lost. Verified against real OCR of two synthetic scanned contents pages
   (`tests/TocScanCheck.kt`): a clean scan comes back with the Arabic-Indic digits mangled into
   Latin digits and slashes (detected by the number rule), and a degraded one loses most numbers
   and reads the dotted leaders as full stops (detected by the chapter-entry rule after leaders are
   stripped from the stop count). None of the twelve scanned body pages is flagged.
3. Skew: measured, and rotating a page back made OCR worse (41.6% vs 36.9%), so it stays out until a
   real sample says otherwise.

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

## Open items

- **Where reading starts.** A fresh import starts at chapter 0, sentence 0: `Store.add` writes progress
  0:0 for every new book, and there is a "start from the beginning" button under the chapter title
  (sends `ACTION_CHAPTER` 0). The reader also restores the saved
  position of the last document and plays it (`openLast` -> `openDoc(play=true)` -> `store.progress`),
  which is why a book reopened mid-listen shows "Pages 1-8" with text from the middle. Front matter
  inside the first 8 pages (cover, title) is skipped now, and a scanned table of contents is too.


1. Packaging build and a device run. `:app:assembleRelease` builds a 45 MB APK at tip `925a97d`;
   nothing after the rebuild has run on a device.
2. Offline Supertonic engine is out of the build until its dependency and config setter names are
   verified (see docs/BATCH-DAY.md).
3. The page view highlights the spoken word when the engine reports a position, and falls back to the
   sentence. Word timings from cached online audio are parsed and served but not yet used by the
   service, because cached-audio playback is not wired into it yet.
4. ~~`PLAY.md` release steps are stale if they still mention Actions.~~ Checked 2026-12-04: no
   Actions or CI mentions left in `PLAY.md`.
5. **`ProviderPolicy` and `ProxyThrottle` are tested but not consulted by the service yet.** The
   service uses the simple rule: cached clip on disk -> play it, otherwise the system voice. That is
   the right rule while the online voice is off; when it is switched on, the policy (network, metered,
   cooldown, on-device coverage) has to be connected at the same place, or a dead Worker will turn
   every sentence into a timeout.
6. The online voice is inert until remote settings name the Worker (`voiceWorkerUrl` in the remote
   config JSON, empty today). With it set, the service downloads the current paragraph and the next
   two off the main thread, then plays them; without it, nothing leaves the phone and the system
   voice reads everything. There is no dashboard section publishing that URL yet.

## What still needs a device, in order

Short, ordered list of things no amount of local building can prove:

1. **Cached audio plays at all.** With at least one paragraph on disk, does it play, does the word
   highlight follow it, does it advance to the next sentence, and does a corrupt file fall back to
   the system voice instead of stalling.
2. **The system voice path still behaves** after the clip work: play, pause, next, previous, speed,
   sleep timer, lock-screen and headset buttons, resuming after a phone call.
3. **The page view is right on a real scanned book**: correct page for the sentence, boxes over the
   right words, no drift at the end of a chapter.
4. **OCR import on a real scanned book**: background progress, resumability after a kill, and whether
   the text is readable enough to listen to.
5. **Every import path**: share sheet, PDF, EPUB, DOCX, TXT, and a link to an article.
6. **A long session**: thirty minutes with the screen off, audio focus changes, and the sleep timer.
7. **Cache size on a real device** after a few chapters, and that eviction never deletes the chapter
   being read.

### Watermark rule vs repeated real content (found 2026-12-04 evening, measured, NOT fixed yet)

A mixed-content synthetic book (/tmp/mix: 10 pages, running header, body, per-page footnote) through
the real service path shows two edges of `PageFlow.dropWatermarks`:

1. **It eats repeated real content.** A cluster is any short line (<= 80 chars) seen on >= 4 pages
   of an 8-page batch, whatever it says. The footnote "هامش: ملاحظة المؤلف عن صفحة رقم N في هذا
   الكتاب." survives OCR on all 10 pages but is dropped on 8 of them (the last batch of 2 pages
   never reaches the 3-page minimum, so pages 9-10 keep it). Short body sentences repeated across
   pages are also dropped (one sentence lost on each of pages 4, 5, 6 of the synthetic book).
2. **It misses furniture in small batches.** The running header is dropped in the 8-page batch but
   read aloud on pages 9-10, so the last short chapter of a book keeps its headers.

Direction, unimplemented: a cluster that is mostly known Arabic words is content, not furniture -
the garbled footers this rule was built for read as non-words (نانا, لآلا) or Latin junk. Gate the
cluster drop on a dictionary check (the full `ar_freq` list via `OcrRepair`, which needs the dict
threaded into `PageFlow`, or `OcrScore.common`, which is pure but thin: it scores the footnote 40%
known, the header 0%, the footer junk ~20%). Measure on every fixture set before shipping: the
12-page and 40-page books must keep their zero-real-words-lost property and their footer dropping.

**Parked (2026-12-04 21:09):** the dictionary gate for the watermark rule. A first attempt (optional
`knownWords` set on `PageFlow.dropWatermarks`, wired through Ocr/OcrService/Importer) did not rescue
the footnote cluster even though 9 of its 10 words are in the dictionary; `rescued()` returned false
for reasons not yet found. Work-in-progress diff kept outside the repo; tree reverted to c4fd911.

## Planned: tools layer (scope decision, Ahmed 2026-12-04 21:06)
The audio reader and a PDF/image/Arabic-text tools suite (merge, split, compress, unlock, PDF to
text, Arabic OCR, image tools, text tools) will live in ONE app and ONE website, local processing
only, free libraries only. Not started; the reader comes first. Keep `extract/` (PDF open, OCR,
import) free of reader-specific state so a tools layer can reuse it.
