package com.rawi.reader.ui

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.runtime.Composable
import com.rawi.reader.data.model.Book
import com.rawi.reader.data.model.EngineStatus
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Dialect
import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.playback.Highlight
import com.rawi.reader.playback.PlaybackState
import com.rawi.reader.ui.screens.LibraryContent
import com.rawi.reader.ui.screens.ReaderActions
import com.rawi.reader.ui.screens.ReaderContent
import com.rawi.reader.ui.screens.SettingsActions
import com.rawi.reader.ui.screens.SettingsContent
import com.rawi.reader.ui.screens.SettingsUiState
import com.rawi.reader.ui.theme.RawiTheme
import org.junit.Rule
import org.junit.Test

/**
 * Renders the real screen composables on the JVM through layoutlib, in both themes, so a change to
 * the look can be seen without a device. Sample data only: no database, no network.
 */
class ScreenSnapshots {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        showSystemUi = false,
        useDeviceResolution = false
    )

    private val books = listOf(
        Book(
            id = 1,
            title = "الطريق إلى الله",
            author = "عباس العقاد",
            sourceName = "al-tareeq.epub",
            format = "epub",
            totalSentences = 412,
            totalChars = 51230,
            progressSentence = 233
        ),
        Book(
            id = 2,
            title = "حديث الصباح",
            author = null,
            sourceName = "hadith.pdf",
            format = "pdf",
            totalSentences = 96,
            totalChars = 12040,
            progressSentence = 0
        ),
        Book(
            id = 3,
            title = "مقال طويل عن الذاكرة والمدينة",
            author = null,
            sourceName = "https://example.com/memory",
            format = "url",
            totalSentences = 58,
            totalChars = 8300,
            progressSentence = 58
        )
    )

    private fun library(dark: Boolean): @Composable () -> Unit = {
        RawiTheme(darkTheme = dark) {
            LibraryContent(
                query = "",
                onQueryChange = {},
                books = books,
                isImporting = false,
                importMessage = null,
                onImportFile = {},
                onImportLink = {},
                onImportText = {},
                onOpenBook = {},
                onDeleteBook = {},
                onOpenSettings = {}
            )
        }
    }

    private val statuses = mapOf(
        EngineType.SHAKIR to EngineStatus(
            type = EngineType.SHAKIR,
            available = true,
            detail = "جاهز — بيولّد الصوت أونلاين وبيخزنه على جهازك (٤٨ ميجا مستخدمة)"
        ),
        EngineType.PIPER to EngineStatus(
            type = EngineType.PIPER,
            available = false,
            detail = "مش متحمّل — تحميل الصوت العربي حوالي ٦٤ ميجا، وبعدها القراءة أوفلاين"
        ),
        EngineType.AUDAR to EngineStatus(
            type = EngineType.AUDAR,
            available = false,
            detail = "تجريبي — محتاج موديل ومكتبة llama.cpp مبنية للأندرويد"
        )
    )

    private fun settings(dark: Boolean): @Composable () -> Unit = {
        RawiTheme(darkTheme = dark) {
            SettingsContent(
                state = SettingsUiState(
                    darkTheme = dark,
                    preferredEngine = EngineType.SHAKIR,
                    statuses = statuses,
                    diacritizerName = "تشكيل بالقاموس والقواعد",
                    diacritizerDetail = "بيضيف التشكيل للكلمات المشكّلة في القاموس، ويسيب الباقي زي ما هو"
                ),
                actions = SettingsActions()
            )
        }
    }


    private val sentences = listOf(
        Sentence(0, 0, 0, "كانت المدينة في ذلك الصباح هادئة، كأنها تستعد لشيء لا تعرفه.", Language.ARABIC, Dialect.MSA),
        Sentence(0, 1, 1, "خرجتُ من البيت قبل السابعة، والشوارع لسه فاضية إلا من بائع الجرايد اللي بيفرش كراسيه على الرصيف.", Language.ARABIC, Dialect.EGYPTIAN),
        Sentence(0, 2, 2, "سألني: إنت رايح فين بدري كده؟ قلت له: مش عارف بصراحة، بس حاسس إني لازم أمشي.", Language.ARABIC, Dialect.EGYPTIAN),
        Sentence(1, 0, 3, "The city keeps a memory of everyone who walks through it, whether they notice or not.", Language.ENGLISH, Dialect.MSA),
        Sentence(1, 1, 4, "وصلت الكورنيش، وقفت أتفرج على النيل، وحسيت إن الوقت بيقف لما أبص على الماء.", Language.ARABIC, Dialect.EGYPTIAN),
        Sentence(1, 2, 5, "ثم رجعت البيت، وكتبت كل اللي شفته في دفتر صغير، عشان ما أنساش.", Language.ARABIC, Dialect.EGYPTIAN)
    )

    private fun reader(dark: Boolean): @Composable () -> Unit = {
        RawiTheme(darkTheme = dark) {
            ReaderContent(
                state = PlaybackState(
                    bookId = 1,
                    bookTitle = "مقال طويل عن الذاكرة والمدينة",
                    isPlaying = true,
                    currentSentence = 2,
                    currentCharOffset = 18,
                    totalSentences = sentences.size,
                    rate = 1f,
                    engineType = EngineType.SHAKIR,
                    engineLabel = "شاكر — مصري طبيعي"
                ),
                sentences = sentences,
                highlightFor = { index ->
                    when {
                        index < 2 -> Highlight.READ
                        index == 2 -> Highlight.CURRENT
                        else -> Highlight.UNREAD
                    }
                },
                onBack = {},
                onOpenSettings = {},
                actions = ReaderActions()
            )
        }
    }

    @Test
    fun reader_dark() = paparazzi.snapshot(name = "reader_dark", composable = reader(true))

    @Test
    fun reader_cream() = paparazzi.snapshot(name = "reader_cream", composable = reader(false))

    @Test
    fun settings_dark() = paparazzi.snapshot(name = "settings_dark", composable = settings(true))

    @Test
    fun settings_cream() = paparazzi.snapshot(name = "settings_cream", composable = settings(false))

    @Test
    fun library_dark() = paparazzi.snapshot(name = "library_dark", composable = library(true))

    @Test
    fun library_cream() = paparazzi.snapshot(name = "library_cream", composable = library(false))
}

