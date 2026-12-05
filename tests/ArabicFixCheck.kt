/*
 * Real broken Arabic, and what ArabicFix does with it.
 *
 * tests/fixtures/ar-broken-raw.txt is a short excerpt (pages 7-8) of a third-party Arabic novel PDF, raw
 * PyMuPDF get_text, unmodified: 3,572 characters, 1,811 of them Arabic presentation-form letters, 32 Farsi
 * heh/yeh/keheh letters, 9 lines opening with punctuation, quote marks flipped. The PDF itself is not ours
 * and is not in the repo; only this excerpt is, as a test fixture.
 *
 * tests/fixtures/ar-garbage-page.txt is page 2 of the same file: a title page whose font has no usable
 * Unicode map, so the text comes out as IPA and private-use letters. NFKC cannot repair that.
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

private fun fixture(path: String) =
    File(path).readLines(Charsets.UTF_8).filterNot { it.startsWith("#") }.joinToString("\n")

private fun presentation(s: String) = s.count { it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' }
private fun farsi(s: String) = s.count { it in "\u06A9\u06AA\u06CC\u06D2\u06D3\u06C1\u06C0\u06C2\u06D5\u06BE\u06C3" }
private fun arabicLetters(s: String) = s.count { it in '\u0621'..'\u064A' }
private const val LEAD = "،؛؟!:.,"

fun main() {
    val raw = fixture("tests/fixtures/ar-broken-raw.txt")
    val garbage = fixture("tests/fixtures/ar-garbage-page.txt")
    val fixed = ArabicFix.fix(raw)

    // the fixture is the real broken shape, not a clean string
    ck("fixture carries presentation forms", presentation(raw) > 1500, "(${presentation(raw)})")
    ck("fixture carries Farsi heh/yeh", farsi(raw) > 20, "(${farsi(raw)})")
    val rawLines = raw.split("\n").filter { it.isNotBlank() }
    ck("fixture has lines opening with punctuation", rawLines.count { it.trimStart()[0] in LEAD } >= 5,
        "(${rawLines.count { it.trimStart()[0] in LEAD }} of ${rawLines.size})")
    ck("fixture has flipped quotes", raw.count { it == '\u00BB' } > 0 && raw.count { it == '\u00AB' } == 0,
        "(»${raw.count { it == '\u00BB' }} «${raw.count { it == '\u00AB' }})")

    // a. NFKC
    ck("no presentation forms left", presentation(fixed) == 0, "(${presentation(fixed)})")
    // b. the letter map
    ck("no Farsi heh/yeh/kaf left", farsi(fixed) == 0, "(${farsi(fixed)})")
    // c. punctuation belongs to the end of its own line
    val outLines = fixed.split("\n").filter { it.isNotBlank() }
    ck("no line opens with punctuation", outLines.none { it.trimStart()[0] in LEAD },
        "(${outLines.count { it.trimStart()[0] in LEAD }})")
    ck("moved punctuation stays on its own line", ArabicFix.fix("، بداية بلا سطر قبلها").trimEnd().endsWith("،"))
    // d. quotes paired and alternating
    ck("quotes alternate", ArabicFix.fix("\u00BBنص\u00AB") == "\u00ABنص\u00BB", "(got: ${ArabicFix.fix("\u00BBنص\u00AB")})")
    ck("correct quotes untouched", ArabicFix.fix("\u00ABنص\u00BB") == "\u00ABنص\u00BB")
    ck("fixture quotes now open then close",
        outLines.joinToString("\n").let { t -> t.indexOf('\u00AB') in 0 until t.indexOf('\u00BB') })

    // the book survives: normalisation must not eat the text
    val kept = arabicLetters(fixed).toDouble() / arabicLetters(java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC))
    ck("arabic letters preserved", kept > 0.97, "(kept ${"%.3f".format(kept)})")
    ck("second pass changes nothing", ArabicFix.fix(fixed) == fixed)

    // e. flow: lines joined with a space, whitespace collapsed, one sentence per line
    val flowed = ArabicFix.flow("سطر أول\nسطر ثان. سطر ثالث؟\n\n  سطر رابع!  ")
    ck("flow splits after . ؟ !", flowed.lines().size == 3, "(got: ${flowed.replace("\n", " | ")})")
    ck("flow collapses whitespace", !flowed.contains("  ") && !flowed.contains("\n\n"))
    ck("flow joins wrapped lines with a space", flowed.startsWith("سطر أول سطر ثان."), "(got: ${flowed.take(30)})")

    // the unreadable page: detected, and not confused with real text
    ck("garbage page detected", ArabicFix.looksUnreadable(garbage))
    ck("real story text is readable", !ArabicFix.looksUnreadable(raw))
    ck("clean arabic is readable", !ArabicFix.looksUnreadable("وصلت إلى المكتبة، وقرأت صفحتين. ثم قالت: «هذا كتاب جيد»."))
    ck("empty page is not garbage", !ArabicFix.looksUnreadable(""))

    // a clean sentence is left alone
    val clean = "وصلت إلى المكتبة، وقرأت صفحتين. ثم قالت: «هذا كتاب جيد»."
    ck("clean text unchanged", ArabicFix.fix(clean) == clean, "(got: ${ArabicFix.fix(clean)})")
    ck("latin and digits kept", ArabicFix.fix("الإصدار 2026 من Android").let { it.contains("2026") && it.contains("Android") })

    println("$checks checks, $failures failed")
    if (failures > 0) kotlin.system.exitProcess(1)
}
