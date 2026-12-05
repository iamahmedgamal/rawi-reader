package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.iamahmedgamal.reader.ui.LibraryView
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Frames of the real screens, rendered on the JVM under Robolectric.
 *
 * There is no phone and no emulator on this box, so a screenshot used to mean a drawing or nothing. These
 * render the actual composables at a stated device, locale and font scale. Record with:
 * `-Proborazzi.test.record=true`. Every frame is labelled with the commit it came from in
 * docs/SCREENSHOTS.md; a frame without that label is not evidence of anything.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
class ScreenShots {
    @get:Rule val compose = createComposeRule()

    // Run only when asked (`-Pscreens=true`): a screenshot must never be the reason a normal test run is
    // slow or hangs. On this box the Robolectric setup alone does not finish; on a runner it does.
    @Before fun onlyWhenAsked() = assumeTrue(System.getProperty("screens") == "true")

    private val light = com.iamahmedgamal.reader.ui.Palette.light()
    private val dark = com.iamahmedgamal.reader.ui.Palette.dark()

    private fun rows() = listOf(
        LibRow("a1", "الأيام", LibraryView.Kind.PDF, LibraryView.Status.READING, "c3", 0, 0),
        LibRow("a2", "مقدمة ابن خلدون", LibraryView.Kind.EPUB, LibraryView.Status.NEW, "", 0, 0),
        LibRow("a3", "حكايات مصرية", LibraryView.Kind.PDF, LibraryView.Status.SCANNING, "p12", 3, 20),
        LibRow("a4", "رسائل إلى ابنتي", LibraryView.Kind.TEXT, LibraryView.Status.NEW, "", 0, 0),
        // the two new states, so a frame can show them: a place that had to move, and a book read to its end
        LibRow("a5", "زقاق المدق", LibraryView.Kind.PDF, LibraryView.Status.READING, "p42", 0, 0,
            note = "القراءة وقفت عند الصفحة ٤٢. تكمل من هنا؟"),
        LibRow("a6", "بين القصرين", LibraryView.Kind.PDF, LibraryView.Status.READING, "c3", 0, 0, finished = true),
    )

    @Composable
    private fun Frame(scheme: androidx.compose.material3.ColorScheme, content: @Composable () -> Unit) {
        MaterialTheme(colorScheme = scheme) {
            Surface(Modifier.fillMaxSize(), color = scheme.background) { content() }
        }
    }

    @Test fun libraryEmpty() {
        compose.setContent { Frame(light) { LibraryScreen(emptyList(), false, {}, {}, {}, {}, {}, {}, { 0L }) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-empty.png")
    }

    @Test fun libraryWithBooks() {
        compose.setContent { Frame(light) { LibraryScreen(rows(), false, {}, {}, {}, {}, {}, {}, { 0L }) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-books.png")
    }

    @Test fun readingColumn() {
        compose.setContent {
            Frame(light) {
                com.iamahmedgamal.reader.SentenceColumn(
                    "وكان يجلس كل مساء على المقعد نفسه، ينتظر أن يمر به أحد فيسأله عن يومه. " +
                        "ولم يكن يعرف أن الوقت الذي يمر أمامه هو العمر كله، لا ساعة ولا ساعتين. " +
                        "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.",
                    "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.",
                    4,
                    Modifier.fillMaxSize(),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reading-column.png")
    }

    @Test fun libraryWithBooksDark() {
        compose.setContent { Frame(dark) { LibraryScreen(rows(), false, {}, {}, {}, {}, {}, {}, { 0L }) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-books-dark.png")
    }

    // the smallest phone and the largest font: a column that only works at one size is not a reading surface
    @Test
    @Config(sdk = [31], qualifiers = "ar-rEG-w320dp-h640dp-xhdpi")
    fun readingColumnSmall() {
        compose.setContent {
            Frame(light) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                        density = androidx.compose.ui.platform.LocalDensity.current.density,
                        fontScale = 2f,
                    ),
                ) {
                    com.iamahmedgamal.reader.SentenceColumn(
                        LONG,
                        "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.",
                        4,
                        Modifier.fillMaxSize(),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reading-column-small.png")
    }

    // the same column with a sentence long enough to run past the fold: the highlighted word has to stay
    // where the eye is, or the highlight is a fact about a word nobody can see
    @Test
    fun readingColumnLong() {
        compose.setContent {
            Frame(light) {
                com.iamahmedgamal.reader.SentenceColumn(
                    LONG,
                    "وكان يجلس كل مساء على المقعد نفسه، ينتظر أن يمر به أحد فيسأله عن يومه، ثم يعود إلى بيته " +
                        "فيحسب ما قاله وما لم يقله، ويعد الساعات حتى الصباح، ثم جاء الصباح كما جاء غيره، إلا " +
                        "أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه ولا أن يشتريه ولا أن يتركه.",
                    40,
                    Modifier.fillMaxSize(),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reading-column-long.png")
    }

    // the picker's list body, with rows the way a phone with a few Arabic voices would build them
    @Test
    fun voicePicker() {
        val rows = listOf(
            com.iamahmedgamal.reader.ui.VoiceRow("ar-eg-x-ism", "العربية (مصر)", "أنثى", false, true, true),
            com.iamahmedgamal.reader.ui.VoiceRow("ar-sa-x-msa", "العربية (فصحى)", "ذكر", false, false, false),
            com.iamahmedgamal.reader.ui.VoiceRow("ar-x-msa-local", "العربية (السعودية)", "ذكر", false, false, false),
            com.iamahmedgamal.reader.ui.VoiceRow("en-us-x-sfg", "الإنجليزية (الولايات المتحدة)", "", true, false, false),
        )
        compose.setContent {
            Frame(light) {
                Surface(Modifier.fillMaxSize(), color = light.surface) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(24.dp)) {
                        com.iamahmedgamal.reader.ui.VoicePickerBody(
                            rows = rows,
                            query = "",
                            onQuery = {},
                            lang = "ar",
                            onLang = {},
                            ready = true,
                            failed = false,
                            defaultChosen = false,
                            onDismiss = {},
                            onDefault = {},
                            onFav = {},
                            onPick = {},
                            onPreview = {},
                            onOpenTts = {},
                        )
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/voice-picker.png")
    }

    private companion object {
        const val LONG =
            "وكان يجلس كل مساء على المقعد نفسه، ينتظر أن يمر به أحد فيسأله عن يومه. " +
                "ولم يكن يعرف أن الوقت الذي يمر أمامه هو العمر كله، لا ساعة ولا ساعتين. " +
                "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه."
    }
}
