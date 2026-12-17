package com.rawi.reader.playback

import android.content.Context
import com.rawi.reader.data.BookRepository
import com.rawi.reader.data.model.Book
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.READING_SPEEDS
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.data.model.defaultVoiceProfile
import com.rawi.reader.data.model.VoiceProfile
import com.rawi.reader.data.prefs.SettingsStore
import com.rawi.reader.tts.TtsEngine
import com.rawi.reader.importer.TextCleaner
import com.rawi.reader.data.model.Dialect
import com.rawi.reader.tts.BreathMarks
import com.rawi.reader.tts.SelectiveDiacritics
import com.rawi.reader.tts.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Highlight {
    READ, CURRENT, UNREAD
}

data class PlaybackState(
    val bookId: Long = 0,
    val bookTitle: String = "",
    val isPlaying: Boolean = false,
    val currentSentence: Int = 0,
    val currentCharOffset: Int = 0,
    val totalSentences: Int = 0,
    val rate: Float = 1f,
    val mood: Mood = Mood.CALM,
    val voiceProfile: VoiceProfile = defaultVoiceProfile(),
    val engineType: EngineType = EngineType.SHAKIR,
    val engineLabel: String = "",
    val sleepTimerMinutesLeft: Int? = null,
    val error: String? = null,
    val isLoading: Boolean = false,
    /** True while the voice is waiting for the next page of a scan to be read. */
    val waitingForPage: Boolean = false
) {
    /**
     * Speed, voice or mood changed mid-reading. The position is part of the state,
     * so it carries over untouched: the same sentence, from the same character.
     * Kept as one named function so the promise is testable on the JVM.
     */
    fun withReadingSettings(
        rate: Float = this.rate,
        mood: Mood = this.mood,
        profile: VoiceProfile = this.voiceProfile,
    ): PlaybackState = copy(rate = rate, mood = mood, voiceProfile = profile)
}

/**
 * The playback state machine. Owns: which sentence is reading, the exact
 * char offset inside it, speed, mood, voice, engine + fallback, sleep timer,
 * and persistence of the resume position (Room, on every sentence boundary,
 * on pause, and on stop — never approximate).
 *
 * Speed / voice / mood changes apply WITHOUT restarting the book: the
 * current sentence is re-spoken from its last reported character offset.
 */
private const val MAX_CONSECUTIVE_FAILURES = 3

/** How long playback waits for the next OCR'd page before stopping the book. */
private const val WAIT_FOR_PAGE_MS = 45_000L

/** How long "play" waits for a scan's first page with words in it (cover, title, index come first). */
private const val WAIT_FOR_FIRST_PAGE_MS = 120_000L

/** Cap on one spoken run: a paragraph is normally a few sentences, a very long one is split. */
private const val MAX_RUN_SENTENCES = 12
private const val MAX_RUN_CHARS = 1200

