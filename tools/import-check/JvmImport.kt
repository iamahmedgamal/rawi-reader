// Off-device import check: runs the app's real extraction code over real files, on a desktop JVM.
//
// Not part of the app source set and not wired into run-jvm.sh, so it cannot break a build. It exists
// because the importer's behaviour on a real book (scan detection, the readability guard, chaptering,
// EPUB, DOCX) can be measured without a phone, and measuring it is how the night report's numbers
// were produced.
//
// Needs on the classpath: Apache PDFBox 2.0.27 (the same codebase as the pdfbox-android the app
// ships), fontbox, commons-logging, jsoup. Usage:
//   kotlinc -cp pdfbox.jar:fontbox.jar:commons-logging.jar:jsoup.jar -d classes \
//       tools/import-check/JvmImport.kt app/src/main/java/com/iamahmedgamal/reader/extract/*.kt \
//       app/src/main/java/com/iamahmedgamal/reader/data/Doc.kt
//   java -cp classes:pdfbox.jar:... importcheck.JvmImportKt book.pdf scan.pdf book.epub book.docx
// The dictionary defaults to /tmp/jvm/assets/ar_freq.txt: copy app/src/main/assets/ar_freq.txt there
// or pass a path as the first argument.
package importcheck

import com.iamahmedgamal.reader.extract.*
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.zip.ZipInputStream

// Same parse as OcrRepair.dict(), reading the shipped asset from disk instead of Android assets.
fun loadDict(path: String = "/tmp/jvm/assets/ar_freq.txt"): Map<String, Int> {
    val m = HashMap<String, Int>(50000)
    File(path).bufferedReader().useLines { ls ->
        ls.forEach { l -> val i = l.lastIndexOf(' '); if (i > 0) l.substring(i + 1).toIntOrNull()?.let { m[l.substring(0, i)] = it } }
    }
    return m
}

fun arabic(s: String) = s.count { it in '\u0600'..'\u06FF' }
fun diac(s: String) = s.count { it in '\u064B'..'\u0652' }
fun sample(s: String, n: Int = 160) = s.replace("\n", "⏎").take(n)

fun pdf(path: String) {
    println("===== PDF ${File(path).name}")
    val d = PDDocument.load(File(path))
    try {
        val pages = d.numberOfPages
        val stripper = PDFTextStripper().apply { sortByPosition = true }
        val picks = (0 until minOf(pages, 5)).map { it * pages / minOf(pages, 5) + 1 }.distinct()
        var scanned = 0
        for (pg in picks) {
            stripper.startPage = pg; stripper.endPage = pg
            val t = stripper.getText(d)
            if (OcrPure.looksScanned(t, 1)) scanned++
        }
        println("pages=$pages sampled=${picks.size} looksScannedPages=$scanned -> " +
            if (scanned * 2 > picks.size) "SCAN PATH (empty chapters + OCR)" else "TEXT PATH")
        val pageTexts = ArrayList<String>()
        val t0 = System.currentTimeMillis()
        val all = stripper.getText(d)  // full document, same stripper settings as the importer
        val ms = System.currentTimeMillis() - t0
        for (p in 1..pages) { stripper.startPage = p; stripper.endPage = p; pageTexts.add(stripper.getText(d)) }
        val rawChars = pageTexts.sumOf { it.length }
        println("raw: pages=$pages chars=$rawChars arabic=${pageTexts.sumOf { arabic(it) }} diacritics=${pageTexts.sumOf { diac(it) }} fullExtractMs=$ms")
        var lost = 0
        val dictionary = loadDict()
        val knownWords = dictionary.keys.mapTo(HashSet()) { PageFlow.key(it) }
        println("dictionary: words=${dictionary.size} knownKeys=${knownWords.size}")
        val pageList = OcrPure.dropWatermarks(pageTexts, knownWords).map { t ->
            val page = PageText.joinWrappedLines(ArabicFix.fix(Text.clean(OcrPure.dropPageLines(t))))
            val l = ArabicFix.looksUnreadable(page)
            if (l) lost++
            PageText.Page(page, alphabetLost = l)
        }
        val guarded = PageText.guardPages(pageList, dictionary.keys)
        println("after pipeline: chars=${guarded.text.length} arabic=${arabic(guarded.text)} diacritics=${diac(guarded.text)} alphabetLostPages=$lost unreadablePages=${guarded.unreadable}")
        val chapters = Text.chapterize(guarded.text, File(path).nameWithoutExtension)
        println("chapters=${chapters.size} titles=${chapters.take(4).map { it.title.take(40) }}")
        val sentences = Text.sentences(guarded.text)
        println("sentences=${sentences.size} first=${sample(sentences.firstOrNull().orEmpty())}")
        println("order-check first=${sample(guarded.text.trim(), 120)}")
        println("order-check last=${guarded.text.trim().takeLast(100).replace("\n","⏎")}")
    } finally { d.close() }
}

