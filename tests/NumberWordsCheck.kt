import com.iamahmedgamal.reader.extract.NumberWords

/**
 * Numbers become words without taking the rest of the sentence with them.
 *
 * The bug this exists for: the number pattern used to match the space after a digit, so "9 ديسمبر"
 * came out "تسعةديسمبر" and "بـ10 جنيه" came out "بـعشرةجنيه". The reader said them as one word and the
 * ASR of the render heard noise where the number was. Every case here is a place a book puts a number.
 */
var failed = 0
fun ck(name: String, got: String, want: String) {
    if (got == want) println("PASS $name")
    else { println("FAIL $name: got «$got» want «$want»"); failed++ }
}

fun main() {
    // the paragraph that found it
    ck("date and year",
        NumberWords.apply("النهاردة 9 ديسمبر 2026."),
        "النهاردة تسعة ديسمبر ألفان وستة وعشرون.")
    ck("number before a noun",
        NumberWords.apply("المشوار بياخد 45 دقيقة من الجيزة."),
        "المشوار بياخد خمسة وأربعون دقيقة من الجيزة.")
    ck("baa before a number",
        NumberWords.apply("والتذكرة بـ10 جنيه."),
        "والتذكرة بعشرة جنيه.")

    // the edges
    ck("number at the start", NumberWords.apply("45 دقيقة تكفي."), "خمسة وأربعون دقيقة تكفي.")
    ck("number at the end", NumberWords.apply("المشوار 45"), "المشوار خمسة وأربعون")
    ck("number before punctuation", NumberWords.apply("دفع 45."), "دفع خمسة وأربعون.")
    ck("number in parentheses", NumberWords.apply("(45)"), "(خمسة وأربعون)")
    ck("number alone", NumberWords.apply("45"), "خمسة وأربعون")
    ck("year alone", NumberWords.apply("2026"), "ألفان وستة وعشرون")
    ck("percent", NumberWords.apply("نسبة 50%"), "نسبة خمسون بالمائة")
    ck("percent with a space", NumberWords.apply("نسبة 50 %"), "نسبة خمسون بالمائة")
    ck("arabic-indic digits", NumberWords.apply("٩ ديسمبر"), "تسعة ديسمبر")
    ck("decimal", NumberWords.apply("2.5 كيلو"), "اثنان فاصلة خمسة كيلو")
    ck("no double space", NumberWords.apply("في 3  أيام"), "في ثلاثة  أيام")
    ck("nothing to spell", NumberWords.apply("محمود عبد الرحمن"), "محمود عبد الرحمن")

    println(if (failed == 0) "ALL PASS" else "$failed FAILED")
    if (failed > 0) kotlin.system.exitProcess(1)
}