class PlaybackController(
    private val appContext: Context,
    private val engines: Map<EngineType, TtsEngine>,
    private val repository: BookRepository,
    private val settings: SettingsStore,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var sentences: List<Sentence> = emptyList()
    /** The paragraph currently being spoken as one piece, and the global index of its first sentence. */
    private var currentRun: ParagraphRun? = null
    private var runBase: Int = 0
    private val _sentencesFlow = MutableStateFlow<List<Sentence>>(emptyList())
    /** Sentences for the reader UI (highlight + auto-scroll). */
    val sentencesFlow: StateFlow<List<Sentence>> = _sentencesFlow.asStateFlow()
    private var currentBook: Book? = null
    /** Sentences whose audio could not be generated. Retried at the end of the pass, never skipped. */
    private val pendingRetry = linkedSetOf<Int>()
    /** Consecutive sentences that failed to start: past this the service is down, not one sentence. */
    private var consecutiveFailures = 0
    private var activeEngine: TtsEngine? = null
    private var loadJob: Job? = null
    /** Watches a scanned book's text grow while its remaining pages are read. */
    private var growJob: Job? = null
    private var sleepJob: Job? = null

    private val listener = object : TtsEngine.Listener {
        override fun onStart() {
            pendingRetry.remove(_state.value.currentSentence)
            consecutiveFailures = 0
        }

        override fun onRangeStart(charOffset: Int) {
            if (charOffset == Int.MAX_VALUE) return // file engines: end marker
            val run = currentRun
            if (run != null && activeEngine?.speaksRuns == true) {
                // Offsets arrive inside the paragraph's spoken text; map them back to a sentence.
                val indexInRun = run.sentenceAtSpoken(charOffset)
                val global = runBase + indexInRun
                val char = run.displayCharInSentence(charOffset, indexInRun)
                val sentenceChanged = global != _state.value.currentSentence
                _state.update { it.copy(currentSentence = global, currentCharOffset = char) }
                if (sentenceChanged) persistProgress()
                return
            }
            _state.update {
                if (charOffset > it.currentCharOffset) it.copy(currentCharOffset = charOffset)
                else it
            }
        }

        override fun onDone() {
            scope.launch { advanceToNextSentence() }
        }

        override fun onError(message: String) {
            scope.launch { handleEngineError(message) }
        }
    }

    fun highlightFor(index: Int): Highlight {
        val current = _state.value.currentSentence
        return when {
            index < current -> Highlight.READ
            index == current -> Highlight.CURRENT
            else -> Highlight.UNREAD
        }
    }

    suspend fun loadBook(bookId: Long) {
        loadJob?.cancel()
        growJob?.cancel()
        activeEngine?.stop()
        _state.update { it.copy(isLoading = true, error = null, isPlaying = false) }
        val (book, loaded) = repository.getBookWithSentences(bookId)
            ?: run {
                _state.update { it.copy(isLoading = false, error = "الكتاب مش موجود — ممكن يكون اتمسح.") }
                return
            }
        currentBook = book
        sentences = loaded
        _sentencesFlow.value = loaded
        val startSentence = book.progressSentence.coerceIn(0, (loaded.size - 1).coerceAtLeast(0))
        val startOffset = if (startSentence == book.progressSentence) book.progressCharOffset else 0
        loadJob = scope.launch {
            settings.ensureShakirDefault()
            val preferredEngine = settings.preferredEngine.first()
            val savedVoiceId = settings.voiceProfileId.first()
            val savedRate = settings.rate.first()
            val savedVoice = VOICE_PROFILES.firstOrNull { it.id == savedVoiceId }
                ?: defaultVoiceProfile()
            _state.update {
                it.copy(
                    bookId = book.id,
                    bookTitle = book.title,
                    totalSentences = loaded.size,
                    currentSentence = startSentence,
                    currentCharOffset = startOffset,
                    mood = book.lastMood,
                    voiceProfile = savedVoice,
                    rate = savedRate,
                    isLoading = false,
                    isPlaying = false
                )
            }
            // A scanned book is read page by page behind the voice. As each page lands the text
            // grows, and the sentences the reader can reach grow with it, without moving the
            // sentence being spoken: pages are only ever appended.
            growJob = scope.launch {
                repository.observeText(book.id).collect { text ->
                    if (text == null) return@collect
                    val grown = TextCleaner.process(text)
                    if (grown.size > sentences.size) {
                        sentences = grown
                        _sentencesFlow.value = grown
                        _state.update { it.copy(totalSentences = grown.size) }
                    }
                }
            }
            val engine = VoiceManager.resolveEngine(appContext, engines, preferredEngine)
            activeEngine = engine
            engine.setVoiceProfile(savedVoice)
            _state.update {
                it.copy(
                    engineType = engine.type,
                    engineLabel = VoiceManager.engineLabel(engine.type)
                )
            }
        }
    }

    fun play() {
        val s = _state.value
        if (s.isLoading) {
            _state.update { it.copy(error = "الكتاب لسه بيتحمّل — ثانية واحدة واضغط تشغيل تاني.") }
            return
        }
        if (sentences.isEmpty() || s.bookId == 0L) {
            _state.update { it.copy(error = "مفيش كتاب مفتوح للقراءة.") }
            return
        }
        if (activeEngine == null) {
            _state.update { it.copy(error = "الصوت لسه بيجهز — ثانية واحدة واضغط تشغيل تاني.") }
            return
        }
        if (sentences.isEmpty() && s.bookId != 0L && repository.isOcrRunning(s.bookId)) {
            // The book's first pages are a cover or an index and OCR has not reached real text yet.
            // Play means "start as soon as there is something to read", not an error.
            _state.update { it.copy(isPlaying = true, error = null, waitingForPage = true) }
            scope.launch {
                if (awaitFirstSentences()) {
                    _state.update { it.copy(waitingForPage = false) }
                    speakCurrent()
                } else {
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            waitingForPage = false,
                            error = "الصفحات اللي في الكتاب مش واضحة — مفيش نص أقدر أقراه."
                        )
                    }
                }
            }
            return
        }
        if (s.currentSentence >= sentences.size) {
            seekToSentence(0)
        }
        _state.update { it.copy(isPlaying = true, error = null) }
        speakCurrent()
    }

    /**
     * Explicit user press on the offline card ("اقرأ بصوت الهاتف"):
     * read with the phone's system voice for THIS session only. The saved
     * preferred engine is NOT changed — Shakir stays the default next
     * time the book is opened. Never called automatically.
     */
    fun playWithPhoneVoice() {
        val engine = engines[EngineType.SYSTEM] ?: run {
            _state.update { it.copy(error = "صوت الهاتف مش متاح على الجهاز ده.") }
            return
        }
        activeEngine?.stop()
        activeEngine = engine
        engine.setVoiceProfile(_state.value.voiceProfile)
        _state.update {
            it.copy(
                engineType = EngineType.SYSTEM,
                engineLabel = VoiceManager.engineLabel(EngineType.SYSTEM),
                error = null
            )
        }
        play()
    }

    fun pause() {
        activeEngine?.stop()
        currentRun = null
        _state.update { it.copy(isPlaying = false) }
        persistProgress()
    }

    fun stop() {
        activeEngine?.stop()
        currentRun = null
        sleepJob?.cancel()
        sleepJob = null
        _state.update { it.copy(isPlaying = false, sleepTimerMinutesLeft = null) }
        persistProgress()
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    fun seekToSentence(index: Int) {
        val wasPlaying = _state.value.isPlaying
        activeEngine?.stop()
        val clamped = index.coerceIn(0, (sentences.size - 1).coerceAtLeast(0))
        _state.update { it.copy(currentSentence = clamped, currentCharOffset = 0) }
        persistProgress()
        if (wasPlaying) speakCurrent()
    }

    fun skipSentence(delta: Int) = seekToSentence(_state.value.currentSentence + delta)

    /**
     * Speed change mid-reading: re-speak the CURRENT sentence from its last
     * reported character offset. The book never restarts.
     */
    fun setRate(newRate: Float) {
        if (newRate !in READING_SPEEDS) return
        val wasPlaying = _state.value.isPlaying
        _state.update { it.withReadingSettings(rate = newRate) }
        scope.launch { settings.setRate(newRate) }
        if (wasPlaying) speakCurrent()
    }

    /** Voice change mid-reading: same rule — resume current sentence. */
    fun setVoiceProfile(profile: VoiceProfile) {
        val wasPlaying = _state.value.isPlaying
        _state.update { it.withReadingSettings(profile = profile) }
        activeEngine?.setVoiceProfile(profile)
        scope.launch {
            settings.setVoiceProfileId(profile.id)
            currentBook?.let { repository.updatePreferences(it.id, _state.value.mood, profile.id) }
        }
        if (wasPlaying) speakCurrent()
    }

    /** Mood change mid-reading: same rule — resume current sentence. */
    fun setMood(mood: Mood) {
        val wasPlaying = _state.value.isPlaying
        _state.update { it.withReadingSettings(mood = mood) }
        scope.launch {
            settings.setMood(mood)
            currentBook?.let { repository.updatePreferences(it.id, mood, _state.value.voiceProfile.id) }
        }
        if (wasPlaying) speakCurrent()
    }

    /** Preferred engine change (Settings). Applies from the next sentence. */
    fun setPreferredEngine(engineType: EngineType) {
        scope.launch {
            settings.setPreferredEngine(engineType)
            val engine = VoiceManager.resolveEngine(appContext, engines, engineType)
            val wasPlaying = _state.value.isPlaying
            activeEngine?.stop()
            activeEngine = engine
            engine.setVoiceProfile(_state.value.voiceProfile)
            _state.update {
                it.copy(engineType = engine.type, engineLabel = VoiceManager.engineLabel(engine.type))
            }
            if (wasPlaying) speakCurrent()
        }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        sleepJob = null
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerMinutesLeft = null) }
            scope.launch { settings.setSleepTimerMinutes(0) }
            return
        }
        _state.update { it.copy(sleepTimerMinutesLeft = minutes) }
        scope.launch { settings.setSleepTimerMinutes(minutes) }
        sleepJob = scope.launch {
            var left = minutes
            while (left > 0) {
                delay(60_000)
                left--
                _state.update { it.copy(sleepTimerMinutesLeft = left) }
                if (left <= 0) {
                    pause()
                    _state.update { it.copy(sleepTimerMinutesLeft = null) }
                }
            }
        }
    }

    private fun speakCurrent() {
        val s = _state.value
        val sentence = sentences.getOrNull(s.currentSentence) ?: run {
            _state.update { it.copy(isPlaying = false) }
            return
        }
        val engine = activeEngine ?: run {
            _state.update {
                it.copy(isPlaying = false, error = "الصوت لسه بيجهز — ثانية واحدة واضغط تشغيل تاني.")
            }
            return
        }
        engine.stop()
        // A paragraph is spoken as one request when the engine supports it. Resuming inside a
        // sentence starts the paragraph from that character instead of re-reading the sentence.
        val run = if (engine.speaksRuns) {
            runFrom(s.currentSentence)?.startingAt(s.currentCharOffset)
        } else {
            null
        }
        currentRun = run
        if (run != null) {
            runBase = s.currentSentence
            engine.speakRun(run, s.mood, s.rate, listener)
        } else {
            engine.speak(sentence, s.mood, s.rate, s.currentCharOffset, listener)
        }
        // Warm the audio ahead of the voice, so the next paragraph starts without waiting.
        // Silent on failure by design. A run engine warms the next paragraph; the rest warm the
        // next two sentences.
        if (engine.speaksRuns) {
            val nextStart = runBase + (run?.sentences?.size ?: 1)
            if (nextStart < sentences.size) runFrom(nextStart)?.let { engine.prefetchRun(it, s.mood, s.rate) }
        } else {
            for (ahead in 1..2) {
                sentences.getOrNull(s.currentSentence + ahead)?.let { next ->
                    engine.prefetch(next, s.mood, s.rate)
                }
            }
        }
    }

    /**
     * The rest of the paragraph that starts at [start], capped so one request stays a sensible size.
     * A paragraph is everything the importer kept together; the cap only splits very long ones.
     */
    private fun runFrom(start: Int): ParagraphRun? {
        val first = sentences.getOrNull(start) ?: return null
        // One sentence longer than a whole run stays on the single-sentence path. It is the same
        // behaviour the reader had before paragraphs were spoken whole, and it never sends a
        // request the service is likely to refuse.
        if (first.text.length > MAX_RUN_CHARS) return null
        var end = start
        var chars = 0
        while (end < sentences.size &&
            // A run is one voice: it must not cross into another paragraph, another language or
            // another dialect. An English sentence inside an Arabic paragraph would otherwise be
            // read with the Arabic voice for the whole run.
            ParagraphRun.compatible(first, sentences[end]) &&
            end - start < MAX_RUN_SENTENCES &&
            chars + sentences[end].text.length <= MAX_RUN_CHARS
        ) {
            chars += sentences[end].text.length
            end++
        }
        if (end <= start) end = start + 1
        return ParagraphRun.of(sentences.subList(start, end))
            // The spoken copy only: a long unpunctuated sentence gets one place to breathe. The
            // text on screen keeps every character it had.
            .withSpokenTextBy { sentence, text ->
                val prepared = TextCleaner.prepareForSpeech(text)
                val marked = SelectiveDiacritics.apply(
                    prepared,
                    egyptian = sentence.dialect == Dialect.EGYPTIAN
                )
                BreathMarks.spoken(marked)
            }
    }

    private suspend fun advanceToNextSentence() {
        val s = _state.value
        if (!s.isPlaying) return
        pendingRetry.remove(s.currentSentence)
        consecutiveFailures = 0
        val run = currentRun
        val runEnd = if (run != null && activeEngine?.speaksRuns == true) {
            runBase + run.sentences.size
        } else {
            s.currentSentence + 1
        }
        var next: Int? = if (runEnd < sentences.size) runEnd else null
        if (next == null && repository.isOcrRunning(s.bookId)) {
            // The voice caught up with the pages read so far. Wait for the next page instead of
            // stopping the book in the middle.
            if (awaitMoreSentences(s.currentSentence)) {
                next = if (runEnd < sentences.size) runEnd else null
            }
        }
        if (next == null) {
            _state.update { it.copy(isPlaying = false, currentSentence = sentences.size, currentCharOffset = 0) }
            persistProgress()
            return
        }
        _state.update { it.copy(currentSentence = next, currentCharOffset = 0) }
        persistProgress()
        speakCurrent()
    }

    /**
     * Waits for the scan to hand over the next page. Returns true when there is more to read.
     * Gives up after [WAIT_FOR_PAGE_MS] so a stalled scan cannot leave the reader spinning.
     */
    private suspend fun awaitMoreSentences(current: Int): Boolean {
        val deadline = System.currentTimeMillis() + WAIT_FOR_PAGE_MS
        _state.update { it.copy(waitingForPage = true) }
        try {
            while (System.currentTimeMillis() < deadline) {
                delay(400)
                if (!_state.value.isPlaying) return false
                if (sentences.size > current + 1) return true
                if (!repository.isOcrRunning(_state.value.bookId)) return sentences.size > current + 1
            }
            return sentences.size > current + 1
        } finally {
            _state.update { it.copy(waitingForPage = false) }
        }
    }

    /** Waits for the first readable page of a scan whose opening pages have no words. */
    private suspend fun awaitFirstSentences(): Boolean {
        val deadline = System.currentTimeMillis() + WAIT_FOR_FIRST_PAGE_MS
        while (System.currentTimeMillis() < deadline) {
            if (sentences.isNotEmpty()) return true
            if (!_state.value.isPlaying) return false
            if (!repository.isOcrRunning(_state.value.bookId)) return sentences.isNotEmpty()
            delay(400)
        }
        return sentences.isNotEmpty()
    }

    private suspend fun handleEngineError(message: String) {
        // NO silent fallback to a flatter voice — ever. If Shakir is offline (and the sentence is not
        // cached) the user reads exactly that, in Arabic, and decides what to do. Switching engines is
        // their explicit choice in Settings.
        val s = _state.value
        val recoverable = !VoiceManager.isNeedsInternetError(message)
        if (recoverable && consecutiveFailures < MAX_CONSECUTIVE_FAILURES) {
            // One sentence the service refused must not stop the book: note it, read on, come back to
            // it at the end of the pass. The retry is never heard as a repeat or a pause.
            pendingRetry.add(s.currentSentence)
            consecutiveFailures++
            val next = PlaybackOrder.next(s.currentSentence, sentences.size, pendingRetry)
            if (next != null) {
                _state.update { it.copy(currentSentence = next, currentCharOffset = 0) }
                persistProgress()
                speakCurrent()
                return
            }
        }
        consecutiveFailures = 0
        _state.update { it.copy(isPlaying = false, error = message) }
        persistProgress()
    }

    private fun persistProgress() {
        val s = _state.value
        if (s.bookId == 0L) return
        scope.launch {
            repository.updateProgress(s.bookId, s.currentSentence, s.currentCharOffset)
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }
}