/**
 * A wide screen, so "the last speed chip is cut off" has an answer: with room, 2x is a whole chip
 * you can pick, and on the phone it is the same row scrolled to its edge.
 */
class WideReaderSnapshot {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_10, showSystemUi = false)

    @Test
    fun reader_wide_all_speeds() {
        paparazzi.snapshot(name = "reader_wide_all_speeds") {
            RawiTheme(darkTheme = true) {
                ReaderContent(
                    initialToolsOpen = true,
                    state = PlaybackState(
                        bookId = 1,
                        bookTitle = "مقال طويل عن الذاكرة والمدينة",
                        isPlaying = false,
                        currentSentence = 2,
                        totalSentences = 6,
                        rate = 2f,
                        engineType = EngineType.SHAKIR,
                        engineLabel = "شاكر — مصري طبيعي"
                    ),
                    sentences = listOf(
                        Sentence(0, 0, 0, "كانت المدينة في ذلك الصباح هادئة، كأنها تستعد لشيء لا تعرفه.", Language.ARABIC, Dialect.MSA),
                        Sentence(0, 1, 1, "خرجتُ من البيت قبل السابعة، والشوارع لسه فاضية إلا من بائع الجرايد.", Language.ARABIC, Dialect.EGYPTIAN),
                        Sentence(0, 2, 2, "سألني: إنت رايح فين بدري كده؟ قلت له: مش عارف بصراحة، بس حاسس إني لازم أمشي.", Language.ARABIC, Dialect.EGYPTIAN)
                    ),
                    highlightFor = { if (it == 2) Highlight.CURRENT else Highlight.UNREAD },
                    onBack = {},
                    onOpenSettings = {},
                    actions = ReaderActions()
                )
            }
        }
    }
}
