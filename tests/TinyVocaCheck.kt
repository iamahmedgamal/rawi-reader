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
    val r = TinyVocaPhonemes.stressByWeight(TinyVocaPhonemes.tokensOf(sentence, known))
    println("phonemes: " + phonemes)
    println("real tokens: " + r.symbols.joinToString(" "))
    println("real stress: " + r.stress.joinToString(""))
    val unknown = r.symbols.filter { it !in known }
    ck("every symbol is in the model's table", unknown.isEmpty(), unknown.joinToString(" "))
    ck("stress lands somewhere", r.stress.sum() >= 3, "sum " + r.stress.sum())
    ck("every stress flag sits on a vowel (real text)", flagsOnVowels(r))

    // the same stream written for v2.1: no length-marked consonants, ɑ in place of a, and its own
    // punctuation table (no quotes, brackets or dash)
    val short = setOf("a", "i", "u")
    val v21 = symbols.filterNot { it.length > 1 && it.endsWith("\u02D0") && it.dropLast(1) !in short }
        .filterNot { it in setOf("\"", "'", "(", ")", "—") }
        .toMutableSet() + setOf("lˤ", "ɑ", "ɑː")
    val f = TinyVocaPhonemes.fit(t, v21)
    println("v2.1 tokens: " + f.symbols.joinToString(" "))
    println("v2.1 stress: " + f.stress.joinToString(""))
    ck("v2.1 geminate is the letter twice", f.symbols.windowed(2).any { it[0] == "r" && it[1] == "r" }, f.symbols.joinToString(" "))
    ck("no length-marked consonant survives", f.symbols.none { it.length > 1 && it.endsWith("\u02D0") && it.dropLast(1) !in short })
    ck("a after an emphatic is ɑ", f.symbols[2] == "ɑ", f.symbols.joinToString(" "))
    ck("a after a plain consonant stays a", f.symbols[4] == "a", f.symbols.joinToString(" "))
    ck("a after r is ɑ", f.symbols[8] == "ɑ", f.symbols.joinToString(" "))
    val fw = TinyVocaPhonemes.fit(
        TinyVocaPhonemes.Tokens(listOf("<bos>", "a", "ðˤ", "<eos>"), listOf(0, 0, 0, 0)), v21,
    )
    ck("a before an emphatic is ɑ", fw.symbols[1] == "ɑ", fw.symbols.joinToString(" "))
    ck("stress survives the rewrite", f.stress.sum() == t.stress.sum(), "before " + t.stress.sum() + " after " + f.stress.sum())
    ck("every v2.1 symbol is in its own table", f.symbols.all { it in v21 })
    val dropped = TinyVocaPhonemes.fit(
        TinyVocaPhonemes.Tokens(listOf("<bos>", "\"", "b", "<eos>"), listOf(0, 0, 0, 0)), v21,
    )
    ck("a symbol the model lacks is dropped, not sent as <unk>", dropped.symbols.none { it == "\"" }, dropped.symbols.joinToString(" "))

    // the stress rule the model was trained on: syllable weight, not position from the end
    fun word(vararg syms: String): TinyVocaPhonemes.Tokens = TinyVocaPhonemes.stressByWeight(
        TinyVocaPhonemes.Tokens(
            listOf("<bos>") + syms.toList() + listOf("<eos>"),
            List(syms.size + 2) { 0 },
        ),
    )
    fun stressedAt(t: TinyVocaPhonemes.Tokens): String =
        t.symbols.filterIndexed { i, _ -> t.stress[i] == 1 }.joinToString(" ")
    ck("a light one-syllable word is not stressed", word("m", "a").stress.sum() == 0, stressedAt(word("m", "a")))
    ck("a long open one-syllable word is heavy, not superheavy, so no stress", word("m", "a\u02D0").stress.sum() == 0, stressedAt(word("m", "a\u02D0")))
    ck("a closed one-syllable word is stressed", stressedAt(word("b", "a", "j", "t")) == "a", stressedAt(word("b", "a", "j", "t")))
    ck("ki-taː-bu takes the long a", stressedAt(word("k", "i", "t", "a\u02D0", "b", "u")) == "a\u02D0", stressedAt(word("k", "i", "t", "a\u02D0", "b", "u")))
    ck("mad-ra-sa-tun takes the antepenult", stressedAt(word("m", "a", "d", "r", "a", "s", "a", "t", "u", "n")) == "a", stressedAt(word("m", "a", "d", "r", "a", "s", "a", "t", "u", "n")))
    ck("a superheavy last syllable takes it", stressedAt(word("k", "i", "t", "a\u02D0", "b")) == "a\u02D0", stressedAt(word("k", "i", "t", "a\u02D0", "b")))
    ck("a geminate closes the syllable it doubles", stressedAt(word("d", "a", "r", "r", "a", "s", "a")) == "a", stressedAt(word("d", "a", "r", "r", "a", "s", "a")))

    // the whole path for the benchmark pair, written for v2.1, printed so the mapping can be spoken
    // through the model and transcribed: tests/run-jvm.sh tinyvoca | grep FIT21
    val two = "ثُمَّ جَاءَ الصَّبَاحُ كَمَا جَاءَ غَيْرُهُ. وَكَانَ يَجْلِسُ كُلَّ مَسَاءٍ عَلَى الْمَقْعَدِ نَفْسِهِ، يَنْتَظِرُ أَنْ يَمُرَّ بِهِ أَحَدٌ فَيَسْأَلُهُ عَنْ يَوْمِهِ."
    val two21 = TinyVocaPhonemes.stressByWeight(TinyVocaPhonemes.fit(TinyVocaPhonemes.tokensOf(two, known), v21))
    ck("the v2.1 stream has no symbol outside its table", two21.symbols.all { it in v21 })
    ck("the v2.1 stream keeps a stress per word", two21.stress.sum() >= 5, "sum " + two21.stress.sum())
    println("FIT21: " + two21.symbols.joinToString(" "))
    println("STRESS21: " + two21.stress.joinToString(""))
    println("W21: " + two21.symbols.filterIndexed { i, _ -> two21.stress[i] == 1 }.joinToString(" "))
    val two21flat = TinyVocaPhonemes.fit(TinyVocaPhonemes.tokensOf(two, known), v21)
    println("FLAT21: " + two21flat.stress.joinToString(""))
    val two2 = TinyVocaPhonemes.tokensOf(two, known)
    println("FIT2: " + two2.symbols.joinToString(" "))
    println("STRESS2: " + two2.stress.joinToString(""))
    println("STRESS2W: " + TinyVocaPhonemes.stressByWeight(two2).stress.joinToString(""))
    // the path the shipped app used before today: our old rule, written into the string as a mark
    val two2old = TinyVocaPhonemes.tokens(TinyVocaPhonemes.stressWords(ArabicG2P.phonemize(two)), known)
    println("STRESS2OLD: " + two2old.stress.joinToString(""))

    println(if (failed == 0) "ALL PASS" else "FAILURES: $failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}
