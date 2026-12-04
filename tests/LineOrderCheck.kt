import com.iamahmedgamal.reader.extract.LineOrder

/**
 * The line-ordering rule: a single-column page whose blocks came back out of turn is sorted top to
 * bottom, and a two-column page keeps its right column whole before the left.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    // one column, block at top 200 read last (the measured defect on degraded pages)
    val misordered = listOf(
        LineOrder.Line(100, 140, 100, 1500),
        LineOrder.Line(300, 340, 100, 1500),
        LineOrder.Line(400, 440, 100, 1500),
        LineOrder.Line(200, 240, 100, 1500))
    ck("misordered blocks sorted by top",
        LineOrder.order(misordered, 1600).toList() == listOf(0, 3, 1, 2))

    // two columns: right column (x 900..1500) first, then left (x 100..700), each top to bottom
    val twoCol = listOf(
        LineOrder.Line(100, 140, 900, 1500),
        LineOrder.Line(100, 140, 100, 700),
        LineOrder.Line(200, 240, 900, 1500),
        LineOrder.Line(200, 240, 100, 700))
    ck("right column before left",
        LineOrder.order(twoCol, 1600).toList() == listOf(0, 2, 1, 3))

    // a heading spanning the gutter travels with the right column
    val heading = listOf(
        LineOrder.Line(60, 100, 300, 1300),
        LineOrder.Line(200, 240, 900, 1500),
        LineOrder.Line(200, 240, 100, 700))
    ck("crossing heading reads first",
        LineOrder.order(heading, 1600).toList() == listOf(0, 1, 2))

    // one line and no lines
    ck("one line", LineOrder.order(listOf(LineOrder.Line(5, 9, 0, 100)), 1600).toList() == listOf(0))
    ck("no lines", LineOrder.order(emptyList(), 1600).isEmpty())

    // full-width prose: no gutter, sorted by top only
    val prose = listOf(
        LineOrder.Line(500, 540, 100, 1500),
        LineOrder.Line(100, 140, 100, 1500))
    ck("full-width sorted by top", LineOrder.order(prose, 1600).toList() == listOf(1, 0))

    if (failed > 0) { println("FAILED $failed"); kotlin.system.exitProcess(1) }
    println("ALL PASS")
}
