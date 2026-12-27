package com.iamahmedgamal.reader

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.iamahmedgamal.reader.player.PlayState
import com.iamahmedgamal.reader.player.Reader
import com.iamahmedgamal.reader.ui.Palette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real reader composable, synthetic playback state: no service start, voice or network operations. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "ar-rEG-w320dp-h700dp-xhdpi")
class ReaderCompactLayoutCheck {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun arabicLargeTextKeepsDocumentAndControlsUnderMultipleErrors() {
        val original = Reader.state.value
        val sentence = "النص الحالي ظاهر للقارئ."
        try {
            compose.activityRule.scenario.onActivity { activity ->
                Reader.state.value = PlayState(
                    title = "دفاتر الميناء", chapterTitle = "الفصل الأول", chapterTitles = listOf("الفصل الأول"),
                    sentCount = 3, sentence = sentence, ocrStoppedPage = 7, ocrRetryable = true,
                    voiceMissing = true, voiceNeedsNetwork = true,
                )
                activity.setContent {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                        MaterialTheme(colorScheme = Palette.dark(true)) { activity.ReaderScreen() }
                    }
                }
            }
            compose.waitForIdle()
            val a = compose.activity
            for (res in listOf(R.string.previous, R.string.next,
                R.string.reader_display, R.string.reader_details,
                R.string.back, R.string.chapters, R.string.search_book)) {
                compose.onNodeWithContentDescription(a.getString(res))
                    .assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            }
            compose.onNodeWithContentDescription(a.getString(R.string.play)).assertDoesNotExist()
            compose.onNodeWithContentDescription(a.getString(R.string.before_sleep)).assertDoesNotExist()
            compose.onNodeWithContentDescription(a.getString(R.string.voice_title)).assertDoesNotExist()
            compose.onNodeWithText(a.getString(R.string.reader_setup_audio))
                .assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            if (System.getProperty("screens") == "true")
                compose.onRoot().captureRoboImage("build/screenshots/reader-320-rtl-200-errors.png")
            // Titles.show intentionally wraps the file name in FSI/PDI. The exact user-facing
            // text includes those bidi controls; don't assert a different raw string.
            val displayedTitle = com.iamahmedgamal.reader.ui.Titles.show("دفاتر الميناء")
            println("Adaptive title bounds: " + compose.onNodeWithText(displayedTitle).getUnclippedBoundsInRoot())
            compose.onNodeWithText(displayedTitle).assertIsDisplayed()
            val location = java.lang.String.format(java.util.Locale.US, a.getString(R.string.chapter_of), 1, 1) +
                " · " + java.lang.String.format(java.util.Locale.US, a.getString(R.string.reader_chapter_position), 0)
            compose.onNodeWithText(location).assertIsDisplayed()
            compose.onNodeWithText(sentence).assertIsDisplayed()
            compose.onNodeWithText(a.getString(R.string.no_voice)).assertDoesNotExist()
            compose.onNodeWithContentDescription(a.getString(R.string.reader_details)).performClick()
            // A disabled device fallback must not suggest Android TTS settings, even under stale error state.
            compose.onNodeWithText(a.getString(R.string.no_voice)).assertDoesNotExist()
            compose.onNodeWithText(a.getString(R.string.voice_local_unavailable_body)).performScrollTo().assertIsDisplayed()
        } finally {
            compose.runOnIdle { Reader.state.value = original }
        }
    }
}
