package com.iamahmedgamal.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.ui.Palette
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Controlled actual dialog interaction; separate from asynchronous Android importer and activity tests. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
class PdfPasswordPromptCheck {
    @get:Rule val compose = createComposeRule()

    @Test fun wrongPasswordKeepsDialogMountedAndClearsField() {
        val password = mutableStateOf("")
        val busy = mutableStateOf(false)
        val wrong = mutableStateOf(false)
        val shown = mutableStateOf(true)
        val attempts = mutableListOf<String>()
        compose.setContent {
            MaterialTheme(colorScheme = Palette.light()) {
                if (shown.value) PdfPasswordPrompt(
                    password = password.value,
                    wrong = wrong.value,
                    busy = busy.value,
                    onPassword = { password.value = it },
                    onOpen = {
                        attempts.add(password.value)
                        password.value = ""
                        busy.value = true
                    },
                    onCancel = { shown.value = false },
                )
            }
        }
        compose.onNodeWithText("This file is locked").assertIsDisplayed()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("first-fixture")
        compose.onNodeWithText("Open").performClick()
        compose.onNodeWithText("This file is locked").assertIsDisplayed()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").assertIsNotEnabled()
        compose.runOnIdle { busy.value = false; wrong.value = true }
        compose.onNodeWithText("That password is not right. Try again.").assertIsDisplayed()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("second-fixture")
        compose.onNodeWithText("Open").performClick()
        compose.runOnIdle { busy.value = false; shown.value = false }
        compose.onNodeWithText("This file is locked").assertDoesNotExist()
        assertEquals(listOf("first-fixture", "second-fixture"), attempts)
    }
}
