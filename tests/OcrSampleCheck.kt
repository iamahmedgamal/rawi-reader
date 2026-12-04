import com.iamahmedgamal.reader.extract.ArabicFix
import com.iamahmedgamal.reader.extract.PageFlow
import com.iamahmedgamal.reader.extract.Text
import java.io.File

/**
 * Measures the page pipeline on real Tesseract output from a scanned Arabic sample, before and after
 * the 0.1.5 fixes. The sample is synthetic prose rendered as page images (with a footer watermark, a
 * Latin stamp and a stray period), OCR'd with the same models the app ships; see docs/OCR-FIXTURES.md.
 *
 * "before" is the pipeline as it stood in 0.1.4 (reproduced here so the comparison stays honest even
 * after the old code is gone); "after" is PageFlow.
 */
object Legacy {
    private val pageLine = Regex("^[-–—\\s]*(صفحة|ص|Page|page)?\\s*[\\d٠-٩]+(\\s*(من|of|/)\\s*[\\d٠-٩]+)?[-–—\\s]*$")

    fun dropRepeatedEdges(pages: List<String>): List<String> {
        fun key(l: String) = l.filter { it.isLetter() }
        val counts = HashMap<String, Int>()
        val edges = pages.map { pg ->
            val ls = pg.lines().filter { it.isNotBlank() }
            (ls.take(2) + ls.takeLast(2)).map { key(it) }.filter { it.length >= 5 }.distinct()
        }
        edges.forEach { e -> e.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        val repeated = counts.filter { it.value >= 3 }.keys
        if (repeated.isEmpty()) return pages
        return pages.map { pg ->
            val ls = pg.lines().filter { it.isNotBlank() }
            val drop = (ls.take(2) + ls.takeLast(2)).filter { key(it) in repeated }.toSet()
            ls.filter { it !in drop }.joinToString("\n")
        }
    }

    fun clean(raw: String): String {
        val noMarks = raw.replace("«", "").replace("»", "").replace("\u200F", "").replace("\u200E", "")
        val lines = noMarks.lines().map { it.trim() }.filter { l ->
            l.isNotEmpty() && !(l.length <= 4 && l.all { it.isDigit() || it in "٠١٢٣٤٥٦٧٨٩-–— " }) && !pageLine.matches(l) && l.any { it.isLetter() }
        }
        var joined = lines.joinToString(" ").replace("\uFFFD", " ")
        if (Text.arabicRatio(joined) > 0.75) {
            joined = joined.split(" ").filter { tok -> tok.none { it in 'A'..'Z' || it in 'a'..'z' } && tok !in setOf("*", "+", "'", "|", "~", "_", "=") }.joinToString(" ")
        }
        joined = joined.replace(Regex("([،؛؟!.])(?=[\\u0621-\\u064A])"), "$1 ")
        return ArabicFix.normalize(joined.replace(Regex("\\s+"), " ").trim())
    }

    /** The 0.1.4 assembly: one cleaned page per line, so a page break always cut the sentence. */
    fun assemble(pages: List<String>): String {
        val sb = StringBuilder()
        for (t in dropRepeatedEdges(pages).map { clean(it) }) if (t.isNotBlank()) sb.append(t).append("\n")
        return sb.toString()
    }
}

var bad = 0
fun report(name: String, text: String) {
    val sentences = Text.sentences(text)
    val latin = text.split(Regex("\\s+")).count { t -> t.any { it in 'A'..'Z' || it in 'a'..'z' } }
    val watermarks = listOf("t.me", "AdamLibrary", "نانا", "@").sumOf { w -> Regex(Regex.escape(w)).findAll(text).count() }
    val punctOnly = sentences.count { s -> s.none { it.isLetterOrDigit() } }
    val ends = charArrayOf('.', '!', '?', '؟', '…', '۔')
    val unpunctuated = sentences.count { s -> val c = s.lastOrNull(); c == null || c !in ends }
    println("--- $name")
    println("  sentences=${sentences.size} watermarkHits=$watermarks latinTokens=$latin punctuationOnlySentences=$punctOnly noFullStop=${unpunctuated}")
    println("  sentence runs over the page break: ${text.contains("وبدأ يقلب")}")
    println("  text: ${text.replace("\n", " ⏎ ")}")
}

fun main(args: Array<String>) {
    val dir = File(args.getOrElse(0) { "/tmp/sample" })
    fun pages(sub: String): List<String>? {
        val out = ArrayList<String>()
        for (i in 1..4) {
            val f = File(dir, "raw/$sub/page$i.txt")
            if (!f.exists()) return null
            out.add(f.readText())
        }
        return out
    }
    val before = pages("oldf")
    val after = pages("newf")
    if (before == null || after == null) { println("no sample at $dir"); return }

    val beforeText = Legacy.assemble(before)
    val afterText = PageFlow.joinPages(PageFlow.dropWatermarks(after).map { PageFlow.cleanOcr(it) })
    report("before (0.1.4 pipeline, ara+eng)", beforeText)
    report("after (PageFlow, ara only)", afterText)

    fun check(name: String, cond: Boolean) { if (!cond) { println("FAIL $name"); bad++ } else println("PASS $name") }
    check("after: no watermark", !afterText.contains("t.me") && !afterText.contains("AdamLibrary") && !afterText.contains("نانا"))
    check("after: no Latin", afterText.split(Regex("\\s+")).none { t -> t.any { it in 'A'..'Z' || it in 'a'..'z' } })
    check("after: no punctuation-only sentence", Text.sentences(afterText).none { s -> s.none { it.isLetterOrDigit() } })
    check("after: page-break sentence stays whole", afterText.contains("وبدأ يقلب"))
    check("after: the book's own words are all there", listOf("جلس الرجل", "الريح تضرب الباب", "أطفأ المصباح").all { afterText.contains(it) })
    // ---- second sample: a cover page, then chapter one. Reading must start at the prose, in order.
    val s2 = File(dir.absoluteFile.parentFile ?: dir, "sample2/raw")
    if (s2.isDirectory) {
        val pages = (1..4).map { File(s2, "page$it.txt").readText() }
        val cleaned = PageFlow.dropWatermarks(pages).map { PageFlow.cleanOcr(it) }
        val startPages = PageFlow.dropFrontMatter(cleaned)
        val text = PageFlow.joinPages(startPages)
        val first = Text.sentences(text).firstOrNull().orEmpty()
        println("--- start position")
        println("  first spoken sentence: $first")
        check("cover page is not read first", !first.contains("رواية تجريبية") && !first.contains("صفحة الغلاف"))
        check("reading starts at the book's opening line", first.contains("بدأ الرجل يومه"))
        val order = listOf("بدأ الرجل", "ثم أخرج الكتاب", "وأخذ يقرأ").map { text.indexOf(it) }
        check("pages read in order", order.all { it >= 0 } && order == order.sorted())
        check("no front matter left", !text.contains("صفحة الغلاف"))
        check("whole opening sentence kept", first.contains("حين يأتي بعد قليل"))
    } else println("(no second sample at ${s2.path})")

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
