package com.rawi.reader.tts

import android.content.Context
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import com.rawi.reader.data.model.EngineStatus
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.VoiceProfile
import com.rawi.reader.data.model.defaultVoiceProfile
import com.rawi.reader.importer.TextCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Shakir — the DEFAULT voice. Egyptian neural (ar-EG-ShakirNeural) via
 * the Microsoft Edge Read Aloud endpoint.
 *
 * Rules this engine lives by:
 *  - Online generation, sentence by sentence. The sentence text goes to
 *    Microsoft; the UI discloses that. Books/files stay on the device.
 *  - Every generated sentence is CACHED on the device
 *    (filesDir/shakir-cache/<hash>.mp3). Re-reading works offline.
 *  - Offline + not cached  =>  a clear "محتاج نت" error. NEVER a silent
 *    switch to the flat system voice. Switching engines is the user's
 *    explicit choice in Settings, not something done behind their back.
 *  - Next sentences are prefetched while the current one plays, so
 *    reading does not stutter between sentences and a chapter heard
 *    once is largely cached for offline replay.
 */
class ShakirEngine(private val appContext: Context) : TtsEngine {

    override val type: EngineType = EngineType.SHAKIR

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var voiceProfile: VoiceProfile = defaultVoiceProfile()
    private var player: MediaPlayer? = null
    private var currentListener: TtsEngine.Listener? = null
    private var speakJob: Job? = null
    private var progressJob: Job? = null
    @Volatile private var generation: Int = 0
    /** One in-flight generation per cache key: speak + prefetch of the
     *  same sentence must not generate (or write the tmp file) twice. */
    private val keyLocks = ConcurrentHashMap<String, Mutex>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    companion object {
        const val CACHE_DIR_NAME = "shakir-cache"
        private const val GENERATE_TIMEOUT_MS = 45_000L

        /** Four attempts: the service drops roughly one request in three. */
        private const val GENERATE_ATTEMPTS = 4

        /** One second before each retry: the drop is random, so a pause is enough. */
        private val RETRY_DELAYS_MS = longArrayOf(1_000L, 1_000L, 1_000L)

        fun cacheDir(context: Context): File =
            File(context.filesDir, CACHE_DIR_NAME).apply { mkdirs() }

        fun cacheSizeBytes(context: Context): Long =
            cacheDir(context).listFiles()?.sumOf { it.length() } ?: 0L

        /**
         * Deletes every cached audio file for [sentences] (all voice /
         * mood / speed combinations). Called when a book is deleted so
         * "حذف نهائي" includes its voice, not only its row and text.
         * A sentence identical to one in another book loses its cache
         * too and simply regenerates on next read. Returns files removed.
         */
        fun deleteCachedAudioForSentences(
            context: Context,
            sentences: List<Sentence>
        ): Int {
            val dir = cacheDir(context)
            var removed = 0
            for (sentence in sentences) {
                val spoken = TextCleaner.prepareForSpeech(sentence.text)
                if (spoken.isBlank()) continue
                for (key in EdgeTts.allCacheKeys(spoken, sentence)) {
                    if (File(dir, "$key.mp3").delete()) removed++
                    File(dir, "$key.meta").delete()
                }
            }
            return removed
        }

        /** Applies the cache budget: oldest sentence audio goes first. */
        fun enforceCacheCap(context: Context, protectedKey: String? = null) {
            val dir = cacheDir(context)
            val mp3s = dir.listFiles { f -> f.extension == "mp3" } ?: return
            val entries = mp3s.map { f ->
                val meta = File(dir, f.nameWithoutExtension + ".meta")
                CachePolicy.Entry(
                    name = f.name,
                    sizeBytes = f.length() + if (meta.exists()) meta.length() else 0L,
                    lastModifiedMs = f.lastModified()
                )
            }
            val protected = protectedKey?.let { setOf("$it.mp3") } ?: emptySet()
            for (name in CachePolicy.planEviction(entries, protectedNames = protected)) {
                File(dir, name).delete()
                File(dir, name.removeSuffix(".mp3") + ".meta").delete()
            }
        }

        fun clearCache(context: Context): Long {
            val dir = cacheDir(context)
            var freed = 0L
            dir.listFiles()?.forEach { f ->
                freed += f.length()
                f.delete()
            }
            return freed
        }

        fun isOnline(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }

    override fun setVoiceProfile(profile: VoiceProfile) {
        voiceProfile = profile
    }

    override suspend fun status(context: Context): EngineStatus {
        val cachedMb = cacheSizeBytes(context) / 1024 / 1024
        return if (isOnline(context)) {
            EngineStatus(
                type, true,
                "جاهز — شاكر مصري طبيعي. بيولّد كل جملة أونلاين وبيخزنها " +
                    "على جهازك (الكاش دلوقتي $cachedMb من 512 ميجا، والأقدم بيتمسح تلقائياً)، فاللي اتقرى يشتغل أوفلاين."
            )
        } else {
            // Still "available" as the chosen engine: cached sentences
            // play, uncached ones say clearly that they need internet.
            // Reporting unavailable here is what used to trigger the
            // silent flat-voice fallback.
            EngineStatus(
                type, true,
                "انت أوفلاين — شاكر محتاج نت للجمل الجديدة. " +
                    "الجمل المتخزنة على جهازك ($cachedMb ميجا) هتشتغل من غير نت."
            )
        }
    }

    override fun speak(
        sentence: Sentence,
        mood: Mood,
        rate: Float,
        startChar: Int,
        listener: TtsEngine.Listener
    ) {
        currentListener = listener
        val myGeneration = ++generation
        speakJob?.cancel()
        speakJob = scope.launch {
            try {
                val spoken = spokenText(sentence, startChar)
                if (spoken.isBlank()) {
                    postDone(listener, myGeneration)
                    return@launch
                }
                val file = ensureAudio(sentence, spoken, mood, rate, listener, myGeneration)
                    ?: return@launch // error already reported
                if (myGeneration != generation) return@launch
                val boundaries = readBoundaries(file)
                val offsets = EdgeTts.boundaryCharOffsets(boundaries, spoken)
                withContext(Dispatchers.Main) {
                    if (myGeneration == generation) {
                        playFile(file, listener, myGeneration, offsets, spoken.length, startChar,
                            SilenceSkipper.zones(boundaries))
                    }
                }
            } catch (e: Exception) {
                if (myGeneration == generation) {
                    postError(listener, myGeneration, friendlyError(e))
                }
            }
        }
    }

    /** Generate (or find cached) audio ahead of time. Silent on failure:
     *  prefetch must never interrupt the sentence being heard. */
    override val speaksRuns: Boolean get() = true

    /**
     * A whole paragraph in one request.
     *
     * Why: speaking sentence by sentence started a new player for every sentence — more than a
     * thousand gaps in a 279-page book — and reset the voice's intonation at every full stop. One
     * request per paragraph keeps the reading continuous, and the word boundaries the service sends
     * back are what keeps the highlight moving.
     */
    override fun speakRun(
        run: com.rawi.reader.playback.ParagraphRun,
        mood: Mood,
        rate: Float,
        listener: TtsEngine.Listener
    ) {
        currentListener = listener
        val myGeneration = ++generation
        speakJob?.cancel()
        speakJob = scope.launch {
            try {
                val spoken = run.spokenText
                if (spoken.isBlank()) {
                    postDone(listener, myGeneration)
                    return@launch
                }
                val file = ensureRunAudio(run, spoken, mood, rate, listener, myGeneration)
                    ?: return@launch
                if (myGeneration != generation) return@launch
                val boundaries = readBoundaries(file)
                val offsets = EdgeTts.boundaryCharOffsets(boundaries, spoken)
                withContext(Dispatchers.Main) {
                    if (myGeneration == generation) {
                        playFile(file, listener, myGeneration, offsets, spoken.length, 0,
                            SilenceSkipper.zones(boundaries))
                    }
                }
            } catch (e: Exception) {
                if (myGeneration == generation) {
                    postError(listener, myGeneration, friendlyError(e))
                }
            }
        }
    }

    /** Same cache rules as a sentence, keyed on the paragraph's spoken text. */
    private suspend fun ensureRunAudio(
        run: com.rawi.reader.playback.ParagraphRun,
        spoken: String,
        mood: Mood,
        rate: Float,
        listener: TtsEngine.Listener?,
        gen: Int
    ): File? {
        val key = EdgeTts.runCacheKey(spoken, voiceProfile, mood, rate)
        val dir = cacheDir(appContext)
        val mp3 = File(dir, "$key.mp3")
        if (mp3.exists() && mp3.length() > 0) {
            runCatching { mp3.setLastModified(System.currentTimeMillis()) }
            return mp3
        }
        val lock = keyLocks.computeIfAbsent(key) { Mutex() }
        try {
            return lock.withLock {
                if (mp3.exists() && mp3.length() > 0) return@withLock mp3
                if (!isOnline(appContext)) {
                    listener?.let { postError(it, gen, EdgeTts.OFFLINE_MESSAGE) }
                    return@withLock null
                }
                val ssml = EdgeTts.buildRunSsml(spoken, voiceProfile, run.sentences.first(), mood, rate)
                var result: Pair<ByteArray, String>? = null
                var dropped = false
                for (attempt in 0 until GENERATE_ATTEMPTS) {
                    if (attempt > 0) delay(RETRY_DELAYS_MS[minOf(attempt - 1, RETRY_DELAYS_MS.lastIndex)])
                    val outcome = runCatching { withTimeoutOrNull(GENERATE_TIMEOUT_MS) { generate(ssml) } }
                    val pair = outcome.getOrNull()
                    if (pair != null && pair.first.isNotEmpty()) {
                        result = pair
                        break
                    }
                    dropped = dropped || outcome.isFailure || pair != null
                }
                if (result == null) {
                    listener?.let {
                        postError(it, gen, if (dropped) EdgeTts.SERVER_REJECTED_MESSAGE else EdgeTts.TIMEOUT_MESSAGE)
                    }
                    return@withLock null
                }
                val (audio, metadataJson) = result
                val tmp = File(dir, "$key.${UUID.randomUUID()}.tmp")
                tmp.writeBytes(audio)
                if (!tmp.renameTo(mp3)) {
                    tmp.copyTo(mp3, overwrite = true)
                    tmp.delete()
                }
                if (metadataJson.isNotBlank()) {
                    runCatching { File(dir, "$key.meta").writeText(metadataJson) }
                }
                runCatching { enforceCacheCap(appContext, protectedKey = key) }
                mp3
            }
        } finally {
            keyLocks.remove(key, lock)
        }
    }

    override fun prefetchRun(run: com.rawi.reader.playback.ParagraphRun, mood: Mood, rate: Float) {
        scope.launch {
            runCatching { ensureRunAudio(run, run.spokenText, mood, rate, null, -1) }
        }
    }

    override fun prefetch(sentence: Sentence, mood: Mood, rate: Float) {
        scope.launch {
            runCatching {
                val spoken = spokenText(sentence, 0)
                if (spoken.isNotBlank()) ensureAudio(sentence, spoken, mood, rate, null, -1)
            }
        }
    }

    private fun spokenText(sentence: Sentence, startChar: Int): String {
        val full = TextCleaner.prepareForSpeech(sentence.text)
        return if (startChar in 1 until full.length) full.substring(startChar) else full
    }

    /**
     * Returns the mp3 file for this sentence, generating + caching it if
     * needed. Returns null after reporting the error to [listener] under
     * [gen] (offline / rejected / timeout) — a null listener is prefetch
     * and stays silent. The generation is captured by the caller, never
     * re-read here, so a stale failure cannot error a newer sentence.
     */
    private suspend fun ensureAudio(
        sentence: Sentence,
        spoken: String,
        mood: Mood,
        rate: Float,
        listener: TtsEngine.Listener?,
        gen: Int
    ): File? {
        val key = EdgeTts.cacheKey(spoken, voiceProfile, sentence, mood, rate)
        val dir = cacheDir(appContext)
        val mp3 = File(dir, "$key.mp3")
        if (mp3.exists() && mp3.length() > 0) {
            // LRU: a sentence just heard is the last to be evicted.
            runCatching { mp3.setLastModified(System.currentTimeMillis()) }
            return mp3
        }

        // Serialize per cache key: prefetch + speak of the same sentence
        // share one generation instead of racing the same tmp file.
        val lock = keyLocks.computeIfAbsent(key) { Mutex() }
        try {
            return lock.withLock {
                if (mp3.exists() && mp3.length() > 0) return@withLock mp3

                if (!isOnline(appContext)) {
                    listener?.let { postError(it, gen, EdgeTts.OFFLINE_MESSAGE) }
                    return@withLock null
                }

                val ssml = EdgeTts.buildSsml(spoken, voiceProfile, sentence, mood, rate)
                // The service closes one request in five or six without sending audio. One drop used to
                // end the sentence; it is tried again with a growing pause instead, and a sentence is only
                // a failure after the last attempt. The cached mp3 is still written once, at the end.
                var result: Pair<ByteArray, String>? = null
                var dropped = false
                for (attempt in 0 until GENERATE_ATTEMPTS) {
                    if (attempt > 0) delay(RETRY_DELAYS_MS[minOf(attempt - 1, RETRY_DELAYS_MS.lastIndex)])
                    val outcome = runCatching { withTimeoutOrNull(GENERATE_TIMEOUT_MS) { generate(ssml) } }
                    val pair = outcome.getOrNull()
                    if (pair != null && pair.first.isNotEmpty()) {
                        result = pair
                        break
                    }
                    dropped = dropped || outcome.isFailure || pair != null
                }
                if (result == null) {
                    listener?.let {
                        postError(it, gen, if (dropped) EdgeTts.SERVER_REJECTED_MESSAGE else EdgeTts.TIMEOUT_MESSAGE)
                    }
                    return@withLock null
                }
                val (audio, metadataJson) = result
                // Write via temp file so a killed app never leaves a half
                // mp3 that later plays as garbage.
                val tmp = File(dir, "$key.${UUID.randomUUID()}.tmp")
                tmp.writeBytes(audio)
                if (!tmp.renameTo(mp3)) {
                    tmp.copyTo(mp3, overwrite = true)
                    tmp.delete()
                }
                if (metadataJson.isNotBlank()) {
                    runCatching { File(dir, "$key.meta").writeText(metadataJson) }
                }
                runCatching { enforceCacheCap(appContext, protectedKey = key) }
                mp3
            }
        } finally {
            keyLocks.remove(key, lock)
        }
    }

    /** One websocket round-trip: config + SSML in, mp3 bytes + word
     *  boundary metadata out. Throws on refusal so the caller can say so. */
    private suspend fun generate(ssml: String): Pair<ByteArray, String> =
        suspendCancellableCoroutine { cont ->
            val connectionId = UUID.randomUUID().toString().replace("-", "")
            val requestId = UUID.randomUUID().toString().replace("-", "")
            val url = EdgeTts.wssUrl(connectionId, System.currentTimeMillis() / 1000)
            val request = Request.Builder()
                .url(url)
                .apply {
                    EdgeTts.handshakeHeaders(UUID.randomUUID().toString().replace("-", "").uppercase())
                        .forEach { (name, value) -> header(name, value) }
                }
                .build()

            val audio = java.io.ByteArrayOutputStream()
            val metadata = StringBuilder()
            var finished = false

            fun finish(error: Throwable?) {
                if (finished) return
                finished = true
                if (!cont.isActive) return
                if (error != null) cont.resumeWithException(error)
                else cont.resume(audio.toByteArray() to metadata.toString())
            }

            val ws = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val ts = timestamp()
                    webSocket.send(EdgeTts.configMessage(ts))
                    webSocket.send(EdgeTts.ssmlMessage(requestId, ts, ssml))
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    when {
                        text.contains("Path:audio.metadata") -> {
                            val body = text.substringAfter("\r\n\r\n", "")
                            if (body.isNotBlank()) metadata.append(body)
                        }
                        text.contains("Path:turn.end") -> {
                            webSocket.close(1000, null)
                            finish(null)
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    val data = bytes.toByteArray()
                    if (data.size < 2) return
                    val headerLen = ((data[0].toInt() and 0xFF) shl 8) or
                        (data[1].toInt() and 0xFF)
                    if (headerLen + 2 > data.size) return
                    val header = String(data, 2, headerLen, Charsets.UTF_8)
                    if (header.contains("Path:audio")) {
                        audio.write(data, 2 + headerLen, data.size - 2 - headerLen)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    finish(
                        IllegalStateException(
                            "edge-websocket-failed http=${response?.code} ${t.message}"
                        )
                    )
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    // Close without turn.end and without audio = refusal.
                    if (audio.size() > 0) finish(null)
                    else finish(IllegalStateException("edge-websocket-closed code=$code"))
                }
            })
            cont.invokeOnCancellation { runCatching { ws.cancel() } }
        }

    private fun readBoundaries(mp3: File): List<EdgeTts.WordBoundary> {
        val meta = File(mp3.parentFile, mp3.nameWithoutExtension + ".meta")
        if (!meta.exists()) return emptyList()
        return runCatching { EdgeTts.parseWordBoundaries(meta.readText()) }
            .getOrDefault(emptyList())
    }

    private fun playFile(
        file: File,
        listener: TtsEngine.Listener,
        myGeneration: Int,
        offsets: List<Pair<Long, Int>>,
        spokenLength: Int,
        startChar: Int,
        skipZones: List<SilenceSkipper.Zone> = emptyList()
    ) {
        stopPlayer()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    player.start()
                    listener.onStart()
                    startProgress(player, listener, myGeneration, offsets, spokenLength, startChar, skipZones)
                }
                setOnCompletionListener {
                    progressJob?.cancel()
                    if (myGeneration == generation) {
                        listener.onRangeStart(Int.MAX_VALUE)
                        listener.onDone()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    progressJob?.cancel()
                    if (myGeneration == generation) {
                        listener.onError("تعذّر تشغيل صوت شاكر للجملة دي. جرّب تشغيل تاني.")
                    }
                    true
                }
                prepareAsync()
            }
            player = mp
        } catch (e: Exception) {
            listener.onError("تعذّر تشغيل صوت شاكر: ${e.message ?: "خطأ غير معروف"}")
        }
    }

    /** Moves the on-screen marker with the voice: real word boundaries
     *  when Microsoft sent them, proportional estimate otherwise. */
    private fun startProgress(
        mp: MediaPlayer,
        listener: TtsEngine.Listener,
        myGeneration: Int,
        offsets: List<Pair<Long, Int>>,
        spokenLength: Int,
        startChar: Int,
        skipZones: List<SilenceSkipper.Zone> = emptyList()
    ) {
        progressJob?.cancel()
        progressJob = scope.launch {
            var lastReported = -1
            while (myGeneration == generation) {
                val positionMs = runCatching { mp.currentPosition }.getOrNull() ?: break
                // A long pause is heard as 450 ms: jump the rest of it. The file's own timeline is
                // untouched, so the word boundaries still point at the right words.
                SilenceSkipper.jumpFor(positionMs.toLong(), skipZones)?.let { target ->
                    runCatching { mp.seekTo(target.toInt()) }
                }
                val durationMs = runCatching { mp.duration }.getOrNull() ?: 0
                if (!runCatching { mp.isPlaying }.getOrDefault(false) && positionMs > 0) break
                val charOffset = when {
                    offsets.isNotEmpty() ->
                        offsets.lastOrNull { it.first <= positionMs }?.second ?: 0
                    durationMs > 0 && spokenLength > 0 ->
                        (spokenLength.toLong() * positionMs / durationMs).toInt()
                    else -> 0
                } + startChar
                if (charOffset != lastReported) {
                    lastReported = charOffset
                    mainHandler.post {
                        if (myGeneration == generation) listener.onRangeStart(charOffset)
                    }
                }
                kotlinx.coroutines.delay(120)
            }
        }
    }

    private fun friendlyError(e: Exception): String {
        val msg = e.message ?: ""
        return when {
            !isOnline(appContext) -> EdgeTts.OFFLINE_MESSAGE
            msg.contains("edge-websocket") -> EdgeTts.SERVER_REJECTED_MESSAGE
            else -> "تعذّر توليد صوت شاكر للجملة دي (${msg.take(80)}). جرّب تاني."
        }
    }

    private fun postError(listener: TtsEngine.Listener, gen: Int, message: String) {
        mainHandler.post { if (gen == generation) listener.onError(message) }
    }

    private fun postDone(listener: TtsEngine.Listener, gen: Int) {
        mainHandler.post { if (gen == generation) listener.onDone() }
    }

    private fun timestamp(): String {
        val fmt = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT'Z (z)", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun stopPlayer() {
        progressJob?.cancel()
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }

    override fun stop() {
        generation++
        speakJob?.cancel()
        currentListener = null
        mainHandler.post { stopPlayer() }
    }

    override fun release() {
        stop()
        // Cache intentionally kept: it is the offline library.
    }
}
