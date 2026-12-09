package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.voice.ArabicG2P
import com.iamahmedgamal.reader.voice.ArabicStress

/**
 * The tiny-voca voice: Arabic text -> the phoneme symbols that model was trained on -> PCM at 24 kHz.
 *
 * Two things make this different from the piper voice it replaces. The model takes one symbol per
 * phoneme with no padding between them, and it takes a second array, `stress`, the same length, with a
 * 1 on the vowel that carries the word's stress - so the stress rule is not only heard, it is
 * addressed, and [TinyVocaPhonemes.stressByWeight] is the rule the model was trained on.
 *
 * Nothing here is Android: [Runner] is the ONNX session, supplied by the phone.
 *
 * The symbol set is the model's own (onnx/model.json on the model page). Where our phonemiser and that
 * set disagree, the mapping is here and it is deliberate:
 *  - our phonemiser marks an emphatic letter with a dot after the vowel of its syllable, and the model
 *    wants the letter itself (sˤ, dˤ, tˤ, ðˤ), so the dot moves back onto the consonant that started
 *    that syllable and is not emitted;
 *  - our geminate is a doubled letter, the model writes it as the letter and a length mark;
 *  - our diphthongs are aj and aw, the model wants a then j, or a then w.
 */
class TinyVocaVoice(
    private val ids: Map<String, Int>,
    override val sampleRate: Int,
    private val voiceIndex: Int,
    private val runner: Runner,
    /**
     * Adds the harakat a book does not print, before the phonemes are built. This model needs fully
     * diacritized input, so the app passes the word list and, when it is installed, the harakat model;
     * a check passes identity so it can feed exact phonemes.
     */
    private val vowelize: (String) -> String = { it },
) : BundledVoice {

    interface Runner {
        fun infer(
            tokens: LongArray,
            stress: LongArray,
            voice: Int,
            speed: Float,
            pitchShift: Float,
            pitchRange: Float,
        ): FloatArray
    }

    override fun pcm(text: String): ShortArray {
        val t = TinyVocaPhonemes.stressByWeight(
            TinyVocaPhonemes.fit(TinyVocaPhonemes.tokensOf(vowelize(text), ids.keys), ids.keys)
        )
        if (t.symbols.size < 3) return ShortArray(0)
        val tokens = LongArray(t.symbols.size) { ids[t.symbols[it]]?.toLong() ?: UNK }
        val stress = LongArray(t.stress.size) { t.stress[it].toLong() }
        val audio = runner.infer(tokens, stress, voiceIndex, 1f, 0f, 1f)
        if (audio.isEmpty()) return ShortArray(0)
        var peak = 0f
        for (v in audio) {
            val a = if (v < 0f) -v else v
            if (a > peak) peak = a
        }
        if (peak < 1e-8f) return ShortArray(0) // a silent render is a failure, not audio
        val gain = 1f / peak
        val out = ShortArray(audio.size)
        for (i in audio.indices) {
            var s = audio[i] * gain
            if (s > 1f) s = 1f
            if (s < -1f) s = -1f
            out[i] = (s * 32767f).toInt().toShort()
        }
        return out
    }

    companion object {
        const val UNK = 4L
    }
}

/**
 * Arabic text to the model's symbols and its stress flags. Pure, so the whole mapping is checked on a
 * desktop JVM against the model's own front end (tests/TinyVocaCheck.kt).
 */
object TinyVocaPhonemes {

    data class Tokens(val symbols: List<String>, val stress: List<Int>)

    private val VOWELS = setOf('a', 'i', 'u')
    private val PAIRS = listOf("dʒ", "sˤ", "dˤ", "tˤ", "ðˤ")
    private val EMPHATIC = mapOf("s" to "sˤ", "d" to "dˤ", "t" to "tˤ", "ð" to "ðˤ")
    private val PUNCT = setOf('.', ',', '?', '!', ';', ':', '،', '؟')

    /** Word edges, so the backing rule never reaches across a space or a full stop. */
    private val BOUNDARY = setOf("<bos>", "<eos>", "<sp>", ".", ",", "?", "!", ";", ":", "…")

    /** Emphatics, q, and the dark l: a / aː next to these is backed to ɑ / ɑː. */
    private val EMPHATIC_BACK = setOf("sˤ", "dˤ", "tˤ", "ðˤ", "q", "lˤ")

    /** a / aː after these is backed too. */
    private val BACKING = setOf("x", "ɣ", "r")

    /**
     * One sentence in, the model's token list and its stress flags out.
     *
     * No stress is written into the phoneme string: the flags are set afterwards, from syllable weight,
     * by [stressByWeight], which needs the final symbols (the geminate as the letter twice, the backed
     * ɑ) to count a syllable's weight at all.
     */
    fun tokensOf(text: String, known: Set<String>): Tokens =
        tokens(ArabicG2P.phonemize(text), known)

