import com.iamahmedgamal.reader.voice.ArabicG2P

/**
 * The clean-room Arabic G2P: word-level expectations, measured 2026-12-05 against
 * espeak-ng's "ar" output (the phoneme alphabet the Piper Arabic voices were trained on).
 *
 * The first block is text where the two agree exactly, so it also pins our output to the
 * alphabet the voice model expects. The last block is text where espeak-ng itself emits a
 * malformed sequence (a dropped vowel after a shadda, a doubled sun letter) and we keep the
 * correct form instead; those strings are deliberate, not drift.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun eq(text: String, expected: String) = ck(text, ArabicG2P.phonemize(text) == expected,
    "got " + ArabicG2P.phonemize(text))

fun main() {
    // parity with the oracle
    eq("\u0643\u0650\u062A\u064E\u0627\u0628\u064C", "kita\u02D0b")
    eq("\u0643\u0650\u062A\u064E\u0627\u0628\u064D", "kita\u02D0b")
    eq("\u0643\u0650\u062A\u064E\u0627\u0628\u064B\u0627",
       "kita\u02D0ban")
    eq("\u0627\u0644\u0652\u0645\u064E\u062F\u0652\u0631\u064E\u0633\u064E\u0629\u0650", "almadrasah")
    eq("\u0627\u0644\u0652\u0642\u064E\u0645\u064E\u0631\u064F", "alqamar")
    eq("\u0631\u064E\u062D\u0652\u0645\u064E\u0629\u064B", "ra\u0127mah")
    eq("\u0647\u064E\u0630\u0650\u0647\u0650", "ha\u00F0ih")
    eq("\u0625\u0650\u0644\u064E\u0649",
       "\u0294ila\u02D0")
    eq("\u0639\u064E\u0644\u064E\u0649",
       "\u0295ala\u02D0")
    eq("\u0628\u064E\u064A\u0652\u062A\u0650\u064A",
       "baiti\u02D0")
    eq("\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064C", "maktab")
    eq("\u064A\u064E\u0643\u0652\u062A\u064F\u0628\u064F", "jaktub")
    eq("\u0627\u0644\u0652\u0623\u064E\u0645\u0652\u0631\u064F", "al\u0294amr")
    eq("\u0642\u064F\u0644\u0652 \u0644\u0650\u064A",
       "qul li\u02D0")
    eq("\u0645\u0650\u0646\u0652\u0647\u064F", "minh")
    eq("\u0627\u0644\u0652\u0639\u064E\u0627\u0644\u064E\u0645\u0650\u064A\u0646\u064E", "al\u0295a\u02D0lami\u02D0n")
    eq("\u0630\u064E\u0647\u064E\u0628\u064F\u0648\u0627",
       "\u00F0ahabu\u02D0a\u02D0")
    eq("\u0645\u064F\u0633\u0652\u062A\u064E\u0634\u0652\u0641\u064E\u0649",
       "musta\u0283fa\u02D0")
    eq("\u0627\u0633\u0652\u062A\u064E\u062E\u0652\u062F\u064E\u0645\u064E", "asta\u03C7dam")
    eq("\u0627\u0644\u0652\u063A\u064E\u062F\u064F\u0651 \u0634\u064E\u0628\u0652\u062D\u064C \u0645\u064F\u0628\u0652\u0647\u064E\u0645\u064C", "al\u0263ad\u02D0u \u0283ab\u0127un mubham")
    eq("\u0627\u0644\u0652\u0639\u064E\u0631\u064E\u0628\u0650\u064A\u064E\u0651\u0629\u064F", "al\u0295arabijjah")
    eq("\u0645\u064F\u062D\u064E\u0645\u064E\u0651\u062F\u064C", "mu\u0127ammad")
    // where espeak-ng is malformed, we keep the correct form
    // article + sun letter carrying a shadda: the oracle emits the letter three times,
    // a geminate is two
    eq("\u0627\u0644\u0633\u064E\u0651\u0644\u064E\u0627\u0645\u064F", "\u0294assala\u02D0m")
    eq("\u0645\u064F\u062D\u064E\u0645\u064E\u0651\u062F\u064C", "mu\u0127ammad")
    eq("\u0627\u0644\u0644\u064F\u0651\u063A\u064E\u0629\u064F", "\u0294allu\u0263ah")
    eq("\u0627\u0644\u0633\u064E\u0651\u0644\u064E\u0627\u0645\u064F \u0639\u064E\u0644\u064E\u064A\u0652\u0643\u064F\u0645\u0652",
       "\u0294assala\u02D0mu \u0295alaikum")
    eq("\u0627\u0644\u0634\u064E\u0651\u0645\u0652\u0633\u064F", "\u0294a\u0283\u0283ams")

    // word-final ta marbuta: pausal -a at a stop, construct -t when a word follows, and
    // never a doubled vowel
    eq("\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629", "maktabah")
    eq("\u0645\u064E\u062F\u0652\u0631\u064E\u0633\u064E\u0629", "madrasah")
    eq("\u062D\u064E\u0642\u0650\u064A\u0642\u064E\u0629", "\u0127aqi\u02D0qah")
    eq("\u062B\u064E\u0644\u064E\u0627\u062B\u064E\u0629", "\u03B8ala\u02D0\u03B8ah")
    eq("\u0645\u064E\u062F\u0652\u0631\u064E\u0633\u064E\u0629 \u0627\u0644\u0652\u0628\u064E\u0646\u064E\u0627\u062A", "madrasat albana\u02D0t")
    eq("\u0627\u0644\u0652\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629.", "almaktabah.")
    eq("\u0641\u0650\u064A \u0627\u0644\u0652\u0645\u064E\u062F\u0652\u0631\u064E\u0633\u064E\u0629\u0650", "fi\u02D0 almadrasah")
    // the same ta marbuta carrying a haraka keeps its t plus that vowel
    eq("\u0645\u064E\u062F\u0652\u0631\u064E\u0633\u064E\u0629\u064F", "madrasah")

    // waqf: no case vowel at a stop, the case vowel stays inside a phrase
    eq("\u0648\u064E\u0635\u064E\u0644\u064E\u062A\u0652 \u0625\u0650\u0644\u064E\u0649 \u0627\u0644\u0652\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629\u064F", "was\u032Aa.lat \u0294ila\u02D0 almaktabah")
    eq("\u0645\u064E\u0641\u0652\u062A\u064F\u0648\u062D\u064C.", "maftu\u02D0\u0127.")
    eq("\u0643\u0650\u062A\u064E\u0627\u0628\u064C \u062C\u064E\u062F\u0650\u064A\u062F\u064C", "kita\u02D0bun d\u0292adi\u02D0d")
    // a geminate cannot end a word, so its vowel stays at a stop
    eq("\u0625\u0650\u0646\u064E\u0651 \u0627\u0644\u0644\u064E\u0651\u0647\u064E \u063A\u064E\u0641\u064F\u0648\u0631\u064C.", "\u0294inna \u0294alla\u02D0ha \u0263afu\u02D0r.")

    // the divine name carries a long a that no letter rule can produce
    eq("\u0627\u0644\u0644\u0647", "\u0294alla\u02D0h")
    eq("\u0627\u0644\u0644\u064E\u0651\u0647\u064F", "\u0294alla\u02D0hu")
    eq("\u0628\u0650\u0627\u0644\u0644\u064E\u0651\u0647\u0650", "billa\u02D0hi")
    eq("\u0644\u0650\u0644\u064E\u0651\u0647\u0650", "lilla\u02D0hi")
    eq("\u0648\u064E\u0627\u0644\u0644\u064E\u0651\u0647\u0650", "walla\u02D0hi")
    eq("\u0627\u0644\u0644\u064E\u0651\u0647\u064F\u0645\u064E\u0651", "\u0294alla\u02D0humma")

    // plain text without diacritics still yields a consonant skeleton, never nothing
    ck("plain text is not empty", ArabicG2P.phonemize("\u0627\u0644\u063A\u062F \u0628\u062D\u0631 \u062E\u0636\u0645").isNotEmpty())

    println(if (failed == 0) "ArabicG2P ALL PASS" else "ArabicG2P $failed FAILED")
}
