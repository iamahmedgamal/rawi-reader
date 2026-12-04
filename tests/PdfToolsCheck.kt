import com.iamahmedgamal.reader.tools.PdfTools
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDStream
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

/** A one-page PDF holding [text]. */
fun makePdf(text: String): ByteArray {
    val doc = PDDocument()
    val page = PDPage()
    doc.addPage(page)
    PDPageContentStream(doc, page).use { cs ->
        cs.beginText(); cs.setFont(PDType1Font.HELVETICA, 12f); cs.newLineAtOffset(50f, 700f)
        cs.showText(text); cs.endText()
    }
    val out = ByteArrayOutputStream(); doc.save(out); doc.close()
    return out.toByteArray()
}

/** A one-page PDF whose content stream is stored raw (no compression), as scanned-book tools write it. */
fun makeFatPdf(repeat: Int): ByteArray {
    val doc = PDDocument()
    val page = PDPage()
    doc.addPage(page)
    val ops = "0.5 0.5 0.5 RG 10 10 200 200 re S\n".repeat(repeat).toByteArray()
    page.setContents(PDStream(doc, ByteArrayInputStream(ops))) // unfiltered on purpose
    doc.documentCatalog.metadata = null
    val out = ByteArrayOutputStream(); doc.save(out); doc.close()
    return out.toByteArray()
}

fun png(color: Int): ByteArray {
    val img = BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB)
    for (x in 0 until 120) for (y in 0 until 80) img.setRGB(x, y, color)
    val out = ByteArrayOutputStream(); ImageIO.write(img, "png", out)
    return out.toByteArray()
}

fun main() {
    val a = makePdf("first page of the alpha document")
    val b = makePdf("the beta file has its own words")

    // ---- merge
    val both = PdfTools.merge(listOf(a, b))
    ck("merge page count", PdfTools.pageCount(both) == 2)
    val text = PdfTools.extractText(both)
    ck("merge keeps first text", text.contains("alpha document"))
    ck("merge keeps second text", text.contains("beta file"))
    ck("merge of one is that one", PdfTools.pageCount(PdfTools.merge(listOf(a))) == 1)

    // ---- split
    val parts = PdfTools.split(both, listOf(1..1, 2..2))
    ck("split makes two files", parts.size == 2)
    ck("split first is alpha", PdfTools.extractText(parts[0]).contains("alpha"))
    ck("split second is beta", PdfTools.extractText(parts[1]).contains("beta"))
    ck("split range picks pages", PdfTools.extractText(PdfTools.split(both, listOf(2..2))[0]).contains("beta"))
    val outOfRange = try { PdfTools.split(both, listOf(1..5)); false } catch (e: PdfTools.PdfError) { true }
    ck("split outside pages refused", outOfRange)

    // ---- unlock: owner-restricted, empty user password
    val locked1 = PDDocument.load(a)
    locked1.protect(StandardProtectionPolicy("ownerpass", "", AccessPermission()))
    val l1 = ByteArrayOutputStream(); locked1.save(l1); locked1.close()
    ck("restricted pdf is encrypted", PDDocument.load(l1.toByteArray()).use { it.isEncrypted })
    val free1 = PdfTools.unlock(l1.toByteArray())
    ck("unlock needs no password when user password is empty", PDDocument.load(free1).use { !it.isEncrypted })
    ck("unlocked text intact", PdfTools.extractText(free1).contains("alpha"))

    // ---- unlock: real user password
    val locked2 = PDDocument.load(a)
    locked2.protect(StandardProtectionPolicy("ownerpass", "user123", AccessPermission()))
    val l2 = ByteArrayOutputStream(); locked2.save(l2); locked2.close()
    val noPass = try { PdfTools.unlock(l2.toByteArray()); false } catch (e: PdfTools.PdfError) { true }
    ck("wrong or missing password refused", noPass)
    val free2 = PdfTools.unlock(l2.toByteArray(), "user123")
    ck("password unlocks", PDDocument.load(free2).use { !it.isEncrypted })
    ck("password-unlocked text intact", PdfTools.extractText(free2).contains("alpha"))

    // ---- images to pdf
    val gallery = PdfTools.imagesToPdf(listOf(png(0x3366cc), png(0xcc6633)))
    ck("two images two pages", PdfTools.pageCount(gallery) == 2)
    ck("image pdf is a4", PDDocument.load(gallery).use {
        val r = it.getPage(0).mediaBox; Math.abs(r.width - 595f) < 2f && Math.abs(r.height - 842f) < 2f
    })
    val fit = PdfTools.fitInto(200f, 100f, 595f, 842f)
    ck("fit keeps aspect", Math.abs(fit[0] / fit[1] - 2f) < 0.01f, fit.joinToString())
    ck("fit centered", Math.abs(fit[2] - (595f - fit[0]) / 2f) < 0.01f)

    // ---- compress-light
    val fat = makeFatPdf(40000)
    val slim = PdfTools.compressLight(fat)
    ck("compressed opens, same pages", PdfTools.pageCount(slim) == 1)
    ck("compressed is smaller", slim.size < fat.size / 2, "${fat.size} -> ${slim.size}")
    val sameText = PdfTools.compressLight(a)
    ck("already-tight pdf stays readable", PdfTools.extractText(sameText).contains("alpha"))

    // ---- page range parsing
    ck("ranges parsed", PdfTools.parseRanges("1-3,5", 10) == listOf(1..3, 5..5))
    ck("ranges arabic digits", PdfTools.parseRanges("٢-٤", 10) == listOf(2..4))
    ck("single page", PdfTools.parseRanges("7", 10) == listOf(7..7))
    val badRange = try { PdfTools.parseRanges("4-2", 10); false } catch (e: PdfTools.PdfError) { true }
    ck("reversed range refused", badRange)
    val emptyRange = try { PdfTools.parseRanges(" ", 10); false } catch (e: PdfTools.PdfError) { true }
    ck("empty ranges refused", emptyRange)

    println(if (failed == 0) "ALL PASS" else "$failed FAILED")
    if (failed > 0) kotlin.system.exitProcess(1)
}
