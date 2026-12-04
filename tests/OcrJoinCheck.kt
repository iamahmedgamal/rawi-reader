import com.iamahmedgamal.reader.extract.OcrRepair

/**
 * The split-word join: a word the engine broke in two is rejoined when the joined form is a known
 * word, and two real, confident words are never glued together.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun join(words: List<Pair<String, Float>>, d: Map<String, Int>): List<String> =
    OcrRepair.joinSplit(words, d, { it.first }, { it.second }, { _, _, m -> m to 0f }).map { it.first }

fun main() {
    val d = mapOf("الوقت" to 187206, "كوب" to 5286, "كو" to 9000, "ب" to 4000,
        "الباب" to 21000, "قال" to 900000, "ذهب" to 300000, "كتاب" to 500000)

    // a fragment that is no word joins its neighbour even when confident
    ck("unknown fragment joins", join(listOf("الو" to 90f, "قت" to 88f), d) == listOf("الوقت"))

    // two dictionary words join only when one was read unsure (كو and ب are both in the dictionary)
    ck("unsure pair joins", join(listOf("كو" to 40f, "ب" to 70f), d) == listOf("كوب"))
    ck("confident real words stay apart", join(listOf("كو" to 92f, "ب" to 95f), d) == listOf("كو", "ب"))
    ck("two real words stay apart", join(listOf("قال" to 90f, "ذهب" to 90f), d) == listOf("قال", "ذهب"))

    // a doubled boundary letter: البا + اب is الباب, not البااب
    ck("shared boundary letter", join(listOf("البا" to 60f, "اب" to 55f), d) == listOf("الباب"))

    // never drop a one-letter word at the boundary: كتاب + ب must not become كتاب
    ck("one-letter neighbour kept", join(listOf("كتاب" to 90f, "ب" to 40f), d) == listOf("كتاب", "ب"))

    // three words, only the split pair joins
    ck("only the split pair joins",
        join(listOf("قال" to 90f, "الو" to 85f, "قت" to 85f), d) == listOf("قال", "الوقت"))

    // a final ya-alef read with an extra hamza, at low confidence, drops the hamza
    ck("خالياء fixed when unsure", OcrRepair.word("خالياء", 40f, d) == "خاليا")
    ck("خالياء kept when confident", OcrRepair.word("خالياء", 90f, d) == "خالياء")

    if (failed > 0) { println("FAILED $failed"); kotlin.system.exitProcess(1) }
    println("ALL PASS")
}
