package com.iamahmedgamal.reader.extract

/**
 * Is this text machine-read (OCR) rather than typed?
 *
 * The readability guard asks whether the words are real Arabic words, and on a bad OCR text layer the
 * answer is yes: every fragment is a word the language has, they are just in the wrong order inside
 * the line. So the guard passes a book that sounds like salad when it is read aloud. This asks the
 * other question: does the text carry the fingerprints of a recogniser that did not know the script?
 *
 * The signal is the letters Tesseract's Arabic model emits when it misreads a glyph shape: the
 * Persian/Urdu family (پ چ ژ ک گ ی ہ ے ۃ ھ ۃ ٹ ڈ ڑ ې ۀ ۂ ە ێ) plus the Eastern Arabic-Indic digits it
 * sometimes returns. Measured on 2026-12-13 over four real files, as a share of all tokens:
 *
 *   clean text PDF, ar.wikipedia «نجيب محفوظ» (5,630 tokens)        0.00%
 *   clean text PDF, ar.wikipedia «الطيب صالح» (4,240 tokens)        0.00%
 *   OCR'd book, archive.org «تاريخ ابن خلدون» (33,231 tokens)       5.72%
 *   the same book's EPUB text layer (80,292 tokens)                 5.99%
 *
 * And through the app's own pipeline, on the first 40 pages, the same three files: 0.00%, 0.00%,
 * 4.87% -> false, false, true.
 *
 * So 1% sits six times below the failing files and above zero on the passing ones. The ratio of
 * isolated one- and two-letter tokens was measured too and does NOT separate them (16.5% and 18.3% on
 * the clean files against 21.3% and 27.7% on the bad ones), which is why it is not used here. Bigram
 * plausibility would be the better signal in principle but needs a clean Arabic corpus we do not ship.
 *
 * A genuinely Persian or Urdu book trips this, and the app is for Arabic: the answer is a warning the
 * reader can accept, never a refusal, so the cost of that false positive is one dialog.
 */
object MachineRead {

    /** Letters and digits a recogniser produces when it misreads Arabic glyph shapes. */
    private val foreign = Regex(
        "[\u067E\u0686\u0698\u06A9\u06AF\u06CC\u06C1\u06D2\u06D3\u06BE\u06C3\u06BA\u0679\u0688\u0691" +
            "\u06D0\u06C0\u06C2\u06D5\u06CE\u06F0-\u06F9]"
    )

    private val token = Regex("\\S+")

    /** Share of tokens carrying a letter the Arabic model does not use. 0.0 when there is no text. */
    fun score(text: String): Double {
        var n = 0
        var bad = 0
        for (m in token.findAll(text)) {
            n++
            if (foreign.containsMatchIn(m.value)) bad++
        }
        return if (n == 0) 0.0 else bad.toDouble() / n
    }

    /** True when the text looks machine-read. [MAX_SHARE] is the threshold the four files set. */
    fun looksMachineRead(text: String): Boolean = score(text) >= MAX_SHARE

    const val MAX_SHARE = 0.01
}
