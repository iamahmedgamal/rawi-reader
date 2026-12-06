import com.iamahmedgamal.reader.player.VoiceFallback
import com.iamahmedgamal.reader.player.VoiceFallback.Bundled
import com.iamahmedgamal.reader.player.VoiceFallback.Plan
import com.iamahmedgamal.reader.player.VoiceFallback.Speaker

/**
 * The fallback rule: the bundled voice first, always; the phone's voice only when the bundled one
 * cannot speak; and one announcement the first time it does, never a silent switch.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    // the bundled voice is the default: it speaks whenever it could, whatever else is true
    ck("bundled speaks", VoiceFallback.plan(Bundled.READY, true, false) == Plan(Speaker.BUNDLED, false))
    ck("bundled speaks with no system engine", VoiceFallback.plan(Bundled.READY, false, false) == Plan(Speaker.BUNDLED, false))
    ck("bundled speaks even after an announcement", VoiceFallback.plan(Bundled.READY, true, true) == Plan(Speaker.BUNDLED, false))

    // no bundled voice, or it failed: the phone reads, and the reader is told once
    ck("absent falls back", VoiceFallback.plan(Bundled.ABSENT, true, false) == Plan(Speaker.SYSTEM, true))
    ck("failed falls back", VoiceFallback.plan(Bundled.FAILED, true, false) == Plan(Speaker.SYSTEM, true))
    ck("announced only once", VoiceFallback.plan(Bundled.FAILED, true, true) == Plan(Speaker.SYSTEM, false))
    ck("absent announced only once", VoiceFallback.plan(Bundled.ABSENT, true, true) == Plan(Speaker.SYSTEM, false))

    // nothing can speak: say nothing rather than announce a voice that never started
    ck("nothing to speak with", VoiceFallback.plan(Bundled.ABSENT, false, false) == Plan(Speaker.NONE, false))
    ck("nothing to speak with, already announced", VoiceFallback.plan(Bundled.FAILED, false, true) == Plan(Speaker.NONE, false))

    // the rule never switches the voice silently and never offers it as a choice: every path that uses
    // the phone's voice on the first sentence carries the announcement with it
    for (b in Bundled.values()) {
        for (ready in listOf(true, false)) {
            val p = VoiceFallback.plan(b, ready, false)
            val mustAnnounce = p.speaker == Speaker.SYSTEM
            ck("first system sentence is announced ($b, ready=$ready)", p.announce == mustAnnounce, p.toString())
        }
    }
    println(if (failed == 0) "ALL PASS" else "FAILURES $failed")
}
