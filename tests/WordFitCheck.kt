import com.iamahmedgamal.reader.ui.WordFit

/**
 * Cutting a long line at a space instead of at a character.
 *
 * The measure here is arithmetic on purpose: the rule being checked is where the cut lands, not how wide a
 * particular font is. A character is 10px, the line is 300px, so a cut is easy to reason about by hand.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val measure: (String) -> Float = { s -> s.length * 10f }
    val line = 300f
    fun fits(s: String) = measure(s) <= line

    // everything fits: nothing is touched, not even the marker
    val short = "زقاق المدق"
    val s1 = WordFit.fit(short, ::fits)
    ck("a short title is left exactly as it is", s1.text == short && s1.cutAt == short.length, s1.text)

    // a long title: the cut lands on a space, and the character after the kept prefix is that space
    val long = "أيام مع الباشا في القرية الصغيرة عند النهر"
    val s2 = WordFit.fit(long, ::fits)
    ck("a long title is cut", s2.text.length < long.length && s2.text.endsWith(WordFit.MARK), s2.text)
    ck("the marker is the last character and only one", s2.text.count { it == WordFit.MARK[0] } == 1)
    ck("the kept part is whole words of the original",
        s2.text.dropLast(1) == long.take(s2.cutAt), "'${s2.text.dropLast(1)}' vs '${long.take(s2.cutAt)}'")
    ck("the cut is a space boundary, never inside a word", long[s2.cutAt] == ' ', "cutAt ${s2.cutAt} -> '${long[s2.cutAt]}'")
    ck("nothing is drawn that was not in the title", long.startsWith(s2.text.dropLast(1)))

    // it is the LONGEST cut that fits: one more word would not have
    val words = long.split(' ')
    val nextWord = words[s2.text.dropLast(1).split(' ').size]
    val oneMore = long.take(s2.cutAt) + " " + nextWord + WordFit.MARK
    ck("one more word would not have fitted", !fits(oneMore), "'$oneMore' is ${measure(oneMore)}px")

    // a single word wider than the line: the marker alone, because half a word is the defect
    val giant = "كلمةطويلةجداماينفعش".repeat(3)
    val s3 = WordFit.fit(giant, ::fits)
    ck("a word wider than the line leaves the marker alone", s3.text == WordFit.MARK && s3.cutAt == 0, s3.text)

    // empty stays empty
    ck("an empty title stays empty", WordFit.fit("", ::fits) == WordFit.Cut("", 0))

    // the boundary: 30 characters is exactly the 300px line, so it must not be cut at all
    val exact = "أ".repeat(30)
    val s4 = WordFit.fit(exact, ::fits)
    ck("a title that lands exactly on the width is not cut", s4.text == exact && s4.cutAt == 30, "'${s4.text}'")

    // two lines in a shelf cell: the answer comes from the caller, and a two-line fit keeps more words
    fun fits2(s: String) = measure(s) <= line * 2
    val s5 = WordFit.fit(long, ::fits2)
    ck("a two-line fit keeps more than a one-line fit", s5.cutAt > s2.cutAt, "${s2.cutAt} -> ${s5.cutAt}")

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
