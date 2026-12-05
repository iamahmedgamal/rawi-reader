import com.iamahmedgamal.reader.data.DocMeta
import com.iamahmedgamal.reader.data.Library
import com.iamahmedgamal.reader.data.Progress
import com.iamahmedgamal.reader.player.SleepTimer

var bad = 0
fun ck(name: String, c: Boolean, extra: String = "") { if (c) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ } }

fun main() {
    val m = 60_000L
    // ---- sleep timer
    val t = SleepTimer()
    ck("off by default", !t.active && !t.shouldStopBefore(0, 0))
    t.setMinutes(10, 1000)
    ck("minutes: active, remaining", t.active && t.remainingMs(1000 + 4 * m) == 6 * m)
    ck("minutes: not yet", !t.shouldStopBefore(0, 1000 + 9 * m))
    ck("minutes: fires at the end", t.shouldStopBefore(0, 1000 + 10 * m))
    ck("minutes: fires once", !t.shouldStopBefore(0, 1000 + 11 * m) && !t.active)
    t.setMinutes(5, 0); t.setMinutes(0, 0)
    ck("zero minutes turns it off", !t.active)
    t.setMinutes(5, 0); t.cancel()
    ck("cancel", !t.active && !t.expired(10 * m))
    t.setEndOfChapter(2)
    ck("end of chapter: keeps reading inside it", t.endOfChapter && !t.shouldStopBefore(2, 0) && !t.shouldStopBefore(2, 99 * m))
    ck("end of chapter: stops at the next chapter", t.shouldStopBefore(3, 0))
    ck("end of chapter: fires once", !t.shouldStopBefore(3, 0) && !t.active)
    t.setEndOfChapter(1); t.setMinutes(3, 0)
    ck("a later mode replaces the earlier", !t.endOfChapter && !t.shouldStopBefore(5, 0))
    t.setMinutes(3, 0); t.setEndOfChapter(0)
    ck("end of chapter replaces minutes", t.remainingMs(1) == 0L && !t.expired(99 * m))
    t.setMinutes(1, 0)
    ck("remaining never negative", t.remainingMs(5 * m) == 0L)

    // ---- library
    val a = DocMeta("a", "A", 3, 100); val b = DocMeta("b", "B", 3, 200); val c = DocMeta("c", "C", 3, 50)
    val opened = mapOf("a" to 900L, "c" to 0L)
    val ordered = Library.order(listOf(a, b, c)) { opened[it] ?: 0L }.map { it.id }
    ck("order: opened first, then import time", ordered == listOf("a", "b", "c"), "$ordered")
    ck("order is stable on ties", Library.order(listOf(DocMeta("y", "", 1, 5), DocMeta("x", "", 1, 5))) { 0 }.map { it.id } == listOf("x", "y"))
    ck("continue reading finds last", Library.continueReading(listOf(a, b), "b") == b)
    ck("continue reading: deleted book", Library.continueReading(listOf(a, b), "zzz") == null && Library.continueReading(listOf(a), null) == null)
    ck("folder name cleaned", Library.cleanFolder("  روايات   عربية ") == "روايات عربية" && Library.cleanFolder("x".repeat(80)).length == 40)
    val folders = mapOf("a" to "Novels", "b" to " Novels ", "c" to "")
    val g = Library.byFolder(listOf(a, b, c)) { folders[it] ?: "" }
    ck("folders group, unfiled last", g.keys.toList() == listOf("Novels", "") && g["Novels"]!!.size == 2, "${g.keys}")
    val counts = { ch: Int -> if (ch == 0) 10 else 4 }
    ck("clamp: valid stays", Library.clamp(Progress(1, 3), 3, counts) == Progress(1, 3))
    ck("clamp: sentence past the end", Library.clamp(Progress(1, 99), 3, counts) == Progress(1, 3))
    ck("clamp: chapter past the end restarts that chapter", Library.clamp(Progress(9, 5), 3, counts) == Progress(2, 0))
    ck("clamp: negatives", Library.clamp(Progress(-1, -4), 3, counts) == Progress(0, 0))
    ck("clamp: empty book", Library.clamp(Progress(2, 2), 0, counts) == Progress(0, 0))
    ck("clamp: empty chapter", Library.clamp(Progress(0, 5), 1, { 0 }) == Progress(0, 0))
    // the reason, so a screen can say it: a chapter that no longer exists is a different sentence from a
    // sentence that no longer exists, and neither may be reported when nothing moved
    ck("clamp reason: a valid position says nothing moved",
        Library.clampWithReason(Progress(1, 2), 3, counts).moved == Library.Moved.NO)
    ck("clamp reason: a chapter past the end moves to the last chapter and says CHAPTER",
        Library.clampWithReason(Progress(9, 5), 3, counts).let {
            it.moved == Library.Moved.CHAPTER && it.progress == Progress(2, 0) && it.from == Progress(9, 5) })
    ck("clamp reason: a sentence past the end keeps the chapter and says SENTENCE",
        Library.clampWithReason(Progress(1, 99), 3, counts).let {
            it.moved == Library.Moved.SENTENCE && it.progress == Progress(1, 3) })
    ck("clamp reason: an empty book says CHAPTER rather than pretending",
        Library.clampWithReason(Progress(2, 2), 0, counts).moved == Library.Moved.CHAPTER)
    // the one button on a book, named case by case: a finished book offers a new start, not a rewind, and a
    // book he never opened offers a start rather than a continuation he does not have
    ck("action: a finished book offers a start over, even though it has a position",
        Library.action(finished = true, started = true) == Library.Action.START_OVER)
    ck("action: a started book continues", Library.action(finished = false, started = true) == Library.Action.CONTINUE)
    ck("action: a book never opened starts", Library.action(finished = false, started = false) == Library.Action.START)

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
