# Wiring spec: machine-read warning, tashkeel flag, connectivity pre-check

Three changes. The pure logic for the first is in `extract/MachineRead.kt` (already proved on four real
files). The other two are small edits at named call sites. Nothing here changes a global rule.

## 1. Machine-read warning

`MachineRead.looksMachineRead(sample)` — sample is the first 40 pages of extracted text joined with
newlines. Measured: 0.00% clean, 4.87% on the OCR'd book, threshold 1%.

- `Importer.fromPdf`, after `pageTexts` is filled and before `store.add`:
  `val machineRead = MachineRead.looksMachineRead(pageTexts.take(40).joinToString("\n"))`
  then `store.setMachineRead(id, machineRead)` next to the existing `store.setUnreadable(...)`.
- `Importer.fromEpub`, after `EpubReader.read`: same call over `book.chapters.take(40).joinToString("\n") { it.text }`.
- `Store`: `fun setMachineRead(id: String, v: Boolean)` and read it back with the other per-book flags.
- `Reader.PlayState`: `val machineRead: Boolean = false`, set on open.
- Screen: when true, one line above the reader and a confirm before the first play:
  - `import_machine_read`: «نص الكتاب ده مقروء آليًا، ممكن تلاقي جمل مش مترتبة. تقدر تسمعه زي ما هو.»
  - `import_machine_read_keep`: «اسمع زي ما هو»
  - `import_machine_read_other`: «اختار ملف تاني»
  It must never block the import and never appear twice.

## 2. Tashkeel per book

`ArabicFix.normalize` strips [\u064B-\u065F\u0670] on purpose. Keep that rule; stop applying it where
the book is vocalised.

- At import compute `diacriticRatio = diacritics / arabicLetters` over the extracted text.
  Measured: Quran DOCX 22,065 / 51,902 = 42.5%; the 20-page text PDF 194 / 25,312 = 0.8%.
- Default the per-book flag on when the ratio is at or above 0.05, store it per book id, and pass it
  to the three call sites that call `normalize` today (`Importer.fromText`, the `fromDocx` fallback,
  and the PDF page loop). Do not change the default for a book that does not set it.
- Reading screen: a switch, remembered per book, label «التشكيل» with the value the book arrived with.

## 3. Connectivity pre-check before the first neural attempt

In `ReadingService.speakCurrent`, before setting `neuralWaitFor` and calling `prefetchAround`:
if the phone has no validated internet connection, skip the neural attempt for this sentence and fall
straight through to the bundled voice. The check is the same one already written for the voice card:
`NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED` on the active network.

Reason: on a connected-but-dead network the connect hangs to the 20-second timeout, per sentence. The
person presses play and hears nothing, which reads as a broken app. With the check, the bundled voice
starts within a second or two.