    /**
     * Our phonemiser's output for [text] with the older rule's mark written into every word.
     *
     * The voice no longer reads this: the mark perturbs the phoneme stream the model sees, and the
     * position it picks is not the one the model was trained to expect. Kept because
     * `tests/StressCheck.kt` still replays the fit that produced it.
     */
    fun stressWords(phonemes: String): String =
        phonemes.split(' ').joinToString(" ") { w ->
            if (w.isEmpty()) w else ArabicStress.apply(w)
        }

    fun tokens(raw: String, known: Set<String>): Tokens {
        // our phonemiser writes the dental emphatics with a bridge below the letter; the model has the
        // pharyngealised symbols, so they are the same sound under a different name
        val phonemes = raw.replace("s\u032A", "s\u02E4").replace("t\u032A", "t\u02E4")
            .replace("d\u032A", "d\u02E4").replace("ð\u032A", "ð\u02E4")
            // the stress rule writes its mark after the first half of a geminate, which lands between
            // a long consonant and its length mark ("sˈː"); the mark belongs before the vowel
            .replace("\u02C8\u02D0", "\u02D0\u02C8")
        val out = ArrayList<String>(phonemes.length + 4)
        val stress = ArrayList<Int>(phonemes.length + 4)
        fun emit(sym: String, stressed: Boolean = false) {
            if (sym == "<sp>" && (out.isEmpty() || out.last() == "<sp>")) return
            out.add(sym)
            stress.add(if (stressed) 1 else 0)
        }

        emit("<bos>")
        var i = 0
        var pending = false
        while (i < phonemes.length) {
            val c = phonemes[i]
            val next = if (i + 1 < phonemes.length) phonemes[i + 1] else ' '
            when {
                c == '\u02C8' -> { pending = true; i++ }
                c == ' ' -> { emit("<sp>"); pending = false; i++ }
                c == '.' && i > 0 && phonemes[i - 1] in VOWELS -> {
                    // an emphatic dot: move it onto the consonant that started this syllable
                    var k = out.size - 1
                    while (k >= 0 && !(out[k].length == 1 && out[k][0] in VOWELS)) k--  // the syllable's vowel
                    if (k > 0) {
                        val onset = out[k - 1]
                        val emphatic = EMPHATIC[onset]
                        if (emphatic != null && emphatic in known) out[k - 1] = emphatic
                    }
                    i++
                }
                c in PUNCT -> {
                    if (out.size > 1 && out.last() != "<sp>" && "." in known && out.last() != ".") emit(".")
                    pending = false
                    i++
                }
                // our phonemiser writes these as one sound already (dʒ, sˤ, dˤ, tˤ, ðˤ)
                PAIRS.any { it[0] == c && it[1] == next } -> {
                    val pair = "$c$next"
                    if (i + 2 < phonemes.length && phonemes[i + 2] == '\u02D0') {
                        val long = "$pair\u02D0"
                        if (long in known) emit(long) else { emit(pair); emit(pair) }
                        i += 3
                    } else {
                        emit(pair)
                        i += 2
                    }
                }
                c in VOWELS -> {
                    val long = next == '\u02D0'
                    val sym = if (long) "$c\u02D0" else "$c"
                    emit(if (sym in known) sym else c.toString(), pending)
                    pending = false
                    i += if (long) 2 else 1
                }
                c == 'a' && (next == 'j' || next == 'w') -> { emit("a", pending); pending = false; i += 1 }
                c == 'j' || c == 'w' -> { emit(c.toString()); i++ }
                else -> {
                    // a consonant: a doubled letter is the model's length-marked one, and our stress
                    // rule can sit between the two halves of a geminate ("rˈr")
                    if (next == '\u02C8' && i + 2 < phonemes.length && phonemes[i + 2] == c) {
                        val long = "$c\u02D0"
                        emit(if (long in known) long else c.toString())
                        pending = true   // the mark was inside the geminate
                        i += 3
                    } else if (next == c) {
                        val long = "$c\u02D0"
                        emit(if (long in known) long else c.toString())
                        i += 2
                    } else {
                        emit(c.toString())
                        i++
                    }
                }
            }
        }
        if (out.last() != "." && "." in known) emit(".")
        emit("<eos>")
        return Tokens(out, stress)
    }

