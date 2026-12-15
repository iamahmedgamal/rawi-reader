package com.rawi.reader.importer

import com.rawi.reader.data.model.Dialect
import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Paragraph
import com.rawi.reader.data.model.Sentence

/**
 * Cleans raw extracted text and splits it into paragraphs and sentences.
 *
 * Rules (kept deterministic so the same file always produces the same
 * sentence list — the resume position depends on it):
 *  - repeated short lines (running headers / footers / page numbers) are
 *    dropped when they appear 4+ times;
 *  - blank-line separated blocks become paragraphs;
 *  - sentences split on . ! ? ؟ … followed by whitespace;
 *  - language is detected per paragraph from the script used.
 */
object TextCleaner {

    private val sentenceBoundary = Regex("(?<=[.!?؟…])\\s+")
    private val pageNumberLine = Regex("^\\d{1,4}$")
    private val pageLabelLine = Regex("^(صفحة|page)\\s+\\d{1,4}$", RegexOption.IGNORE_CASE)
    private val arabicDigitMap = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9'
    )

    fun clean(raw: String): String {
        var text = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\u00A0', ' ')
            .replace('\u200B', ' ')
        val lines = text.lines()
        val freq = lines
            .map { it.trim() }
            .filter { it.length in 3..80 }
            .groupingBy { it }
            .eachCount()
        val repeated = freq.filter { it.value >= 4 }.keys
        val kept = lines.filter { line ->
            val t = line.trim()
            when {
                t.isEmpty() -> true
                pageNumberLine.matches(t) -> false
                pageLabelLine.matches(t) -> false
                t in repeated -> false
                else -> true
            }
        }
        text = kept.joinToString("\n")
        // Collapse 3+ blank lines into a paragraph break.
        text = Regex("\n{3,}").replace(text, "\n\n")
        // Collapse repeated spaces inside lines (but keep newlines).
        text = text.lines().joinToString("\n") { it.trimEnd() }
        return text.trim()
    }

    fun splitParagraphs(cleaned: String): List<Paragraph> {
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split(Regex("\n\\s*\n"))
            .map { it.replace("\n", " ").trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { index, text ->
                val language = detectLanguage(text)
                Paragraph(index, text, language, detectDialect(text, language))
            }
    }

    fun splitSentences(paragraphs: List<Paragraph>): List<Sentence> {
        val out = ArrayList<Sentence>()
        var global = 0
        var lastLanguage = Language.ARABIC
        var lastDialect = Dialect.MSA
        for (p in paragraphs) {
            val parts = sentenceBoundary.split(p.text)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val lang = if (p.language == Language.UNKNOWN) lastLanguage else p.language
            if (p.language != Language.UNKNOWN) {
                lastLanguage = p.language
                lastDialect = p.dialect
            }
            // UNKNOWN paragraphs (numbers, symbols) inherit the previous
            // paragraph's dialect too, not just its language.
            val dialect = if (p.language == Language.UNKNOWN) lastDialect else p.dialect
            for ((i, s) in parts.withIndex()) {
                out += Sentence(p.index, i, global++, s, lang, dialect)
            }
        }
        return out
    }

    /** Full pipeline: raw text -> ordered sentences. */
    fun process(raw: String): List<Sentence> = splitSentences(splitParagraphs(clean(raw)))

    fun detectLanguage(text: String): Language {
        var arabic = 0
        var latin = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0600..0x06FF, in 0x0750..0x077F, in 0x08A0..0x08FF,
                in 0xFB50..0xFDFF, in 0xFE70..0xFEFF -> arabic++
                in 0x0041..0x005A, in 0x0061..0x007A -> latin++
            }
        }
        return when {
            arabic > 0 && arabic >= latin -> Language.ARABIC
            latin > 0 && latin > arabic -> Language.ENGLISH
            else -> Language.UNKNOWN
        }
    }

    // ---- Dialect: MSA vs Egyptian (per paragraph) ----

    private val egyptianMarkers = setOf(
        "مش", "ده", "دي", "دول", "عشان", "كده", "كدا", "ازاي", "إزاي",
        "دلوقتي", "دلوقتى", "لسه", "لسا", "برضه", "بردو", "يعني", "فين",
        "امتى", "إمتى", "ليه", "كمان", "أوي", "اوي", "خالص", "بقى", "بقا",
        "حاجة", "حاجات", "كلام", "يلا", "اهو", "اهي", "زي", "زى", "كده",
        "عايز", "عايزة", "عاوز", "نفسه", "كفاية", "طبعا", "طبعاً", "جدا",
        "اوى", "فاكر", "عارف", "شايف", "قاعد", "رايح", "جاي", "هات",
        "بص", "اسمع", "يلاّ", "تمام", "أهو", "أهي"
    )
    private val msaMarkers = setOf(
        "إن", "أن", "الذي", "التي", "الذين", "هذا", "هذه", "ذلك", "تلك",
        "سوف", "قد", "لم", "لن", "ما زال", "مازال", "حيث", "إذ", "لذلك",
        "كما", "عندئذ", "حينئذ", "بينما", "رغم", "على الرغم", "بيد",
        "إنما", "لكن", "لكنّ", "غير", "سوى", "أمام", "خلف", "فوق", "تحت",
        "بين", "منذ", "حتى", "إلى", "على", "في", "من", "عن", "بعد", "قبل"
    )
    private val egyptianPrefix = Regex("^(بي|ها|ح|ه)([تاين][\\u0600-\\u06FF]+)")
    private val egyptianSuffix = Regex("[\\u0600-\\u06FF]+(ني|ك|ه|ها|هم|نا|كم|كن)$")

    /**
     * Scores a paragraph as Egyptian vs MSA. Word-list markers dominate;
     * Egyptian verb prefixes (بيـ / هـ / حـ) and the "مش" negation family
     * add weight. Mixed paragraphs fall back to MSA (safer for TTS).
     * English text returns ENGLISH.
     */
    fun detectDialect(text: String, language: Language): Dialect {
        if (language == Language.ENGLISH) return Dialect.ENGLISH
        if (language == Language.UNKNOWN) return Dialect.MSA
        val tokens = text.split(Regex("[\\s،,؛;:.!؟?()\"'«»\\[\\]]+"))
            .map { it.trim() }.filter { it.length >= 2 }
        if (tokens.isEmpty()) return Dialect.MSA
        var egyptian = 0
        var msa = 0
        for (t in tokens) {
            if (t in egyptianMarkers) egyptian += 2
            if (t in msaMarkers) msa += 1
            if (egyptianPrefix.matches(t)) egyptian += 1
        }
        // "مش" + "ده/دي" together are a strong Egyptian signal.
        val hasMesh = tokens.any { it == "مش" }
        val hasDa = tokens.any { it == "ده" || it == "دي" || it == "دول" }
        if (hasMesh && hasDa) egyptian += 3
        return if (egyptian >= 3 && egyptian > msa) Dialect.EGYPTIAN else Dialect.MSA
    }

    // ---- Pauses: normalize punctuation so every engine pauses correctly ----

    /**
     * Fixes the punctuation that decides pauses: no space before ، , . ! ؟ ? …
     * exactly one space after them, "..." becomes "…", and repeated marks
     * ("!!!") collapse to one. Applied to the spoken copy (display kept as-is).
     */
    fun normalizePauses(text: String): String {
        var t = text
        t = t.replace("...", "…").replace("..", "…")
        // One space after pause punctuation — but never split a decimal
        // (3.5) or a time (12:30) into "3. 5" / "12: 30" for the voice.
        t = Regex("(?<!\\d)([،,؛;:.!؟?…])\\s*").replace(t, "$1 ")
        t = Regex("(?<=\\d)([،,؛;!؟?…])\\s*").replace(t, "$1 ")
        t = Regex("(?<=\\d)([:.])(?!\\d)\\s*").replace(t, "$1 ")
        t = Regex("\\s+([،,؛;:.!؟?…])").replace(t, "$1")
        t = Regex("([!؟?])\\1+").replace(t, "$1")
        t = Regex("\\s+").replace(t, " ")
        return t.trim()
    }

    /** Full spoken-copy pipeline: digits + tatweel + pauses + terminal pause. */
    fun prepareForSpeech(text: String): String {
        var t = normalizeForSpeech(text)
        t = normalizePauses(t)
        if (t.isNotEmpty() && t.last() !in ".!؟?…") t += " ."
        return t
    }

    /**
     * Normalization applied to the *spoken* copy only (the displayed text is
     * kept as-is). Arabic-Indic digits become Western digits, tatweel is
     * removed, and dates like ٢٠٢٦/١٢/٢ become 2026/12/2 so the TTS engine
     * reads them instead of stumbling.
     */
    fun normalizeForSpeech(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(arabicDigitMap[ch] ?: ch)
        }
        return sb.toString()
            .replace("\u0640", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Decodes a TXT/Markdown file. UTF-8 first; older Arabic Windows
     * files are usually windows-1256, which decodes as replacement-char
     * garbage under UTF-8 — detect that and re-decode instead of
     * importing mojibake.
     */
    fun decodeTextBytes(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        val replacements = utf8.count { it == '\uFFFD' }
        if (replacements == 0) return utf8
        val legacy = runCatching {
            String(bytes, java.nio.charset.Charset.forName("windows-1256"))
        }.getOrNull() ?: return utf8
        return if (legacy.count { it == '\uFFFD' } < replacements) legacy else utf8
    }
}
