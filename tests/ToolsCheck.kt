import com.iamahmedgamal.reader.tools.TextTools
import com.iamahmedgamal.reader.data.Sizes
import com.iamahmedgamal.reader.data.ReplacementRules

/** Pure Arabic text tools: tashkeel, letters, digits, number words, Hijri calendar. */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    // ---- tashkeel
    ck("tashkeel stripped", TextTools.removeTashkeel("بِسْمِ اللَّهِ الرَّحْمَٰنِ") == "بسم الله الرحمٰن".replace("ٰ", ""))
    ck("plain text untouched", TextTools.removeTashkeel("قال الرجل إنه ذهب") == "قال الرجل إنه ذهب")
    ck("tatweel kept by default", TextTools.removeTashkeel("يســـكت") == "يســـكت")
    ck("tatweel stripped on request", TextTools.removeTashkeel("يســـكت", andTatweel = true) == "يسكت")
    ck("superscript alef stripped", TextTools.removeTashkeel("هَٰذَا") == "هذا")

    // ---- letters
    ck("alef family folded", TextTools.normalizeLetters("أحمد إبراهيم آمن ٱلله") == "احمد ابراهيم امن الله")
    ck("alef maqsura to yaa", TextTools.normalizeLetters("على موسى فتى") == "علي موسي فتي")
    ck("taa marbuta kept", TextTools.normalizeLetters("مدرسة جميلة") == "مدرسة جميلة")

    // ---- digits
    ck("to eastern", TextTools.digitsToEastern("سنة 2024 م") == "سنة ٢٠٢٤ م")
    ck("to western", TextTools.digitsToWestern("صفحة ٤٨") == "صفحة 48")
    ck("persian digits to western", TextTools.digitsToWestern("۱۴۴۶") == "1446")
    ck("round trip digits", TextTools.digitsToWestern(TextTools.digitsToEastern("0123456789")) == "0123456789")

    // ---- number words
    ck("zero", TextTools.numberToWords(0) == "صفر")
    ck("small", TextTools.numberToWords(7) == "سبعة")
    ck("compound", TextTools.numberToWords(2024) == "ألفان وأربعة وعشرون")
    ck("million", TextTools.numberToWords(1000000) == "مليون")

    // ---- hijri
    val epoch = TextTools.hijriToGregorian(1, 1, 1)
    ck("epoch is July 622", epoch.y == 622 && epoch.m == 7 && epoch.d == 19, "$epoch")
    var rt = 0; var rtTotal = 0
    var y = 1900
    while (y <= 2100) {
        for (m in listOf(1, 6, 12)) for (d in listOf(1, 15, 28)) {
            rtTotal++
            val h = TextTools.gregorianToHijri(y, m, d)
            val g = TextTools.hijriToGregorian(h.y, h.m, h.d)
            if (g.y == y && g.m == m && g.d == d) rt++
        }
        y += 7
    }
    ck("gregorian round trip", rt == rtTotal, "$rt/$rtTotal")
    var hr = 0; var hrTotal = 0
    var hy = 1300
    while (hy <= 1500) {
        for (m in 1..12) for (d in listOf(1, 12, 25)) {
            hrTotal++
            val g = TextTools.hijriToGregorian(hy, m, d)
            val h = TextTools.gregorianToHijri(g.y, g.m, g.d)
            if (h.y == hy && h.m == m && h.d == d) hr++
        }
        hy += 9
    }
    ck("hijri round trip", hr == hrTotal, "$hr/$hrTotal")
    val today = TextTools.gregorianToHijri(2026, 12, 4)
    ck("dec 2026 is 1448", today.y == 1448, "$today")

    // ---- scan size on the library row
    ck("0 bytes reads as 0 KB", Sizes.text(0) == "0 KB", Sizes.text(0))
    ck("a missing scan reads as 0 KB", Sizes.text(-1) == "0 KB", Sizes.text(-1))
    ck("999 KB stays in KB", Sizes.text(1022976) == "999 KB", Sizes.text(1022976))
    ck("just under a megabyte rounds up to 1024 KB", Sizes.text(1048575) == "1024 KB", Sizes.text(1048575))
    ck("the 120-page scan reads as 5.3 MB", Sizes.text(5557452) == "5.3 MB", Sizes.text(5557452))
    ck("exactly 10 MB loses the decimal", Sizes.text(10485760) == "10 MB", Sizes.text(10485760))
    ck("87 MB reads as 87 MB", Sizes.text(91226112) == "87 MB", Sizes.text(91226112))
    ck("a 645-page scan reads as about 28 MB", Sizes.text(29360128) == "28 MB", Sizes.text(29360128))

    // ---- user replacement rules, the pure half the harnesses and the phone share
    val rules = ReplacementRules.parse("# comment\n\nأحمد=>Ahmed\n(ج)=>جيم\n\n")
    ck("replacement rules skip comments and blank lines", rules.size == 2, "${rules.size}")
    ck("a rule replaces the whole word", ReplacementRules.apply(rules, "قال أحمد كده") == "قال Ahmed كده")
    ck("a rule does not fire inside a word", ReplacementRules.apply(rules, "أحمدي") == "أحمدي")
    ck("regex characters in a rule are literal", ReplacementRules.apply(rules, "بين (ج) هنا") == "بين جيم هنا")
    ck("no rules leaves the sentence alone", ReplacementRules.apply(emptyList(), "زي ما هو") == "زي ما هو")

    println(if (failed == 0) "ALL PASS" else "$failed FAILED")
    if (failed > 0) kotlin.system.exitProcess(1)
}
