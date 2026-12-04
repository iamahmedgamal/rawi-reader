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
