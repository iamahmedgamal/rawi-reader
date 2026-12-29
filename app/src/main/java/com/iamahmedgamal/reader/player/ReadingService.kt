package com.iamahmedgamal.reader.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.app.ServiceCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.iamahmedgamal.reader.MainActivity
import com.iamahmedgamal.reader.R
import com.iamahmedgamal.reader.data.Doc
import com.iamahmedgamal.reader.data.RemoteConfig
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.extract.LangSplit
import com.iamahmedgamal.reader.extract.Paragraphs
import com.iamahmedgamal.reader.extract.Text
import java.io.File
import java.util.Locale

/**
 * Foreground media service: owns the TTS engine, audio focus, the media session (lock screen,
 * headset buttons) and the saved position. Position is saved at the start of every sentence,
 * so a phone call, a swipe-away or a reboot resumes at exactly that sentence.
 */
class ReadingService : Service(), TextToSpeech.OnInitListener {
    private val main = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private lateinit var session: MediaSessionCompat
    private lateinit var audio: AudioManager
    private var wake: PowerManager.WakeLock? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitDone = false
    private var focusReq: AudioFocusRequest? = null

    private var doc: Doc? = null
    private var chIdx = 0
    private var sIdx = 0
    private var sentences: List<String> = emptyList()
    /**
     * The safe half of the text layer: harakat at a pause, the final case vowel dropped at a stop.
     * It is NOT the diacritiser (on text with no harakat it changes nothing), and nothing in the UI or
     * the notes claims it improves the voice, because that is unmeasured on a system engine.
     */
    private val TEXT_PREP_ON = true
    private var playing = false
    private var resumeAfterFocus = false
    private var pendingPlay = false

    /**
     * The sentence we already waited on for the neural voice. One wait per sentence: if the audio still
     * did not arrive, the next attempt reads it with another voice instead of stalling in silence.
     */
    private var neuralWaitFor = -1

    /** Nothing is asked of the endpoint before this moment. Set from what it answered, not from a guess. */
    private var neuralBlockedUntil = 0L

    /** Consecutive rate refusals: the backoff doubles per strike, capped at the same 15 minutes. */
    private var neuralStrikes = 0

    /** How many times each paragraph has been tried, so one bad paragraph cannot stop a whole book. */
    private val paraAttempts = HashMap<String, Int>()

    /** Paragraphs that failed twice: read with the chosen fallback instead of asked for again. */
    private val paraImpossible = HashSet<String>()

    private fun neuralAllowed(): Boolean = System.currentTimeMillis() >= neuralBlockedUntil

    /** Why the last attempt failed, as the screen says it: "offline", "refused", "rate" or "paragraph". */
    private var neuralFailReason = ""

    /**
     * The person asked for the good voice again. The wait the app set for itself is dropped, this
     * sentence's two strikes are cleared, and it is tried once more. Only a press does this: nothing
     * here polls the endpoint.
     */
    private fun retryNeural() {
        neuralBlockedUntil = 0L
        neuralStrikes = 0
        neuralFailReason = ""
        neuralWaitFor = -1
        pendingPlay = false
        val text = sentences.getOrNull(sIdx).orEmpty()
        if (text.isNotBlank()) {
            val key = AudioCache.key(store.neuralVoice, settingsFor(sIdx), text)
            paraImpossible.remove(key)
            paraAttempts.remove(key)
        }
        store.phoneVoiceChosen = false
        onDeviceSkip = -1
        Reader.state.value = Reader.state.value.copy(voiceNeedsNetwork = false, voiceNeedsNetworkReason = "")
        if (speechEngine == null && engineInitDone && !playing) {
            pendingPlay = true
            loadLocalEngine()
        } else if (playing) speakCurrent() else playNow()
    }

    /** One place that puts the "needs a connection" state on screen, with the reason that caused it. */
    private fun markNeedsNetwork(reason: String) {
        neuralFailReason = reason
        Reader.state.value = Reader.state.value.copy(voiceNeedsNetwork = true, voiceNeedsNetworkReason = reason)
        // A voice failure is a paused player, not a spinner that keeps the screen awake.
        pauseNow()
    }

