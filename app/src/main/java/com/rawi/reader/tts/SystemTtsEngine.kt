package com.rawi.reader.tts

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.rawi.reader.data.model.Dialect
import com.rawi.reader.data.model.EngineStatus
import com.rawi.reader.data.model.EngineType
import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.defaultVoiceProfile
import com.rawi.reader.data.model.VoiceProfile
import com.rawi.reader.importer.TextCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * The Android system TTS engine. Works immediately on any phone, no
 * download, no server — but flat. It is NOT the default (Shakir is)
 * and it is never switched to silently; the user picks it explicitly
 * in Settings if they want fully-offline reading.
 *
 * Arabic voice availability is checked explicitly: many phones ship without
 * an Arabic voice installed, and the failure message must say so (with a
 * path to install one) instead of crashing or staying silent.
 */
class SystemTtsEngine(private val appContext: Context) : TtsEngine {

    override val type: EngineType = EngineType.SYSTEM

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var initResult: Int = TextToSpeech.ERROR
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var currentListener: TtsEngine.Listener? = null
    private var currentStartChar: Int = 0
    @Volatile private var generation: Int = 0
    private var currentMood: Mood = Mood.CALM
    private var voiceProfile: VoiceProfile = defaultVoiceProfile()

    /**
     * Applies the chosen voice profile: picks the closest installed system
     * voice by name hints (male/female/…) and stores pitch/rate shifts.
     * Child voices are pitch-shifted profiles, never real children's voices.
     */
    override fun setVoiceProfile(profile: VoiceProfile) {
        voiceProfile = profile
        selectVoiceForCurrentLocale()
    }

    private var lastLocale: Locale = Locale("ar")

    private fun selectVoiceForCurrentLocale() {
        val engine = tts ?: return
        val voices = try {
            engine.voices
        } catch (_: Exception) {
            return
        } ?: return
        val candidates = voices.filter { it.locale?.language == lastLocale.language }
        if (candidates.isEmpty()) return
        val hinted = voiceProfile.systemVoiceHints.firstNotNullOfOrNull { hint ->
            candidates.firstOrNull { it.name.lowercase().contains(hint.lowercase()) }
        }
        val chosen = hinted ?: candidates.firstOrNull()
        if (chosen != null) {
            try {
                engine.voice = chosen
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun ensureInit(): Boolean {
        if (tts != null) return initResult == TextToSpeech.SUCCESS
        return suspendCancellableCoroutine { cont ->
            // the callback runs after this assignment, so it reads the variable rather than the val
            // it used to name: a val cannot be referenced inside its own initialiser.
            var created: TextToSpeech? = null
            created = TextToSpeech(appContext) { status ->
                initResult = status
                if (status == TextToSpeech.SUCCESS) {
                    tts = created
                    created?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String) {
                            post { currentListener?.onStart() }
                        }

                        override fun onDone(utteranceId: String) {
                            post { currentListener?.onDone() }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String) {
                            post { currentListener?.onError("تعذّر نطق هذه الجملة بصوت النظام.") }
                        }

                        override fun onError(utteranceId: String, errorCode: Int) {
                            post { currentListener?.onError("تعذّر نطق هذه الجملة بصوت النظام (كود $errorCode).") }
                        }

                        override fun onRangeStart(
                            utteranceId: String,
                            start: Int,
                            end: Int,
                            frame: Int
                        ) {
                            // Range is relative to the substring actually
                            // spoken; report it in whole-sentence coords.
                            post { currentListener?.onRangeStart(start + currentStartChar) }
                        }
                    })
                }
                if (cont.isActive) cont.resume(status == TextToSpeech.SUCCESS)
            }
            // Keep a reference even before init completes so stop() works.
            tts = created
        }
    }

    private fun post(block: () -> Unit) = mainHandler.post(block)

