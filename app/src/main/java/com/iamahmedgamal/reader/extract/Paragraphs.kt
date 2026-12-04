package com.iamahmedgamal.reader.extract

/**
 * Paragraphs are the unit of the online voice: one cached mp3 per paragraph, and the caching spec's
 * measurements showed a request of 200-250 characters is what the provider handles well (a 1204-char
 * request failed while five 240-char ones succeeded). So a chapter is cut into paragraphs of roughly
 * that size on sentence boundaries, never mid-sentence.
 *
 * Ids are "chapter:paragraph" and are stable for a given text, which is what lets a cache entry, a
 * playback plan and a downloaded file agree about which paragraph they mean.
 */
object Paragraphs {

    const val TARGET_MIN = 200
    const val TARGET_MAX = 250

    data class Para(
        val id: String,
        val text: String,
        /** Index of this paragraph's first sentence in the chapter's sentence list. */
        val sentenceStart: Int,
        /** How many sentences it holds; the sum over a chapter equals the sentence count. */
        val sentenceCount: Int,
    )

    /**
     * Cuts one chapter into paragraphs. A sentence longer than [TARGET_MAX] becomes its own paragraph
     * rather than being split: breaking a sentence would make the voice pause in the middle of it.
     */
    fun split(chapterIndex: Int, text: String, maxLen: Int = 280): List<Para> {
        if (text.isBlank()) return emptyList()
        val sentences = Text.sentences(text, maxLen)
        if (sentences.isEmpty()) return emptyList()
        val out = ArrayList<Para>()
        var start = 0
        var len = 0
        var i = 0
        while (i < sentences.size) {
            val s = sentences[i]
            if (len == 0) {
                start = i
                len = s.length
                i++
                if (len >= TARGET_MIN) {
                    out.add(make(chapterIndex, out.size, sentences, start, i - start))
                    len = 0
                }
                continue
            }
            // close the paragraph once it is big enough and the next sentence would push it past the cap
            if (len >= TARGET_MIN || len + 1 + s.length > TARGET_MAX) {
                out.add(make(chapterIndex, out.size, sentences, start, i - start))
                len = 0
                continue
            }
            len += 1 + s.length
            i++
        }
        if (len > 0) out.add(make(chapterIndex, out.size, sentences, start, sentences.size - start))
        // A chapter's last sentence or two can land in a tiny tail paragraph: a 30-char request is a
        // wasteful round trip for the voice provider. Fold it into the paragraph before when the
        // combined size stays within the proven cap; when it would not fit, keep the tail as is.
        if (out.size >= 2) {
            val lastP = out.last()
            val prev = out[out.size - 2]
            if (lastP.text.length < TARGET_MIN && prev.text.length + 1 + lastP.text.length <= maxLen) {
                out.removeAt(out.size - 1)
                out[out.size - 1] = make(chapterIndex, out.size - 1, sentences, prev.sentenceStart, prev.sentenceCount + lastP.sentenceCount)
            }
        }
        return out
    }

    private fun make(chapterIndex: Int, index: Int, sentences: List<String>, start: Int, count: Int) =
        Para("$chapterIndex:$index", sentences.subList(start, start + count).joinToString(" "), start, count)

    /** The paragraph holding [sentenceIndex], or null when the list is empty. */
    fun paraOf(paras: List<Para>, sentenceIndex: Int): Para? =
        paras.firstOrNull { sentenceIndex >= it.sentenceStart && sentenceIndex < it.sentenceStart + it.sentenceCount }
            ?: paras.lastOrNull()
}
