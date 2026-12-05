import com.iamahmedgamal.reader.extract.DialogueCues
import com.iamahmedgamal.reader.player.VoiceCast

/**
 * The multi-voice split: which part of a sentence is narration, which is a quoted line, and which voice
 * speaks it. Two rules matter most - the segments must cover the sentence with no gaps (or words get lost),
 * and an unknown speaker must never be guessed into a character voice.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val plain = "وكان يجلس كل مساء على المقعد"
    val narration = VoiceCast.segments(plain)
    ck("narration with no quotes is one segment", narration.size == 1)
    ck("and it covers the whole sentence", narration[0].start == 0 && narration[0].end == plain.length)
    ck("and it is not a quote", !narration[0].quoted)

    val mixed = "قالت مريم: «لن أذهب اليوم» ثم خرجت"
    val seg = VoiceCast.segments(mixed)
    ck("a quoted line splits the sentence", seg.size >= 2)
    ck("the segments cover it with no gaps", seg.zipWithNext().all { (a, b) -> a.end == b.start } && seg.first().start == 0 && seg.last().end == mixed.length)
    ck("the quote is marked as a quote", seg.any { it.quoted })
    ck("the woman's line is a woman's line", seg.any { it.quoted && it.speaker == DialogueCues.Gender.FEMALE })

    ck("no quotes needs no cast", !VoiceCast.needsCast("وكان يجلس", "m", "f"))
    ck("a known woman's line needs a cast", VoiceCast.needsCast(mixed, "m", "f"))

    // the cast rule itself
    ck("a woman's line goes to the woman's voice", VoiceCast.castFor(DialogueCues.Gender.FEMALE, "narr", "m", "f") == "f")
    ck("a man's line goes to the man's voice", VoiceCast.castFor(DialogueCues.Gender.MALE, "narr", "m", "f") == "m")
    ck("an unknown speaker stays with the narrator", VoiceCast.castFor(DialogueCues.Gender.UNKNOWN, "narr", "m", "f") == "narr")
    ck("no woman's voice means the narrator reads it", VoiceCast.castFor(DialogueCues.Gender.FEMALE, "narr", "m", null) == "narr")
    ck("no narrator means no voice at all", VoiceCast.castFor(DialogueCues.Gender.MALE, null, "m", "f") == null)

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
