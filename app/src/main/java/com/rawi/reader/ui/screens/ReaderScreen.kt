package com.rawi.reader.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import com.rawi.reader.ui.components.RawiChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.READING_SPEEDS
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.di.AppContainer
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.VoiceProfile
import com.rawi.reader.importer.OcrJobs
import com.rawi.reader.playback.Highlight
import com.rawi.reader.playback.PlaybackState
import com.rawi.reader.playback.ReaderService
import com.rawi.reader.tts.VoiceManager
import com.rawi.reader.ui.components.RawiChip
import com.rawi.reader.ui.theme.ReaderHighlightColors
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.launch

/**
 * The reader: listen AND watch at the same time.
 *  - the whole book text is on screen;
 *  - the sentence being read is marked with a translucent yellow marker;
 *  - sentences already read stay marked with a lighter tint;
 *  - the list auto-scrolls so the current sentence stays visible;
 *  - tapping any sentence jumps reading to it.
 */
@Composable
fun ReaderScreen(
    bookId: Long,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val controller = container.playbackController
    val state by controller.state.collectAsState()
    val sentences by controller.sentencesFlow.collectAsState()
    // A scanned book is read page by page; the reader says which page is being read.
    val ocrProgress by OcrJobs.progress.collectAsState()

    LaunchedEffect(bookId) {
        container.repository.resumeOcrIfNeeded(bookId)
        controller.loadBook(bookId)
    }

    fun ensureForeground() {
        val intent = Intent(context, ReaderService::class.java)
            .setAction(ReaderService.ACTION_ENSURE_FOREGROUND)
        ContextCompat.startForegroundService(context, intent)
    }

    val ocr = ocrProgress[bookId]
    ReaderContent(
        state = state,
        sentences = sentences,
        ocrLine = when {
            state.waitingForPage -> "بيستنى الصفحة الجاية"
            else -> ocr?.takeIf { it.running && it.pageCount > 0 }
                ?.let { "بيقرا الصفحة ${(it.page + 1).coerceAtMost(it.pageCount)} من ${it.pageCount}" }
        },
        highlightFor = { controller.highlightFor(it) },
        onBack = onBack,
        onOpenSettings = onOpenSettings,
        actions = ReaderActions(
            onPlay = {
                // Start the foreground service only; play() is called once here
                // (ACTION_PLAY would call it a second time and restart the sentence).
                ensureForeground()
                controller.play()
            },
            onPause = { controller.pause() },
            onSkip = { controller.skipSentence(it) },
            onSeek = { controller.seekToSentence(it) },
            onSetRate = { controller.setRate(it) },
            onSetMood = { controller.setMood(it) },
            onSetVoice = { controller.setVoiceProfile(it) },
            onSetSleepTimer = { controller.setSleepTimer(it) },
            onRetry = {
                controller.clearError()
                ensureForeground()
                controller.play()
            },
            onPlayWithPhoneVoice = {
                controller.clearError()
                ensureForeground()
                controller.playWithPhoneVoice()
            },
            onDismissError = { controller.clearError() }
        )
    )
}

/** What the reader can ask for, so the page can be rendered without a playback engine. */
data class ReaderActions(
    val onPlay: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onSkip: (Int) -> Unit = {},
    val onSeek: (Int) -> Unit = {},
    val onSetRate: (Float) -> Unit = {},
    val onSetMood: (Mood) -> Unit = {},
    val onSetVoice: (VoiceProfile) -> Unit = {},
    val onSetSleepTimer: (Int?) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onPlayWithPhoneVoice: () -> Unit = {},
    val onDismissError: () -> Unit = {}
)

/**
 * Which arrow means which way, in one place.
 *
 * The screen is Arabic (RTL). Auto-mirrored icons flip with the layout: ArrowBack points left in
 * English and right in Arabic. In Arabic "previous" is to the right and "next" is to the left, so
 * previous takes the mirrored back arrow and next takes the mirrored forward arrow. Swapping these
 * two puts the arrows the wrong way round on a real phone, which is what happened before.
 */
enum class SentenceNav { PREVIOUS, NEXT }

fun navIcon(nav: SentenceNav): ImageVector = when (nav) {
    SentenceNav.PREVIOUS -> Icons.AutoMirrored.Filled.ArrowBack
    SentenceNav.NEXT -> Icons.AutoMirrored.Filled.ArrowForward
}