    override suspend fun status(context: Context): EngineStatus {
        if (!ensureInit()) {
            return EngineStatus(
                type, false,
                "محرك النطق بتاع النظام مش شغال على الجهاز ده. جرّب تثبيت Google Text-to-Speech من المتجر."
            )
        }
        val engine = tts ?: return EngineStatus(type, false, "محرك النظام غير متاح.")
        val voices = try {
            engine.voices
        } catch (_: Exception) {
            null
        }
        val hasArabic = voices?.any { it.locale?.language == "ar" } == true
        val hasEnglish = voices?.any { it.locale?.language == "en" } == true
        return when {
            hasArabic && hasEnglish -> EngineStatus(type, true, "جاهز — فيه صوت عربي وإنجليزي.")
            hasArabic -> EngineStatus(type, true, "جاهز للعربي. الإنجليزي هيتقرأ بصوت عربي لو مفيش صوت إنجليزي.")
            hasEnglish -> EngineStatus(
                type, true,
                "جاهز للإنجليزي بس — مفيش صوت عربي مثبّت. نزّل صوت عربي من إعدادات النطق في جهازك."
            )
            else -> EngineStatus(
                type, false,
                "مفيش أي صوت مثبّت. نزّل Google Text-to-Speech وصوت عربي من المتجر."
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
        currentMood = mood
        currentStartChar = startChar
        val myGeneration = ++generation
        if (tts == null || initResult != TextToSpeech.SUCCESS) {
            // First use (e.g. the offline card's phone-voice button):
            // initialise, then speak — don't fail with "not ready".
            scope.launch {
                if (myGeneration != generation) return@launch
                if (!ensureInit()) {
                    if (myGeneration == generation) {
                        listener.onError(
                            "محرك النطق بتاع النظام مش شغال على الجهاز ده. " +
                                "جرّب تثبيت Google Text-to-Speech من المتجر."
                        )
                    }
                    return@launch
                }
                if (myGeneration == generation) {
                    speakReady(sentence, mood, rate, startChar, listener)
                }
            }
            return
        }
        speakReady(sentence, mood, rate, startChar, listener)
    }

    private fun speakReady(
        sentence: Sentence,
        mood: Mood,
        rate: Float,
        startChar: Int,
        listener: TtsEngine.Listener
    ) {
        val engine = tts ?: run {
            listener.onError("محرك النظام مش جاهز.")
            return
        }
        // Dialect-aware locale: Egyptian paragraphs get ar-EG when the
        // device has an Egyptian voice, otherwise plain ar. English stays en.
        val locale = when (sentence.language) {
            Language.ARABIC -> if (sentence.dialect == Dialect.EGYPTIAN) Locale("ar", "EG") else Locale("ar")
            Language.ENGLISH -> Locale.US
            Language.UNKNOWN -> Locale("ar")
        }
        lastLocale = locale
        val langResult = engine.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA ||
            langResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            // Fall back: Egyptian voice missing -> plain Arabic voice.
            if (locale.country == "EG") {
                engine.setLanguage(Locale("ar"))
            } else {
                listener.onError(
                    if (locale.language == "ar") {
                        "مفيش صوت عربي مثبّت على جهازك. افتح إعدادات النظام > النطق ونزّل صوت عربي."
                    } else {
                        "مفيش صوت إنجليزي مثبّت على جهازك."
                    }
                )
                return
            }
        }
        selectVoiceForCurrentLocale()
        val (moodPitch, moodRate) = MoodMapper.systemSpeechParams(mood)
        // Voice profile pitch/rate + mood + user speed, all combined.
        // Explicit user choice: tune it to sound as natural as possible.
        engine.setPitch((moodPitch * voiceProfile.pitch).coerceIn(0.5f, 2f))
        engine.setSpeechRate((rate * voiceProfile.rateFactor * moodRate).coerceIn(0.25f, 4f))
        val full = TextCleaner.prepareForSpeech(sentence.text)
        val text = if (startChar in 1 until full.length) full.substring(startChar) else full
        val utteranceId = "rawi-${sentence.globalIndex}"
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            listener.onError("تعذّر تشغيل صوت النظام.")
        }
    }

    override fun stop() {
        generation++
        currentListener = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    override fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
    }
}