    /**
     * The wait before the next attempt, from what the endpoint actually said: its own Retry-After when it
     * gives one, fifteen minutes when it refuses the token outright, and a doubling minute otherwise.
     */
    private fun backoffMs(kind: String, retryAfterSeconds: Long?): Long = when {
        kind == "refused" -> 15 * 60_000L
        retryAfterSeconds != null && retryAfterSeconds > 0 -> minOf(15 * 60_000L, retryAfterSeconds * 1000)
        else -> minOf(15 * 60_000L, 60_000L shl minOf(neuralStrikes, 4))
    }
    private var gen = 0
    private var waitingForOcr = false
    private var awaitingNextChapter = false
    private var lastProgressWrite = 0L
    /** The answer to "does this phone really have an Arabic voice", measured once per service start. */
    private var probeState = VoiceGuard.State.OK
    private var probeFile: java.io.File? = null
    private var spokenText = ""
    private var wordIdx = -1
    /** Characters of the current sentence the engine was not handed, because playback resumed mid-sentence. */
    private var spokenFrom = 0
    /** Character offset inside the sentence the engine last reported, the pause position. */
    private var lastChar = 0
    /** When the current utterance started, so a speed change with no reported offset can estimate one. */
    private var spokenAt = 0L
    /** How long this utterance has actually been speaking: time only counts while the voice runs, never paused time. */
    private var spokenMs = 0L
    /** Which sentence [spokenText] belongs to, so a resume knows whether the offset still applies. */
    private var curSentence = -1
    private var pagesFor = ""
    private var pageCount = 0
    private var paras: List<Paragraphs.Para> = emptyList()
    private var clipPlayer: MediaPlayer? = null
    private var clipTimings: List<WordTimings.Word>? = null
    private var clipWord = -1
    private var clipFailedFor = -1
    private var fetching = false
    private var onlineFailures = 0
    private var lastOnlineFailureMs: Long? = null
    /** Day (local) on which the Worker said this install's share is spent; online is off until the next day. */
    private var quotaSpentDay: Long? = null
    /** The bundled voice, when one is installed. Null means it falls through to whatever else may speak. */
    private var speechEngine: LocalRenderEngine? = null
    private var engineInitDone = false
    private var engineGeneration = 0
    private val localLoadWatch = LocalNarrationWatch()
    private val localRenderWatch = LocalNarrationWatch()
    @Volatile private var destroyed = false
    /** Renders run here: a sentence takes a second or two, and the reading path must not wait for it. */
    private val renderThread = java.util.concurrent.Executors.newSingleThreadExecutor()
    /** A sentence the bundled voice could not say, so the next attempt falls back instead of looping. */
    private var onDeviceSkip = -1
    private var lastGeneratedPrune = 0L
    private val clientId: String by lazy {
        val p = getSharedPreferences("voice", MODE_PRIVATE)
        p.getString("cid", null) ?: java.util.UUID.randomUUID().toString().replace("-", "").also { p.edit().putString("cid", it).apply() }
    }
    private val ocrPoll = object : Runnable {
        override fun run() {
            if (!playing || !waitingForOcr) return
            if (awaitingNextChapter) {
                waitingForOcr = false
                awaitingNextChapter = false
                advanceChapter() // refresh the chapter list; never restart the already-read final sentence
                return
            }
            loadChapter(chIdx, sIdx)
            if (!waitingForOcr) speakCurrent() else main.postDelayed(this, 3000)
        }
    }
    private var rate = 1f
    private val sleep = SleepTimer()
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && playing) pauseNow()
        }
    }
    private val timerRunnable = Runnable {
        if (sleep.expired(System.currentTimeMillis())) { store.timerEndAt = 0L; pauseNow() }
        publish()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        rate = store.rate
        session = MediaSessionCompat(this, "reader").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = playNow()
                override fun onPause() = pauseNow()
                override fun onSkipToNext() = nextSentenceBlock()
                override fun onSkipToPrevious() = prevSentenceBlock()
                override fun onStop() = stopAll()
            })
            isActive = true
        }
        // headphones pulled out: stop instead of reading the book out loud on a bus
        ContextCompat.registerReceiver(
            this, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reader:tts").apply { setReferenceCounted(false) }
        channel()
        startFg()
        // The build rejects the phone voice. Do not even bind a system TTS engine unless that
        // option is explicitly enabled, and do not leave its initialization gate waiting forever.
        if (com.iamahmedgamal.reader.BuildConfig.DEVICE_TTS) {
            tts = TextToSpeech(this, this, if (googleTtsInstalled()) VoicePick.GOOGLE_ENGINE else null)
        } else ttsInitDone = true
        loadLocalEngine()
    }

    private fun loadLocalEngine() {
        // A native session that never returns must not hold the reader in "loading" forever, nor
        // allow repeated presses to pile up copies of a potentially hung loader.
        val ticket = localLoadWatch.begin() ?: run {
            engineInitDone = true
            if (pendingPlay) markNeedsNetwork("local-timeout") else publish()
            return
        }
        val version = ++engineGeneration
        engineInitDone = false
        val old = speechEngine
        speechEngine = null
        val deadline = Runnable {
            if (!destroyed && version == engineGeneration && localLoadWatch.timeout(ticket)) {
                engineInitDone = true
                if (pendingPlay) markNeedsNetwork("local-timeout") else publish()
            }
        }
        main.postDelayed(deadline, LocalNarrationWatch.LOAD_TIMEOUT_MS)
        renderThread.execute {
            runCatching { old?.close() }
            val loaded = if (!localLoadWatch.shouldStart(ticket) || store.phoneVoiceChosen) null
                else runCatching { VoiceCatalog.engine(applicationContext) }.getOrNull()
            if (destroyed) { runCatching { loaded?.close() }; return@execute }
            main.post {
                main.removeCallbacks(deadline)
                val accepted = localLoadWatch.finish(ticket)
                if (destroyed || version != engineGeneration || !accepted) {
                    runCatching { renderThread.execute { loaded?.close() } }.onFailure { loaded?.close() }
                    return@post
                }
                speechEngine = loaded
                engineInitDone = true
                if (pendingPlay) { pendingPlay = false; playNow() } else publish()
            }
        }
    }

    /**
     * One short Arabic sentence synthesised to a file, because an installed-and-broken voice reports no
     * error at all. An empty or absurdly short file is the only evidence that the voice cannot speak.
     */
    private fun probeArabicVoice() {
        val e = tts ?: return
        runCatching {
            val r = arabicLanguage(e)
            val langState = VoiceGuard.fromLanguage(r, e.voice?.locale?.language)
            if (VoiceGuard.blocksReading(langState)) { probeState = langState; return }
            val f = java.io.File(cacheDir, "voice-probe.wav")
            runCatching { if (f.exists()) f.delete() }
            probeFile = f
            if (e.synthesizeToFile("هذا اختبار للصوت العربي", android.os.Bundle(), f, "probe") != TextToSpeech.SUCCESS) {
                probeState = VoiceGuard.State.BROKEN_PROBE
            }
        }
    }

    /**
     * What the reader screen calls the voice: the same rule the picker uses, never the engine's id.
     * Null means the system default is in use, which the screen says in its own words.
     */
    private fun readableVoiceName(): String? {
        val v = runCatching { tts?.voice }.getOrNull() ?: return null
        val tag = v.locale.toLanguageTag()
        return com.iamahmedgamal.reader.player.VoiceLabel.label(
            tag = tag,
            localeDisplayName = v.locale.displayName,
            fusha = getString(R.string.voice_fusha_name),
            regional = { code ->
                getString(R.string.voice_regional_name, java.util.Locale("", code).displayCountry.ifBlank { code })
            }
        )
    }

    private fun googleTtsInstalled(): Boolean = runCatching {
        packageManager.getPackageInfo(VoicePick.GOOGLE_ENGINE, 0) != null
    }.getOrDefault(false)

    /**
     * Egyptian Arabic, then any Arabic, and the result is what the engine said: a negative code means the
     * phone has no Arabic voice data at all, which the guard in the reading path turns into one plain
     * sentence with the way to install it, never into silent English.
     */
    private fun arabicLanguage(e: TextToSpeech): Int = localLanguage(e, "ar")

    /** Selecting a system voice is an explicit fallback; even then only an installed offline voice
     * that covers this sentence is allowed. setLanguage after setVoice may silently choose a network voice. */
    private fun localLanguage(e: TextToSpeech, lang: String): Int {
        val choices = runCatching { e.voices.orEmpty().filter { v ->
            VoicePrivacy.localPlatformVoice(v.isNetworkConnectionRequired, v.locale.language.equals(lang, true))
        } }.getOrDefault(emptyList())
        val selected = choices.sortedWith(compareBy<android.speech.tts.Voice>(
            { if (it.name == store.voice) 0 else 1 },
            { if (lang == "ar" && it.locale.country.equals("EG", true)) 0 else 1 },
            { it.name }
        )).firstOrNull() ?: return TextToSpeech.LANG_NOT_SUPPORTED
        return if (e.setVoice(selected) == TextToSpeech.SUCCESS && e.voice?.isNetworkConnectionRequired == false)
            TextToSpeech.LANG_AVAILABLE else TextToSpeech.LANG_NOT_SUPPORTED
    }

    /**
     * Puts the chosen voice on the engine. The saved voice outlives the app, so this has to run on
     * every init: 0.1.4 only picked a voice when the pref was empty, which meant every restart after
     * the first read with whatever the engine defaults to instead of the Arabic voice he chose.
     * A saved voice the phone no longer has falls back to the best Arabic one it does have.
     */
    private fun applyVoice(remember: Boolean = false) {
        runCatching {
            val enginePkg = if (googleTtsInstalled()) VoicePick.GOOGLE_ENGINE else tts?.defaultEngine.orEmpty()
            val candidates = tts?.voices?.filterNot { it.isNetworkConnectionRequired }?.map { VoicePick.Candidate(enginePkg, it.name, it.locale.toLanguageTag()) }.orEmpty()
            val name = VoicePick.best(candidates, store.voice) ?: return
            tts?.voices?.firstOrNull { it.name == name }?.let { v -> tts?.voice = v }
            if (remember) store.voice = name
        }
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.iamahmedgamal.reader.ui.LocaleChoice.wrap(newBase))
    }

    override fun onInit(status: Int) {
        ttsInitDone = true
        if (status != TextToSpeech.SUCCESS) {
            if (pendingPlay && engineInitDone) { pendingPlay = false; playNow() }
            return
        }
        tts?.setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        )
        tts?.setSpeechRate(rate)
        applyVoice(remember = store.voice == null)
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) { main.post { onUtteranceStart(id) } }
            override fun onDone(id: String) { main.post { onUtteranceDone(id) } }
            override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) { main.post { onRange(id, start) } }
            @Deprecated("deprecated") override fun onError(id: String) { main.post {
                if (id == "probe") { probeState = VoiceGuard.State.BROKEN_PROBE; return@post }
                if (id.substringBefore(':').toIntOrNull() == gen && playing) markNeedsNetwork("local-unavailable")
            } }
        })
        ttsReady = true
        // The listener must be installed before the probe completes, or the result is silently lost.
        probeArabicVoice()
        restoreTimer()
        if (pendingPlay) { pendingPlay = false; playNow() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // START_STICKY brings the service back with no intent after the system kills it. The document only
        // ever lived in memory, so there is nothing here to read and nothing to show: stop cleanly and let
        // him reopen the app, which resumes at the saved sentence. It does not start talking on its own.
        if (intent == null) {
            // START_STICKY brings the service back with no intent after the system kills it. The document
            // only ever lived in memory, so the saved document and sentence are what put the reading back:
            // resume there when it was actually reading, and stay stopped when he had paused or stopped,
            // when nothing is saved, or when this phone has already killed it again within a minute.
            val id = store.lastDocId
            val now = System.currentTimeMillis()
            val resume = id != null && Restart.decide(store.wasPlaying, true, store.lastAutoResumeAt, now)
            if (resume) {
                store.lastAutoResumeAt = now
                startFg()
                openDoc(id!!, true)
            } else {
                stopAll()
            }
            // never sticky again: a second automatic restart is the loop this guard exists to avoid
            return START_NOT_STICKY
        }
        startFg()
        when (intent?.action) {
            Reader.ACTION_OPEN -> openDoc(
                intent.getStringExtra("id") ?: return START_NOT_STICKY,
                intent.getBooleanExtra("play", true),
                intent.getBooleanExtra("reload", false),
            )
            Reader.ACTION_PLAY -> playNow()
            Reader.ACTION_PAUSE -> pauseNow()
            Reader.ACTION_TOGGLE -> if (playing) pauseNow() else playNow()
            Reader.ACTION_NEXT -> nextSentenceBlock()
            Reader.ACTION_PREV -> prevSentenceBlock()
            // the chapter, and optionally the sentence inside it: a search hit knows both, and landing at
            // the top of a long chapter is most of the work the search was supposed to save
            Reader.ACTION_CHAPTER -> goChapter(
                intent.getIntExtra("idx", 0),
                intent.getIntExtra("sent", 0),
            )
            Reader.ACTION_RATE -> setRate(intent.getFloatExtra("rate", 1f))
            Reader.ACTION_TIMER -> setTimer(intent.getIntExtra("min", 0))
            Reader.ACTION_RETRY_VOICE -> retryNeural()
            Reader.ACTION_MODEL_REFRESH -> {
                pauseNow()
                onDeviceSkip = -1
                store.phoneVoiceChosen = false
                Reader.state.value = Reader.state.value.copy(voiceMissing = false, voiceWrongLocale = false, voiceFallback = false,
                    voiceNeedsNetwork = false, voiceNeedsNetworkReason = "")
                loadLocalEngine()
                publish()
            }
            Reader.ACTION_VOICE -> {
                if (store.phoneVoiceChosen) {
                    val old = speechEngine
                    speechEngine = null; engineGeneration++; engineInitDone = true
                    runCatching { renderThread.execute { old?.close() } }
                }
                val resume = doc != null && (playing || Reader.state.value.voiceNeedsNetwork)
                applyVoice()
                Reader.state.value = Reader.state.value.copy(voiceMissing = false, voiceWrongLocale = false, voiceFallback = false,
                    voiceNeedsNetwork = false, voiceNeedsNetworkReason = "")
                onDeviceSkip = -1
                if (resume) { if (playing) interrupt(); playNow() } else publish()
            }
            Reader.ACTION_STOP -> stopAll()
        }
        return START_STICKY
    }

    // ---- document / position -------------------------------------------------

    private fun openDoc(id: String, play: Boolean, reload: Boolean = false) {
        if (doc?.id == id && !reload) { if (play) playNow(); return }
        pauseNow()
        var d = store.load(id) ?: return
        // a book OCR'd before the heading chaptering was added still has block chapters and no page starts;
        // rebuild it from the pages already saved instead of asking for the scan again
        if (d.chapters.isNotEmpty() && d.chapters.all { it.pageStart == 0 } && store.hasPageTexts(id)) {
            runCatching { store.rebuildChaptersFromPages(id) }
            d = store.load(id) ?: d
        }
        doc = d
        Reader.state.value = Reader.state.value.copy(voiceNeedsNetwork = false, voiceNeedsNetworkReason = "")
        store.lastDocId = id
        // a book still being read from a scan can hold a saved position that points into the placeholder
        // blocks the OCR has since replaced. The blocks are 8 pages each, so the page he was on is known,
        // and the position is mapped to the part that really exists now instead of being clamped to
        // whatever happens to be last and resuming him in a paragraph he never reached
        val raw = store.progress(id)
        val priorChapterPage = d.chapters.getOrNull(raw.chapter)?.pageStart ?: 0
        // loadChapter writes its new position. Read the previous offset before that write, not after.
        val savedChar = store.savedChar(id)
        val saved = if (store.ocrNext(id) != null && raw.chapter > d.chapters.lastIndex && d.chapters.isNotEmpty())
            com.iamahmedgamal.reader.data.Progress(
                Reload.chapterAtPage(
                    store.savedPage(id).takeIf { it > 0 }?.toLong()
                        ?: Reload.placeholderPage(raw.chapter, com.iamahmedgamal.reader.extract.Ocr.PAGES_PER_CHAPTER),
                    d.chapters.map { it.pageStart }
                ),
                0
            )
        else raw
        val clamped = com.iamahmedgamal.reader.data.Library.clampWithReason(saved, d.chapters.size) { c ->
            Text.sentences(d.chapters[c].text).size
        }
        val p = clamped.progress
        chIdx = p.chapter
        loadChapter(chIdx, p.sentence)
        // Compare with the original cursor, not the already remapped one; loadChapter can also
        // remap against OCR that commits between the initial load and the second read.
        val moved = com.iamahmedgamal.reader.data.Library.movement(
            raw, com.iamahmedgamal.reader.data.Progress(chIdx, sIdx),
            priorChapterPage, doc?.chapters?.getOrNull(chIdx)?.pageStart ?: 0
        )
        // the move is said once, in the library row, instead of happening silently
        store.setClampNote(id, when (moved) {
            com.iamahmedgamal.reader.data.Library.Moved.CHAPTER -> getString(R.string.clamp_moved_chapter)
            com.iamahmedgamal.reader.data.Library.Moved.SENTENCE -> getString(R.string.clamp_moved_sentence)
            com.iamahmedgamal.reader.data.Library.Moved.NO -> null
        })
        // the offset is only meaningful for the sentence it was saved in, so it is restored together with
        // the sentence index and nothing else: a resume after a kill continues from the word he heard, not
        // from the first word of the sentence
        // only when the place did not move: an offset into a sentence that is no longer the same sentence
        // would skip words he has never heard
        lastChar = com.iamahmedgamal.reader.data.Library.resumeChar(savedChar, moved)
        curSentence = sIdx
        save()
        if (play) playNow()
    }

    private fun loadChapter(idx: Int, sentence: Int) {
        var d = doc ?: return
        var i = if (d.chapters.isEmpty()) 0 else idx.coerceIn(0, d.chapters.lastIndex)
        var wantedSentence = sentence
        var text = d.chapters.getOrNull(i)?.text.orEmpty()
        if (text.isBlank()) { // scanned book: this part may have been OCR'd since we loaded the document
            store.load(d.id)?.let { fresh ->
                if (fresh.chapters.isNotEmpty()) {
                    // the real chapters replace the import's placeholder blocks as the OCR lands, so the
                    // list can get shorter under a chapter he picked ahead: follow the page, never the
                    // raw index, or the next reload indexes past the end of the list
                    val mapped = Reload.chapterAfterOcr(i, d.chapters.map { it.pageStart }, fresh.chapters.map { it.pageStart })
                    val beforePage = d.chapters.getOrNull(i)?.pageStart ?: 0
                    val afterPage = fresh.chapters.getOrNull(mapped)?.pageStart ?: 0
                    if (mapped != i || (beforePage > 0 && afterPage > 0 && beforePage != afterPage)) wantedSentence = 0
                    i = mapped
                    d = fresh
                    doc = fresh
                    text = fresh.chapters.getOrNull(i)?.text.orEmpty()
                }
            }
        }
        chIdx = i
        waitingForOcr = text.isBlank() && store.ocrNext(d.id) != null && store.ocrNote(d.id) == null
        awaitingNextChapter = false
        sentences = Text.sentences(text)
        paras = Paragraphs.split(i, text)
        sIdx = Reload.sentenceAfterOcr(wantedSentence, sentences.size)
        curSentence = sIdx
        lastChar = 0; spokenAt = 0L; spokenMs = 0L; spokenFrom = 0; wordIdx = -1
        onDeviceSkip = -1; clipFailedFor = -1
        save(); publish()
    }

    private fun goChapter(idx: Int, sentence: Int = 0) {
        val d = doc ?: return
        if (idx !in d.chapters.indices) return
        val was = playing
        interrupt()
        // loadChapter clamps the sentence to the chapter it actually loaded (Reload.sentenceAfterOcr), so a
        // stale index from a book whose OCR landed since the search ran cannot land past the end
        loadChapter(idx, sentence.coerceAtLeast(0))
        if (was) speakCurrent()
    }

    private fun save() { doc?.let { store.saveProgress(it.id, chIdx, sIdx, lastChar) } }

    // ---- playback ------------------------------------------------------------

    private fun canPlayAudioNow(): Boolean = speechEngine != null || (store.phoneVoiceChosen && ttsReady)

    private fun playNow() {
        val opened = doc ?: run { openLast(); return }
        if (!engineInitDone || (speechEngine == null && store.phoneVoiceChosen && !ttsInitDone)) { pendingPlay = true; publish(); return }
        // A stale media-session Play action must not reset a completed book, request audio focus,
        // or start a rejected engine merely because the user opened the text reader.
        if (!canPlayAudioNow()) { markNeedsNetwork("local-unavailable"); return }
        if (store.finished(opened.id)) {
            store.setFinished(opened.id, false)
            loadChapter(0, 0) // explicit play on a completed book means read it again
        }
        pendingPlay = false
        if (!requestFocus()) return
        Reader.state.value = Reader.state.value.copy(voiceNeedsNetwork = false, voiceNeedsNetworkReason = "")
        playing = true
        store.wasPlaying = true
        holdAwake()
        speakCurrent()
        publish()
    }

    private fun openLast() { store.lastDocId?.let { openDoc(it, true) } }

    /**
     * A timer set before the app was killed still has to stop the reading: "it kept going after I told it to
     * stop" is the app's fault, not the phone's. The deadline is wall-clock, so a timer that ran out while
     * the app was dead is simply cleared and nothing plays on its own.
     */
    private fun restoreTimer() {
        val ch = store.timerEndChapter
        if (ch >= 0) { sleep.setEndOfChapter(ch); publish(); return }
        val end = store.timerEndAt
        if (end <= 0L) return
        val now = System.currentTimeMillis()
        if (end <= now) { store.timerEndAt = 0L; sleep.cancel(); publish(); return }
        sleep.restoreDeadline(end)
        main.postDelayed(timerRunnable, end - now)
        publish()
    }

    /**
     * Hold the CPU for as long as this reading session lasts, not for a fixed number of minutes. A timed
     * acquire is a guarantee with an expiry: a long listening session used to lose it in the middle of a
     * book and the reading could stall with the screen off. The lock is held while a document is open and
     * reading is on, and released on a user pause, a stop and on destroy. An interruption by a call keeps
     * it on purpose: the reading resumes by itself when the call ends, and with the screen off that resume
     * is exactly what needs the CPU.
     */
    private fun holdAwake() {
        runCatching { if (wake?.isHeld != true) wake?.acquire() }
    }

    private fun pauseNow() {
        playing = false; resumeAfterFocus = false; pendingPlay = false
        store.wasPlaying = false
        interrupt()
        main.removeCallbacks(ocrPoll)
        save()
        abandonFocus()
        if (wake?.isHeld == true) wake?.release()
        publish()
    }

    private fun stopAll() {
        pauseNow()
        main.removeCallbacks(timerRunnable); sleep.cancel()
        // he stopped reading, so the timer he set is spent: nothing should still be waiting to stop him
        store.timerEndAt = 0L; store.timerEndChapter = -1
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private var queuedIdx = -1

    // utterance watchdog: an id, a deadline and how many times this utterance has already been re-issued.
    // watchToken makes a stale deadline harmless after a pause, a skip or a new sentence.
    private var watchId = ""
    private var watchStarted = false
    private var watchReissued = false
    private var watchToken = 0

    private val watchRunnable = Runnable {
        if (!playing || waitingForOcr) return@Runnable
        if (watchStarted) {
            // it started and its done never came: the chain would wait on it forever
            android.util.Log.i("RawiVoice", "no done for " + watchId + ", moving on")
            onUtteranceDone(watchId)
            return@Runnable
        }
        when (UtteranceWatch.silent(watchReissued)) {
            UtteranceWatch.Action.REISSUE -> {
                watchReissued = true
                android.util.Log.i("RawiVoice", "no start for " + watchId + ", re-issuing")
                speakCurrent()
            }
            UtteranceWatch.Action.ADVANCE -> {
                android.util.Log.i("RawiVoice", "no start for " + watchId + " twice, skipping it")
                onUtteranceDone(watchId)
            }
        }
    }

    private fun armWatch(id: String, chars: Int, started: Boolean) {
        watchToken++
        watchId = id
        watchStarted = started
        main.removeCallbacks(watchRunnable)
        val ms = if (started) UtteranceWatch.doneTimeoutMs(chars, rate) else UtteranceWatch.startTimeoutMs(chars, rate)
        main.postDelayed(watchRunnable, ms)
    }

    private fun clearWatch() {
        watchToken++
        main.removeCallbacks(watchRunnable)
    }

    private fun interrupt() {
        // paused time is not speaking time: fold in what has actually been spoken and stop the clock, or a
        // sentence paused for an hour would report an hour of speech and resume near its end
        if (spokenAt > 0L) { spokenMs = Resume.speakingMs(spokenMs, spokenAt, System.currentTimeMillis()); spokenAt = 0L }
        gen++; queuedIdx = -1; wordIdx = -1; tts?.stop(); stopClip()
        // a pause or a skip ends this utterance's deadline, and the next one starts with a clean slate
        watchReissued = false
        clearWatch()
    }

    
    
    
    
    /** The engine says which character of the sentence it is speaking; map it to a page word. */
    private fun onRange(id: String, start: Int) {
        val g = id.substringBefore(':').toIntOrNull() ?: return
        if (g != gen || !playing || id.substringAfter(':', "").toIntOrNull() != sIdx) return
        // the engine reports characters of what it was handed, which may be the tail of the sentence
        val at = spokenFrom + start
        lastChar = at
        // A word boundary is a real position. Persist at a bounded pace; a sudden process death
        // no longer restarts an entire long sentence. Never persist a queued utterance under another index.
        val now = android.os.SystemClock.elapsedRealtime()
        if (id.substringAfter(':', "").toIntOrNull() == sIdx && now - lastProgressWrite >= 1500L) {
            lastProgressWrite = now; save()
        }
        val w = WordHighlight.indexAt(spokenText, at)
        if (w != wordIdx) { wordIdx = w; publishState() }
    }

    private fun spoken(s: String) = if (Text.arabicRatio(s) > 0.3) com.iamahmedgamal.reader.extract.NumberWords.apply(s) else s

    /**
     * The text a sentence is actually spoken from: replacements, then numbers as words, then the safe
     * text layer. It lives in one function because it used to live in two: the sentence that started a run
     * went through ArabicTextPrep and every sentence queued behind it did not, so only the first sentence of
     * a session got the pause marks the rest of the book went without. One path, so what he hears does not
     * depend on whether a sentence was queued.
     */
    private fun spokenFor(s: String): String {
        val arabic = Text.arabicRatio(s) > 0.3
        val withRules = spoken(com.iamahmedgamal.reader.data.Replacements.apply(this, s))
        return if (TEXT_PREP_ON && arabic) com.iamahmedgamal.reader.voice.ArabicTextPrep.prepare(withRules) else withRules
    }

    private fun localeFor(s: String) = if (Text.arabicRatio(s) > 0.3) Locale("ar") else Locale.ENGLISH

    /** Hand the next sentence to the engine while the current one plays, so there is no gap between sentences. */
    private fun queueAhead(from: Int) {
        val engine = tts ?: return
        val cur = sentences.getOrNull(from) ?: return
        val nxt = sentences.getOrNull(from + 1) ?: return
        if (localeFor(cur) != localeFor(nxt)) return
        engine.speak(spokenFor(nxt), TextToSpeech.QUEUE_ADD, null, "$gen:${from + 1}")
        queuedIdx = from + 1
    }

    private fun speakCurrent() {
        if (!playing) return
        if (waitingForOcr) { publish(); main.removeCallbacks(ocrPoll); main.postDelayed(ocrPoll, 3000); return }
        // Do not turn a failed, unreadable scan into a chain of empty chapters or a fake finished book.
        if (sentences.isEmpty() && doc?.id?.let { store.ocrNote(it) } != null) { pauseNow(); return }
        val s = when (val step = SpeakRules.step(sIdx, sentences.size)) {
            SpeakStep.ChapterEnd -> { advanceChapter(); return }
            is SpeakStep.Sentence -> sentences[step.index]
        }
        val clip = cachedClipFor(sIdx)
        if (clip != null && playClip(clip)) return
        // The neural voice is the voice he chose: wait for this sentence's audio rather than read it in a
        // voice he rejected. A refusal or a spent quota falls through to the bundled voice, never silence.
        // A phone on a connected network with no route out is not online: asking the endpoint anyway
        // costs the twenty-second timeout on every sentence, which reads as a broken app. One check
        // before the first attempt sends the sentence straight to the bundled voice instead.
        val online = hasValidatedInternet()
        if (neuralReady() && online) {
            val text = sentences.getOrNull(sIdx).orEmpty()
            val key = AudioCache.key(store.neuralVoice, settingsFor(sIdx), text)
            // a paragraph that already failed twice, or a wait the endpoint asked for, means this sentence
            // is not asked for now. It is read with the phone's voice only if the person pressed the
            // button that names it; otherwise the screen says what happened and offers that button.
            val stopped = key in paraImpossible || !neuralAllowed()
            if (stopped && !store.phoneVoiceChosen) {
                markNeedsNetwork(if (key in paraImpossible) "paragraph" else neuralFailReason.ifBlank { "silent" })
                return
            }
            if (!stopped && neuralWaitFor != sIdx) {
                neuralWaitFor = sIdx
                pendingPlay = true
                prefetchAround(sIdx)
                return
            }
        }
        val source = ProviderPolicy.sourceFor(
            lang = if (Text.arabicRatio(s) > 0.3) LangSplit.Lang.AR else LangSplit.Lang.LATIN,
            onlineConfigured = onlineConfigured() && online,
            engine = speechEngine,
            cacheHit = false,
            backingOff = !ProviderPolicy.retryOnlineAfter(onlineFailures, lastOnlineFailureMs, System.currentTimeMillis()),
            quotaSpent = quotaSpentDay == todayKey(),
        )
        // speak with the fallback voice now, and have the online audio for next time when that is allowed
        if (source.kind == ProviderPolicy.Kind.ONLINE_CACHED && source.needsNetwork) prefetchAround(sIdx)
        // the bundled voice is the product: render the sentence here and play it through the same player
        // the cached clips use, so speed, pause, resume and "next sentence" behave exactly as they do now
        // The bundled voice is skipped when the person pressed the button that asks for the phone's own
        // voice: otherwise the button would say "phone voice" and tiny-voca would read, which is the
        // kind of quiet lie this screen exists to remove.
        if (VoiceChoice.useBundled(
                onDeviceChosen = source.kind == ProviderPolicy.Kind.ON_DEVICE,
                skippedThisSentence = sIdx == onDeviceSkip,
                phoneVoiceChosen = store.phoneVoiceChosen,
            )
        ) {
            speakOnDevice(sIdx, s)
            return
        }
        if (playing) holdAwake()
        // Reaching here means the bundled voice did not speak this sentence: this build has none, or its
        // render failed for this sentence. Latin text is not a failure, it is simply not its language.
        // A platform voice is never automatic, not even for English, and a failed local narrator
        // cannot trigger a hidden upload or a voice the user did not choose.
        if (!store.phoneVoiceChosen || !ttsReady || tts == null) {
            markNeedsNetwork("local-unavailable")
            return
        }
        val engine = requireNotNull(tts)
        val arabic = Text.arabicRatio(s) > 0.3
        // Egyptian Arabic first, then any Arabic the phone has, then the engine's default. This is only the
        // request; the guard below is what actually stops Arabic being read in an English voice.
        val r = localLanguage(engine, if (arabic) "ar" else "en")
        if (r < TextToSpeech.LANG_AVAILABLE) { markNeedsNetwork("offline-voice-missing"); return }
        Reader.state.value = Reader.state.value.copy(voiceFallback = true, voiceNeedsNetwork = false, voiceNeedsNetworkReason = "", voiceMissing = false)
        if (arabic) {
            // a success code is not proof: the voice actually selected has to be Arabic, and the probe
            // has to have produced sound. Reading Arabic with an English voice is the failure we do not ship.
            var state = VoiceGuard.fromLanguage(r, engine.voice?.locale?.language)
            if (state == VoiceGuard.State.OK) state = probeState
            if (VoiceGuard.blocksReading(state)) {
                if (!Reader.state.value.voiceMissing) Reader.state.value = Reader.state.value.copy(
                    voiceMissing = true,
                    voiceWrongLocale = state == VoiceGuard.State.WRONG_LOCALE
                )
                markNeedsNetwork("offline-voice-missing")
                return
            }
        }
        save(); publish()
        val full = spokenFor(s)
        // resuming a paused sentence continues from the word he stopped in, not from its first letter
        val now = System.currentTimeMillis()
        val elapsed = Resume.speakingMs(spokenMs, spokenAt, now)
        val from = SpeakRules.resumeOffset(full, curSentence == sIdx, lastChar, elapsed, rate)
        spokenAt = now
        spokenMs = 0L
        spokenText = full
        spokenFrom = from
        lastChar = from
        curSentence = sIdx
        wordIdx = -1
        save()
        if (engine.speak(if (from > 0) full.substring(from) else full, TextToSpeech.QUEUE_FLUSH, null, "$gen:$sIdx") != TextToSpeech.SUCCESS) {
            markNeedsNetwork("local-unavailable"); return
        }
        armWatch("$gen:$sIdx", full.length - from, false)
        queuedIdx = -1
        queueAhead(sIdx)
    }

    /**
     * A sentence queued behind the current one starts speaking before the engine reports the previous
     * one done (that is what makes it gapless), so the highlight has to follow the utterance that is
     * actually being read, not the sentence index that has not advanced yet.
     */
    private fun onUtteranceStart(id: String) {
        val g = id.substringBefore(':').toIntOrNull() ?: return
        if (g != gen) return
        val idx = id.substringAfter(':', "").toIntOrNull() ?: return
        // it answered: the start deadline becomes the longer done deadline for this utterance
        armWatch(id, sentences.getOrNull(idx)?.length ?: 0, true)
        if (idx == sIdx) return
        val text = sentences.getOrNull(idx) ?: return
        spokenText = spokenFor(text)
        spokenFrom = 0
        lastChar = 0
        // the queued sentence is speaking from now: its clock starts here, not when the previous one did
        spokenAt = System.currentTimeMillis()
        spokenMs = 0L
        curSentence = idx
        wordIdx = -1
    }

    private fun onUtteranceDone(id: String) {
        if (id == "probe") {
            val bytes = probeFile?.length() ?: 0L
            probeState = VoiceGuard.afterProbe(probeState, bytes)
            runCatching { probeFile?.delete() }
            android.util.Log.i("RawiVoice", "probe bytes=" + bytes + " state=" + probeState)
            if (VoiceGuard.blocksReading(probeState)) {
                Reader.state.value = Reader.state.value.copy(
                    voiceMissing = true,
                    voiceWrongLocale = probeState == VoiceGuard.State.WRONG_LOCALE
                )
                publish()
            }
            return
        }
        val g = id.substringBefore(':').toIntOrNull() ?: return
        if (!SpeakRules.acceptDone(g, gen, playing)) return
        // a done means the engine is alive and talking: this deadline is spent, and the next sentence gets
        // its own re-issue if it needs one
        clearWatch()
        watchReissued = false
        // The sentence just finished on its own, which is the only thing that counts as listening: a skip,
        // a pause or a stop never reaches here. Words heard against the time they took is this book's pace,
        // and the only basis for ever saying how long is left.
        val finishedAt = System.currentTimeMillis() - spokenAt
        val heard = sentences.getOrNull(sIdx)?.trim()?.split(Regex("\\s+"))?.count { it.isNotEmpty() } ?: 0
        if (finishedAt in 500L..60_000L) doc?.let { store.addListening(it.id, heard, finishedAt) }
        sIdx++
        if (SpeakRules.afterDone(sIdx - 1, sentences.size) == SpeakStep.ChapterEnd) advanceChapter()
        else if (queuedIdx == sIdx) {
            // already playing: it was queued behind the last one
            spokenText = sentences.getOrNull(sIdx)?.let { sp -> spokenFor(sp) }.orEmpty()
            spokenFrom = 0
            lastChar = 0
            spokenAt = System.currentTimeMillis()
            spokenMs = 0L
            curSentence = sIdx
            wordIdx = -1
            save(); publish(); queuedIdx = -1; queueAhead(sIdx)
        }
        else speakCurrent()
    }

    private fun advanceChapter() {
        var d = doc ?: return
        // OCR may have appended chapters since playback opened this copy of the document. Never
        // mark an incomplete scan finished just because its current snapshot ended.
        if (chIdx + 1 >= d.chapters.size || store.ocrNext(d.id) != null) {
            store.load(d.id)?.let { d = it; doc = it }
        }
        val pending = store.ocrNext(d.id) != null
        val failed = store.ocrNote(d.id) != null
        val hasNext = chIdx + 1 < d.chapters.size && (!failed || Text.sentences(d.chapters[chIdx + 1].text).isNotEmpty())
        val stop = (hasNext || pending) && sleep.shouldStopBefore(chIdx + 1, System.currentTimeMillis())
        when (SpeakRules.chapterEnd(hasNext, stop, pending, failed)) {
            SpeakRules.ChapterEnd.FINISH -> {
                // Stop once. The old synthetic spoken closing line called speakCurrent again and
                // re-entered this branch indefinitely. No rejected platform voice reads UI filler.
                if (d.chapters.any { Text.sentences(it.text).isNotEmpty() }) store.setFinished(d.id, true)
                sIdx = (sentences.size - 1).coerceAtLeast(0)
                lastChar = 0
                main.removeCallbacks(timerRunnable); sleep.cancel()
                store.timerEndChapter = -1; store.timerEndAt = 0L
                pauseNow()
            }
            SpeakRules.ChapterEnd.WAIT_FOR_OCR -> {
                awaitingNextChapter = true
                waitingForOcr = true
                if (stop) { store.timerEndChapter = -1; pauseNow() }
                else { publish(); main.removeCallbacks(ocrPoll); main.postDelayed(ocrPoll, 3000) }
            }
            SpeakRules.ChapterEnd.OCR_STOPPED -> {
                store.setFinished(d.id, false)
                pauseNow()
            }
            SpeakRules.ChapterEnd.ADVANCE_PAUSE, SpeakRules.ChapterEnd.ADVANCE_PLAY -> {
                loadChapter(chIdx + 1, 0)
                if (stop) { store.timerEndChapter = -1; pauseNow() }
                else if (playing) {
                    // Post the next entry: a long run of unreadable chapters cannot overflow the stack.
                    val generation = gen
                    main.post { if (playing && gen == generation) speakCurrent() }
                }
            }
        }
    }

    /** Headset/lock-screen next/prev jump by sentence block of ~1 sentence; swipe actions move chapters. */
    private fun nextSentenceBlock() {
        val was = playing; interrupt()
        when (val step = SpeakRules.nextBlock(sIdx, sentences.size, chIdx, doc?.chapters?.size ?: 0)) {
            is BlockStep.Sentence -> { sIdx = step.index; lastChar = 0; spokenAt = 0L; spokenMs = 0L; curSentence = sIdx; save(); publish() }
            is BlockStep.Chapter -> loadChapter(step.index, 0)
            BlockStep.Stay -> Unit
        }
        if (was) speakCurrent()
    }

    private fun prevSentenceBlock() {
        val was = playing; interrupt()
        when (val step = SpeakRules.prevBlock(sIdx, chIdx)) {
            is BlockStep.Sentence -> { sIdx = step.index; lastChar = 0; spokenAt = 0L; spokenMs = 0L; curSentence = sIdx; save(); publish() }
            is BlockStep.Chapter -> loadChapter(step.index, 0)
            BlockStep.Stay -> Unit
        }
        if (was) speakCurrent()
    }

    private fun setRate(r: Float) {
        // a speed change is not a new sentence: keep the offset we have, and if the engine never reported
        // one, keep the time already spent so speakCurrent can estimate where it had got to
        val hadOffset = lastChar
        rate = r.coerceIn(0.5f, 2.5f); store.rate = rate
        tts?.setSpeechRate(rate)
        if (playing) { interrupt(); lastChar = hadOffset; speakCurrent() } else publish()
    }

    private fun setTimer(min: Int) {
        main.removeCallbacks(timerRunnable)
        if (min < 0) { sleep.setEndOfChapter(chIdx); store.timerEndChapter = chIdx } // -1: stop when this chapter ends
        else {
            val now = System.currentTimeMillis()
            sleep.setMinutes(min, now)
            if (min > 0) {
                store.timerEndAt = now + min * 60_000L
                main.postDelayed(timerRunnable, min * 60_000L)
            } else store.timerEndAt = 0L
        }
        store.timerEndChapter = if (min < 0) chIdx else -1
        publish()
    }

    // ---- audio focus: resume after calls ------------------------------------

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (playing) {
                    resumeAfterFocus = true; playing = false; interrupt()
                    // the lock stays held: the reading resumes by itself when the call ends, and with the
                    // screen off that resume needs the CPU. Only a user pause or a stop releases it.
                    publish()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (resumeAfterFocus) {
                    resumeAfterFocus = false; playing = true
                    holdAwake()
                    speakCurrent(); publish()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> pauseNow()
        }
    }

    @Suppress("DEPRECATION")
    private fun requestFocus(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 26) {
            return audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            .setOnAudioFocusChangeListener(focusListener, main).build()
        focusReq = req
        return audio.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        if (android.os.Build.VERSION.SDK_INT < 26) audio.abandonAudioFocus(focusListener)
        else focusReq?.let { audio.abandonAudioFocusRequest(it) }
        focusReq = null
    }

    /** True when the phone has a validated internet connection right now. */
    private fun hasValidatedInternet(): Boolean {
        val cm = getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    // ---- state, session, notification ---------------------------------------

    private fun publishState() {
        val d = doc
        val pg = pageFor()
        if (d != null && pg > 0) store.savePage(d.id, pg)
        Reader.state.value = PlayState(
            docId = d?.id, title = d?.title.orEmpty(), chapterIdx = chIdx,
            chapterTitle = d?.chapters?.getOrNull(chIdx)?.title.orEmpty(),
            chapterTitles = d?.chapters?.map { it.title } ?: emptyList(),
            sentIdx = sIdx, sentCount = sentences.size, sentence = sentences.getOrNull(sIdx).orEmpty(),
            playing = playing, timerEndsAt = System.currentTimeMillis().let { n ->
                sleep.deadlineFor(sleep.endOfChapter, sleep.remainingMs(n), n)
            }, rate = rate,
            voiceMissing = Reader.state.value.voiceMissing,
            voiceWrongLocale = Reader.state.value.voiceWrongLocale,
            voiceFallback = Reader.state.value.voiceFallback,
            // markNeedsNetwork pauses and publishes; do not discard that error in the new snapshot.
            voiceNeedsNetwork = Reader.state.value.voiceNeedsNetwork,
            voiceNeedsNetworkReason = Reader.state.value.voiceNeedsNetworkReason,
            machineRead = d != null && store.machineRead(d.id),
            voiceName = readableVoiceName(),
            // a chapter that is still being read from the scan has nothing to speak yet: say so instead of
            // looking stuck, and carry the page progress so the reader can show it
            preparing = waitingForOcr,
            preparingDone = if (waitingForOcr && com.iamahmedgamal.reader.extract.Ocr.progress.value.docId == d?.id) com.iamahmedgamal.reader.extract.Ocr.progress.value.done else 0,
            preparingTotal = if (waitingForOcr && com.iamahmedgamal.reader.extract.Ocr.progress.value.docId == d?.id) com.iamahmedgamal.reader.extract.Ocr.progress.value.total else 0,
            ocrStoppedPage = d?.id?.let { store.ocrNote(it) },
            ocrRetryable = d?.id?.let { store.ocrNext(it) != null && store.sourcePdf(it).isFile } == true,
            bookFinished = d?.id?.let { store.finished(it) } == true,
            voiceLoading = !engineInitDone || (pendingPlay && !ttsInitDone),
            page = pg,
            word = wordIdx,
            spoken = spokenText,
        )
    }

    private fun publish() {
        publishState()
        val d = doc
        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, d?.chapters?.getOrNull(chIdx)?.title.orEmpty())
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, d?.title.orEmpty()).build()
        )
        val audioActions = if (playing || canPlayAudioNow()) PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE else 0L
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    audioActions or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_STOP
                )
                .setState(
                    if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                    sIdx.toLong(), if (playing) rate else 0f
                ).build()
        )
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification())
    }

    // ---- cached paragraph audio -------------------------------------------------

    /** Where downloaded paragraph audio lives; the Worker's paths are relative to this. */
    private fun cacheRoot(): File = File(filesDir, "voice").apply { mkdirs() }

    /**
     * The voice's model id, part of the cache key. A neural voice and the proxy voice must never share a
     * key, or a paragraph rendered by one would be replayed as the other.
     */
    private val model: String
        get() = if (neuralReady()) {
            "edge-${store.neuralVoice}-c${if (store.multiCharacterCast) 1 else 0}-e${if (store.expressiveMode) 1 else 0}"
        } else "inworld-tts-2"

    /** Reads a paragraph through the Edge endpoint, on the device, with no server in between. */
    private val neural: EdgeTts by lazy { EdgeTts() }

    private var bookCast: CharacterCast.BookCast? = null
    private var bookCastKey: String = ""

    /** Stable book-wide character voice registry, refreshed only when book or casting settings change. */
    private fun activeBookCast(): CharacterCast.BookCast {
        val d = doc
        val key = "${d?.id.orEmpty()}|${store.neuralVoice}|${store.multiCharacterCast}|${store.expressiveMode}"
        val existing = bookCast
        if (existing != null && bookCastKey == key) return existing
        val cast = CharacterCast.BookCast(
            narratorVoice = store.neuralVoice,
            multiCharacter = store.multiCharacterCast,
            expressive = store.expressiveMode,
        )
        if (d != null && store.multiCharacterCast) {
            val sample = ArrayList<String>(512)
            for (ch in d.chapters) {
                for (s in Text.sentences(ch.text)) {
                    sample.add(s)
                    if (sample.size >= 2000) break
                }
                if (sample.size >= 2000) break
            }
            cast.scan(sample)
        }
        bookCast = cast
        bookCastKey = key
        return cast
    }

    private fun neuralReady(): Boolean = VoicePrivacy.ONLINE_BOOK_SPEECH && store.neuralOn && store.neuralVoice.isNotBlank()

    /** The cache-key settings for a sentence. rate is applied on the player, so it is always 1.00 here. */
    private fun settingsFor(sentence: Int): String {
        val lang = if (Text.arabicRatio(sentences.getOrNull(sentence).orEmpty()) > 0.3) "ar" else "en"
        return AudioCache.settings(1f, 0f, "", lang, model)
    }

    /**
     * Downloads the audio of the current paragraph and the next two, off the main thread. Runs only
     * when remote settings name a Worker; a blank URL means the online voice is off and no request is
     * made. Failures are silent: the system voice is already reading this sentence.
     */
    private fun todayKey(): Long {
        val now = System.currentTimeMillis()
        return ProxyThrottle.dayKey(now, java.util.TimeZone.getDefault().getOffset(now).toLong())
    }

    private fun onlineConfigured(): Boolean {
        if (!VoicePrivacy.ONLINE_BOOK_SPEECH) return false
        if (neuralReady()) return true
        return runCatching { RemoteConfig(this).current().voiceWorkerUrl.isNotBlank() }.getOrDefault(false) &&
            !store.voice.isNullOrBlank()
    }

    private fun prefetchAround(sentence: Int) {
        if (!VoicePrivacy.ONLINE_BOOK_SPEECH) return
        if (fetching) return
        // a dead or spent online voice backs off (1, 2, 4... up to 15 min) instead of one attempt per sentence
        if (!ProviderPolicy.retryOnlineAfter(onlineFailures, lastOnlineFailureMs, System.currentTimeMillis())) return
        if (neuralReady()) { prefetchNeural(sentence); return }
        val url = runCatching { RemoteConfig(this).current().voiceWorkerUrl }.getOrDefault("")
        if (url.isBlank()) return
        val v = store.voice ?: return
        val d = doc ?: return
        val start = paras.indexOfFirst { sentence >= it.sentenceStart && sentence < it.sentenceStart + it.sentenceCount }
        if (start < 0) return
        val batch = paras.drop(start).take(3)
        if (batch.isEmpty()) return
        val settings = settingsFor(sentence)
        fetching = true
        Thread {
            val res = runCatching {
                val root = cacheRoot()
                ClipFetcher(
                    baseUrl = url,
                    voice = v,
                    settings = settings,
                    transport = HttpTransport(url),
                    write = { rel, bytes -> File(root, rel).apply { parentFile?.mkdirs() }.writeBytes(bytes) },
                    rename = { from, to -> File(root, from).renameTo(File(root, to)) },
                    exists = { rel -> File(root, rel).let { it.isFile && AudioFiles.usable(it.length()) } },
                    provider = "inworld",
                    clientId = clientId,
                ).fetch(d.id, chIdx + 1, batch)
            }.getOrNull()
            val blocked = res == null || (res.isNotEmpty() && res.none { it.stored } && res.any { ClipFetcher.isBlocked(it.reason) })
            main.post {
                fetching = false
                if (res?.any { it.reason == "user_capped" } == true) quotaSpentDay = todayKey()
                if (blocked) { onlineFailures++; lastOnlineFailureMs = System.currentTimeMillis() } else onlineFailures = 0
            }
        }.start()
    }

    /**
     * Renders the current paragraph and the next two with ReadVox's expressive multi-character neural
     * narrator and caches both MP3 audio and word-by-word timings locally.
     */
    private fun prefetchNeural(sentence: Int) {
        if (!VoicePrivacy.ONLINE_BOOK_SPEECH) return
        val d = doc ?: return
        val start = paras.indexOfFirst { sentence >= it.sentenceStart && sentence < it.sentenceStart + it.sentenceCount }
        if (start < 0) return
        val batch = paras.drop(start).take(3)
        if (batch.isEmpty()) return
        val settings = settingsFor(sentence)
        val voice = store.neuralVoice
        val cast = activeBookCast()
        val root = cacheRoot()
        fetching = true
        Thread {
            val outcome = runCatching {
                NeuralCache(root, { text ->
                    val key = AudioCache.key(voice, settings, text)
                    val tries = paraAttempts[key] ?: 0
                    if (tries >= 2) {
                        paraImpossible.add(key)
                        NeuralSynth.Failed("gave up after two tries", false, "given-up")
                    } else {
                        paraAttempts[key] = tries + 1
                        val segments = cast.plan(text)
                        if (segments.isEmpty()) neural.synthesize(text, EdgeTts.VOICE_SHAKIR)
                        else neural.synthesizeCast(segments)
                    }
                }).fill(batch.map { it.id to it.text }, voice, settings)
            }.getOrNull()
            val blocked = outcome == null || outcome.blocked
            main.post {
                fetching = false
                if (blocked) {
                    onlineFailures++
                    lastOnlineFailureMs = System.currentTimeMillis()
                    neuralStrikes++
                    neuralBlockedUntil = System.currentTimeMillis() +
                        backoffMs(outcome?.blockKind ?: "other", outcome?.retryAfterSeconds)
                    markNeedsNetwork(
                        when (outcome?.blockKind) {
                            "refused" -> "refused"
                            "rate" -> "rate"
                            else -> "silent"
                        }
                    )
                } else {
                    onlineFailures = 0
                    neuralStrikes = 0
                    neuralFailReason = ""
                    Reader.state.value = Reader.state.value.copy(
                        voiceNeedsNetwork = false, voiceNeedsNetworkReason = "")
                }
                // the sentence that was waiting now has its audio, or it does not and reads another way
                if (pendingPlay) { pendingPlay = false; playNow() }
            }
        }.start()
    }

    /** Cached audio for the sentence's paragraph, when the device already has it. */
    private fun cachedClipFor(sentence: Int): CachedAudio.Clip? {
        if (!VoicePrivacy.ONLINE_BOOK_SPEECH) return null
        if (clipFailedFor == sentence) return null
        // the neural voice keys its own files, and it is the voice that reads when it is on: asking for
        // store.voice here would look for the phone's voice files and never find the ones we rendered
        val v = if (neuralReady()) store.neuralVoice else store.voice ?: return null
        if (v.isBlank()) return null
        val settings = settingsFor(sentence)
        val root = cacheRoot()
        return CachedAudio.clipFor(paras, sentence, v, settings) { rel ->
            val f = File(root, rel)
            f.isFile && AudioFiles.usable(f.length())
        }
    }

    /** Starts a cached clip. False means "not playable", and the caller speaks with the system voice. */
    private fun playClip(c: CachedAudio.Clip): Boolean {
        val file = File(cacheRoot(), c.path)
        val mp = MediaPlayer()
        val generation = gen
        val playingSentence = sIdx
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            runCatching { mp.playbackParams = mp.playbackParams.setSpeed(rate) }
            mp.setOnCompletionListener { main.post {
                if (clipPlayer === mp && SpeakRules.acceptsClip(generation, gen, playingSentence, sIdx, playing)) onClipDone()
            } }
            mp.setOnErrorListener { _, _, _ -> main.post {
                if (clipPlayer === mp && SpeakRules.acceptsClip(generation, gen, playingSentence, sIdx, playing)) onClipFailed(playingSentence)
            }; true }
            mp.start()
            clipPlayer = mp
            clipTimings = loadTimings(c)
            clipWord = -1
            spokenText = sentences.getOrNull(sIdx).orEmpty()
            spokenFrom = 0
            lastChar = 0
            curSentence = sIdx
            startClipTicker()
            publish()
            true
        } catch (e: Throwable) {
            runCatching { mp.release() }
            clipPlayer = null; clipTimings = null
            clipFailedFor = sIdx
            false
        }
    }

    private fun loadTimings(c: CachedAudio.Clip): List<WordTimings.Word>? = runCatching {
        val f = File(cacheRoot(), c.timingsPath)
        if (!f.isFile) null else WordTimings.parse(f.readText())
    }.getOrNull()

    private val clipTicker = object : Runnable {
        override fun run() {
            val mp = clipPlayer ?: return
            val at = runCatching { mp.currentPosition }.getOrDefault(0)
            val w = WordHighlight.indexAtMs(clipTimings, at)
            if (w != clipWord) { clipWord = w; wordIdx = w; publishState() }
            if (playing && curSentence == sIdx) {
                val offset = ClipResume.charAt(sentences.getOrNull(sIdx).orEmpty(), clipTimings, at)
                if (offset != null) {
                    lastChar = offset
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastProgressWrite >= 1500L) { lastProgressWrite = now; save() }
                }
            }
            main.postDelayed(this, 150)
        }
    }

    private fun startClipTicker() { main.removeCallbacks(clipTicker); main.postDelayed(clipTicker, 150) }

    private fun stopClip() {
        main.removeCallbacks(clipTicker)
        runCatching { clipPlayer?.stop() }
        runCatching { clipPlayer?.release() }
        clipPlayer = null
        clipTimings = null
        clipWord = -1
    }

    /** The clip reached its end: move on exactly as a finished utterance would. */
    private fun onClipDone() {
        stopClip()
        if (!playing) return
        sIdx++
        lastChar = 0; curSentence = -1
        if (sIdx >= sentences.size) advanceChapter() else { save(); speakCurrent() }
    }

    /** The player failed mid-clip: fall back to the system voice for this sentence, once. */
    private fun onClipFailed(sentence: Int) {
        stopClip()
        clipFailedFor = sentence
        if (playing) speakCurrent() else publish()
    }

    /**
     * Renders one sentence with the bundled voice and plays it. Off the main thread, written once under
     * the voice cache keyed by the engine id, so re-reading a page does not re-render it. A render that
     * produces nothing falls back for that sentence only, and the sentence is marked so it cannot loop.
     */
    private fun speakOnDevice(sentence: Int, s: String) {
        val eng = speechEngine
        if (eng == null) { onDeviceSkip = sentence; speakCurrent(); return }
        val text = spokenFor(s)
        val generation = gen
        val docId = doc?.id ?: run { pauseNow(); return }
        val chapter = chIdx
        val ticket = localRenderWatch.begin() ?: run {
            // The previous native operation is still returning. Do not enqueue another one behind it.
            markNeedsNetwork("local-timeout")
            return
        }
        fun isCurrent() = !destroyed && SpeakRules.acceptsClip(generation, gen, sentence, sIdx, playing) &&
            doc?.id == docId && chIdx == chapter
        val deadline = Runnable {
            if (isCurrent() && localRenderWatch.timeout(ticket)) {
                // Preserve the sentence and pause instead of skipping unheard text or changing voice.
                markNeedsNetwork("local-timeout")
            }
        }
        main.postDelayed(deadline, LocalNarrationWatch.RENDER_TIMEOUT_MS)
        val out = File(File(GeneratedAudioFiles.book(cacheDir, docId), eng.id),
            AudioCache.key(eng.id, settingsFor(sentence), text) + ".wav")
        val timingsFile = File(out.parentFile, out.name + ".timings.json")
        renderThread.execute {
            val ok = runCatching {
                // Superseded queued work has no reason to render at all.
                if (!localRenderWatch.shouldStart(ticket) || !store.exists(docId)) false
                else {
                    // The model provides no alignments. Estimate timings from PCM and save them only
                    // with usable output, so the word mark can follow playback.
                    val cached = out.isFile && AudioFiles.usable(out.length()) && timingsFile.isFile
                    val rendered = cached || runCatching {
                        val pcm = eng.render(text)
                        if (pcm.isEmpty() || !store.exists(docId)) false
                        else eng.wavOf(pcm, out).also { wrote ->
                            if (wrote) writeTimings(timingsFile, WordTimings.estimate(text, pcm, eng.sampleRate))
                        }
                    }.getOrDefault(false)
                    // A delete while rendering must not recreate the deleted book's derived audio.
                    if (!store.exists(docId)) { store.deleteGeneratedAudio(docId); false }
                    else {
                        if (rendered) {
                            out.setLastModified(System.currentTimeMillis())
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (lastGeneratedPrune == 0L || now - lastGeneratedPrune >= 60000L) {
                                lastGeneratedPrune = now
                                runCatching { GeneratedAudioFiles.prune(cacheDir, out) }
                            }
                        }
                        rendered
                    }
                }
            }.getOrDefault(false)
            main.post {
                main.removeCallbacks(deadline)
                val accepted = localRenderWatch.finish(ticket)
                if (!accepted || !isCurrent()) return@post
                if (ok && playLocalWav(out, sentence, text)) return@post
                onDeviceSkip = sentence
                if (playing) speakCurrent() else publish()
            }
        }
    }

    /** Word timings beside a rendered sentence, in the shape [WordTimings.parse] reads back. */
    private fun writeTimings(file: File, words: List<WordTimings.Word>) {
        if (words.isEmpty()) return
        runCatching { file.writeText(WordTimings.toJson(words)) }
    }

    /** The cached-clip player, with the word marks the render produced. */
    private fun playLocalWav(file: File, sentence: Int, renderedText: String): Boolean {
        val mp = MediaPlayer()
        val generation = gen
        val playingSentence = sIdx
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            mp.setOnCompletionListener { main.post {
                if (clipPlayer === mp && SpeakRules.acceptsClip(generation, gen, playingSentence, sIdx, playing)) onClipDone()
            } }
            mp.setOnErrorListener { _, _, _ -> main.post {
                if (clipPlayer === mp && SpeakRules.acceptsClip(generation, gen, playingSentence, sIdx, playing)) {
                    onDeviceSkip = sentence; onClipFailed(sentence)
                }
            }; true }
            clipPlayer = mp
            clipTimings = runCatching {
                val tf = File(file.parentFile, file.name + ".timings.json")
                if (tf.isFile) WordTimings.parse(tf.readText()) else null
            }.getOrNull()
            clipWord = -1
            val original = sentences.getOrNull(sentence).orEmpty()
            // The timings refer to exactly the text synthesized (including spoken numbers/replacements),
            // while persisted word offsets belong to the original book text.
            spokenText = renderedText
            spokenFrom = 0
            val seek = if (curSentence == sentence) ClipResume.seekMs(original, clipTimings, lastChar) else 0
            if (seek <= 0) lastChar = 0
            curSentence = sentence
            fun begin() {
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(rate) }
                mp.start()
                startClipTicker()
                publish()
            }
            if (seek > 0) {
                // Wait for the actual seek completion rather than risk briefly playing the first word.
                var seekPending = true
                fun failSeek() { onDeviceSkip = sentence; onClipFailed(sentence) }
                mp.setOnSeekCompleteListener { player -> main.post {
                    if (seekPending && clipPlayer === player && SpeakRules.acceptsClip(generation, gen, playingSentence, sIdx, playing)) {
                        seekPending = false
                        player.setOnSeekCompleteListener(null)
                        runCatching { begin() }.onFailure { failSeek() }
                    }
                } }
                mp.seekTo(seek.coerceAtMost((mp.duration - 1).coerceAtLeast(0)))
                main.postDelayed({
                    if (seekPending && clipPlayer === mp && SpeakRules.acceptsClip(generation, gen, playingSentence, sIdx, playing)) {
                        seekPending = false
                        failSeek()
                    }
                }, 3000)
            } else begin()
            true
        } catch (e: Throwable) {
            runCatching { mp.release() }
            clipPlayer = null; clipTimings = null
            false
        }
    }

    /** 1-based page for the sentence being read, or 0 when this book has no page view. */
    private fun pageFor(): Int {
        val d = doc ?: return 0
        val pdf = store.sourcePdf(d.id)
        if (!pdf.exists()) return 0
        if (pagesFor != d.id) { pageCount = com.iamahmedgamal.reader.extract.Ocr.pageCount(pdf); pagesFor = d.id }
        if (pageCount <= 0) return 0
        // chapters that know their own first page (a scan split at its real headings) come first
        com.iamahmedgamal.reader.extract.ChapterPages.pageFromStarts(
            d.chapters.map { it.pageStart }, chIdx, sIdx, sentences.size, pageCount
        )?.let { return it }
        val per = com.iamahmedgamal.reader.extract.ChapterPages.PAGES_PER_CHAPTER
        // otherwise only scanned imports read in fixed page blocks have a page view
        if (d.chapters.size != (pageCount + per - 1) / per) return 0
        return com.iamahmedgamal.reader.extract.ChapterPages.pageInChapter(chIdx, sIdx, sentences.size, pageCount) ?: 0
    }

    private fun act(action: String, icon: Int, title: String): NotificationCompat.Action {
        val pi = PendingIntent.getService(
            this, action.hashCode(), Intent(this, ReadingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Action(icon, title, pi)
    }

    private fun notification(): Notification {
        val d = doc
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val audioAvailable = playing || canPlayAudioNow()
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_readvoxa_notification)
            .setContentTitle(d?.chapters?.getOrNull(chIdx)?.title ?: getString(com.iamahmedgamal.reader.AppIdentity.labelResource))
            .setContentText(if (audioAvailable) d?.title.orEmpty() else
                listOfNotNull(d?.title, getString(if (engineInitDone) R.string.reader_narrator_setup else R.string.voice_loading)).joinToString(" · "))
            // where he is, readable from the shade: chapter 3 of 12, sentence 45 of 120
            // in words, not "3/12": two slashed fractions in a right-to-left shade can be drawn backwards
            .setSubText(if (d == null) null else com.iamahmedgamal.reader.player.NotificationText.where(
                chIdx, d.chapters.size, sIdx, sentences.size,
            ) { c, cn, s, sn -> getString(R.string.notif_where, c, cn, s, sn) })
            .setContentIntent(open)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(act(Reader.ACTION_PREV, android.R.drawable.ic_media_previous, getString(R.string.previous)))
        if (audioAvailable) builder.addAction(
            if (playing) act(Reader.ACTION_PAUSE, android.R.drawable.ic_media_pause, getString(R.string.pause))
            else act(Reader.ACTION_PLAY, android.R.drawable.ic_media_play, getString(R.string.play))
        )
        return builder.addAction(act(Reader.ACTION_NEXT, android.R.drawable.ic_media_next, getString(R.string.next)))
            .addAction(act(Reader.ACTION_STOP, android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.stop)))
            .setStyle(MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun channel() {
        if (android.os.Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(com.iamahmedgamal.reader.AppIdentity.labelResource), NotificationManager.IMPORTANCE_LOW))
    }

    private fun startFg() {
        ServiceCompat.startForeground(
            this, NOTIF_ID, notification(),
            if (android.os.Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )
    }

    override fun onTaskRemoved(rootIntent: Intent?) { /* keep reading when the app is swiped away */ }

    override fun onDestroy() {
        try { unregisterReceiver(noisy) } catch (ignored: IllegalArgumentException) { }
        playing = false; gen++; destroyed = true
        main.removeCallbacksAndMessages(null)
        stopClip(); abandonFocus()
        val closing = speechEngine
        speechEngine = null
        runCatching { renderThread.execute { closing?.close() } }
        renderThread.shutdown()
        tts?.shutdown(); session.release()
        if (wake?.isHeld == true) wake?.release()
        super.onDestroy()
    }

    companion object { const val CHANNEL = "playback"; const val NOTIF_ID = 1 }
}