/** The reader page itself: state in, callbacks out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderContent(
    state: PlaybackState,
    sentences: List<Sentence>,
    /** "بيقرا الصفحة ١٢ من ٢٧٩" while a scanned book is still being read. Null when idle. */
    ocrLine: String? = null,
    /** Whether the speed and sleep-timer panel starts open. Only the snapshots pass true. */
    initialToolsOpen: Boolean = false,
    highlightFor: (Int) -> Highlight,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    actions: ReaderActions
) {
    val listState = rememberLazyListState()
    // Speeds and the sleep timer used to sit on the page at all times, which is what made the
    // reader look crowded. They live behind one button now; the transport stays on screen.
    var toolsOpen by remember { mutableStateOf(initialToolsOpen) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.bookTitle.ifEmpty { "راوي" }, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = {
                        actions.onPause()
                        onBack()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "الإعدادات")
                    }
                }
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // The sleep-timer row is the last thing on screen; without the navigation-bar
                    // inset the phone's gesture bar sits on top of it.
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                ocrLine?.let { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                if (state.totalSentences > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (state.currentSentence.toFloat() / state.totalSentences.toFloat())
                                .coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "جملة ${(state.currentSentence + 1).coerceAtMost(state.totalSentences)} من ${state.totalSentences}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(state.engineLabel, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { actions.onSkip(-1) }) {
                        Icon(navIcon(SentenceNav.PREVIOUS), contentDescription = "الجملة السابقة")
                    }
                    Button(
                        enabled = !state.isLoading && state.totalSentences > 0,
                        onClick = {
                            if (state.isPlaying) actions.onPause() else actions.onPlay()
                        }
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (state.isPlaying) "إيقاف مؤقت" else "تشغيل"
                        )
                        Text(if (state.isPlaying) " إيقاف مؤقت" else " تشغيل")
                    }
                    IconButton(onClick = { actions.onSkip(1) }) {
                        Icon(navIcon(SentenceNav.NEXT), contentDescription = "الجملة التالية")
                    }
                    // One way in to the settings that are not used every minute, with the current
                    // speed on the button so the state is visible without opening it.
                    TextButton(onClick = { toolsOpen = !toolsOpen }) {
                        Text(if (toolsOpen) "إغلاق" else "${state.rate}x · أدوات")
                    }
                }
                if (toolsOpen) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("السرعة", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (speed in READING_SPEEDS) {
                                RawiChip(
                                    selected = state.rate == speed,
                                    onClick = { actions.onSetRate(speed) },
                                    label = { Text("${speed}x") }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("مؤقت النوم", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (minutes in listOf<Int?>(null, 15, 30, 60)) {
                                RawiChip(
                                    selected = state.sleepTimerMinutesLeft == minutes ||
                                        (minutes == null && state.sleepTimerMinutesLeft == null),
                                    onClick = { actions.onSetSleepTimer(minutes) },
                                    label = {
                                        Text(
                                            when (minutes) {
                                                null -> "بدون"
                                                else -> "$minutes دقيقة" +
                                                    (state.sleepTimerMinutesLeft
                                                        ?.takeIf { it == minutes }
                                                        ?.let { " (متبقي $it)" } ?: "")
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(modifier = Modifier.padding(padding)) {
            if (state.error != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            state.error ?: "",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(onClick = actions.onRetry) { Text("حاول تاني") }
                            // Offline + uncached: the flat phone voice is
                            // offered ONLY as this explicit user press —
                            // never an automatic fallback.
                            if (VoiceManager.isNeedsInternetError(state.error)) {
                                TextButton(onClick = actions.onPlayWithPhoneVoice) { Text("اقرأ بصوت الهاتف") }
                            }
                            TextButton(onClick = actions.onDismissError) {
                                Text("تمام")
                            }
                            TextButton(onClick = onOpenSettings) {
                                Text("إعدادات الصوت")
                            }
                        }
                    }
                }
            }
            if (state.engineType == EngineType.SHAKIR) {
                Text(
                    "شاكر بيولّد الصوت أونلاين وبيخزن كل جملة على جهازك، فاللي اتقرى يشتغل أوفلاين.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )
            }
            if (!state.isLoading && sentences.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("الكتاب ده مفيهوش جمل قابلة للقراءة.", style = MaterialTheme.typography.bodyLarge)
                }
            }
            // Voice picker: 6 voices, switchable during reading.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (voice in VOICE_PROFILES) {
                    RawiChip(
                        selected = state.voiceProfile.id == voice.id,
                        onClick = { actions.onSetVoice(voice) },
                        label = { Text(voice.arabicName) }
                    )
                }
            }
            // The text itself, with highlighting.
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                itemsIndexed(sentences) { index, sentence ->
                    // No dialect label above the text: the listener hears the voice, and a line
                    // saying "فصحى" over every paragraph is noise on the page, not information.
                    if (index == 0 || sentences[index - 1].paragraphIndex != sentence.paragraphIndex) {
                        Spacer(Modifier.height(10.dp))
                    }
                    val highlight = highlightFor(index)
                    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                    val background = when (highlight) {
                        Highlight.CURRENT -> ReaderHighlightColors.current(isDark)
                        Highlight.READ -> ReaderHighlightColors.read(isDark)
                        Highlight.UNREAD -> Color.Transparent
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(background, RoundedCornerShape(6.dp))
                            .clickable { actions.onSeek(index) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        // Word marker: inside the current sentence, the word
                        // being spoken (from engine word boundaries) gets a
                        // stronger marker than the sentence tint.
                        val displayText = if (highlight == Highlight.CURRENT) {
                            val range = wordRangeAt(sentence.text, state.currentCharOffset)
                            if (range == null) {
                                buildAnnotatedString { append(sentence.text) }
                            } else {
                                buildAnnotatedString {
                                    append(sentence.text.substring(0, range.first))
                                    withStyle(
                                        SpanStyle(
                                            background = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                                        )
                                    ) {
                                        append(sentence.text.substring(range.first, range.last + 1))
                                    }
                                    append(sentence.text.substring(range.last + 1))
                                }
                            }
                        } else {
                            buildAnnotatedString { append(sentence.text) }
                        }
                        Text(
                            displayText,
                            fontSize = 18.sp,
                            lineHeight = 30.sp,
                            textAlign = TextAlign.Start,
                            color = if (highlight == Highlight.READ) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Word bounds around [offset] in [text], or null when there is no word
 *  there. Offsets come from engine word boundaries (spoken-copy coords),
 *  so they are clamped to the displayed text. */
private fun wordRangeAt(text: String, offset: Int): IntRange? {
    if (text.isEmpty()) return null
    var i = offset.coerceIn(0, text.lastIndex)
    if (text[i].isWhitespace()) {
        // Boundary landed on a space: mark the next word, if any.
        while (i <= text.lastIndex && text[i].isWhitespace()) i++
        if (i > text.lastIndex) return null
    }
    var start = i
    while (start > 0 && !text[start - 1].isWhitespace()) start--
    var end = i
    while (end < text.lastIndex && !text[end + 1].isWhitespace()) end++
    return start..end
}
