import com.iamahmedgamal.reader.player.SleepTimer

/**
 * A sleep timer that dies with the process keeps reading after he told it to stop, which is the app's fault
 * and not the phone's. These checks cover the restored-deadline path the service uses after a kill.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val t = SleepTimer()
    ck("a fresh timer is off", t.active.not() && t.remainingMs(1_000L) == 0L)
    t.restoreDeadline(1_000_000L)
    ck("a restored timer keeps the deadline it was saved with", t.active && t.remainingMs(400_000L) == 600_000L)
    ck("a restored timer is minutes, not end-of-chapter", t.endOfChapter.not())
    ck("a restored timer that ran out while the app was dead is already expired", t.expired(1_200_000L))
    ck("it fires once, not on every later call", t.expired(1_300_000L).not())
    ck("after firing it is off", t.active.not())

    val z = SleepTimer()
    z.restoreDeadline(0L)
    ck("a zero deadline restores as no timer at all", z.active.not())

    // the deadline the reader screen shows
    ck("end of chapter has no clock time", t.deadlineFor(true, 0, 1_000) == -1L)
    ck("no timer means no deadline", t.deadlineFor(false, 0, 1_000) == 0L)
    ck("a minutes timer shows its moment", t.deadlineFor(false, 60_000, 1_000) == 61_000L)

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}
