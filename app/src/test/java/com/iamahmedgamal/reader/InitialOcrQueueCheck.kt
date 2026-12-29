package com.iamahmedgamal.reader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.data.Chapter
import com.iamahmedgamal.reader.data.Store
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Android-side regression for the precise persisted-state process-death window. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class InitialOcrQueueCheck {
    @Test fun visibleScanRecoversWithoutPreferenceAndMissingSourceStops() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val id = "ocr-queue-fixture"
        val first = Store(ctx)
        first.sourcePdf(id).writeText("synthetic file, only presence is inspected here")
        try {
            first.addOcr("Fictional scan", listOf(Chapter("Pages 1–8", "", 1)), id, 8)
            val prefs = ctx.getSharedPreferences("progress", Context.MODE_PRIVATE)
            assertTrue(prefs.edit().remove("ocr_$id").commit())
            val recovered = Store(ctx)
            assertEquals(listOf(id), recovered.pendingOcr().filter { it == id })
            assertEquals(0, recovered.ocrNext(id))
            assertEquals(1, recovered.list().count { it.id == id })
            assertEquals(listOf(id), Store(ctx).pendingOcr().filter { it == id })
            recovered.sourcePdf(id).delete()
            val missing = Store(ctx)
            assertFalse(missing.pendingOcr().contains(id))
            assertNull(missing.ocrNext(id))
            assertEquals(1, missing.ocrNote(id))
            assertNotNull(missing.load(id))
        } finally { first.delete(id) }
    }
}
