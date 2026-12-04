# OCR fixtures and what they measure

Built 2026-12-04, after the reset destroyed the fixtures that came from the six real Arabic test
PDFs. Those PDFs are not reachable from the build environment: the download folder is empty, no
email attachment, Drive, or message media survives, and the messages that carried them only kept
their text. So these fixtures are **synthetic Arabic pages**, written for this purpose, and every
number below comes from synthetic text. Real-scan numbers still need the real PDFs.

Nothing from a real book is committed here. That rule does not change.

## How to run

```
kotlinc app/src/main/java/com/iamahmedgamal/reader/extract/{OcrScore,OcrRepair,Text,ArabicFix}.kt \
        app/src/main/java/com/iamahmedgamal/reader/data/Doc.kt <android stubs> tests/FixtureCheck.kt \
        -include-runtime -d fx.jar
java -jar fx.jar tests/fixtures/ocr app/src/main/assets/ar_freq.txt
```

It uses the dictionary the app actually ships (`assets/ar_freq.txt`, 40,000 words) and exits non-zero
if a readable page and garbage get too close, or if the repair stops working.

## Measured 2026-12-04 (dictionary: 40,000 words)

| fixture | arabicRatio | meanLen | dictHit | composite |
| --- | --- | --- | --- | --- |
| clean.txt (plain MSA prose) | 1.00 | 0.90 | **0.89** | 0.93 |
| ocr_noise.txt (12% of words with one letter wrong) | 1.00 | 0.90 | **0.82** | 0.89 |
| harakat.txt (same prose, partly vocalized) | 1.00 | 0.90 | **0.89** | 0.93 |
| reversed.txt (each line reversed, the classic extraction bug) | 1.00 | 0.90 | **0.17** | 0.60 |
| reversed.txt after the reversal fix | 1.00 | 0.90 | **0.89** | 0.93 |
| garbage_latin.txt (Latin text OCR'd with an Arabic model) | 1.00 | 0.79 | **0.06** | 0.52 |

Word repair on the noisy page: 6 of 9 corrupted words came back to the original word with
`OcrRepair.word(word, 50f, dictionary)`.

## What the numbers say

- **Dictionary hit is the signal that works.** It separates a readable page (0.89) from garbage (0.06)
  and from a reversed page (0.17). `arabicRatio` cannot: Latin text read with the Arabic model is
  still Arabic letters, so it scores 1.00 either way. `meanWordLen` also stays high on garbage.
  The composite weights dictionary hit highest already, which is right.
- **The reversal fix works.** Reversing every line drops the page to 0.17; running `ArabicFix.fix`
  with the reversal forced brings it back to 0.89, the same as clean text.
- **Vocalized text is now scored the same as plain text.** Before the fix a partly vocalized page
  scored 0.81 against 0.89 because harakat split words and broke dictionary lookups; `OcrScore`
  now strips harakat and tatweel before scoring, and the vocalized fixture lands at 0.89 / 0.93.
- **Repair is useful but not magic**: two thirds of corrupted words recovered at confidence 50, and
  it never invents a word that is not in the dictionary.

## What still needs the real scans

- Whether real Tesseract output on these books lands above or below the 0.5-ish composite that the
  two-track OCR decision uses.
- Two-column detection (`OcrScore.gutterOf`) needs real word boxes from a real page.
- Whether the Egyptian-dialect pages behave differently from the MSA ones. The synthetic pages here
  are MSA only.

## The page pipeline on a real OCR pass (0.1.5)

The fixtures above score single pages. This check runs the whole page pipeline on **actual Tesseract
output**: four synthetic book pages rendered to images at 1600 px wide, with a footer watermark
(`t.me/AdamLibrary ©`), a Latin stamp in the margin, a stray period on its own line, and one sentence
that runs over the bottom of a page. OCR'd with the shipped models (`ara` and `ara+eng`), then run
through both pipelines. The 0.1.4 pipeline is reproduced inside the test so the comparison survives
the old code being deleted.

```
# regenerate the sample (needs tesseract, PIL, an Arabic font), then:
kotlinc <pure module files> AndroidStubs.kt tests/OcrSampleCheck.kt -include-runtime -d os.jar
java -Dfile.encoding=UTF-8 -jar os.jar /tmp/sample
```

| | 0.1.4 pipeline, ara+eng | PageFlow, ara only |
|---|---|---|
| sentences | 12 | 8 |
| sentences with no full stop (cut at a page break) | 4 | 0 |
| watermark in the text | 0 (only because it OCR'd as Latin garbage) | 0 |
| Latin tokens | 0 | 0 |
| punctuation-only sentences | 0 | 0 |

- **The watermark is the hard one.** With the English model loaded it came back as `g.000…0`, which the
  Latin filter happened to drop. With the Arabic model only, the same footer comes back as *Arabic*
  garbage (`لا نالا اننا نان نان نا نان نانا.نا`), which looks like words and scores `arabicRatio` 1.00.
  No text rule can tell it from prose, so the pipeline drops it by repetition: the same short line on
  3+ pages of a batch, compared as a word set because OCR reads it slightly differently on each page.
  A readable footer (`t.me/…`, `©`, `@handle`) is dropped by pattern.
- **A page break cut 4 of 12 sentences.** Joining pages so that a page ending mid-sentence continues on
  the next page takes that to 0.
- **Confidence is a usable junk signal on the device**: body words came back at 87-96, the stamp and the
  garbled footer at 0-46. `Ocr.pageAndWords` now drops words below 25 and one-or-two-word lines below a
  mean of 50, so a stamp never reaches the text.

A second sample (cover page, then chapter one) checks the start of reading: the cover is skipped, the
first spoken sentence is the book's opening line, and the pages come out in order.

## Lighting: the one preprocessing step that pays (0.1.6)

A scanned page is rarely evenly lit. Even a good scan is darker at the binding and yellowed at the
edges, and a phone photo of a page has a shadow across half of it. Tesseract loses the words in the
dark part. `PageImage` divides every pixel by the brightness of the paper around it (a small, blurred
background estimate, sampled back at full size), which removes the lighting and leaves the ink.

Measured on the twelve page images from the chapter sample, degraded to look like a phone photo of a
page (0.75x resolution, 0.8 px blur, 2.2 degree skew, a light gradient plus a corner shadow, JPEG
quality 45). Body text only, footer excluded, word error rate against the known text:

| | word error rate |
| --- | --- |
| degraded, as rendered | 39.9% (162/406) |
| degraded, after `PageImage` | **11.8% (48/406)** |
| clean scan, as rendered | 1.2% (5/406) |
| clean scan, after `PageImage` | 1.2% (5/406) |

- **Three and a half times fewer wrong words** on the degraded pages, and **no change at all** on a
  page that was already even: the step measures how far the paper's brightness moves across the page
  and switches itself off below 20 levels. Clean pages measured 0-1 levels, the degraded ones 75.
- **What did not help**, measured the same way: sharpening and contrast stretch (1.2% -> 3.2% on clean
  pages), binarizing, upscaling the page before OCR (53.7% on the degraded set), and rotating the page
  back by its known skew (41.6%). Each made the text worse, so none of them is in the app.
- The step is pure Kotlin over a pixel array (`PageImage`), checked in `tests/PageImageCheck.kt` and
  run end to end on real page images with `java -jar pic.jar in.pgm out.pgm` before measuring above.

Reproduce: `python3 tests/ocr_wer.py degrade` builds the degraded set, `java -jar pic.jar in.pgm out.pgm`
corrects a page, and `python3 tests/ocr_wer.py measure <dir>` prints the word error rate.

## Line order: the engine reads blocks out of turn (0.1.6)

On an unevenly lit page Tesseract does not just misread words; it reads whole blocks out of order,
so the sentence after the current one can come from the wrong part of the page. `LineOrder` puts
the lines back in reading order after every pass: find a vertical gutter in the middle half of the
page no line crosses, and if it is there read the right column top to bottom then the left (a
two-column Arabic page already reads that way and must not be broken); otherwise read every line
top to bottom.

Measured on the same twelve pages as above, after lighting correction, word error rate against the
known text:

| | word error rate |
| --- | --- |
| degraded, engine order | 11.6% (47/406) |
| degraded, lines reordered | **4.7% (19/406)** |
| clean scan, engine order | 1.3% |
| clean scan, lines reordered | 1.3% |
| two-column page, clean | 4/109 wrong words, order kept |
| two-column page, degraded | 5/109 wrong words, order kept |

The misorder is at block level, not line level (the out-of-turn line is its own block), so sorting
inside a block would not have fixed it. The rule lives in `LineOrder`, is wired into both
`Ocr.Engine.page` and `pageAndWords`, and is checked in `tests/LineOrderCheck.kt`.

## Split words: the engine breaks a word in two (0.1.6)

What was left after the line-order fix was mostly one defect: a word broken into two fragments
("الو" "قت" for "الوقت"), read aloud as two bits of nothing. `OcrRepair.joinSplit` rejoins a pair
when the joined form is a known dictionary word and at least one fragment is not a word or was read
unsure; a doubled boundary letter is folded ("البا" "اب" for "الباب"), a one-letter neighbour is
never swallowed, and two confident real words are never glued. Measured on the degraded set after
lighting correction and line ordering:

| | word error rate |
| --- | --- |
| degraded, before joining | 4.7% (19/406) |
| degraded, after joining | **3.7% (15/406)** |
| clean scan, before/after | 1.3%, and not one pair merged |

What remains: "و وعد" (both fragments real words read at 93-95 confidence, the joined form not in
the dictionary; a conjunction-و merge rule was tried and its confidence gate refused every fire, so
it is not in the app), and one dropped line fragment. The خالياء misread is fixed: a final ياء at
low read confidence drops the hamza (`OcrRepair.word`), taking the degraded set from 3.7% to
**2.7%** with no fires on clean pages. Checked in `tests/OcrJoinCheck.kt`.

## End to end against the printed book: the 40-page scale book (0.1.7)

The chapter-loop fixtures (`tests/fixtures/big`, `big-degraded`) come with a printed ground truth,
so the text the reader would speak can be compared with the book itself, not only with the OCR
layer's output. Pages go through the real service path: per-batch watermark dropping, front matter,
`cleanOcr`, and the text is measured against the printed words (1248 across 37 body pages):

| | word error rate vs the printed book |
| --- | --- |
| clean renders | 8.4% |
| degraded (phone-photo) renders | 6.9% |

The remaining errors are engine layout loss, not pipeline: on the sparse pages of this synthetic
book the engine occasionally emits nothing at all for a whole line (clean page 17: the first line
is absent from the engine output at every confidence), the same engine-loss class as the
"فقراها مرتين" fragment on the 12-page set. No app-side filter or repair can recover a line the
engine never emitted.

Would running `PageImage`'s lighting correction on flat pages too (its gate skips pages whose
background spread is under 20) recover those lines? Measured by forcing it on:

| | gate on (shipped) | forced on every page |
| --- | --- | --- |
| 40-page clean book vs print | 8.4% | 6.0% |
| 12-page clean book vs print | 1.3% | 2.0% |

It helps the sparse synthetic pages and hurts the dense realistic ones, and it does not even
recover the lost line that prompted the question (page 17 loses its first line with and without
correction; the degraded render of the same page finds it with and without correction too - the
difference is the photo itself, not the normalization). The gate stays as shipped, and the cost
would not have been the argument anyway: correction is about 53 ms a page.

The same heard-vs-print measurement on the realistic 12-page books (dense pages, real sentences),
through the same service path:

| | OCR layer only | end to end vs print |
| --- | --- | --- |
| clean | 1.3% | 3.4% |
| degraded | 2.7% | 3.7% |

The end-to-end step adds watermark dropping, front matter and page joining, so it costs about two
points on both books; the cover page is dropped as front matter on purpose. A listener on a
phone-photo book hears about four wrong or missing words in every hundred.

Where the end-to-end points go: nowhere recoverable. Diffing heard vs print word by word on the
12-page books, every remaining error is in the engine's own output, not the page rules: misreads it
was confident about (قليلا as قليلاء five times, قال as كال, حدث as 102, السابعه as الشابعه 7),
words it never emitted (ببطء on page 2, كرسيه on page 12 - both absent from the engine's raw text
on those pages while present on their neighbours), and شا+ي left split by design (a one-letter
neighbour is never glued). The page rules drop zero real words on these books, which is what the
"no word of the book lost" checks in ChapterFlowCheck and BookScaleCheck assert.
