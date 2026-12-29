// Pause/resume and voice choice as arithmetic, so the two device defects of 2026-12-05 are proved by a
// test instead of by a phone: (a) reloading a chapter that the OCR just filled must keep the sentence,
// (b) resuming a paused sentence must continue from the word it stopped in, not from its first letter.
// No Android, no device.

import com.iamahmedgamal.reader.player.Reload
import com.iamahmedgamal.reader.player.Restart
import com.iamahmedgamal.reader.player.SpeedChoice
import com.iamahmedgamal.reader.player.Resume
import com.iamahmedgamal.reader.player.UtteranceWatch
import com.iamahmedgamal.reader.player.VoicePick

var bad = 0
fun ck(name: String, c: Boolean, extra: String = "") { if (c) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ } }

fun main() {
    val s = "الجار أغلق الباب بهدوء وعاد إلى كرسيه"

    // ---- (b) word-level resume ----
    val aghlaq = s.indexOf("أغلق")
    ck("no offset reads the whole sentence", Resume.startOf(s, 0) == 0)
    ck("pause inside a word repeats that word", Resume.startOf(s, aghlaq + 2) == aghlaq, "start=${Resume.startOf(s, aghlaq + 2)} want=$aghlaq")
    ck("pause at a word start repeats it", Resume.startOf(s, aghlaq) == aghlaq)
    val bab = s.indexOf("الباب")
    ck("pause at the space before a word starts that word", Resume.startOf(s, bab - 1) == bab, "start=${Resume.startOf(s, bab - 1)}")
    ck("pause in the first word starts at the beginning", Resume.startOf(s, 2) == 0)
    ck("pause at the end reads the sentence again", Resume.startOf(s, s.length) == 0)
    ck("offset past the end reads the sentence again", Resume.startOf(s, s.length + 9) == 0)
    ck("single word sentence always starts at 0", Resume.startOf("الباب", 2) == 0)
    ck("whitespace runs are skipped", Resume.startOf("a  b  c", 4) == 6, "start=${Resume.startOf("a  b  c", 4)}")
    val from = Resume.startOf(s, aghlaq + 3)
    ck("the remainder starts with the word he was in", s.substring(from).startsWith("أغلق"), s.substring(from).take(12))
    ck("the remainder is shorter than the sentence", s.substring(from).length < s.length)

    // ---- (c) paused time is not speaking time (found reading the playback path, 2026-12-05 15:46) ----
    // The resume estimate took wall-clock time since the utterance started. On an engine that never reports
    // a character position, pausing mid-sentence and coming back later made the estimate large, so the
    // sentence resumed near its end and the rest of it was never read. Time now counts only while the voice
    // is actually running.
    ck("speaking time adds only while the voice runs", Resume.speakingMs(0L, 1_000L, 6_000L) == 5_000L)
    ck("a stopped clock adds nothing", Resume.speakingMs(4_000L, 0L, 9_999_999L) == 4_000L)
    ck("an already folded amount is kept", Resume.speakingMs(3_000L, 1_000L, 3_000L) == 5_000L)
    ck("a clock that went backwards does not subtract", Resume.speakingMs(2_000L, 9_000L, 1_000L) == 2_000L)
    ck("a clock that never started leaves the fold alone", Resume.speakingMs(0L, 0L, 3_600_000L) == 0L)
    val pausedHour = Resume.speakingMs(1_000L, 0L, 3_600_000L)
    ck("an hour paused is one second spoken", pausedHour == 1_000L, "got=$pausedHour")
    val resumedAfterPause = Resume.estimateOffset(s, pausedHour, 1f)
    val resumedAfterHour = Resume.estimateOffset(s, 3_600_000L, 1f)
    ck("a sentence paused for an hour does not resume at its end",
        resumedAfterPause < resumedAfterHour, "paused=$resumedAfterPause hour=$resumedAfterHour")
    ck("a sentence paused for an hour resumes near where it stopped",
        resumedAfterPause <= s.length / 3, "offset=$resumedAfterPause of ${s.length}")

    // ---- (a) reload after OCR keeps the place ----
    ck("OCR reload keeps the sentence he was on", Reload.sentenceAfterOcr(5, 40) == 5)
    ck("OCR reload at the last sentence keeps it", Reload.sentenceAfterOcr(39, 40) == 39)
    ck("OCR reload clamps when the text has fewer sentences", Reload.sentenceAfterOcr(50, 40) == 39)
    ck("OCR reload of an empty chapter starts at 0", Reload.sentenceAfterOcr(3, 0) == 0)
    ck("OCR reload never returns a negative index", Reload.sentenceAfterOcr(-4, 12) == 0)
    ck("OCR reload of the first sentence stays at 0", Reload.sentenceAfterOcr(0, 12) == 0)

    // a 645-page scan: 81 placeholder blocks, then the first OCR batch replaces them with one chapter
    val placeholders = (0 until 81).map { it * 8 }
    ck("placeholder chapter ahead of the reader keeps the page when the real list lands",
        Reload.chapterAfterOcr(40, placeholders, listOf(0, 12, 40, 96)) == 3)
    ck("placeholder chapter 0 lands on the first real chapter",
        Reload.chapterAfterOcr(0, placeholders, listOf(0, 12, 40)) == 0)
    ck("a chapter that is still in range is left alone",
        Reload.chapterAfterOcr(2, placeholders, placeholders) == 2)
    // A chapter index can still be valid even when it now points to the wrong physical page.
    ck("in-range placeholder follows its physical page after headings split chapters",
        Reload.chapterAfterOcr(2, listOf(1, 9, 17, 25), listOf(1, 4, 12, 17)) == 3)
    ck("in-range chapter maps backward when earlier headings are merged",
        Reload.chapterAfterOcr(2, listOf(1, 5, 9, 17), listOf(1, 9, 17, 25)) == 1)
    ck("unknown page map preserves an existing valid index",
        Reload.chapterAfterOcr(2, listOf(0, 0, 0), listOf(1, 9, 17)) == 2)
    ck("chapter starts without page evidence cannot override a known physical start",
        Reload.chapterAtPage(19L, listOf(1, 9, 17, 0)) == 2)
    ck("page earlier than the first known start stays on first chapter",
        Reload.chapterAtPage(1L, listOf(4, 12)) == 0)
    ck("placeholder page is one-based", Reload.placeholderPage(2, 8) == 17L)
    ck("corrupt huge saved chapter never allocates or overflows",
        Reload.placeholderPage(Int.MAX_VALUE, 8) == 17179869177L &&
        Reload.chapterAtPage(Reload.placeholderPage(Int.MAX_VALUE, 8), listOf(1, 9, 17)) == 2)
    ck("no new chapter has reached the page yet falls back to the first chapter",
        Reload.chapterAfterOcr(40, placeholders, listOf(0)) == 0)
    ck("an empty new list cannot index past the end", Reload.chapterAfterOcr(40, placeholders, emptyList()) == 0)
    ck("a page past the last new chapter start takes the last chapter",
        Reload.chapterAfterOcr(80, placeholders, listOf(0, 12, 40)) == 2)
    // the defect itself: whatever the old position was, a reload must not answer 0 for it
    ck("no reload of a mid-chapter position answers 0",
        (1..30).none { Reload.sentenceAfterOcr(it, 40) == 0 }, "positions 1..30")

    // ---- voice choice on first run ----
    val googleArXa = VoicePick.Candidate(VoicePick.GOOGLE_ENGINE, "ar-xa-x-arc-local", "ar-XA")
    val googleArEg = VoicePick.Candidate(VoicePick.GOOGLE_ENGINE, "ar-eg-x-egr-local", "ar-EG")
    val samsungAr = VoicePick.Candidate("com.samsung.SMT", "ar-eg-samsung", "ar-EG")
    val samsungEn = VoicePick.Candidate("com.samsung.SMT", "en-us-samsung", "en-US")
    val all = listOf(samsungAr, samsungEn, googleArXa)
    val genericAr = VoicePick.Candidate("com.samsung.SMT", "ar-generic", "ar")
    // one engine, the phone's own (2026-12-05 decision): the locale ranks the voice, not the vendor
    ck("Egyptian Arabic wins over another variant", VoicePick.best(listOf(googleArXa, googleArEg), null) == googleArEg.name)
    ck("Egyptian Arabic wins even when it comes from another engine", VoicePick.best(listOf(googleArXa, samsungAr), null) == samsungAr.name)
    ck("any Arabic is used when there is no Egyptian voice", VoicePick.best(listOf(googleArXa, samsungEn), null) == googleArXa.name)
    ck("the generic Arabic voice beats a regional one that is not Egyptian", VoicePick.best(listOf(googleArXa, genericAr), null) == genericAr.name)
    ck("no Arabic voice means no choice", VoicePick.best(listOf(samsungEn), null) == null)
    ck("a saved voice wins", VoicePick.best(all, samsungAr.name) == samsungAr.name)
    ck("a saved voice that is gone falls back to the best", VoicePick.best(all, "deleted-voice") == samsungAr.name)
    ck("empty saved value is ignored", VoicePick.best(all, "  ") == samsungAr.name)

    // engines that never report a position: a speed change must not start the sentence over
    ck("no time spent means no estimate", Resume.estimateOffset(s, 0L, 1f) == 0)
    ck("an empty sentence has no estimate", Resume.estimateOffset("", 5000L, 1f) == 0)
    ck("a few seconds in is a real offset, not zero",
        Resume.estimateOffset(s.repeat(4), 3000L, 1f) > 0)
    ck("faster speech means further in for the same time",
        Resume.estimateOffset(s.repeat(4), 3000L, 2f) > Resume.estimateOffset(s.repeat(4), 3000L, 1f))
    ck("the estimate never runs off the end of the sentence",
        Resume.estimateOffset(s, 60_000L, 2.5f) <= s.length * 9 / 10)
    ck("the estimate under-shoots rather than over-shoots",
        Resume.estimateOffset(s.repeat(4), 3000L, 1f) < s.repeat(4).length)

    // an utterance that answers nothing must not freeze the book (UtteranceWatch): a first silence
    // re-issues the sentence, a second one skips it, and a started sentence that never reports done
    // is moved past on a longer deadline
    ck("a silent utterance is issued once more", UtteranceWatch.silent(false) == UtteranceWatch.Action.REISSUE)
    ck("a second silence skips the sentence", UtteranceWatch.silent(true) == UtteranceWatch.Action.ADVANCE)
    ck("the start deadline is never instant", UtteranceWatch.startTimeoutMs(0, 1f) >= 4_000L)
    ck("the start deadline is capped", UtteranceWatch.startTimeoutMs(10_000, 1f) <= 30_000L)
    ck("a longer sentence gets a longer deadline",
        UtteranceWatch.startTimeoutMs(300, 1f) > UtteranceWatch.startTimeoutMs(20, 1f))
    ck("a faster rate shortens the deadline",
        UtteranceWatch.startTimeoutMs(200, 2f) < UtteranceWatch.startTimeoutMs(200, 1f))
    ck("a zero or broken rate does not divide by zero",
        UtteranceWatch.startTimeoutMs(100, 0f) in 4_000L..30_000L && UtteranceWatch.startTimeoutMs(100, Float.NaN) in 4_000L..30_000L)
    ck("the done deadline is longer than the start deadline",
        UtteranceWatch.doneTimeoutMs(100, 1f) > UtteranceWatch.startTimeoutMs(100, 1f))
    ck("the done deadline is capped", UtteranceWatch.doneTimeoutMs(10_000, 0.5f) <= 90_000L)

    // a restart after the system killed the process (Restart): it resumes only what was actually reading,
    // and it does not fight a phone that kills it again straight away
    ck("a kill while reading resumes", Restart.decide(true, true, 0L, 1_000_000L))
    ck("a kill while paused stays stopped", !Restart.decide(false, true, 0L, 1_000_000L))
    ck("nothing saved stays stopped", !Restart.decide(true, false, 0L, 1_000_000L))
    ck("a second kill within a minute stays stopped",
        !Restart.decide(true, true, 1_000_000L, 1_030_000L))
    ck("a kill a minute later may resume again",
        Restart.decide(true, true, 1_000_000L, 1_060_000L))
    ck("a clock that went backwards does not resume in a loop",
        !Restart.decide(true, true, 2_000_000L, 1_000_000L))

    // the one speed chip (SpeedChoice): Arabic-Indic digits, Arabic decimal separator, the sign last
    ck("normal speed reads as one", SpeedChoice.label(1f) == "1×")
    ck("a half step keeps its decimal", SpeedChoice.label(1.5f) == "1.5×")
    ck("two decimals stay when they are real", SpeedChoice.label(1.75f) == "1.75×")
    ck("below one keeps the leading zero", SpeedChoice.label(0.7f) == "0.7×")
    ck("the picker offers normal speed", SpeedChoice.ALL.contains(1f))
    ck("the picker is sorted", SpeedChoice.ALL == SpeedChoice.ALL.sorted())

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
}
