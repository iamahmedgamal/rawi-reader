import com.iamahmedgamal.reader.player.VoiceGuard

/**
 * The rule that stops Arabic being read by an English voice. Each state is a real way a phone can
 * answer: no Arabic at all, data missing, a success code with the wrong locale selected, and a voice
 * that reports success and produces nothing.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    ck("a real Arabic voice is OK", VoiceGuard.fromLanguage(0, "ar") == VoiceGuard.State.OK)
    ck("an Egyptian Arabic voice is OK", VoiceGuard.fromLanguage(2, "ar") == VoiceGuard.State.OK)
    ck("LANG_NOT_SUPPORTED is no Arabic at all",
        VoiceGuard.fromLanguage(-2, "ar") == VoiceGuard.State.NO_ARABIC)
    ck("LANG_MISSING_DATA is its own state, with its own fix",
        VoiceGuard.fromLanguage(-1, "ar") == VoiceGuard.State.MISSING_DATA)
    ck("a success code with an English voice selected is refused",
        VoiceGuard.fromLanguage(0, "en") == VoiceGuard.State.WRONG_LOCALE)
    ck("no voice object at all is refused", VoiceGuard.fromLanguage(0, null) == VoiceGuard.State.WRONG_LOCALE)
    ck("every non-OK state blocks reading Arabic",
        VoiceGuard.State.entries.filter { it != VoiceGuard.State.OK }.all { VoiceGuard.blocksReading(it) })
    ck("OK does not block", VoiceGuard.blocksReading(VoiceGuard.State.OK).not())
    ck("a probe that produced almost nothing is a broken voice",
        VoiceGuard.afterProbe(VoiceGuard.State.OK, 200) == VoiceGuard.State.BROKEN_PROBE)
    ck("a probe with real audio in it passes",
        VoiceGuard.afterProbe(VoiceGuard.State.OK, 44_100) == VoiceGuard.State.OK)
    ck("the probe cannot rescue a voice that was already refused",
        VoiceGuard.afterProbe(VoiceGuard.State.WRONG_LOCALE, 44_100) == VoiceGuard.State.WRONG_LOCALE)
    ck("an empty probe file is broken", VoiceGuard.afterProbe(VoiceGuard.State.OK, 0) == VoiceGuard.State.BROKEN_PROBE)
    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
