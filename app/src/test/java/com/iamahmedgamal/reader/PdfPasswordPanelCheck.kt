package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.ui.Palette
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Controlled single window using the actual password body and exact dialog buttons. The separate
 * full-modal and Activity tests remain in the tree: this does not certify Android modal-window idling.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
class PdfPasswordPanelCheck {
    @get:Rule val compose = createComposeRule()

    @Test fun actualPasswordControlsRejectBlankBusyAndRetainNoPassword() {
        val password = mutableStateOf("")
        val busy = mutableStateOf(false)
        val wrong = mutableStateOf(false)
        val opened = mutableListOf<String>()
        val cancelled = mutableListOf<Boolean>()
        compose.setContent {
            MaterialTheme(colorScheme = Palette.light()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(20.dp)) {
                        PdfPasswordBody(password.value, wrong.value, busy.value) { password.value = it }
                        Row {
                            PdfPasswordCancelAction(busy.value, onCancel = { cancelled.add(true) })
                            PdfPasswordOpenAction(password.value, busy.value, onOpen = {
                                opened.add(password.value)
                                password.value = ""
                                busy.value = true
                            })
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("wrong-fixture")
        compose.onNodeWithText("Open").performClick()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").assertIsNotEnabled()
        compose.runOnIdle { busy.value = false; wrong.value = true }
        compose.onNodeWithText("That password is not right. Try again.").assertIsDisplayed()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("right-fixture")
        compose.onNodeWithText("Open").performClick()
        compose.runOnIdle { busy.value = false; wrong.value = false }
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(listOf("wrong-fixture", "right-fixture"), opened)
        assertEquals(listOf(true), cancelled)
    }
}
