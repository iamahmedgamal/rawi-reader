import com.iamahmedgamal.reader.extract.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

var bad = 0
fun ck(name: String, c: Boolean, extra: String = "") { if (c) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ } }

fun zip(files: Map<String, String>): Map<String, ByteArray> = files.mapValues { it.value.toByteArray(Charsets.UTF_8) }

fun main() {
    // ---- file kind
    ck("pdf by name", ImportKinds.classify("Book.PDF", null) == ImportKind.PDF)
    ck("pdf by mime", ImportKinds.classify("download", "application/pdf") == ImportKind.PDF)
    ck("octet-stream falls back to extension", ImportKinds.classify("a.epub", "application/octet-stream") == ImportKind.EPUB)
    ck("docx by mime", ImportKinds.classify("x", "application/vnd.openxmlformats-officedocument.wordprocessingml.document") == ImportKind.DOCX)
    ck("txt and md", ImportKinds.classify("n.txt", null) == ImportKind.TEXT && ImportKinds.classify("n.md", "text/markdown") == ImportKind.TEXT)
    ck("unknown", ImportKinds.classify("p.png", "image/png") == ImportKind.UNSUPPORTED)
    ck("arabic file name", ImportKinds.classify("كتاب.pdf", null) == ImportKind.PDF)
    // ---- link kind
    ck("link to pdf with query", ImportKinds.linkKind("https://x.org/a/b.pdf?dl=1#page=2") == ImportKind.PDF)
    ck("link to an article page", ImportKinds.linkKind("https://x.org/news/123?id=a.pdf") == ImportKind.UNSUPPORTED)
    ck("link to epub", ImportKinds.linkKind("https://x.org/b.EPUB") == ImportKind.EPUB)

    // ---- share text routing
    fun link(t: String) = (ShareText.route(t) as? ShareText.Route.Link)?.url
    ck("bare link", link("https://example.com/a") == "https://example.com/a")
    ck("headline + link (browser share)", link("عنوان المقال الجديد https://example.com/a?id=5") == "https://example.com/a?id=5")
    ck("link then headline", link("https://example.com/a\nعنوان") == "https://example.com/a")
    ck("trailing punctuation stripped", link("شاهد https://example.com/a، ثم") == "https://example.com/a")
    ck("closing bracket", link("(https://example.com/a)") == "https://example.com/a")
    ck("wikipedia bracket kept", link("https://en.wikipedia.org/wiki/Foo_(bar)") == "https://en.wikipedia.org/wiki/Foo_(bar)")
    ck("tracking params removed", link("https://example.com/a?utm_source=x&id=7&fbclid=abc#top") == "https://example.com/a?id=7#top")
    ck("only tracking params", link("https://example.com/a?utm_source=x&utm_medium=y") == "https://example.com/a")
    ck("long prose with a link is text", ShareText.route("جملة طويلة ".repeat(40) + " https://example.com/a") is ShareText.Route.Plain)
    ck("two links is text", ShareText.route("https://a.com/x https://b.com/y") is ShareText.Route.Plain)
    ck("plain text", ShareText.route("مرحبا بالعالم") is ShareText.Route.Plain)
    ck("http only scheme alone is not a link", ShareText.route("https://") is ShareText.Route.Plain)

    // ---- text decoding
    val ar = "مرحبا بالعالم، هذه جملة عربية للاختبار."
    ck("utf-8", TextDecoding.decode(ar.toByteArray(Charsets.UTF_8)) == ar)
    ck("utf-8 with BOM", TextDecoding.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + ar.toByteArray(Charsets.UTF_8)) == ar)
    ck("utf-16 LE with BOM", TextDecoding.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + ar.toByteArray(Charsets.UTF_16LE)) == ar)
    ck("utf-16 BE with BOM", TextDecoding.decode(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + ar.toByteArray(Charsets.UTF_16BE)) == ar)
    ck("windows-1256", TextDecoding.decode(ar.toByteArray(java.nio.charset.Charset.forName("windows-1256"))) == ar)
    ck("empty", TextDecoding.decode(ByteArray(0)) == "")
    ck("ascii", TextDecoding.decode("hello".toByteArray()) == "hello")

    // ---- docx
    val w = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
    val docx = """<?xml version="1.0"?><w:document $w><w:body>
      <w:p><w:r><w:t>الفصل الأول</w:t></w:r></w:p>
      <w:p><w:r><w:t xml:space="preserve">كان الجو </w:t></w:r><w:r><w:t>جميلا</w:t></w:r><w:r><w:tab/><w:t>اليوم.</w:t></w:r></w:p>
      <w:p><w:r><w:t>سطر</w:t></w:r><w:r><w:br/></w:r><w:r><w:t>جديد</w:t></w:r></w:p>
      <w:p></w:p></w:body></w:document>"""
    val dt = DocxReader.text(docx)
    ck("docx paragraphs", dt.lines().size == 4 || dt.lines().size == 3, dt.lines().toString())
    ck("docx run spacing preserved", dt.contains("كان الجو جميلا"), dt)
    ck("docx tab becomes a space", dt.contains("جميلا اليوم."), dt)
    ck("docx line break becomes a space", dt.contains("سطر جديد"), dt)
    ck("docx empty throws", runCatching { DocxReader.text("<w:document $w><w:body><w:p/></w:body></w:document>") }.isFailure)

    // ---- epub
    val container = """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
    val opf = """<?xml version="1.0"?><package xmlns:dc="http://purl.org/dc/elements/1.1/"><metadata><dc:title>رواية العينة</dc:title></metadata>
      <manifest><item id="c1" href="ch%201.xhtml"/><item id="c2" href="ch2.xhtml#x"/><item id="c3" href="tiny.xhtml"/><item id="nav" href="nav.xhtml"/></manifest>
      <spine><itemref idref="c1"/><itemref idref="c3"/><itemref idref="c2"/><itemref idref="missing"/></spine></package>"""
    val body1 = "<p>" + "هذه فقرة طويلة من الفصل الأول في الكتاب. ".repeat(4) + "</p>"
    val files = zip(mapOf(
        "META-INF/container.xml" to container, "OEBPS/content.opf" to opf,
        "OEBPS/ch 1.xhtml" to "<html><body><h1>البداية</h1>$body1</body></html>",
        "OEBPS/ch2.xhtml" to "<html><body><p>" + "فقرة بلا عنوان في الفصل الثاني من الكتاب كله. ".repeat(3) + "</p></body></html>",
        "OEBPS/tiny.xhtml" to "<html><body><p>غلاف</p></body></html>"))
    val book = EpubReader.read(files, "fallback")
    ck("epub title", book.title == "رواية العينة", book.title)
    ck("epub chapters in spine order, tiny skipped, missing ignored", book.chapters.size == 2, "${book.chapters.size}")
    ck("epub heading becomes title", book.chapters[0].title == "البداية", book.chapters[0].title)
    ck("epub untitled chapter numbered", book.chapters[1].title == "رواية العينة (2)", book.chapters[1].title)
    ck("epub url-encoded path and fragment resolved", book.chapters[0].text.contains("الفصل الأول") && book.chapters[1].text.contains("الفصل الثاني"))
    ck("epub no container throws", runCatching { EpubReader.read(emptyMap(), "x") }.isFailure)
    ck("epub no text throws", runCatching { EpubReader.read(files.filterKeys { it != "OEBPS/ch 1.xhtml" && it != "OEBPS/ch2.xhtml" }, "x") }.isFailure)
    val long = "<p>" + "جملة عادية في الكتاب الطويل جدا. ".repeat(900) + "</p>"
    val big = EpubReader.read(files + ("OEBPS/ch 1.xhtml" to "<html><body><h1>طويل</h1>$long</body></html>".toByteArray()), "x")
    ck("epub very long chapter is split", big.chapters.size > 2, "${big.chapters.size}")

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
