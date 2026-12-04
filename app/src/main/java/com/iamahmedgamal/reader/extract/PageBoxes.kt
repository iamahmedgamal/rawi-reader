package com.iamahmedgamal.reader.extract

/**
 * On-disk form of one page's OCR word boxes: one line per word, "left,top,right,bottom<TAB>text".
 *
 * Chosen for being readable and tolerant: a line that does not parse is skipped instead of losing
 * the whole page, because a half-written file (killed import) should still show what it has.
 */
object PageBoxes {

    fun encode(words: List<PageAlign.Word>): String =
        words.joinToString("\n") { "${it.left},${it.top},${it.right},${it.bottom}\t${it.text.replace('\t', ' ').replace('\n', ' ')}" }

    fun decode(text: String): List<PageAlign.Word> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<PageAlign.Word>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val nums = line.substring(0, tab).split(',')
            if (nums.size != 4) continue
            val l = nums[0].toIntOrNull() ?: continue
            val t = nums[1].toIntOrNull() ?: continue
            val r = nums[2].toIntOrNull() ?: continue
            val b = nums[3].toIntOrNull() ?: continue
            val word = line.substring(tab + 1).trim()
            if (word.isEmpty()) continue
            out.add(PageAlign.Word(word, l, t, r, b))
        }
        return out
    }
}
