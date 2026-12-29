import com.iamahmedgamal.reader.player.BlockStep
import com.iamahmedgamal.reader.player.SpeakRules
import com.iamahmedgamal.reader.player.SpeakStep
import com.iamahmedgamal.reader.player.VoicePrivacy

/**
 * The playback service's decisions, tested without a phone. Each group has at least one check that fails
 * if the rule is collapsed back into the inline `if` it came from, because those inline ifs are exactly
 * where the position bugs lived.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    // ---- what to speak
    ck("the first sentence of a chapter is spoken", SpeakRules.step(0, 5) == SpeakStep.Sentence(0))
    ck("the last sentence of a chapter is spoken", SpeakRules.step(4, 5) == SpeakStep.Sentence(4))
    ck("past the last sentence is the end of the chapter", SpeakRules.step(5, 5) == SpeakStep.ChapterEnd)
    ck("an empty chapter ends immediately", SpeakRules.step(0, 0) == SpeakStep.ChapterEnd)
    ck("a negative index cannot ask for a sentence", SpeakRules.step(-2, 5) == SpeakStep.ChapterEnd)
    ck("mutation guard: no index outside the chapter ever resolves to a sentence",
        (-5..10).none { SpeakRules.step(it, 5).let { s -> s is SpeakStep.Sentence && (s.index < 0 || s.index > 4) } })

    // ---- after an utterance finishes
    ck("after the first sentence comes the second", SpeakRules.afterDone(0, 5) == SpeakStep.Sentence(1))
    ck("after the last sentence the chapter ends", SpeakRules.afterDone(4, 5) == SpeakStep.ChapterEnd)
    ck("after a one-sentence chapter the chapter ends", SpeakRules.afterDone(0, 1) == SpeakStep.ChapterEnd)
    ck("mutation guard: a finished sentence always advances by exactly one",
        (0..20).all { SpeakRules.afterDone(it, 100) == SpeakStep.Sentence(it + 1) })

    // ---- a stale callback must not move the position
    ck("the current generation while playing counts", SpeakRules.acceptDone(7, 7, playing = true))
    ck("a callback from a previous generation is ignored", !SpeakRules.acceptDone(6, 7, playing = true))
    ck("a callback while paused is ignored", !SpeakRules.acceptDone(7, 7, playing = false))
    ck("mutation guard: no stale generation is ever accepted",
        (0..20).none { SpeakRules.acceptDone(it, 21, playing = true) })

    // ---- resuming inside a sentence
    val sentence = "قال الرجل إنه ذهب إلى البيت"
    ck("a pause in this sentence resumes at its word", SpeakRules.resumeOffset(sentence, true, 12) > 0)
    ck("a pause in another sentence starts from the beginning", SpeakRules.resumeOffset(sentence, false, 12) == 0)
    ck("no recorded offset starts from the beginning", SpeakRules.resumeOffset(sentence, true, 0) == 0)
    ck("an offset past the end starts from the beginning", SpeakRules.resumeOffset(sentence, true, sentence.length + 5) == 0)

    // ---- headset next and previous
    ck("next inside a chapter moves one sentence", SpeakRules.nextBlock(1, 5, 0, 3) == BlockStep.Sentence(2))
    ck("next at the last sentence moves to the next chapter", SpeakRules.nextBlock(4, 5, 0, 3) == BlockStep.Chapter(1))
    ck("next at the end of the book stays", SpeakRules.nextBlock(4, 5, 2, 3) == BlockStep.Stay)
    ck("previous inside a chapter moves back one sentence", SpeakRules.prevBlock(2, 0) == BlockStep.Sentence(1))
    ck("previous at the first sentence moves to the previous chapter", SpeakRules.prevBlock(0, 2) == BlockStep.Chapter(1))
    ck("previous at the very beginning stays", SpeakRules.prevBlock(0, 0) == BlockStep.Stay)
    ck("mutation guard: next never skips a sentence inside a chapter",
        (0..8).all { SpeakRules.nextBlock(it, 10, 0, 1) == BlockStep.Sentence(it + 1) })

    // the end of a chapter
    ck("a middle chapter keeps playing", SpeakRules.chapterEnd(true, false) == SpeakRules.ChapterEnd.ADVANCE_PLAY)
    ck("a timer stops it at the seam", SpeakRules.chapterEnd(true, true) == SpeakRules.ChapterEnd.ADVANCE_PAUSE)
    ck("the last chapter is the book ending", SpeakRules.chapterEnd(false, false) == SpeakRules.ChapterEnd.FINISH)
    ck("a stop request does not turn the end into a seam", SpeakRules.chapterEnd(false, true) == SpeakRules.ChapterEnd.FINISH)

    ck("a growing scan is not the end", SpeakRules.chapterEnd(false, false, pendingOcr = true) == SpeakRules.ChapterEnd.WAIT_FOR_OCR)
    ck("a stopped scan is not the end", SpeakRules.chapterEnd(false, false, ocrStopped = true) == SpeakRules.ChapterEnd.OCR_STOPPED)
    ck("a ready next chapter can play even during scanning", SpeakRules.chapterEnd(true, false, pendingOcr = true) == SpeakRules.ChapterEnd.ADVANCE_PLAY)
    ck("current clip completion counts", SpeakRules.acceptsClip(7, 7, 2, 2, true))
    ck("wrong sentence completion is ignored", !SpeakRules.acceptsClip(7, 7, 1, 2, true))
    ck("wrong generation completion is ignored", !SpeakRules.acceptsClip(6, 7, 2, 2, true))
    ck("paused clip completion ignored", !SpeakRules.acceptsClip(7, 7, 2, 2, false))
    ck("expressive neural narration enabled", VoicePrivacy.ONLINE_BOOK_SPEECH)
    ck("local supported platform voice accepted", VoicePrivacy.localPlatformVoice(false, true))
    ck("network platform voice rejected", !VoicePrivacy.localPlatformVoice(true, true))
    ck("wrong language platform voice rejected", !VoicePrivacy.localPlatformVoice(false, false))

    println(if (failed == 0) "ALL PASS" else "$failed FAILED")
    if (failed > 0) kotlin.system.exitProcess(1)
}