fun epub(path: String) {
    println("===== EPUB ${File(path).name}")
    val files = HashMap<String, ByteArray>()
    ZipInputStream(File(path).inputStream()).use { z ->
        var e = z.nextEntry
        while (e != null) { if (!e.isDirectory) files[e.name] = z.readBytes(); e = z.nextEntry }
    }
    println("zip entries=${files.size} has container=${files.keys.any { it.endsWith("container.xml") }}")
    val book = EpubReader.read(files, File(path).nameWithoutExtension)
    println("title=${book.title}")
    println("chapters=${book.chapters.size} chars=${book.chapters.sumOf { it.text.length }} arabic=${book.chapters.sumOf { arabic(it.text) }}")
    println("first chapter '${book.chapters.firstOrNull()?.title?.take(50)}' first=${sample(book.chapters.firstOrNull()?.text.orEmpty())}")
}

fun docx(path: String) {
    println("===== DOCX ${File(path).name}")
    var xml: String? = null
    ZipInputStream(File(path).inputStream()).use { z ->
        var e = z.nextEntry
        while (e != null) { if (e.name == "word/document.xml") { xml = z.readBytes().toString(Charsets.UTF_8); break }; e = z.nextEntry }
    }
    val doc = xml ?: run { println("no word/document.xml"); return }
    println("document.xml chars=${doc.length}")
    val sections = DocxReader.sections(doc, File(path).nameWithoutExtension)
    println("heading-styled sections=${sections?.size}")
    val text = DocxReader.text(doc)
    println("text chars=${text.length} arabic=${arabic(text)} diacritics=${diac(text)}")
    println("sample=${sample(text)}")
    val chapters = sections ?: Text.chapterize(ArabicFix.normalize(Text.clean(text)), File(path).nameWithoutExtension)
    println("chapters=${chapters.size} first='${chapters.firstOrNull()?.title?.take(40)}' chars=${chapters.sumOf { it.text.length }}")
}

fun main(args: Array<String>) {
    for (a in args) when {
        a.endsWith(".pdf") -> pdf(a)
        a.endsWith(".epub") -> epub(a)
        a.endsWith(".docx") -> docx(a)
    }
    System.exit(0)
}

/**
 * The two pure functions the check needs from extract/Ocr.kt, copied verbatim: the rest of that file
 * needs Tesseract and android.graphics, so the real object cannot be compiled here. If those two
 * functions change in the app, this copy has to change with them.
 */
object OcrPure {
    private val pageLine = Regex("^[-–—\\s]*(صفحة|ص|Page|page)?\\s*[\\d٠-٩]+(\\s*(من|of|/)\\s*[\\d٠-٩]+)?[-–—\\s]*$")

    fun looksScanned(extractedSample: String, pagesSampled: Int) =
        extractedSample.count { !it.isWhitespace() } < 40 * pagesSampled.coerceAtLeast(1)

    fun dropPageLines(page: String): String = page.lines().filter { !pageLine.matches(it.trim()) }.joinToString("\n")

    fun dropWatermarks(pages: List<String>, knownWords: Set<String> = emptySet()): List<String> =
        PageFlow.dropWatermarks(pages, knownWords)
}
