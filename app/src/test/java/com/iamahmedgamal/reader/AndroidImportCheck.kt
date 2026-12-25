package com.iamahmedgamal.reader

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.extract.ImportLimits
import com.iamahmedgamal.reader.extract.ImportReason
import com.iamahmedgamal.reader.extract.Importer
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The actual Android Importer/Store path, entirely synthetic files and no OCR native/device dependency. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class AndroidImportCheck {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val store = Store(ctx)
    private val importer = Importer(ctx, store)
    private fun fixture(suffix: String) = File.createTempFile("rawi-import-test-", suffix, ctx.cacheDir)
    private fun zip(file: File, entries: Map<String, String>) {
        ZipOutputStream(file.outputStream()).use { out ->
            for ((name, content) in entries) {
                out.putNextEntry(ZipEntry(name)); out.write(content.toByteArray(Charsets.UTF_8)); out.closeEntry()
            }
        }
    }

    @Test fun localFilesAndBadArchive() {
        val initial = store.list().map { it.id }.toSet()
        val txt = fixture(".txt"); val epub = fixture(".epub"); val docx = fixture(".docx"); val bad = fixture(".epub")
        try {
            txt.writeText("My quiet harbour notebook. The keeper opened the door and looked across the sea.")
            val note = importer.fromUri(Uri.fromFile(txt), "text/plain", "note.txt")
            assertTrue(note.chapters.joinToString { it.text }.contains("keeper"))
            zip(epub, mapOf(
                "META-INF/container.xml" to "<container><rootfiles><rootfile full-path=\"OEBPS/book.opf\"/></rootfiles></container>",
                "OEBPS/book.opf" to "<package><metadata><title>Lantern Street</title></metadata><manifest><item id=\"c1\" href=\"one.xhtml\"/></manifest><spine><itemref idref=\"c1\"/></spine></package>",
                "OEBPS/one.xhtml" to "<html><body><h1>Chapter one</h1><p>The lantern keeper walked slowly along the harbour wall and found a letter.</p></body></html>",
                "OEBPS/image.bin" to "not book text"
            ))
            val book = importer.fromUri(Uri.fromFile(epub), "application/epub+zip", "lantern.epub")
            assertTrue(book.chapters.joinToString { it.text }.contains("harbour wall"))
            zip(docx, mapOf("word/document.xml" to "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p><w:r><w:t>هذه حكاية الراوي على شاطئ هادئ، نص واضح للتجربة فقط.</w:t></w:r></w:p></w:body></w:document>"))
            val word = importer.fromUri(Uri.fromFile(docx), "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "story.docx")
            assertTrue(word.chapters.joinToString { it.text }.contains("حكاية الراوي"))
            val beforeBad = store.list().map { it.id }.toSet()
            bad.writeText("not an archive")
            val problem = runCatching { importer.fromUri(Uri.fromFile(bad), "application/epub+zip", "bad.epub") }.exceptionOrNull()
            assertNotNull(problem)
            assertEquals(ImportReason.UNSUPPORTED, ImportReason.of(problem!!))
            assertEquals(beforeBad, store.list().map { it.id }.toSet())
        } finally {
            listOf(txt, epub, docx, bad).forEach { it.delete() }
            store.list().filterNot { it.id in initial }.forEach { store.delete(it.id) }
        }
    }

    @Test fun pdfEnglishLayerAndOversizedTextAreHonest() {
        val initial = store.list().map { it.id }.toSet()
        val pdf = fixture(".pdf"); val oversized = fixture(".txt")
        try {
            PDDocument().use { doc ->
                val page = PDPage(); doc.addPage(page)
                PDPageContentStream(doc, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 12f)
                    stream.newLineAtOffset(40f, 720f)
                    stream.showText("The harbour keeper opened the old notebook on a quiet winter morning.")
                    stream.newLineAtOffset(0f, -25f)
                    stream.showText("A lighthouse stood beside the water and the boats returned before sunset.")
                    stream.endText()
                }
                doc.save(pdf)
            }
            val book = importer.fromUri(Uri.fromFile(pdf), "application/pdf", "harbour.pdf")
            assertTrue(book.chapters.joinToString { it.text }.contains("lighthouse"))
            assertNull("English text PDF must not be queued as a scan", store.ocrNext(book.id))
            val beforeBad = store.list().map { it.id }.toSet()
            RandomAccessFile(oversized, "rw").use { it.setLength(ImportLimits.MAX_TEXT_BYTES + 1) }
            val problem = runCatching { importer.fromUri(Uri.fromFile(oversized), "text/plain", "too-large.txt") }.exceptionOrNull()
            assertNotNull(problem)
            assertEquals(ImportReason.TOO_LARGE, ImportReason.of(problem!!))
            assertEquals(beforeBad, store.list().map { it.id }.toSet())
        } finally {
            listOf(pdf, oversized).forEach { it.delete() }
            store.list().filterNot { it.id in initial }.forEach { store.delete(it.id) }
        }
    }
}
