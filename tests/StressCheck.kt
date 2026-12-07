import com.iamahmedgamal.reader.voice.ArabicG2P
import com.iamahmedgamal.reader.voice.ArabicStress
import java.io.File

/**
 * The stress rule, checked two ways: a handful of named shapes it must get right, and then the
 * whole corpus it was fitted on, word by word, against the position the reference put the stress.
 *
 * The fixture is `tests/fixtures/stress-words.txt`: one word per line, our own phonemes for the
 * word, a tab, then the reference's stress position counted back from the end of the word. It was
 * produced on a host from 62 sentences of ordinary prose. Without the fixture the suite still
 * checks the named shapes and says the corpus part was skipped.
 *
 *   kotlinc <the pure voice sources> tests/StressCheck.kt -include-runtime -d stress.jar
 *   java -cp stress.jar StressCheckKt tests/fixtures/stress-words.txt
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

/** Syllables after the stress mark: what the fixture counts. */
fun fromEnd(word: String): Int {
    val k = word.indexOf(ArabicStress.MARK)
    if (k < 0) return -1
    return ArabicStress.nuclei(word.substring(k + 1)).size
}

fun main(args: Array<String>) {
    // the named shapes the fit turned up
    ck("two syllables take the first", ArabicStress.apply("qaːlat") == "ˈqaːlat", ArabicStress.apply("qaːlat"))
    ck("three syllables take the antepenult", ArabicStress.apply("dʒazaːʔu") == "ˈdʒazaːʔu", ArabicStress.apply("dʒazaːʔu"))
    ck("heavy-heavy-light takes the penult", ArabicStress.apply("maktuːbu") == "makˈtuːbu", ArabicStress.apply("maktuːbu"))
    ck("four syllables take the antepenult", ArabicStress.apply("jatasallamu") == "jataˈsallamu", ArabicStress.apply("jatasallamu"))
    ck("a single syllable is not marked twice", ArabicStress.apply("min") == "ˈmin", ArabicStress.apply("min"))
    ck("the emphatic dot is not a syllable", ArabicStress.apply("sˤa.b") == "ˈsˤa.b", ArabicStress.apply("sˤa.b"))
    ck("an already marked word is left alone", ArabicStress.apply("ˈqaːlat") == "ˈqaːlat")
    ck("no vowels, no mark", ArabicStress.apply("") == "")

    // what the app actually produces, stressed: the definite article, a geminate, a diphthong
    val art = ArabicG2P.wordFull("\u0627\u0644\u0643\u062A\u0627\u0628")
    ck("article word carries one mark", ArabicStress.apply(art).count { it == ArabicStress.MARK[0] } == 1, ArabicStress.apply(art))
    val diph = ArabicG2P.wordFull("\u0628\u064A\u062A")
    ck("diphthong is one syllable", ArabicStress.apply(diph) == "ˈbajt", ArabicStress.apply(diph))

    val f = File(if (args.isNotEmpty()) args[0] else "tests/fixtures/stress-words.txt")
    if (!f.exists()) {
        println("SKIP corpus fixture not found at ${f.path}")
    } else {
        var hit = 0
        var total = 0
        val misses = StringBuilder()
        for (line in f.readLines()) {
            if (line.isBlank()) continue
            val w = line.substringBefore('\t')
            val want = line.substringAfter('\t').trim().toIntOrNull() ?: continue
            val got = fromEnd(ArabicStress.apply(w))
            total++
            if (got == want) hit++ else if (misses.length < 400) misses.append("\n    $w want $want got $got")
        }
        val pct = if (total == 0) 0.0 else 100.0 * hit / total
        ck("corpus agreement at least 95%", pct >= 95.0, "%.1f%% of %d words".format(pct, total))
        if (pct < 100.0) println("  misses:$misses")
    }

    println(if (failed == 0) "ALL PASS" else "FAILURES: $failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}
