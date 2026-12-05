/*
 * The Arabic a broken PDF hands back, and what ArabicFix does with it.
 *
 * tests/fixtures/ar-broken-raw.txt is the raw text layer of a real PDF (real Arabic prose, laid out by a
 * generator that stores Arabic as presentation forms in visual order - the shape the voice lane hit on a
 * real Egyptian novel). It is not a clean string typed for the occasion: 674 of its characters are
 * presentation forms and 5 of its 6 lines open with punctuation that belongs at the end.
 *
 * Run: bash tests/run-jvm.sh SUITES=arabicfix
 */
import com.iamahmedgamal.reader.extract.ArabicFix
import java.io.File

private var checks = 0
private var failures = 0
private fun ck(name: String, ok: Boolean, extra: String = "") {
    checks++
    if (ok) println("PASS $name $extra") else { println("FAIL $name $extra"); failures++ }
}

private fun presentation(s: String) = s.count { it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' }
private fun farsi(s: String) = s.count { it in "\u06A9\u06AA\u06CC\u06D2\u06D3\u06C1\u06C0\u06C2\u06D5\u06BE\u06C3" }
private fun arabicLetters(s: String) = s.count { it in '\u0621'..'\u064A' }
private const val LEAD = "،؛؟!:.,»«"
private const val OPENERS = "«\u201C\u2018"

fun main() {
    val raw = File("tests/fixtures/ar-broken-raw.txt").readText(Charsets.UTF_8)
    val fixed = ArabicFix.fix(raw)

    // the fixture really is the broken shape, not a clean one
    ck("fixture has presentation forms", presentation(raw) > 500, "(${presentation(raw)})")
    val rawLines = raw.split("\n").filter { it.isNotBlank() }
    ck("fixture has lines opening with punctuation", rawLines.count { it.trimStart()[0] in LEAD } >= 4,
        "(${rawLines.count { it.trimStart()[0] in LEAD }} of ${rawLines.size})")
    ck("fixture has reversed quotes", raw.contains("\u00BB") && raw.contains("\u00AB"))

    // after the fix, none of that survives
    ck("no presentation forms left", presentation(fixed) == 0, "(${presentation(fixed)})")
    ck("no Farsi heh/yeh/kaf left", farsi(fixed) == 0, "(${farsi(fixed)})")
    val outLines = fixed.split("\n").filter { it.isNotBlank() }
    ck("no line opens with punctuation", outLines.none { it.trimStart()[0] in LEAD },
        "(${outLines.count { it.trimStart()[0] in LEAD }})")
    ck("no line opens with a closing quote", outLines.none { it.trimStart()[0] == '\u00BB' || it.trimStart()[0] == '\u201D' })

    // the text itself is still there: normalisation must not eat the book
    val kept = arabicLetters(fixed).toDouble() / arabicLetters(java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC))
    ck("arabic letters preserved", kept > 0.97, "(kept ${"%.3f".format(kept)})")

    // idempotent: running it again changes nothing
    ck("second pass changes nothing", ArabicFix.fix(fixed) == fixed)

    // a clean sentence is left alone
    val clean = "وصلت إلى المكتبة، وقرأت صفحتين. ثم قالت: «هذا كتاب جيد»."
    ck("clean text unchanged", ArabicFix.fix(clean) == clean, "(got: ${ArabicFix.fix(clean)})")

    // Latin, digits and links survive the letter map and the line repairs
    ck("latin and digits kept", ArabicFix.fix("الإصدار 2026 من Android").contains("2026") &&
        ArabicFix.fix("الإصدار 2026 من Android").contains("Android"))

    // a closing quote that opens a line is turned around, an opener is not touched
    ck("reversed quotes swapped", ArabicFix.fix("\u00BBنص\u00AB") == "\u00ABنص\u00BB")
    ck("correct quotes untouched", ArabicFix.fix("\u00ABنص\u00BB") == "\u00ABنص\u00BB")

    // the punctuation move: a line that starts with "،" gives it to the line above
    val moved = ArabicFix.fix("البيت كبير\n، وكان واسعا")
    ck("punctuation moved to the line above", moved.lines()[0].endsWith("،") && moved.lines()[1].trimStart().startsWith("و"),
        "(got: ${moved.replace("\n", "\\n")})")

    // first line has nothing above it: the punctuation goes to its own end instead of being dropped
    val alone = ArabicFix.fix("، بداية بلا سطر قبلها")
    ck("leading punctuation kept on a first line", alone.trimEnd().endsWith("،") && !alone.trimStart().startsWith("،"),
        "(got: $alone)")

    // the visual-order path keeps Latin runs the right way round
    val reversed = ArabicFix.reverseLine("نظام Android")
    ck("latin run not reversed", reversed.contains("Android") && !reversed.contains("diordnA"), "(got: $reversed)")

    println("$checks checks, $failures failed")
    if (failures > 0) kotlin.system.exitProcess(1)
}
