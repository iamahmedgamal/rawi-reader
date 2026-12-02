package com.iamahmedgamal.reader.extract

import com.iamahmedgamal.reader.data.Chapter
import java.text.Normalizer

object Text {
    private val sentenceEnd = Regex("(?<=[.!?؟۔…])\\s+|\\n+")

    fun arabicRatio(s: String): Double {
        var letters = 0; var ar = 0
        for (c in s) if (c.isLetter()) { letters++; if (c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F') ar++ }
        return if (letters == 0) 0.0 else ar.toDouble() / letters
    }

    /** Split into sentences small enough for the TTS engine and for precise resume. */
    fun sentences(text: String, maxLen: Int = 280): List<String> {
        val out = ArrayList<String>()
        for (raw in sentenceEnd.split(text)) {
            var s = raw.trim()
            if (s.isEmpty()) continue
            while (s.length > maxLen) {
                var cut = s.lastIndexOfAny(charArrayOf(' ', '،', ',', ';', '؛'), maxLen)
                if (cut < maxLen / 2) cut = maxLen
                out.add(s.substring(0, cut).trim())
                s = s.substring(cut).trim()
            }
            if (s.isNotEmpty()) out.add(s)
        }
        // Drop pieces with nothing speakable (page numbers alone are fine, pure punctuation is not).
        return out.filter { p -> p.any { it.isLetterOrDigit() } }
    }

    val headingRx = Regex("^(chapter|part|section|الفصل|فصل|الباب|باب|الجزء|جزء|المقدمة|مقدمة)(?=\\s|$|[:.\\-–]).{0,60}$", RegexOption.IGNORE_CASE)

    /** Split plain text into chapters: explicit headings first, else ~4000-char chunks on paragraph breaks. */
    fun chapterize(fullText: String, fallbackTitle: String, target: Int = 4000): List<Chapter> {
        val lines = fullText.lines()
        val heads = lines.indices.filter { lines[it].trim().length in 2..70 && headingRx.matches(lines[it].trim()) }
        if (heads.size >= 2) {
            val res = ArrayList<Chapter>()
            val pre = lines.subList(0, heads[0]).joinToString("\n").trim()
            if (pre.length > 200) res.add(Chapter(fallbackTitle, pre))
            for ((i, h) in heads.withIndex()) {
                val end = if (i + 1 < heads.size) heads[i + 1] else lines.size
                val body = lines.subList(h + 1, end).joinToString("\n").trim()
                if (body.isNotEmpty()) res.addAll(chunk(body, lines[h].trim(), target * 3))
            }
            if (res.isNotEmpty()) return res
        }
        return chunk(fullText, fallbackTitle, target)
    }

    private fun chunk(text: String, title: String, target: Int): List<Chapter> {
        val paras = text.split(Regex("\\n\\s*\\n|\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        for (p in paras) {
            if (sb.length + p.length > target && sb.isNotEmpty()) { parts.add(sb.toString().trim()); sb.clear() }
            sb.append(p).append("\n")
        }
        if (sb.isNotBlank()) parts.add(sb.toString().trim())
        if (parts.size <= 1) return listOf(Chapter(title, parts.firstOrNull() ?: text.trim()))
        return parts.mapIndexed { i, t -> Chapter("$title (${i + 1})", t) }
    }

    fun clean(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)
        .replace('\u00A0', ' ').replace(Regex("[\u200E\u200F\u202A-\u202E\u2066-\u2069]"), "")
        .replace(Regex("[ \\t]+"), " ")
}
