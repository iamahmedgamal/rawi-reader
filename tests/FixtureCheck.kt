import com.iamahmedgamal.reader.extract.ArabicFix
import com.iamahmedgamal.reader.extract.OcrRepair
import com.iamahmedgamal.reader.extract.OcrScore
import java.io.File

/**
 * Measures the OCR scoring path on the fixtures in tests/fixtures/ocr, using the dictionary the app
 * actually ships (assets/ar_freq.txt). Prints a table; exits non-zero when the separation between a
 * readable page and garbage gets too small, so a regression cannot slip by silently.
 *
 * These are synthetic pages on purpose: real book text must never be committed. Numbers from this
 * run belong in docs/OCR-FIXTURES.md with that caveat.
 */
fun main(args: Array<String>) {
    val dir = File(args.getOrElse(0) { "tests/fixtures/ocr" })
    val dictFile = File(args.getOrElse(1) { "app/src/main/assets/ar_freq.txt" })
    val dict = HashMap<String, Int>(60000)
    dictFile.forEachLine { l ->
        val i = l.lastIndexOf(' ')
        if (i > 0) l.substring(i + 1).toIntOrNull()?.let { dict[l.substring(0, i)] = it }
    }
    val words = dict.keys
    println("dictionary words: ${words.size}")
    println(String.format("%-18s %7s %7s %7s %9s", "fixture", "arabic", "len", "dictHit", "composite"))

    val files = dir.listFiles()?.filter { it.extension == "txt" }?.sortedBy { it.name }.orEmpty()
    var cleanHit = 0.0
    var garbageHit = 1.0
    for (f in files) {
        val q = OcrScore.quality(f.readText(), words)
        println(String.format("%-18s %7.2f %7.2f %7.2f %9.2f", f.name, q.arabicRatio, q.meanWordLen, q.dictHit, q.composite))
        if (f.name.startsWith("clean")) cleanHit = q.dictHit
        if (f.name.startsWith("garbage")) garbageHit = q.dictHit
    }

    // does the reversed-line repair recover a page that came out backwards?
    val rev = File(dir, "reversed.txt")
    var reversedFixed = 0.0
    if (rev.exists()) {
        val fixedText = ArabicFix.fix(rev.readText(), forceReverse = true)
        val q = OcrScore.quality(fixedText, words)
        reversedFixed = q.dictHit
        println(String.format("%-18s %7.2f %7.2f %7.2f %9.2f", "reversed+fix", q.arabicRatio, q.meanWordLen, q.dictHit, q.composite))
    }

    // repair rate: how many corrupted words come back to the original word
    val clean = File(dir, "clean.txt")
    val noisy = File(dir, "ocr_noise.txt")
    var fixed = 0
    var broken = 0
    if (clean.exists() && noisy.exists()) {
        val a = clean.readText().split(Regex("\\s+")).filter { it.isNotBlank() }
        val b = noisy.readText().split(Regex("\\s+")).filter { it.isNotBlank() }
        for (i in 0 until minOf(a.size, b.size)) {
            if (a[i] != b[i]) {
                broken++
                if (OcrRepair.word(b[i], 50f, dict) == a[i]) fixed++
            }
        }
    }
    println("repair: $fixed of $broken corrupted words restored")
    println(String.format("separation: clean %.2f vs garbage %.2f", cleanHit, garbageHit))

    var bad = 0
    if (cleanHit - garbageHit < 0.4) { println("FAIL: clean and garbage are too close"); bad++ }
    if (broken > 0 && fixed * 3 < broken) { println("FAIL: repair restores under a third"); bad++ }
    if (reversedFixed > 0 && reversedFixed < 0.6) { println("FAIL: reversed-line repair did not recover the page"); bad++ }
    println(if (bad == 0) "FIXTURES OK" else "FIXTURES FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
