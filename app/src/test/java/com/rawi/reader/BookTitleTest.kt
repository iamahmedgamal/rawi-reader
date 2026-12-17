package com.rawi.reader

import com.rawi.reader.importer.BookTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Names as they actually arrive from download sites. The library used to show the whole name,
 * site and hash included.
 */
class BookTitleTest {

    @Test
    fun `the real name of Ahmed's book becomes the book's title`() {
        assertEquals(
            "أيام مع الباشا",
            BookTitle.clean("أيام-مع-الباشا-kutub-pdf.net-6d43ade3-4ec22d88.pdf")
        )
    }

    @Test
    fun `download sites and ids are removed, other names are left alone`() {
        assertEquals("كتاب التوحيد", BookTitle.clean("كتاب_التوحيد_www.archive.org.pdf"))
        assertEquals("The Hobbit", BookTitle.clean("The-Hobbit-1lib.sk-a1b2c3d4.epub"))
        assertEquals("Sahih Bukhari", BookTitle.clean("Sahih-Bukhari.pdf"))
        // Separators become spaces: the title is what is left, without the dashes.
        assertEquals("رواية نسخة نهائية", BookTitle.clean("رواية - نسخة نهائية.pdf"))
        assertEquals("الفصل 3", BookTitle.clean("الفصل 3.docx"))
    }

    @Test
    fun `a name that is only a site and an id leaves nothing, so the caller falls back`() {
        assertTrue(BookTitle.clean("kutub-pdf.net-6d43ade3.pdf").isBlank())
    }
}
