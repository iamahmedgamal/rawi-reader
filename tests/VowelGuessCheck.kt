import com.iamahmedgamal.reader.voice.ArabicG2P
import com.iamahmedgamal.reader.voice.ArabicVowelGuess

/**
 * Guessed harakat: the properties that must hold whatever the rules say, plus the handful of words
 * whose reading is not a matter of taste. Measured effect on the rendered audio lives in
 * docs/VOWELS.md; this suite is what keeps the module honest between measurements.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

private fun isMark(c: Char) = c in '\u064B'..'\u0652' || c == '\u0670' || c == '\u0640'
private fun strip(s: String) = s.filter { !isMark(it) && !it.isWhitespace() }
private fun w(s: String) = ArabicVowelGuess.word(s)

fun main() {
    // 1. a word that already carries harakat is handed back exactly as it came in: this is what makes
    //    the module safe on a book that is already diacritized
    val diac = "\u0627\u0644\u0652\u0643\u0650\u062A\u064E\u0627\u0628\u064F"
    ck("marked word untouched", w(diac) == diac, "got " + w(diac))
    ck("marked word untouched in text", ArabicVowelGuess.guess(diac) == diac)

    // 2. the lexicon is asked before the rules, and only for a word with no marks
    val fake: (String) -> String? = { k ->
        if (k == ArabicVowelGuess.keyOf("\u0645\u0643\u062A\u0628\u0629")) "\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629" else null
    }
    ck("lexicon is used", ArabicVowelGuess.word("\u0645\u0643\u062A\u0628\u0629", fake) == "\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629")
    ck("lexicon does not touch a marked word",
        ArabicVowelGuess.word("\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629", fake) == "\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629")
    ck("rules still answer an unknown word",
        ArabicVowelGuess.word("\u062C\u0644\u0633", fake) == w("\u062C\u0644\u0633"))

    // 3. nothing is added or lost: the guessed text carries the same letters as the input
    for (plain in listOf("\u0642\u0627\u0644 \u062F\u0645\u0646\u0629 \u0648\u0643\u064A\u0641 \u0643\u0627\u0646 \u0630\u0644\u0643",
                         "\u0627\u0644\u0646\u062C\u0627\u0631 \u0630\u0647\u0628 \u0644\u0628\u0639\u0636 \u0634\u0623\u0646\u0647")) {
        ck("letters preserved", strip(ArabicVowelGuess.guess(plain)) == strip(plain),
            "got " + ArabicVowelGuess.guess(plain))
    }

    // 4. a consonant cluster is what made the voice unreadable: every consonant now carries a vowel or
    //    is closed by a long vowel, so no three consonants stand in a row
    for (plain in listOf("\u062C\u0644\u0633", "\u0645\u0642\u0639\u062F", "\u0646\u062C\u0627\u0631", "\u064A\u0646\u062A\u0638\u0631")) {
        val g = w(plain)
        var run = 0
        var worst = 0
        for (c in g) { if (isMark(c) || c == '\u0627' || c == '\u0648' || c == '\u064A') run = 0 else { run++; if (run > worst) worst = run } }
        ck("no consonant run in " + plain, worst <= 2, "got " + g)
    }

    // 5. readings that are not a matter of taste
    ck("\u062C\u0644\u0633 is jalas", w("\u062C\u0644\u0633") == "\u062C\u064E\u0644\u064E\u0633", "got " + w("\u062C\u0644\u0633"))
    // the closed-class list carries its own case vowel (\u0642\u0627\u0644\u064E), so the stem is what is pinned here
    ck("\u0642\u0627\u0644 keeps its long a", w("\u0642\u0627\u0644").startsWith("\u0642\u064E\u0627\u0644"), "got " + w("\u0642\u0627\u0644"))
    ck("\u0628\u064A\u062A is a diphthong", w("\u0628\u064A\u062A") == "\u0628\u064E\u064A\u0652\u062A", "got " + w("\u0628\u064A\u062A"))
    ck("\u064A\u0642\u0648\u0644 has a long u", w("\u064A\u0642\u0648\u0644").startsWith("\u064A\u064E\u0642\u064F\u0648\u0644"), "got " + w("\u064A\u0642\u0648\u0644"))
    ck("the article is marked", w("\u0627\u0644\u0643\u062A\u0627\u0628").startsWith("\u0627\u0644\u0652"), "got " + w("\u0627\u0644\u0643\u062A\u0627\u0628"))
    ck("\u0648 prefix is a separate word", w("\u0648\u0642\u0627\u0644").startsWith("\u0648\u064E"), "got " + w("\u0648\u0642\u0627\u0644"))

    // 6. the whole point: the phonemiser now produces something with vowels in it
    val ipa = ArabicG2P.phonemize(ArabicVowelGuess.guess("\u062C\u0644\u0633 \u0639\u0644\u0649 \u0627\u0644\u0645\u0642\u0639\u062F"))
    ck("phonemes carry vowels", ipa.count { it == 'a' || it == 'i' || it == 'u' } >= 6, ipa)

    // 7. the word list is read by its bytes, not its file name: the build unpacked the .gz once, and an
    //    empty list would have cost about nine points while looking perfectly healthy
    val sample = listOf("\u0642\u064E\u0627\u0644\u064E", "\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629", "\u0643\u064E\u0627\u0646\u064E")
    val plain = sample.joinToString("\n").toByteArray(Charsets.UTF_8)
    val gz = java.io.ByteArrayOutputStream().also { out ->
        java.util.zip.GZIPOutputStream(out).use { it.write(plain) }
    }.toByteArray()
    val fromPlain = com.iamahmedgamal.reader.voice.LexiconReader.read(plain.inputStream())
    val fromGz = com.iamahmedgamal.reader.voice.LexiconReader.read(gz.inputStream())
    ck("plain list parses", fromPlain.size == sample.size, fromPlain.size.toString())
    ck("gzipped list parses", fromGz.size == sample.size, fromGz.size.toString())
    ck("both forms give the same readings", fromPlain == fromGz)
    ck("gzip magic is detected whatever the name", com.iamahmedgamal.reader.voice.LexiconReader
        .read(gz.inputStream())[ArabicVowelGuess.keyOf("\u0642\u0627\u0644")] != null)
    ck("an empty stream is an empty list, not a crash",
        com.iamahmedgamal.reader.voice.LexiconReader.read(ByteArray(0).inputStream()).isEmpty())

    // 8. input that is not ours to touch
    ck("empty", ArabicVowelGuess.guess("") == "")
    ck("latin and digits untouched", ArabicVowelGuess.guess("hello 123") == "hello 123")

    println(if (failed == 0) "ALL PASS" else "FAILURES $failed")
}
