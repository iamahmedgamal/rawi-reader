package com.iamahmedgamal.reader

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.player.PlayState
import com.iamahmedgamal.reader.player.Reader
import com.iamahmedgamal.reader.ui.Palette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** No model/permission/network operation: missing narrator exposes one setup action, not Play. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "en-rUS-w411dp-h890dp-xxhdpi")
class ReaderVoiceSetupCheck {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun uninstalledNarratorIsSetupNotTextError() {
        val original = Reader.state.value
        try {
            compose.activityRule.scenario.onActivity { activity ->
                Reader.state.value = PlayState(title = "QA text fixture",
                    chapterTitle = "QA text fixture", chapterTitles = listOf("QA text fixture"),
                    sentIdx = 0, sentCount = 2, sentence = "A quiet garden.")
                activity.setContent { MaterialTheme(colorScheme = Palette.light()) { activity.ReaderScreen() } }
            }
            compose.waitForIdle()
            val a = compose.activity
            val location = java.lang.String.format(java.util.Locale.US, a.getString(R.string.chapter_of), 1, 1) +
                " · " + java.lang.String.format(java.util.Locale.US, a.getString(R.string.reader_chapter_position), 0)
            compose.onNodeWithText(location).assertIsDisplayed()
            compose.onNodeWithText(a.getString(R.string.reader_narrator_setup)).assertIsDisplayed()
            compose.onNodeWithText(a.getString(R.string.voice_unavailable)).assertDoesNotExist()
            compose.onNodeWithContentDescription(a.getString(R.string.play)).assertDoesNotExist()
            compose.onNodeWithContentDescription(a.getString(R.string.voice_title)).assertDoesNotExist()
            compose.onNodeWithText(a.getString(R.string.pack_open)).assertDoesNotExist()
            compose.onAllNodesWithText(a.getString(R.string.reader_setup_audio)).assertCountEquals(1)
            compose.onNodeWithText(a.getString(R.string.reader_setup_audio)).performClick()
            compose.onNodeWithText(a.getString(R.string.pack_title)).assertIsDisplayed()
            compose.onNodeWithText(a.getString(R.string.cancel)).performClick()
        } finally {
            compose.runOnIdle { Reader.state.value = original }
        }
    }
}
