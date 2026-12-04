import com.iamahmedgamal.reader.extract.PageFlow
import java.io.File

/**
 * The contents-page rule against real OCR output: two scanned contents pages (a clean scan and a
 * degraded phone-photo-style one, both synthetic Arabic rendered and OCR'd locally) must be
 * flagged, and none of the twelve scanned body pages may be.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    ck("clean scanned contents flagged", PageFlow.looksLikeContents(File("/tmp/toc/toc2_ocr.txt").readText()))
    ck("degraded scanned contents flagged", PageFlow.looksLikeContents(File("/tmp/toc/toc_ocr.txt").readText()))
    var flagged = 0
    for (n in 2..12) {
        val t = File("/tmp/book/raw/page%02d.txt".format(n)).readText()
        if (PageFlow.looksLikeContents(t)) { flagged++; println("  page$n wrongly flagged") }
    }
    ck("no body page flagged", flagged == 0, "flagged=$flagged")
    if (failed > 0) { println("FAILED $failed"); kotlin.system.exitProcess(1) }
    println("ALL PASS")
}