    /**
     * The same token stream, written in whatever symbol table the loaded model declares.
     *
     * The two tiny-voca generations spell the same sounds differently. v2 writes a geminate as one
     * length-marked symbol (rː) and its short a as `a`; v2.1 has no length-marked consonants at all
     * (the letter twice is the geminate) and no plain `a`, only `ɑ`. Everything else is shared, so the
     * stream is rewritten rather than re-derived, and a symbol the model does not have is dropped here
     * instead of reaching the model as <unk>.
     */
    fun fit(t: Tokens, known: Set<String>): Tokens {
        val out = ArrayList<String>(t.symbols.size + 8)
        val stress = ArrayList<Int>(t.symbols.size + 8)
        fun put(sym: String, stressed: Boolean) {
            out.add(sym)
            stress.add(if (stressed) 1 else 0)
        }
        for (i in t.symbols.indices) {
            val s = t.symbols[i]
            val stressed = t.stress[i] == 1
            if (s.length > 1 && s.endsWith("\u02D0") && s !in known) {
                val base = s.dropLast(1)
                if (base in known) {
                    put(base, false)
                    put(base, false)
                    continue
                }
            }
            val mapped = when {
                s in known -> s
                s == "a" && "ɑ" in known -> "ɑ"
                s == "a\u02D0" && "ɑ\u02D0" in known -> "ɑ\u02D0"
                else -> null
            }
            if (mapped != null) put(mapped, stressed)
        }
        // the same backing the model's own front end does, and only where the model has the back vowel
        if ("ɑ" in known) back(out)
        return Tokens(out, stress)
    }

    /**
     * Back a / aː next to an emphatic (sˤ dˤ tˤ ðˤ q lˤ) or after x ɣ r.
     *
     * The model's own front end writes ɑ in exactly those places and plain a everywhere else, and it was
     * trained on that split, so the same rule is applied here to the stream our phonemiser produces.
     */
    /** Everything in the model's table that is not a phone. */
    private val STRUCT = setOf(
        "<pad>", "<bos>", "<eos>", "<sp>", "<unk>", ",", ".", "?", "!", ";", ":", "…",
        "\"", "'", "(", ")", "—",
    )

    /** The vowels the model writes, short and long. A diphthong is a then j or w, so a is the nucleus. */
    private val NUCLEI = setOf("a", "i", "u", "a\u02D0", "i\u02D0", "u\u02D0", "ɑ", "ɑ\u02D0")

    /**
     * The stress the model was trained to expect: one flag on the vowel of the heaviest syllable.
     *
     * This is the rule in the v2.1 front end (`tiny_voca.text.stress_levels`), ported. Per syllable the
     * weight is 0 light, 1 heavy, 2 or more superheavy: +1 when the vowel is long, plus one slot for
     * every consonant in the coda (2 when that consonant is itself long, which in v2.1 is a geminate
     * written twice). The coda of a syllable that is not the last stops one consonant short, because
     * that consonant opens the next syllable. Then: a superheavy last syllable takes the stress; else a
     * heavy penult, or a word of two syllables, takes the penult; else the antepenult. A one-syllable
     * word takes none unless it is superheavy, which is why the particles stay flat.
     *
     * The front end also forbids the stress from landing on the first syllable of a spoken definite
     * article. That needs to know the word is an article, which the token stream does not carry, and
     * the case is rare enough that it is left out here and measured instead of guessed.
     */
    fun stressByWeight(t: Tokens): Tokens {
        val out = t.stress.toMutableList()
        for (i in out.indices) out[i] = 0
        var i = 0
        while (i < t.symbols.size) {
            if (t.symbols[i] in STRUCT) { i++; continue }
            var end = i
            while (end < t.symbols.size && t.symbols[end] !in STRUCT) end++
            stressWord(t.symbols, out, i, end)
            i = end
        }
        return Tokens(t.symbols, out)
    }

    /** Set the flag for one word, the symbols in `[from, to)`. */
    private fun stressWord(symbols: List<String>, out: MutableList<Int>, from: Int, to: Int) {
        val nuclei = ArrayList<Int>(4)
        for (k in from until to) if (symbols[k] in NUCLEI) nuclei.add(k)
        if (nuclei.isEmpty()) return
        val weights = IntArray(nuclei.size)
        for (k in nuclei.indices) {
            val at = nuclei[k]
            val end = if (k + 1 < nuclei.size) nuclei[k + 1] else to
            var slots = 0
            for (j in at + 1 until end) slots += if (symbols[j].endsWith("\u02D0")) 2 else 1
            val coda = if (k + 1 < nuclei.size) slots - 1 else slots
            val long = if (symbols[at].endsWith("\u02D0")) 1 else 0
            weights[k] = long + maxOf(coda, 0)
        }
        val last = nuclei.size - 1
        val chosen = when {
            weights[last] >= 2 -> last
            last == 0 -> return
            weights[last - 1] >= 1 || last == 1 -> last - 1
            else -> last - 2
        }
        out[nuclei[chosen]] = 1
    }

    private fun back(list: MutableList<String>) {
        for (k in list.indices) {
            val s = list[k]
            if (s != "a" && s != "a\u02D0") continue
            val prev = if (k > 0 && list[k - 1] !in BOUNDARY) list[k - 1] else ""
            val next = if (k + 1 < list.size && list[k + 1] !in BOUNDARY) list[k + 1] else ""
            if (prev in EMPHATIC_BACK || prev in BACKING || next in EMPHATIC_BACK) {
                list[k] = if (s == "a") "ɑ" else "ɑ\u02D0"
            }
        }
    }
}
