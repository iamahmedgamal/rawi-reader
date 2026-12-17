package com.rawi.reader.importer

/**
 * Fixes what OCR does to punctuation, before the text reaches the voice or the screen.
 *
 * Measured on page 5 of the test book: 29 wrong characters in 537, and the largest single group was
 * punctuation — the comma came back as "»" three times and the quotation marks as curly quotes. That
 * matters twice over: a lost comma is a lost pause, because the pauses come from the punctuation in
 * the text, not from how we split sentences.
 *
 * Everything here is a rule about characters, not about meaning: no word is guessed or replaced.
 */
object OcrRepair {

    private val arabicLetter = Regex("[\\u0600-\\u06FF]")
    private val arabicOrDigit = Regex("[\\u0600-\\u06FF0-9]")

    /** Kept as they are: Arabic and Latin letters, digits, and punctuation that means something. */
    private const val KEEP = ".,،؛:؟!?…-()[]«»\"' \n"

    fun repair(text: String): String {
        var t = text

        // The comma, read as a right guillemet: "دقيقة» مرت" is "دقيقة، مرت".
        t = t.replace(Regex("(?<=[\\u0600-\\u06FF])\\s*»\\s*(?=[\\u0600-\\u06FF])"), "، ")
        // Curly quotes and the guillemets around dialogue become straight quotes.
        t = t.replace('“', '"').replace('”', '"')
        // A "<" where "(" was: only when a closing bracket follows, so nothing else is touched.
        t = t.replace(Regex("<(?=[\\u0600-\\u06FF][^)]{0,40}\\))"), "(")
        // A stray vertical bar at the start of a line is a scan artefact, not a word.
        t = t.replace(Regex("(?m)^\\s*[|¦]\\s*"), "")

        // Anything left that cannot be part of a sentence is dropped.
        val kept = StringBuilder(t.length)
        for (ch in t) {
            if (ch in KEEP || arabicOrDigit.containsMatchIn(ch.toString()) ||
                ch.isLetterOrDigit()
            ) {
                kept.append(ch)
            } else if (ch == '\t' || ch == '\u00A0') {
                kept.append(' ')
            }
        }
        t = kept.toString()
        // A comma must not float between spaces, and a space must not sit before punctuation.
        t = t.replace(Regex("\\s+([،؛:.!؟?])"), "$1")
        t = t.replace(Regex("[ \\t]{2,}"), " ")
        return t.lines().joinToString("\n") { it.trim() }.trim()
    }

    /** True when the character can sit inside an Arabic sentence. */
    fun isSentenceChar(ch: Char): Boolean =
        ch in KEEP || arabicOrDigit.containsMatchIn(ch.toString()) || ch.isLetterOrDigit()

    fun hasArabic(text: String): Boolean = arabicLetter.containsMatchIn(text)
}
