import com.iamahmedgamal.reader.player.NotificationText

/**
 * The notification's "where he is" line. Two rules: a place is said in words, never as two slashed
 * fractions that bidi can draw backwards, and an impossible place says nothing instead of guessing.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val f: (Int, Int, Int, Int) -> String = { c, cn, s, sn -> "chapter $c of $cn, sentence $s of $sn" }

    ck("a real place is said with both counts", NotificationText.where(2, 12, 44, 120, f) ==
        "chapter 3 of 12, sentence 45 of 120")
    ck("the first sentence is 1, not 0", NotificationText.where(0, 3, 0, 9, f) ==
        "chapter 1 of 3, sentence 1 of 9")
    ck("no chapters means nothing", NotificationText.where(0, 0, 0, 9, f) == null)
    ck("no sentences means nothing", NotificationText.where(0, 3, 0, 0, f) == null)
    ck("a chapter past the end means nothing", NotificationText.where(3, 3, 0, 9, f) == null)
    ck("a negative chapter means nothing", NotificationText.where(-1, 3, 0, 9, f) == null)
    ck("a sentence past the end means nothing", NotificationText.where(0, 3, 9, 9, f) == null)

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
