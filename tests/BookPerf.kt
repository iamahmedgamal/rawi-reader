import com.iamahmedgamal.reader.extract.ArabicFix
import com.iamahmedgamal.reader.extract.PageFlow
import com.iamahmedgamal.reader.extract.PageText
import com.iamahmedgamal.reader.extract.Paragraphs
import com.iamahmedgamal.reader.extract.Text
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.lang.management.ManagementFactory

/**
 * What a real book costs the import path, measured on the JVM.
 *
 * Mirrors Importer's PDF branch: sample for a text layer, then per page the stripper's text, the
 * watermark drop, the page-number drop, the unreadable-alphabet guard, then clean, fix, chapterise.
 * What it cannot mirror is Android: PdfRenderer, the store, and Tesseract for a scan. So this measures
 * the extraction path, not a phone, and every line it prints says so.
 *
 * usage: BookPerfKt <pdf> [label]
 */
fun main(args: Array<String>) {
    val file = File(args[0])
    val label = args.getOrElse(1) { file.nameWithoutExtension }
    val doc = PDDocument.load(file)
    try {
        val pages = doc.numberOfPages
        val bean = ManagementFactory.getMemoryMXBean()
        fun used() = bean.heapMemoryUsage.used / (1024 * 1024)
        var peak = used()

        val t0 = System.nanoTime()
        val samplePages = minOf(5, pages)
        val stripper = PDFTextStripper()
        val sample = StringBuilder()
        for (p in 1..samplePages) {
            stripper.startPage = p; stripper.endPage = p
            sample.append(stripper.getText(doc))
        }
        val scanMs = (System.nanoTime() - t0) / 1_000_000
        val scanned = PageText.looksScanned(sample.toString(), samplePages)
        println("$label: pages=$pages bytes=${file.length()} samplePages=$samplePages sampleMs=$scanMs looksScanned=$scanned")

        if (scanned) {
            println("$label: RESULT scan, no readable page without OCR; the app makes empty chapters and hands off to Tesseract, which is Android-only and cannot run here")
            return
        }

        val pageTexts = ArrayList<String>(pages)
        var firstReadableMs = -1L
        val t1 = System.nanoTime()
        for (p in 1..pages) {
            stripper.startPage = p; stripper.endPage = p
            pageTexts.add(stripper.getText(doc))
            if (firstReadableMs < 0 && pageTexts.last().count { !it.isWhitespace() } > 40)
                firstReadableMs = (System.nanoTime() - t1) / 1_000_000
            if (p % 25 == 0) peak = maxOf(peak, used())
        }
        val extractMs = (System.nanoTime() - t1) / 1_000_000

        val t2 = System.nanoTime()
        val kept = PageFlow.dropWatermarks(pageTexts, emptySet())
        val raw = StringBuilder()
        var readable = 0
        val emptyPages = ArrayList<Int>()
        for ((i, t) in kept.withIndex()) {
            val page = PageText.dropPageLines(t)
            if (ArabicFix.looksUnreadable(page)) { emptyPages.add(i + 1); continue }
            if (page.isNotBlank()) readable++ else emptyPages.add(i + 1)
            raw.append(page).append("\n\n")
        }
        val fixed = ArabicFix.fix(Text.clean(raw.toString()))
        val chapters = Text.chapterize(fixed, label)
        val cleanMs = (System.nanoTime() - t2) / 1_000_000
        peak = maxOf(peak, used())

        val chars = chapters.sumOf { it.text.length }
        val paras = chapters.withIndex().sumOf { (i, c) -> Paragraphs.split(i, c.text).size }
        println("$label: firstReadablePageMs=$firstReadableMs extractAllMs=$extractMs cleanChapteriseMs=$cleanMs peakHeapMB=$peak")
        println("$label: readablePages=$readable emptyOrUnreadablePages=${emptyPages.size} firstEmpty=${emptyPages.take(8)} chapters=${chapters.size} chars=$chars paragraphs=$paras")
        println("$label: longestChapter=${chapters.maxOfOrNull { it.text.length } ?: 0} sample=\"${chapters.firstOrNull()?.text?.take(80)?.replace('\n', ' ')}\"")
    } finally {
        doc.close()
    }
}
