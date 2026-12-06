import com.iamahmedgamal.reader.extract.ArabicFix
import com.iamahmedgamal.reader.extract.PageFlow
import com.iamahmedgamal.reader.extract.PageText
import com.iamahmedgamal.reader.extract.Paragraphs
import com.iamahmedgamal.reader.extract.Text
import java.io.File
import java.lang.management.ManagementFactory

/**
 * The app's own post-extraction pipeline over a real book's page text: the watermark drop, the
 * page-number drop, the unreadable-alphabet guard, clean, fix, chapterise and paragraph split.
 *
 * It starts from text already extracted by another tool, so the extraction step is NOT the app's and
 * the timings here exclude it. What it measures is the part of the import that is this repo's code.
 */
fun main(args: Array<String>) {
    val label = args.getOrElse(1) { "book" }
    val pages = File(args[0]).readText().split('\u000C')
    val bean = ManagementFactory.getMemoryMXBean()
    fun used() = bean.heapMemoryUsage.used / (1024 * 1024)
    // what the recurrence rule learns in each half of the book: if the two sets differ, one pass over the
    // whole file would have kept the first half's furniture and quietly left the second half's in the text
    val half = pages.size / 2
    for ((name, part) in listOf("firstHalf" to pages.subList(0, half), "secondHalf" to pages.subList(half, pages.size))) {
        val learned = PageFlow.learnedFurniture(part, emptySet()).take(6)
        println("$label: $name furniture=${learned.size} ${learned.map { it.take(40) }}")
    }

    val t0 = System.nanoTime()
    val kept = PageFlow.dropWatermarks(pages, emptySet())
    val raw = StringBuilder()
    var readable = 0
    val empty = ArrayList<Int>()
    for ((i, t) in kept.withIndex()) {
        val page = PageText.dropPageLines(t)
        if (ArabicFix.looksUnreadable(page)) { empty.add(i + 1); continue }
        if (page.isNotBlank()) readable++ else empty.add(i + 1)
        raw.append(page).append("\n\n")
    }
    val afterDrop = (System.nanoTime() - t0) / 1_000_000
    val t1 = System.nanoTime()
    val fixed = ArabicFix.fix(Text.clean(raw.toString()))
    val tFix = (System.nanoTime() - t1) / 1_000_000
    val t2 = System.nanoTime()
    val chapters = Text.chapterize(fixed, label)
    val tChap = (System.nanoTime() - t2) / 1_000_000
    val t3 = System.nanoTime()
    var paras = 0
    for ((i, c) in chapters.withIndex()) paras += Paragraphs.split(i, c.text).size
    val tParas = (System.nanoTime() - t3) / 1_000_000
    val peak = used()
    println("$label: pages=${pages.size} readable=$readable empty=${empty.size} firstEmpty=${empty.take(8)}")
    println("$label: dropMs=$afterDrop fixMs=$tFix chapteriseMs=$tChap paragraphsMs=$tParas totalMs=${afterDrop + tFix + tChap + tParas} peakHeapMB=$peak")
    println("$label: chars=${fixed.length} chapters=${chapters.size} paragraphs=$paras longestChapter=${chapters.maxOfOrNull { it.text.length } ?: 0}")
    println("$label: firstPageSample=\"${chapters.firstOrNull()?.text?.take(80)?.replace('\n', ' ')}\"")
}
