package com.iamahmedgamal.reader.extract

/**
 * Pronunciation dictionary: resolves what a word should SOUND like before synthesis.
 * Schema: rawi-pronunciation-dictionary v1 (app/src/main/assets/pron_dict.json).
 *
 * Layers: user overrides > per-book entries > shipped seed; within a layer the most specific
 * match wins. Lookup order per word:
 *   1. exact diacritized match (author's own vowelling always wins; a vowelled word with no
 *      exact entry is never rewritten)
 *   2. entry with a context rule that matches the next token (if_next_in)
 *   3. affixed form (clitics stripped: و ف ب ك ل ال prefixes, ها هم suffixes)
 *   4. bare form, variant chosen by the active dialect (eg falls back to msa)
 *   5. as written
 *
 * Tashkeel is added only where an entry says so — never blanket-diacritization.
 */
object PronDict {
    enum class Dialect { MSA, EG }

    data class ContextRule(val ifNextIn: Set<String>, val say: String)

    data class Entry(
        val key: String,
        val clazz: String = "",
        val msa: String? = null,
        val eg: String? = null,
        val context: List<ContextRule> = emptyList(),
    )

    private val tashkeel = Regex("[ً-ْٰـ]")
    private val wordRx = Regex("[ء-ي][ء-يً-ْٰ]*")

    private val prefixes = listOf("وال", "فال", "بال", "كال", "لل", "ال", "و", "ف", "ب", "ك", "ل")
    private val suffixes = listOf("هما", "ها", "هم", "هن", "ه")

    private fun norm(w: String) = w.replace("ـ", "")
    private fun vowelled(w: String) = tashkeel.containsMatchIn(w)

    class Resolver(
        seed: List<Entry>,
        book: List<Entry> = emptyList(),
        user: List<Entry> = emptyList(),
    ) {
        // user layer first: it wins over book, book wins over seed
        private val layers = listOf(user, book, seed).map { list -> list.associateBy { norm(it.key) } }

        private fun say(e: Entry, d: Dialect): String? = when (d) {
            Dialect.EG -> e.eg ?: e.msa
            Dialect.MSA -> e.msa ?: e.eg
        }

        /** One word, or null when nothing in any layer claims it. */
        fun lookup(word: String, next: String?, dialect: Dialect): String? {
            val w = norm(word)
            for (layer in layers) {
                if (layer.isEmpty()) continue
                // 1. exact (this is also the only path for an already-vowelled word)
                layer[w]?.let { e ->
                    contextSay(e, next)?.let { return it }
                    if (vowelled(w) || w == norm(e.key)) return say(e, dialect)
                }
                if (vowelled(w)) continue // author's tashkeel is never rewritten by a bare entry
                // 3. affixed forms
                for (p in prefixes) {
                    if (w.length > p.length + 2 && w.startsWith(p)) {
                        layer[w.substring(p.length)]?.let { e ->
                            contextSay(e, next)?.let { return it }
                            return say(e, dialect)
                        }
                    }
                }
                for (sfx in suffixes) {
                    if (w.length > sfx.length + 2 && w.endsWith(sfx)) {
                        layer[w.dropLast(sfx.length)]?.let { e ->
                            contextSay(e, next)?.let { return it }
                            return say(e, dialect)
                        }
                    }
                }
            }
            return null
        }

        private fun contextSay(e: Entry, next: String?): String? {
            if (next == null) return null
            val n = norm(next)
            return e.context.firstOrNull { n in it.ifNextIn }?.say
        }

        /** Whole sentence: replace the words any layer claims, keep everything else untouched. */
        fun resolve(sentence: String, dialect: Dialect = Dialect.MSA): String {
            val tokens = wordRx.findAll(sentence).toList()
            if (tokens.isEmpty()) return sentence
            var out = sentence
            // replace from the end so earlier match offsets stay valid
            for (i in tokens.indices.reversed()) {
                val m = tokens[i]
                val next = tokens.getOrNull(i + 1)?.value
                val rep = lookup(m.value, next, dialect) ?: continue
                if (rep != m.value) out = out.replaceRange(m.range, rep)
            }
            return out
        }
    }
}
