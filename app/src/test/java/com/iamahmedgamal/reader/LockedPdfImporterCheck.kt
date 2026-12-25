package com.iamahmedgamal.reader

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.extract.ImportReason
import com.iamahmedgamal.reader.extract.Importer
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Real encrypted document import and store, independent of Compose clock/idling. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class LockedPdfImporterCheck {
    @Test fun wrongPasswordDoesNotCreateBookAndCorrectPasswordOpens() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val store = Store(ctx)
        val importer = Importer(ctx, store)
        val initial = store.list().map { it.id }.toSet()
        val pdf = File.createTempFile("locked-pdf-fixture-", ".pdf", ctx.cacheDir)
        try {
            PDDocument().use { doc ->
                val page = PDPage(); doc.addPage(page)
                PDPageContentStream(doc, page).use {
                    it.beginText(); it.setFont(PDType1Font.HELVETICA, 12f)
                    it.newLineAtOffset(40f,720f)
                    it.showText("The harbour keeper opened a notebook on a quiet winter morning.")
                    it.newLineAtOffset(0f,-25f)
                    it.showText("A lighthouse stood beside the water and the boats returned before sunset.")
                    it.endText()
                }
                val policy = StandardProtectionPolicy("owner-fixture", "right-fixture", AccessPermission())
                policy.encryptionKeyLength = 128
                doc.protect(policy); doc.save(pdf)
            }
            val uri = Uri.fromFile(pdf)
            for (password in listOf(null, "wrong-fixture")) {
                val failure = runCatching { importer.fromUri(uri, "application/pdf", "locked.pdf", password) }
                    .exceptionOrNull() ?: error("Locked PDF unexpectedly imported")
                assertEquals(ImportReason.LOCKED, ImportReason.of(failure))
                assertEquals(initial, store.list().map { it.id }.toSet())
            }
            val opened = importer.fromUri(uri, "application/pdf", "locked.pdf", "right-fixture")
            assertEquals(initial + opened.id, store.list().map { it.id }.toSet())
            assertTrue(opened.chapters.joinToString { it.text }.contains("lighthouse"))
        } finally {
            store.list().filterNot { it.id in initial }.forEach { store.delete(it.id) }
            pdf.delete()
        }
    }
}
