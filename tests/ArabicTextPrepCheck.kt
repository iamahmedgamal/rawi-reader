/* Plain Kotlin checks for ArabicTextPrep. Run: kotlinc ArabicTextPrep.kt ArabicTextPrepCheck.kt -include-runtime -d p.jar && java -jar p.jar */
import com.iamahmedgamal.reader.voice.ArabicTextPrep

private var checks = 0
private var failures = 0
private fun ck(name: String, actual: String, expected: String) {
    checks++
    if (actual != expected) { failures++; println("FAIL $name\n  expected: $expected\n  actual:   $actual") }
}
private fun ck(name: String, ok: Boolean) {
    checks++
    if (!ok) { failures++; println("FAIL $name") }
}

fun main() {
    val p = ArabicTextPrep::prepare

    // the waqf rule: a stop drops the final case vowel, a continuing word keeps it
    ck("stop drops the case vowel", p("\u0627\u0644\u0628\u0627\u0628\u064F \u0645\u0641\u062A\u0648\u062D\u064C."), "\u0627\u0644\u0628\u0627\u0628\u064F \u0645\u0641\u062A\u0648\u062D.")
    ck("mid-sentence word keeps its vowel", p("\u0627\u0644\u0628\u0627\u0628\u064F \u0645\u0641\u062A\u0648\u062D\u064C \u0648\u0627\u0644\u0646\u0627\u0633\u064F."), "\u0627\u0644\u0628\u0627\u0628\u064F \u0645\u0641\u062A\u0648\u062D\u064C \u0648\u0627\u0644\u0646\u0627\u0633.")
    ck("an utterance end with no punctuation is still a stop", p("\u0645\u0641\u062A\u0648\u062D\u064C"), "\u0645\u0641\u062A\u0648\u062D")
    ck("question mark is a stop", p("\u0647\u0644 \u0630\u0647\u0628\u062A\u064E\u061F"), "\u0647\u0644 \u0630\u0647\u0628\u062A\u061F")
    ck("shadda keeps its vowel", p("\u0645\u064E\u062F\u0651\u064E."), "\u0645\u064E\u062F\u0651\u064E.")

    // idempotent: a second pass changes nothing
    val once = p("\u0627\u0644\u0628\u0627\u0628\u064F \u0645\u0641\u062A\u0648\u062D\u064C. \u0648\u0635\u0644\u062A\u0652 \u0625\u0644\u0649 \u0627\u0644\u0645\u0643\u062A\u0628\u0629\u0650.")
    ck("second pass changes nothing", p(once), once)

    // Latin, digits and links are not ours
    ck("latin untouched", p("Android \u0646\u0638\u0627\u0645."), "Android \u0646\u0638\u0627\u0645.")
    ck("digits untouched", p("2026 \u0639\u0627\u0645."), "2026 \u0639\u0627\u0645.")
    ck("url untouched", p("https://example.com/a.b \u0631\u0627\u0628\u0637."), "https://example.com/a.b \u0631\u0627\u0628\u0637.")
    ck("email untouched", p("ahmed@example.com \u0628\u0631\u064A\u062F."), "ahmed@example.com \u0628\u0631\u064A\u062F.")
    ck("mixed token untouched", p("\u0627\u0644\u0645\u0644\u0641.pdf \u062C\u0627\u0647\u0632."), "\u0627\u0644\u0645\u0644\u0641.pdf \u062C\u0627\u0647\u0632.")

    // undiacritised text is left exactly as it is: this module adds nothing
    val plain = "\u0648\u0635\u0644\u062A \u0625\u0644\u0649 \u0627\u0644\u0645\u0643\u062A\u0628\u0629."
    ck("plain text unchanged", p(plain), plain)

    println("$checks checks, $failures failed")
    if (failures > 0) kotlin.system.exitProcess(1)
}
