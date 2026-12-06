import com.iamahmedgamal.reader.player.WordHighlight
import com.iamahmedgamal.reader.player.WordTimings

/**
 * Timings for audio the engine returns without any. The estimate is proportional to phoneme counts and
 * then moved onto real silences; these checks pin both halves with a waveform whose silences are known.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val rate = 22050
    val quiet = (rate * 0.02).toInt()
    val loud = (rate * 0.30).toInt()
    val pcm = ShortArray(loud + quiet + loud + quiet + loud) { i ->
        val inGap = (i >= loud && i < loud + quiet) || (i >= 2 * loud + quiet && i < 2 * loud + 2 * quiet)
        if (inGap) 0 else (if (i % 2 == 0) 12000 else -12000).toShort()
    }
    val words = WordTimings.estimate("أيام مع الباشا", pcm, rate)
    ck("every word gets a timing", words.size == 3, words.size.toString())
    ck("the first word starts at zero", words.first().startMs == 0)
    ck("the last word ends at the end of the audio",
        words.last().endMs == pcm.size * 1000 / rate, words.last().endMs.toString())
    ck("timings never go backwards", words.zipWithNext().all { p -> p.first.endMs <= p.second.startMs })
    ck("no word is empty", words.all { it.endMs >= it.startMs })
    ck("a boundary lands on real silence, not in the middle of speech", run {
        val b = words[0].endMs * rate / 1000
        (b >= loud - rate / 50 && b <= loud + quiet + rate / 50) ||
            (b >= 2 * loud + quiet - rate / 50 && b <= 2 * loud + 2 * quiet + rate / 50)
    }, words[0].endMs.toString())
    ck("no audio means no timings", WordTimings.estimate("أيام", ShortArray(0), rate).isEmpty())
    ck("no text means no timings", WordTimings.estimate("  ", pcm, rate).isEmpty())
    ck("a silent waveform leaves the estimate alone", run {
        val flat = WordTimings.estimate("أيام مع", ShortArray(rate) { 0 }, rate)
        flat.size == 2 && flat.last().endMs == 1000
    })
    ck("the words come back in the sentence's order",
        WordTimings.estimate("أيام مع الباشا", pcm, rate).map { it.text } == listOf("أيام", "مع", "الباشا"))
    // the engine's word number belongs to the text we handed it, and that is not always the page's text
    ck("the same sentence has the same word count", WordHighlight.alignsWithPage("قرأ الكتاب", "قرأ الكتاب"))
    ck("a number becomes one word, so the word count still lines up",
        WordHighlight.alignsWithPage("قرأ 3 كتب", "قرأ ثلاثة كتب"))
    ck("a replacement that rewrites a phrase changes the count",
        WordHighlight.alignsWithPage("صلى الله عليه وسلم", "ﷺ").not())
    ck("punctuation is not a word", WordHighlight.words("قرأ، الكتاب.") == 2)
    ck("digits count as a word", WordHighlight.words("صفحة 20") == 2)
    ck("an empty string has no words", WordHighlight.words("") == 0)

    // ---- the timings file the bundled voice writes beside a rendered sentence must parse back exactly:
    // a file that does not parse is a mark that never moves, and nothing on a phone says so
    val twoSec = ShortArray(rate * 2) { if (it % 2000 < 1000) 0 else 3000 }
    val est = WordTimings.estimate("ثم جاء الصباح", twoSec, rate)
    val back = WordTimings.parse(WordTimings.toJson(est))
    ck("timings round-trip through the written file", back != null && back!!.size == est.size)
    ck("round-trip keeps the words", back?.map { it.text } == est.map { it.text })
    ck("round-trip keeps the times", back?.map { it.startMs to it.endMs } == est.map { it.startMs to it.endMs })
    val quoted = WordTimings.parse(WordTimings.toJson(listOf(WordTimings.Word("a\"b\\c", 0, 10))))
    ck("a quote and a backslash do not break the file", quoted?.firstOrNull()?.text == "a\"b\\c")

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
