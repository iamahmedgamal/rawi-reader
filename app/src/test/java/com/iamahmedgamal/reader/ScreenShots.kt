package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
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
        // one fact, one sentence: the card carries the statement and the «كمل» chip is its question,
        // and the cell shows the same statement in its smaller type
        LibRow("a1", "دفاتر الميناء", LibraryView.Kind.PDF, LibraryView.Status.READING, "c3", 0, 0,
            note = "القراءة وقفت عند الصفحة ٤٢",
            cellNote = "وقفت عند صفحة ٤٢",
            // the string the app composes once a book has five minutes of measured listening behind it
            timeLeft = "فاضل حوالي ٥٠ دقيقة"),
        LibRow("a2", "على رصيف المحطة", LibraryView.Kind.EPUB, LibraryView.Status.NEW, "", 0, 0),
        LibRow("a3", "حكايات شارع النور", LibraryView.Kind.PDF, LibraryView.Status.SCANNING, "p12", 3, 20),
        LibRow("a4", "رسائل من الشتا", LibraryView.Kind.TEXT, LibraryView.Status.NEW, "", 0, 0),
        // the two new states, so a frame can show them: a place that had to move, and a book read to its end
        LibRow("a5", "مقهى آخر النهار", LibraryView.Kind.PDF, LibraryView.Status.READING, "p42", 0, 0,
            note = "القراءة وقفت عند الصفحة ٤٢",
            cellNote = "وقفت عند صفحة ٤٢"),
        // the combination that used to contradict: read to the end and still carrying a place and a note.
        // The state machine says «خلصته» and nothing else, so the cell is never empty and never two states.
        LibRow("a6", "ضوء النافذة", LibraryView.Kind.PDF, LibraryView.Status.READING, "p42", 0, 0,
            note = "القراءة وقفت عند الصفحة ٤٢",
            cellNote = "وقفت عند صفحة ٤٢", finished = true),
        // a deliberately long status: the longest sentence the store can put under a cover. It has to stay
        // inside its own card, and two lines with an ellipsis is what that has to look like.
        LibRow("a7", "ورق الياسمين", LibraryView.Kind.PDF, LibraryView.Status.READING, "p42", 0, 0,
            note = "مكانك اتغير لأن الصفحة اتقصرت، رجعناك لأول جملة فيها",
            cellNote = "مكانك اتغير لأن الصفحة اتقصرت، رجعناك لأول جملة فيها"),
    )

    @Composable
    private fun Frame(scheme: androidx.compose.material3.ColorScheme, content: @Composable () -> Unit) {
        MaterialTheme(colorScheme = scheme) {
            Surface(Modifier.fillMaxSize(), color = scheme.background) { content() }
        }
    }

    @Test fun libraryEmpty() {
        compose.setContent { Frame(light) { LibraryScreen(emptyList(), false, {}, {}, {}, {}, {}, {}, { 0L }, onListen = {}) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-empty.png")
    }

    @Test
    @Config(sdk = [31], qualifiers = "en-rUS-w320dp-h700dp-xhdpi")
    fun libraryClearSearch() {
        compose.setContent { Frame(light) { ShelfFrame(englishRows()) } }
        compose.onNode(hasSetTextAction()).performTextInput("Harbour")
        compose.onNodeWithContentDescription("Clear search").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Clear search").assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/screenshots/library-clear-search.png")
    }

    @Test
    @Config(sdk = [31], qualifiers = "ar-rEG-w320dp-h700dp-xhdpi")
    fun firstBookCompactArtworkAndAction() {
        var picked = false
        compose.setContent {
            Frame(com.iamahmedgamal.reader.ui.Palette.dark(amoled = true)) {
                LibraryScreen(emptyList(), false, { picked = true }, {}, {}, {}, {}, {}, { 0L }, onListen = {})
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/library-empty-320-rtl-amoled.png")
        compose.onNodeWithText("أضف كتاب").assertIsDisplayed().performClick()
        compose.onNodeWithText("من ملف").assertIsDisplayed().performClick()
        compose.runOnIdle { org.junit.Assert.assertTrue(picked) }
    }

    @Test fun libraryWithBooks() {
        compose.setContent { Frame(light) { ShelfFrame(rows()) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-books.png")
    }

    @Composable
    private fun ShelfFrame(books: List<LibRow>) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            com.iamahmedgamal.reader.ui.LibraryTopBar({}, {}, {}, {}, showDeveloperActions = false)
            LibraryScreen(books, false, {}, {}, {}, {}, {}, {}, { 0L }, onListen = {})
        }
    }

    private fun englishRows() = listOf(
        LibRow("e1", "Harbour Notebooks", LibraryView.Kind.PDF, LibraryView.Status.READING, "c3", 0, 0,
            note = "Reading stopped at page 42", cellNote = "Page 42", timeLeft = "About 50 minutes left"),
        LibRow("e2", "On the Station Platform", LibraryView.Kind.EPUB, LibraryView.Status.NEW, "", 0, 0),
        LibRow("e3", "Stories from Lantern Street", LibraryView.Kind.PDF, LibraryView.Status.SCANNING, "p12", 3, 20),
        LibRow("e4", "Letters from Winter", LibraryView.Kind.TEXT, LibraryView.Status.NEW, "", 0, 0)
    )

    @Test
    @Config(sdk = [31], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun libraryEnglish() {
        compose.setContent { Frame(light) { ShelfFrame(englishRows()) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-english.png")
    }

    @Test
    @Config(sdk = [31], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun libraryEnglishDark() {
        compose.setContent { Frame(dark) { ShelfFrame(englishRows()) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-english-dark.png")
    }

    @Test
    @Config(sdk = [31], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun narratorPackConsent() {
        compose.setContent { Frame(light) {
            com.iamahmedgamal.reader.ui.NarratorPackDialog(onDismiss = {}, onReady = {})
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Download 129 MB").assertIsNotEnabled()
        // This test never presses Download. Consent is a deliberate UI action, not a launch side effect.
        captureScreenRoboImage("build/screenshots/narrator-pack-consent.png")
    }

    @Test
    @Config(sdk = [31], qualifiers = "ar-rEG-w320dp-h700dp-xhdpi")
    fun libraryCompact320Actions() {
        var deleted: String? = null
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                    com.iamahmedgamal.reader.ui.LibraryTopBar({}, {}, {}, {}, showDeveloperActions = false)
                    LibraryScreen(rows().take(1), false, {}, {}, {}, {}, { deleted = it.id }, {}, { 0L }, onListen = {})
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/library-320-rtl.png")
        // The only book is also the featured book; its menu must still be reachable on a 320dp phone.
        compose.onNodeWithContentDescription("خيارات الكتاب").assertIsDisplayed().performClick()
        compose.onNodeWithText("حذف").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals("a1", deleted) }
    }

    @Test
    @Config(sdk = [31], qualifiers = "en-rUS-w700dp-h900dp-xhdpi")
    fun libraryWideShelf() {
        compose.setContent { Frame(light) { ShelfFrame(englishRows()) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-wide-en.png")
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
        compose.setContent { Frame(dark) { ShelfFrame(rows()) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-books-dark.png")
    }

    // the import sheet, as the sheet he sees: up from the bottom edge, handle, three tiled rows, and the
    // line that says what happens to the file before he picks one. A ModalBottomSheet is its own window and
    // does not render here, so the frame composes the same body over the library the sheet covers.
    @Test
    fun libraryAddSheet() {
        compose.setContent { Frame(light) { SheetFrame(light) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-add-sheet.png")
    }

    @Test
    fun libraryAddSheetDark() {
        compose.setContent { Frame(dark) { SheetFrame(dark) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-add-sheet-dark.png")
    }

    @Composable
    private fun SheetFrame(scheme: androidx.compose.material3.ColorScheme) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = scheme.background) {
                LibraryScreen(rows(), false, {}, {}, {}, {}, {}, {}, { 0L }, onListen = {})
            }
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x6B000000)))
            androidx.compose.material3.Surface(
                Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth(),
                color = scheme.surfaceContainerLow,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            ) { com.iamahmedgamal.reader.AddSheetBody({}, {}, {}) }
        }
    }

    // The settings sheet the gear opens, composed over the library the same way the add sheet is: a
    // ModalBottomSheet is its own window and does not render here, so the frame shows the body it shows.
    @androidx.compose.runtime.Composable
    private fun SettingsFrame(scheme: androidx.compose.material3.ColorScheme, mode: Int) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = scheme.background) {
                LibraryScreen(rows(), false, {}, {}, {}, {}, {}, {}, { 0L }, onListen = {})
            }
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0x6B000000)))
            androidx.compose.material3.Surface(
                Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth(),
                color = scheme.surfaceContainerLow,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            ) { com.iamahmedgamal.reader.ui.SettingsSheetBody(mode, {}, onLanguage = {}) }
        }
    }

    // The library bar with its four actions, so the gear that opens the settings sheet is a thing he can
    // see rather than a thing I claim exists. The bar lives in the Activity, which no other frame renders.
    @androidx.compose.runtime.Composable
    private fun BarFrame(scheme: androidx.compose.material3.ColorScheme) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            com.iamahmedgamal.reader.ui.LibraryTopBar({}, {}, {}, {})
            LibraryScreen(rows(), false, {}, {}, {}, {}, {}, {}, { 0L }, onListen = {})
        }
    }

    // The voice line under the reader's controls, both states: the bundled voice states itself, and a build
    // with no bundled voice keeps the picker. This is the control the "no list of voices" rule changed.
    @Test
    fun voiceLineBundled() {
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column(Modifier.padding(20.dp)) {
                    com.iamahmedgamal.reader.VoiceLine(label = "صوت عربي تجريبي") {}
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/voice-line-bundled.png")
    }

    @Test
    fun voiceLinePicker() {
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column(Modifier.padding(20.dp)) {
                    com.iamahmedgamal.reader.VoiceLine(label = "العربية، مصر") {}
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/voice-line-picker.png")
    }

    @Test
    fun libraryTopBar() {
        compose.setContent { Frame(light) { BarFrame(light) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-topbar.png")
    }

    @Test
    fun libraryTopBarDark() {
        compose.setContent { Frame(dark) { BarFrame(dark) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-topbar-dark.png")
    }

    @Test
    fun settingsSheet() {
        compose.setContent { Frame(light) { SettingsFrame(light, 0) } }
        compose.onRoot().captureRoboImage("build/screenshots/settings-sheet.png")
    }

    // amoled, because that is the case where a sheet can vanish into the page: pure black behind it
    @Test
    fun settingsSheetDark() {
        val amoled = com.iamahmedgamal.reader.ui.Palette.dark(true)
        compose.setContent { Frame(amoled) { SettingsFrame(amoled, 3) } }
        compose.onRoot().captureRoboImage("build/screenshots/settings-sheet-dark.png")
    }

    // a book opened where he left it: the progress bar, the chapter, the line that says it resumed,
    // and the way back to the start - the whole header, so crowding shows in the frame, not on his phone
    @Test fun readerResume() {
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column(
                    Modifier.fillMaxSize().padding(20.dp),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                ) {
                    androidx.compose.material3.LinearProgressIndicator(progress = { 0.42f },
                        Modifier.fillMaxWidth().height(3.dp),
                        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round)
                    androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                    com.iamahmedgamal.reader.ReaderHead("الفصل الثالث: العودة إلى البيت", true, false) {}
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reader-resume.png")
    }

    // the reader's bar from the concept, above the real reading surface: a bar cannot be judged over a
    // page that does not exist, so the frame carries the page the app would draw under it
    @Test fun readerBar() {
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column {
                    com.iamahmedgamal.reader.ReaderBar("الأيام", 2, 12, 42, {}, {}, {})
                    com.iamahmedgamal.reader.TextPageSurface(
                        LONG, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                        Modifier.fillMaxSize().padding(16.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reader-bar.png")
    }

    // the longest real title in the corpus: the file name Ahmed actually sent (أيام-مع-الباشا-kutub-pdf.net.pdf,
    // observed Dec 2 and Dec 5), Arabic with a Latin run at the end - exactly the title that gets destroyed
    // next to a row of icons
    @Test fun readerBarLong() {
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column {
                    com.iamahmedgamal.reader.ReaderBar("أيام-مع-الباشا-kutub-pdf.net.pdf", 2, 12, 42, {}, {}, {})
                    com.iamahmedgamal.reader.TextPageSurface(
                        LONG, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                        Modifier.fillMaxSize().padding(16.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reader-bar-long.png")
    }

    // the chip row from the concept over the real reading surface: the chips existing is not the proof,
    // the chips over a page without crowding the text is
    @Test fun readerChips() {
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(20.dp)) {
                    com.iamahmedgamal.reader.ReaderChips("1.0×", {}, {})
                    com.iamahmedgamal.reader.TextPageSurface(
                        LONG, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                        Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reader-chips.png")
    }

    // the same row at 200% font: «قبل النوم» is a long label in a wide script, and two OutlinedButtons in
    // one row is exactly the shape that squeezes silently
    @Test fun readerChips200() {
        compose.setContent {
            Frame(light) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                        density = androidx.compose.ui.platform.LocalDensity.current.density,
                        fontScale = 2f,
                    ),
                ) {
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(20.dp)) {
                        com.iamahmedgamal.reader.ReaderChips("1.75×", {}, {})
                        com.iamahmedgamal.reader.TextPageSurface(
                            LONG, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                            Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reader-chips-200.png")
    }

    // The size and leading row under the chips, at the two widths that matter: the narrow phone is where a
    // row of buttons stops fitting, and it stops fitting silently - the row does not wrap, it just runs off
    // the edge or squeezes a label to nothing. 360 is the common Android width, 320 the smallest still sold.
    @Test
    @Config(qualifiers = "ar-rEG-w360dp-h780dp-xxhdpi")
    fun textChips360() {
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(20.dp)) {
                    com.iamahmedgamal.reader.ReaderChips("1.0×", {}, {})
                    com.iamahmedgamal.reader.TextChips(100, false, {}, {}, {})
                    com.iamahmedgamal.reader.TextPageSurface(
                        LONG, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                        Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/text-chips-360.png")
    }

    @Test
    @Config(qualifiers = "ar-rEG-w320dp-h640dp-xhdpi")
    fun textChips320() {
        compose.setContent {
            Frame(light) {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(20.dp)) {
                    com.iamahmedgamal.reader.ReaderChips("1.0×", {}, {})
                    com.iamahmedgamal.reader.TextChips(100, false, {}, {}, {})
                    com.iamahmedgamal.reader.TextPageSurface(
                        LONG, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                        Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/text-chips-320.png")
    }

    // the worst case both at once: the narrowest phone and the largest text the buttons allow (200%).
    // If the row survives here it survives anywhere.
    @Test
    @Config(qualifiers = "ar-rEG-w320dp-h640dp-xhdpi")
    fun textChips320Large() {
        compose.setContent {
            Frame(light) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                        density = androidx.compose.ui.platform.LocalDensity.current.density,
                        fontScale = 2f,
                    ),
                ) {
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(20.dp)) {
                        com.iamahmedgamal.reader.ReaderChips("1.0×", {}, {})
                        com.iamahmedgamal.reader.TextChips(250, true, {}, {}, {})
                        com.iamahmedgamal.reader.TextPageSurface(
                            LONG, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                            Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
                            scale = 2f,
                        )
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/text-chips-320-large.png")
    }

    // The dialog's body in a card at dialog width. The dialog's own window is a second window that this
    // renderer cannot see, so what is drawn here is the part that breaks: a masked field, and the error
    // line under it once a password was refused.
    @androidx.compose.runtime.Composable
    private fun PasswordCard(password: String, wrong: Boolean) {
        androidx.compose.material3.Surface(
            Modifier.fillMaxWidth().padding(24.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
                androidx.compose.material3.Text(
                    androidx.compose.ui.res.stringResource(com.iamahmedgamal.reader.R.string.pdf_password_title),
                    style = MaterialTheme.typography.titleLarge)
                androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                PdfPasswordBody(password, wrong) {}
                androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                ) {
                    // the same two components the dialog uses, or the frame proves the wrong thing
                    androidx.compose.material3.TextButton({}) {
                        androidx.compose.material3.Text(
                            androidx.compose.ui.res.stringResource(com.iamahmedgamal.reader.R.string.cancel))
                    }
                    androidx.compose.material3.Button({}) {
                        androidx.compose.material3.Text(
                            androidx.compose.ui.res.stringResource(com.iamahmedgamal.reader.R.string.pdf_password_open))
                    }
                }
            }
        }
    }

    // The password field of a locked PDF, in both states: empty, and after a password that was refused.
    // A masked field with a message under it is the shape that breaks quietly - no room for the line, or
    // a field so narrow the dots run past it.
    @Test
    @Config(qualifiers = "ar-rEG-w360dp-h780dp-xxhdpi")
    fun pdfPasswordEmpty() {
        compose.setContent { Frame(light) { PasswordCard("", false) } }
        compose.onRoot().captureRoboImage("build/screenshots/pdf-password-empty.png")
    }

    @Test
    @Config(qualifiers = "ar-rEG-w360dp-h780dp-xxhdpi")
    fun pdfPasswordWrong() {
        compose.setContent { Frame(light) { PasswordCard("12345678", true) } }
        compose.onRoot().captureRoboImage("build/screenshots/pdf-password-wrong.png")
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
            // comma names, as the picker now composes them from what each voice declares
            com.iamahmedgamal.reader.ui.VoiceRow("ar-eg-x-ism", "العربية، مصر", "أنثى", false, true, true),
            com.iamahmedgamal.reader.ui.VoiceRow("ar-sa-x-msa", "فصحى", "ذكر", false, false, false),
            com.iamahmedgamal.reader.ui.VoiceRow("ar-x-msa-local", "العربية، السعودية", "ذكر", false, false, false),
            // stays in the all-voices list, marked rather than hidden
            com.iamahmedgamal.reader.ui.VoiceRow("en-us-x-sfg", "الإنجليزية، الولايات المتحدة", "", true, false, false,
                readsBook = false),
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

    // The shelf with the real thing: page 1 of a real scanned PDF, rendered by the app's own cover code,
    // shown where the drawn placeholder used to be. If the renderer cannot run here the frame says so by
    // showing the placeholder, which is also what a book without a cover looks like.
    @Test fun libraryWithCovers() {
        // The app's own renderer cannot run under Robolectric: PdfRenderer is native and returns nothing
        // here, which is what COVER-RENDER made=null recorded. So the cover image for this frame is page 1
        // of the same real PDF produced with pdftoppm, and the frame proves the display path - aspect,
        // crop, legibility at cell size - not the renderer. The renderer needs a phone.
        // two real pages, side by side on one shelf: a blank title page, and a page with ink on it
        val blank = java.io.File("build/cover-test.jpg").takeIf { it.isFile }
        val inked = java.io.File("build/cover-text.jpg").takeIf { it.isFile }
        println("COVER-RENDER blank=" + blank + " inked=" + inked)
        // The measured tone and the decision for each cover in the frame, so the frame can be checked
        // against a number instead of an impression.
        for (f in listOf(blank, inked)) {
            val b = f?.let { android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
            if (b == null) { println("PROBE " + f?.name + " bmp=null"); continue }
            val w = b.width; val h = b.height
            val stepX = (w / 20).coerceAtLeast(1); val stepY = (h / 20).coerceAtLeast(1)
            val samples = ArrayList<Int>()
            var y = 0
            val row = IntArray(w)
            while (y < h) {
                b.getPixels(row, 0, w, 0, y, w, 1)
                var x = 0
                while (x < w) { samples.add(row[x]); x += stepX }
                y += stepY
            }
            val tone = com.iamahmedgamal.reader.data.Covers.tone(samples.toIntArray())
            println("PROBE " + f?.name + " bmp=" + w + "x" + h + " tone=" + tone +
                " style=" + com.iamahmedgamal.reader.data.Covers.style(tone))
        }
        val withCover = rows().mapIndexed { i, r ->
            when (i) {
                1 -> blank?.let { r.copy(coverPath = it.absolutePath) } ?: r
                2 -> inked?.let { r.copy(coverPath = it.absolutePath) } ?: r
                else -> r
            }
        }
        compose.setContent { Frame(light) { LibraryScreen(withCover, false, {}, {}, {}, {}, {}, {}, { 0L }, onListen = {}) } }
        compose.onRoot().captureRoboImage("build/screenshots/library-covers.png")
    }

    // The reading surface for a text book: the chapter paginated, the page holding the spoken sentence,
    // and the word marked on it. This is the screen Ahmed asked to see the page on.
    @Test fun readingPage() {
        compose.setContent {
            Frame(light) {
                com.iamahmedgamal.reader.TextPageSurface(
                    LONG, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                    Modifier.fillMaxSize().padding(16.dp),
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/reading-page.png")
    }

    // The pair that decides whether the app is usable by someone who needs large text: the same book at
    // 100% and at 200%, the same sentence, the same word («جاء») marked. The chapter is long enough that the
    // sentence is on a different page at 200% - the folio at the foot of the two frames differs - so the pair
    // proves the reading position follows the sentence through re-pagination instead of the page number.
    // the filler lines carry Arabic-Indic digits like the rest of the Arabic copy, so a frame of this page
    // cannot be read as a digit-rule defect: it is test text, and it follows the rule too
    private fun n(i: Int) = com.iamahmedgamal.reader.ui.Digits.eastern(i)

    private val ANCHOR_TEXT =
        (1..40).joinToString(" ") { "سطر رقم ${n(it)} في الفصل" } + " " +
            "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه." + " " +
            (41..90).joinToString(" ") { "سطر رقم ${n(it)} بعد ذلك" }

    private fun anchorFrame(fontScale: Float, name: String) {
        compose.setContent {
            Frame(light) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                        density = androidx.compose.ui.platform.LocalDensity.current.density,
                        fontScale = fontScale,
                    ),
                ) {
                    com.iamahmedgamal.reader.TextPageSurface(
                        ANCHOR_TEXT, "ثم جاء الصباح كما جاء غيره، إلا أن شيئا فيه كان مختلفا، شيئا لا يستطيع أن يسميه.", 4,
                        Modifier.fillMaxSize().padding(16.dp),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/$name")
    }

    @Test fun readingAnchor100() = anchorFrame(1f, "reading-anchor-100.png")

    @Test fun readingAnchor200() = anchorFrame(2f, "reading-anchor-200.png")
    // The title's cut, at the two widths a phone actually is, in both themes: a long title, a short one, and
    // one whose cut lands at the end of the line. Each bar writes where its cut fell to a text file next to
    // the frames, so a report can name the character index instead of describing it.
    private val CUT_TITLES = listOf(
        "long" to "أيام مع الباشا في القرية الصغيرة عند النهر",
        "short" to "زقاق المدق",
        "boundary" to (1..12).joinToString(" ") { "كلمة" },
    )

    private fun titleFitFrames(name: String, scheme: androidx.compose.material3.ColorScheme) {
        val log = java.io.File("build/screenshots/title-fit.txt")
        log.parentFile?.mkdirs()
        compose.setContent {
            Frame(scheme) {
                androidx.compose.foundation.layout.Column {
                    for ((label, title) in CUT_TITLES) {
                        com.iamahmedgamal.reader.ReaderBar(title, 2, 12, 42, {}, {}, {},
                            onTitleFit = { cut ->
                                log.appendText("$name $label cutAt=${cut.cutAt} of ${title.length} text=${cut.text}\n")
                            })
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Config(sdk = [31], qualifiers = "ar-rEG-w360dp-h740dp-xxhdpi")
    @Test fun titleFit360Light() = titleFitFrames("title-fit-360-light", light)

    @Config(sdk = [31], qualifiers = "ar-rEG-w360dp-h740dp-xxhdpi")
    @Test fun titleFit360Dark() = titleFitFrames("title-fit-360-dark", dark)

    @Config(sdk = [31], qualifiers = "ar-rEG-w430dp-h932dp-xxhdpi")
    @Test fun titleFit430Light() = titleFitFrames("title-fit-430-light", light)

    @Config(sdk = [31], qualifiers = "ar-rEG-w430dp-h932dp-xxhdpi")
    @Test fun titleFit430Dark() = titleFitFrames("title-fit-430-dark", dark)

    // The update prompt, forced. No build can reach it - there is no update feed - so a frame is the only
    // place this state can be seen. It is a render, not a phone: the alert is a separate window and does not
    // render in the harness, so the frame composes the same body on a dialog-shaped surface.
    private fun updatePromptFrame(name: String, scheme: androidx.compose.material3.ColorScheme) {
        compose.setContent {
            Frame(scheme) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = androidx.compose.ui.Alignment.Center) {
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                        color = scheme.surfaceContainerHigh,
                        tonalElevation = 6.dp,
                    ) {
                        com.iamahmedgamal.reader.UpdatePrompt(
                            versionName = "0.1.16",
                            notes = "الاستئناف بقى من نفس الجملة بعد ما تقفل التطبيق، وصفحة القراءة بتكبر مع حجم الخط.",
                            progress = -1, failed = false, onUpdate = {}, onLater = {},
                        )
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test fun updatePromptLight() = updatePromptFrame("update-prompt-light", light)

    @Test fun updatePromptDark() = updatePromptFrame("update-prompt-dark", dark)

}
