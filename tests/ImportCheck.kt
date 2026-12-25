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
    val tempZip = java.io.File.createTempFile("rawi-epub-", ".epub")
    try {
        ZipOutputStream(tempZip.outputStream()).use { archive ->
            for ((path, bytes) in files) {
                archive.putNextEntry(ZipEntry(path)); archive.write(bytes); archive.closeEntry()
            }
            archive.putNextEntry(ZipEntry("ignored-image.png")); archive.write(ByteArray(50000)); archive.closeEntry()
        }
        BoundedZip(tempZip, entryLimit = 16000).use { archive ->
            val lazyBook = EpubReader.read(archive, "fallback")
            ck("EPUB lazy zip path preserves text and chapter order without expanding images",
                lazyBook.title == book.title && lazyBook.chapters == book.chapters)
        }
    } finally { tempZip.delete() }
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

    // ---- epub: the layouts real books use, not just the happy path
    fun opfOf(title: String, docs: List<Pair<String, String>>, navHref: String?, ncxHref: String?): String {
        val items = docs.joinToString("") { (id, href) -> "<item id=\"$id\" href=\"$href\"/>" }
        val navItem = if (navHref != null) "<item id=\"nav\" href=\"$navHref\" properties=\"nav\"/>" else ""
        val ncxItem = if (ncxHref != null) "<item id=\"ncx\" href=\"$ncxHref\" media-type=\"application/x-dtbncx+xml\"/>" else ""
        val spine = docs.joinToString("") { (id, _) -> "<itemref idref=\"$id\"/>" }
        return "<?xml version=\"1.0\"?><package xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><metadata><dc:title>$title</dc:title></metadata>" +
            "<manifest>$items$navItem$ncxItem</manifest><spine>$spine</spine></package>"
    }

    fun bookOf(
        docs: List<Pair<String, String>>,
        bodies: Map<String, String>,
        title: String = "كتاب العينة",
        navHref: String? = null,
        navBody: String? = null,
        ncxHref: String? = null,
        ncxBody: String? = null,
    ): Map<String, ByteArray> {
        val m = LinkedHashMap<String, String>()
        m["META-INF/container.xml"] = container
        m["OEBPS/content.opf"] = opfOf(title, docs, navHref, ncxHref)
        for ((_, href) in docs) m["OEBPS/$href"] = bodies.getValue(href)
        if (navHref != null && navBody != null) m["OEBPS/$navHref"] = navBody
        if (ncxHref != null && ncxBody != null) m["OEBPS/$ncxHref"] = ncxBody
        return zip(m)
    }

    fun xhtml(vararg blocks: String) = "<html><body>" + blocks.joinToString("") + "</body></html>"
    fun para(times: Int) = "نص عربي طويل يكفي ليكون فصلا في الكتاب. ".repeat(times)

    // a paragraph inside a blockquote or a list item was collected twice: the book read it out twice
    val nested = bookOf(listOf("c1" to "n1.xhtml"), mapOf("n1.xhtml" to xhtml(
        "<blockquote><p>اقتباس داخل صندوق النص العربي الطويل.</p></blockquote>",
        "<ul><li><p>عنصر قائمة فيه فقرة كاملة من النص العربي.</p></li></ul>",
        "<p>" + para(2) + "</p>")))
    val nestedText = EpubReader.read(nested, "x").chapters.joinToString(" ") { it.text }
    ck("epub nested block read once", Regex("اقتباس داخل صندوق").findAll(nestedText).count() == 1, nestedText.take(60))
    ck("epub list item paragraph read once", Regex("عنصر قائمة").findAll(nestedText).count() == 1)

    // old converters put the chapter in bare divs with <br> and no <p> at all
    val bareDiv = bookOf(listOf("c1" to "b1.xhtml"), mapOf("b1.xhtml" to
        "<html><body><div>سطر أول من النص العربي في هذا الفصل<br/>سطر ثانٍ من النص العربي في هذا الفصل<br/>سطر ثالث من النص العربي في هذا الفصل</div></body></html>"))
    ck("epub bare div chapter read", EpubReader.read(bareDiv, "x").chapters.joinToString(" ") { it.text }.contains("سطر ثالث"))

    // the book's own table of contents names the chapters; without it a 242-file book is "كتاب (37)"
    val twoDocs = listOf("c1" to "n1.xhtml", "c2" to "n2.xhtml")
    val twoBodies = mapOf("n1.xhtml" to xhtml("<p>" + para(3) + "</p>"), "n2.xhtml" to xhtml("<p>" + para(3) + " الفصل الثاني</p>"))
    val navDoc = "<html><body><nav><ol><li><a href=\"n1.xhtml\">مقدمة الكتاب</a></li><li><a href=\"n2.xhtml\">الفصل الثاني</a></li></ol></nav></body></html>"
    val withNav = EpubReader.read(bookOf(twoDocs, twoBodies, navHref = "nav.xhtml", navBody = navDoc), "x")
    ck("epub nav titles", withNav.chapters.map { it.title } == listOf("مقدمة الكتاب", "الفصل الثاني"), withNav.chapters.map { it.title }.toString())

    val ncxDoc = "<?xml version=\"1.0\"?><ncx><navMap>" +
        "<navPoint id=\"p1\"><navLabel><text>الباب الأول</text></navLabel><content src=\"n1.xhtml\"/></navPoint>" +
        "<navPoint id=\"p2\"><navLabel><text>الباب الثاني</text></navLabel><content src=\"n2.xhtml#s\"/></navPoint>" +
        "</navMap></ncx>"
    val withNcx = EpubReader.read(bookOf(twoDocs, twoBodies, ncxHref = "toc.ncx", ncxBody = ncxDoc), "x")
    ck("epub ncx titles", withNcx.chapters.map { it.title } == listOf("الباب الأول", "الباب الثاني"), withNcx.chapters.map { it.title }.toString())

    // producer front matter must not be read aloud as page one
    val noticePage = "<html><body><h1>Notice</h1><p>This book was produced in EPUB format by the Internet Archive. " +
        "The book pages were scanned and converted to EPUB format automatically. This process relies on optical character recognition.</p></body></html>"
    val withNotice = EpubReader.read(bookOf(
        listOf("c0" to "notice.html", "c1" to "n1.xhtml"),
        mapOf("notice.html" to noticePage, "n1.xhtml" to xhtml("<p>" + para(4) + "</p>"))), "x")
    ck("epub producer notice dropped", withNotice.chapters.size == 1 && !withNotice.chapters[0].text.contains("Internet Archive"), "${withNotice.chapters.size}")

    val bannerPage = xhtml("<p>The text on this page is estimated to be only 30.78% accurate</p>", "<p>Page 7</p>", "<p>" + para(3) + "</p>")
    val withBanner = EpubReader.read(bookOf(listOf("c1" to "n1.xhtml"), mapOf("n1.xhtml" to bannerPage)), "x")
    val bannerText = withBanner.chapters.joinToString(" ") { it.text }
    ck("epub ocr banner and page label dropped", !bannerText.contains("estimated") && !bannerText.contains("Page 7"), bannerText.take(50))

    // a Project Gutenberg licence block sits between markers inside the text
    val gutenberg = xhtml(
        "<p>*** START OF THE PROJECT GUTENBERG EBOOK كتاب ***</p>",
        "<p>" + para(4) + "</p>",
        "<p>*** END OF THE PROJECT GUTENBERG EBOOK كتاب ***</p>",
        "<p>This licence text must never be read aloud to the reader.</p>")
    val gbText = EpubReader.read(bookOf(listOf("c1" to "n1.xhtml"), mapOf("n1.xhtml" to gutenberg)), "x")
        .chapters.joinToString(" ") { it.text }
    ck("epub gutenberg markers removed", !gbText.contains("GUTENBERG") && !gbText.contains("licence text") && gbText.contains("نص عربي"), gbText.take(50))

    val shared = xhtml("<p>The text on this page is estimated to be only 12.50% accurate " + para(2) + "</p>")
    val sharedText = EpubReader.read(bookOf(listOf("c1" to "n1.xhtml"), mapOf("n1.xhtml" to shared)), "x")
        .chapters.joinToString(" ") { it.text }
    ck("epub accuracy banner cut from a shared line", !sharedText.contains("estimated") && sharedText.contains("نص عربي"), sharedText.take(40))

    // a Windows-1256 page used to arrive as replacement characters
    val cp1256 = java.nio.charset.Charset.forName("windows-1256")
    val cpFiles = LinkedHashMap<String, ByteArray>()
    cpFiles["META-INF/container.xml"] = container.toByteArray()
    cpFiles["OEBPS/content.opf"] = opfOf("كتاب قديم", listOf("c1" to "n1.xhtml"), null, null).toByteArray()
    cpFiles["OEBPS/n1.xhtml"] = xhtml("<p>" + para(3) + "</p>").toByteArray(cp1256)
    ck("epub windows-1256 page decoded", EpubReader.read(cpFiles, "x").chapters.joinToString(" ") { it.text }.contains("نص عربي"))

    // the metadata title is often the file's name
    ck("epub title drops a pdf prefix", EpubReader.read(
        bookOf(listOf("c1" to "n1.xhtml"), mapOf("n1.xhtml" to xhtml("<p>" + para(2) + "</p>")), title = "pdf ارتياض العلوم"), "x").title == "ارتياض العلوم")

    // a scan converted to EPUB is one file per page: 1,637 pages became 1,637 chapters
    val pages = (1..6).map { "c$it" to "p$it.xhtml" }
    val pageBodies = pages.associate { (_, href) -> href to xhtml("<p>" + "نص صفحة من الكتاب الممسوح ضوئيا. ".repeat(50) + "</p>") }
    val scanned = EpubReader.read(bookOf(pages, pageBodies), "x")
    // the test must fail if the grouping is removed: without it all six pages become one 8,400-char chapter
    ck("epub page-per-file grouped into chapters", scanned.chapters.size >= 2 && scanned.chapters.all { it.text.length in 4000..6000 }, "${scanned.chapters.size} ${scanned.chapters.map { it.text.length }}")

    // ---- docx: heading styles and text boxes
    val headDoc = "<?xml version=\"1.0\"?><w:document $w><w:body>" +
        "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>المقدمة</w:t></w:r></w:p>" +
        "<w:p><w:r><w:t>نص المقدمة في المخطوط العربي.</w:t></w:r></w:p>" +
        "<w:p><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>الفصل الأول</w:t></w:r></w:p>" +
        "<w:p><w:r><w:t>نص الفصل الأول في المخطوط العربي.</w:t></w:r></w:p></w:body></w:document>"
    val sections = DocxReader.sections(headDoc, "س")
    ck("docx headings become chapters", sections != null && sections.size == 2 && sections[0].title == "المقدمة", sections?.map { it.title }.toString())
    ck("docx headings carry their own text", sections != null && sections[1].text.contains("نص الفصل الأول") && !sections[1].text.contains("نص المقدمة"))
    ck("docx without heading styles has no sections", DocxReader.sections(docx, "س") == null)

    val textBox = "<?xml version=\"1.0\"?><w:document $w><w:body><w:p><w:r><w:t>قبل الصندوق</w:t></w:r>" +
        "<w:r><w:pict><w:txbxContent><w:p><w:r><w:t>نص الصندوق</w:t></w:r></w:p></w:txbxContent></w:pict></w:r></w:p></w:body></w:document>"
    val boxText = DocxReader.text(textBox)
    ck("docx text box read once", Regex("نص الصندوق").findAll(boxText).count() == 1, boxText)

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}
