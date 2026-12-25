package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.extract.PageText
import com.iamahmedgamal.reader.ui.Palette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "en-rUS-w320dp-h700dp-xhdpi")
class AccessibleTextCheck {
    @get:Rule val compose = createComposeRule()

    @Test fun exactExtractedPageIsExposedAsText() {
        compose.setContent {
            MaterialTheme(colorScheme = Palette.dark(true)) {
                AccessibleReadingText("A lighthouse across the quiet harbour.", 42, 1f, Modifier.fillMaxSize())
            }
        }
        compose.onNodeWithText("Extracted text — page 42").assertIsDisplayed()
        compose.onNodeWithText("A lighthouse across the quiet harbour.").assertIsDisplayed()
    }

    @Test fun missingTextDoesNotInventPageContent() {
        compose.setContent {
            MaterialTheme(colorScheme = Palette.light()) {
                AccessibleReadingText(null, 7, 1f, Modifier.fillMaxSize())
            }
        }
        compose.onNodeWithText("Extracted text — page 7").assertIsDisplayed()
        compose.onNodeWithText("Text is not ready to show.").assertIsDisplayed()
    }

    @Test fun unreadableGuardIsVisibleRatherThanRawSentinel() {
        compose.setContent {
            MaterialTheme(colorScheme = Palette.light()) {
                AccessibleReadingText(PageText.markLine(12, PageText.Quality.NOT_TEXT), 12, 1f, Modifier.fillMaxSize())
            }
        }
        compose.onNodeWithText("Page 12 is not clear, so we will read what comes after it").assertIsDisplayed()
        compose.onNodeWithText(PageText.markLine(12, PageText.Quality.NOT_TEXT)).assertDoesNotExist()
    }
}
