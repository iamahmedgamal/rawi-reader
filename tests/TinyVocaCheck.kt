import com.iamahmedgamal.reader.player.TinyVocaPhonemes
import com.iamahmedgamal.reader.voice.ArabicG2P

/**
 * The tiny-voca symbol mapping, checked without Android and without the model.
 *
 * Two things are checked. The mapping itself, on a phoneme string written by hand, so the emphatic dot,
 * the geminate, the diphthong and the stress flag are each pinned to what the model's own symbol table
 * expects. Then the whole path from Arabic text: every symbol our phonemiser produces has to be a symbol
 * the model knows, because an unknown one would be spoken as <unk> and nothing would say so.
 *
 *   java -cp stressout StressCheckKt         (build the same way: kotlinc, no runtime included)
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main(args: Array<String>) {
    val symbols = listOf(
        "<pad>", "<bos>", "<eos>", "<sp>", "<unk>", ",", ".", "?", "!", ";", ":", "\"", "'", "(", ")", "—", "…",
        "ʔ", "b", "t", "θ", "dʒ", "ħ", "x", "d", "ð", "r", "z", "s", "ʃ", "sˤ", "dˤ", "tˤ", "ðˤ", "ʕ", "ɣ", "f",
        "q", "k", "l", "m", "n", "h", "w", "j",
        "ʔː", "bː", "tː", "θː", "dʒː", "ħː", "xː", "dː", "ðː", "rː", "zː", "sː", "ʃː", "sˤː", "dˤː", "tˤː", "ðˤː",
        "ʕː", "ɣː", "fː", "qː", "kː", "lː", "mː", "nː", "hː", "wː", "jː",
        "a", "i", "u", "aː", "iː", "uː",
    )
    val known = symbols.toSet()

    // a hand-written word: emphatic sad, a geminate, and the stress mark our rule writes
    val t = TinyVocaPhonemes.tokens("\u02C8s\u02E4aba r\u02C8rad\u0292ulu", known)
    println("tokens: " + t.symbols.joinToString(" "))
    println("stress: " + t.stress.joinToString(""))
    ck("starts with bos", t.symbols.first() == "<bos>")
    ck("ends with eos", t.symbols.last() == "<eos>")
    ck("emphatic dot moved onto the consonant", "sˤ" in t.symbols, t.symbols.joinToString(" "))
    ck("no dot left from emphasis", t.symbols.count { it == "." } == 1, t.symbols.joinToString(" "))
    ck("geminate is one long symbol", "rː" in t.symbols, t.symbols.joinToString(" "))
    ck("word break is a space symbol", "<sp>" in t.symbols)
    ck("one stress per word", t.stress.sum() == 2, "sum " + t.stress.sum())
    fun flagsOnVowels(tokens: TinyVocaPhonemes.Tokens): Boolean {
        val vowels = setOf("a", "i", "u", "aː", "iː", "uː")
        for (i in tokens.stress.indices) if (tokens.stress[i] == 1 && tokens.symbols[i] !in vowels) return false
        return true
    }
    ck("every stress flag sits on a vowel", flagsOnVowels(t))

    // the real path: our phonemiser and our stress rule on Arabic text
    val sentence = "\u0635\u064E\u0628\u064E\u0631\u064E \u0627\u0644\u0631\u0651\u064E\u062C\u064F\u0644\u064F \u0641\u0650\u064A \u0627\u0644\u0628\u064E\u064A\u0652\u062A\u0650."
    val phonemes = ArabicG2P.phonemize(sentence)
    val r = TinyVocaPhonemes.tokensOf(sentence, known)
    println("phonemes: " + phonemes)
    println("real tokens: " + r.symbols.joinToString(" "))
    println("real stress: " + r.stress.joinToString(""))
    val unknown = r.symbols.filter { it !in known }
    ck("every symbol is in the model's table", unknown.isEmpty(), unknown.joinToString(" "))
    ck("stress lands somewhere", r.stress.sum() >= 3, "sum " + r.stress.sum())
    ck("every stress flag sits on a vowel (real text)", flagsOnVowels(r))

    println(if (failed == 0) "ALL PASS" else "FAILURES: $failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}
