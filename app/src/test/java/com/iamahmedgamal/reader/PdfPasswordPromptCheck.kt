package com.iamahmedgamal.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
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
        // AlertDialog lives in a separate Android window. Give it a measured host and use the
        // test clock explicitly rather than spinning Robolectric's idle loop on window/IME work.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = Palette.light()) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {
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
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("This file is locked").assertIsDisplayed()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("first-fixture")
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("Open").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("This file is locked").assertIsDisplayed()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").assertIsNotEnabled()
        compose.runOnIdle { busy.value = false; wrong.value = true }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("That password is not right. Try again.").assertIsDisplayed()
        compose.onNodeWithText("Open").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("second-fixture")
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("Open").performClick()
        compose.runOnIdle { busy.value = false; shown.value = false }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("This file is locked").assertDoesNotExist()
        assertEquals(listOf("first-fixture", "second-fixture"), attempts)
    }
}
