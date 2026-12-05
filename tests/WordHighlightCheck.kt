import com.iamahmedgamal.reader.player.WordHighlight

/**
 * The advance rule for the page marker: which word the voice is on, and what to paint for it.
 *
 * These are the cases the reading screen meets in real use - a character offset from the engine, an
 * offset at the very start of a word, an offset past the end, a sentence whose spoken form no longer has
 * the page's words, and a page that has no box for the word at all.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val s = "وكان يجلس كل مساء"
    ck("the start of the sentence is the first word", WordHighlight.indexAt(s, 0) == 0)
    ck("an offset inside the second word is the second word", WordHighlight.indexAt(s, 7) == 1)
    ck("an offset at the start of a word belongs to that word", WordHighlight.indexAt(s, 5) == 1)
    ck("an offset at the end of the sentence is the last word", WordHighlight.indexAt(s, s.length) == 3)
    ck("an offset past the end is still the last word", WordHighlight.indexAt(s, s.length + 50) == 3)
    ck("an empty sentence has no word", WordHighlight.indexAt("", 0) == -1)
    ck("a space is not a word", WordHighlight.words("  وكان   يجلس ") == 2)

    // the spoken form and the page form have to agree before a word number means anything
    ck("the same words align", WordHighlight.alignsWithPage("وكان يجلس", "وكان يجلس"))
    ck("a number read aloud does not align with the digit", !WordHighlight.alignsWithPage("اثنا عشر", "12"))

    ck("no timings means no timed word", WordHighlight.indexAtMs(null, 1200) == -1)
    ck("an empty page paints nothing", WordHighlight.pick("وكان", emptyList(), 0).isEmpty())

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
