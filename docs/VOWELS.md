# Harakat for a book that prints none

The bundled voice was trained on fully diacritized Arabic. A book carries almost none, so the
phonemiser emitted a consonant skeleton (`جلس` → `dʒls`) and the rendered audio was not speech:
a transcriber returns "No speech detected" on 38 seconds of it. That was 0% of the source words
recovered, measured, not estimated.

Two things fix it, and they ship together:

1. `voice/ArabicVowelGuess.kt` - our own rules. A lexicon of the closed class, clitic analysis
   (و ف ب ك ل س, the article, the pronoun suffixes), then a pattern pass over the stem that decides
   syllable shape from the letters. A word that already carries any haraka is returned untouched,
   so a diacritized book keeps its own reading.
2. `assets/vowels/ar-lex.txt.gz` - 31,715 word readings, 643 KB raw, **175,249 bytes in the APK**,
   asked before the rules and after the closed-class list. Provenance and licence in
   `assets/vowels/NOTICE.txt`.

## Measurements

120-word passages of real undiacritized book prose (كليلة ودمنة, Wikisource), read by the shipped
voice through the shipped path, transcribed, then aligned word by word against the source.
"Recovered" allows a one-letter transcriber slip; "exact" does not.

Passage A is the passage the rules were built against. **Passage B is held out** and is the number
to judge by.

| path | A exact | A recovered | B exact | B recovered |
|---|---|---|---|---|
| before: no harakat | 0.0% | 0.0% | - | - |
| rules only | 96.7% | 99.2% | 68.3% | 80.8% |
| rules + 12k lexicon | - | - | 80.0% | 90.8% |
| rules + full 40k lexicon | - | - | 82.5% | 89.2% |
| CATT diacritization in place | 89.2% | 97.5% | 94.2% | 96.7% |

Reading it honestly: the last six to eight points need a model that knows the word in a sentence.
A bigger word list does not buy them - the app's frequency list covers only 75% of a book's words
even at 40k entries, and the run-to-run transcriber variance is about 1.5 points, which is why the
12k and 40k rows sit inside each other. CATT stays an optional one-time download, off by default.

Known limits, stated in the release note: the lexicon reads each word alone, so a case ending can
come out nominative mid-phrase (بَابٌ الْمِلْكِ for باب الملك); the rules get the vowel inside an
unfamiliar word wrong about as often as right; and no shadda is added outside the article.

## Bench rule: transcribe WAV, never the compressed file

The same audio encoded as Opus came back "No speech detected" twice while the WAV of the identical
render transcribed fine. Any comparison built on the compressed file can therefore read as a zero
that is not there. Every number above was measured from WAV. Re-run the baseline from WAV before
believing a regression.

## The optional model, running

`player/CattDiacritizer.kt` runs the two ONNX graphs the download carries: one encoder pass, then one
decoder step per letter. `voice/CattTokenizer.kt` is the alphabet and the Buckwalter round trip the
graphs were trained on. `voice/CattChunker.kt` cuts the page before either runs.

Why the cut: the encoder's positional table holds 1,024 tokens. A page of book text fed straight in
throws inside the graph - measured, not assumed: a broadcast of 1,024 against 2,615 on a 2,600
character page. Pieces are cut at about 120 characters, pushed at most to 220 to land on a boundary a
reader would recognise, and never inside a word. The pieces join back to exactly the text they came
from.

Measured on 2026-12-07, host, 1 CPU, the same two graphs the phone downloads:

- the port reproduces the reference implementation exactly: 459 characters of prose in 4 pieces,
  90 words out of both, zero differing words;
- 5.7 s for those 459 characters, about 12 ms per character on this box. A 1,500 character page is
  roughly 20 s here. **Nothing has been timed on a phone;**
- punctuation and digits do not survive, because the model's own normalisation drops them. The output
  is speech text with the same words in the same order, not a copy of the page.

What that means for the table above: the 94.2% / 96.7% row was measured on CATT's own output, and the
ported code produces that same output word for word, so the row carries over. It is still a
host-rendered, machine-transcribed number.

The checks that need no model: `tests/CattCheck.kt` (`SUITES=catt`) - alphabet sizes, the
normalisation, a shadda printed before and after its haraka, the round trip, the lam-alef ligature the
reference implementation cannot encode, and the cutter's four guarantees.
## Stress

`ArabicStress` writes the primary stress mark into our own phonemes. The rule in it was fitted on a
host, not taken from a grammar: two passages of ordinary prose (62 sentences of Kalila wa-Dimna)
were diacritized, phonemized by `ArabicG2P`, syllabified the same way the file does, and the
reference's stress position was counted back from the end of each word. 558 words survived the
alignment check and the rule agrees with the reference on 96.4% of them, 95.9% and 96.7% on
sentences held out of the fit. The reference is a measuring instrument here, never a dependency:
the arithmetic and the exceptions are ours.

What it found is not the textbook rule. The reference stresses the antepenult wherever it can, takes
the penult in heavy-heavy-light three-syllable words where the textbook takes the antepenult, and
puts secondary stress on a final light syllable, which we do not write at all.

The check that needs no model: `tests/StressCheck.kt` - named shapes, the article, a diphthong, an
emphatic dot that must not count as a syllable, and then every word in
`tests/fixtures/stress-words.txt` replayed through the Kotlin rule against the position the
reference gave. That number is a host measurement of stress placement, not of speech.
