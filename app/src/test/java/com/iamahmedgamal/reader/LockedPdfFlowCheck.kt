package com.iamahmedgamal.reader

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iamahmedgamal.reader.data.Store
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Actual activity library -> encrypted local PDF -> retry/cancel/retry, no network or device OCR. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
class LockedPdfFlowCheck {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() { Store(ctx).seenIntro = true }
    }).around(compose)

    private fun waitFor(label: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun lockedFileFromLibraryCanRetryCancelAndOpen() {
        val store = Store(ctx)
        val initial = store.list().map { it.id }.toSet()
        val pdf = File.createTempFile("readvoxa-locked-test-", ".pdf", ctx.cacheDir)
        val second = File.createTempFile("readvoxa-locked-second-", ".pdf", ctx.cacheDir)
        try {
            PDDocument().use { doc ->
                val page = PDPage(); doc.addPage(page)
                PDPageContentStream(doc, page).use { stream ->
                    stream.beginText(); stream.setFont(PDType1Font.HELVETICA, 12f)
                    stream.newLineAtOffset(40f, 720f)
                    stream.showText("The harbour keeper opened a notebook on a quiet winter morning.")
                    stream.newLineAtOffset(0f, -25f)
                    stream.showText("A lighthouse stood beside the water and the boats returned before sunset.")
                    stream.endText()
                }
                val policy = StandardProtectionPolicy("fixture-owner", "fixture-pass", AccessPermission())
                policy.encryptionKeyLength = 128
                doc.protect(policy)
                doc.save(pdf)
            }
            pdf.copyTo(second, overwrite = true)
            fun submit(file: File = pdf) {
                compose.activityRule.scenario.onActivity {
                    InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it,
                        Intent(Intent.ACTION_VIEW).setDataAndType(Uri.fromFile(file), "application/pdf"))
                }
            }
            val title = compose.activity.getString(R.string.pdf_password_title)
            val open = compose.activity.getString(R.string.pdf_password_open)
            val wrong = compose.activity.getString(R.string.pdf_password_wrong)
            val cancel = compose.activity.getString(R.string.cancel)
            submit()
            waitFor(title)
            compose.onNodeWithText(open).assertIsNotEnabled()
            // An independently shared file replaces the pending gate and must not inherit its password.
            compose.onNode(hasSetTextAction()).performTextInput("do-not-keep-this")
            submit(second)
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText(open).fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(open).assertIsNotEnabled()
            compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.waitUntil(15_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty() }
            assertEquals(initial, store.list().map { it.id }.toSet())
            submit()
            waitFor(title)
            compose.onNodeWithText(open).assertIsNotEnabled()
            compose.onNode(hasSetTextAction()).performTextInput("wrong-fixture-password")
            compose.mainClock.advanceTimeBy(200)
            compose.onNodeWithText(open).performClick()
            waitFor(wrong)
            assertEquals(initial, store.list().map { it.id }.toSet())
            compose.onNodeWithText(open).assertIsNotEnabled() // rejected password was not retained
            compose.onNodeWithText(cancel).performClick()
            compose.mainClock.advanceTimeBy(300)
            compose.onNodeWithText(title).assertDoesNotExist()
            assertEquals(initial, store.list().map { it.id }.toSet())
            submit()
            waitFor(title)
            compose.onNode(hasSetTextAction()).performTextInput("fixture-pass")
            compose.mainClock.advanceTimeBy(200)
            compose.onNodeWithText(open).performClick()
            waitFor(compose.activity.getString(R.string.review_title))
            compose.onNodeWithText(title).assertDoesNotExist()
            val imported = store.list().filterNot { it.id in initial }
            assertEquals(1, imported.size)
            assertTrue(store.load(imported.single().id)!!.chapters.joinToString { it.text }.contains("lighthouse"))
        } finally {
            store.list().filterNot { it.id in initial }.forEach { store.delete(it.id) }
            pdf.delete()
            second.delete()
        }
    }
}
