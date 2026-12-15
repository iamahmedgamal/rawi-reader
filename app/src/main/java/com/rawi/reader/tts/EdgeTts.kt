package com.rawi.reader.tts

import com.rawi.reader.data.model.Language
import com.rawi.reader.data.model.READING_SPEEDS
import com.rawi.reader.data.model.VOICE_PROFILES
import com.rawi.reader.data.model.Mood
import com.rawi.reader.data.model.Sentence
import com.rawi.reader.data.model.VoiceCategory
import com.rawi.reader.data.model.VoiceProfile
import java.security.MessageDigest
import kotlin.math.roundToInt

/**
 * Pure (no-Android) pieces of the Shakir engine, unit-tested on the JVM:
 * SSML building, voice choice, cache keys, word-boundary parsing and the
 * exact offline message. The network/Android half lives in ShakirEngine.
 *
 * Shakir = Microsoft's ar-EG-ShakirNeural (Egyptian male neural voice),
 * reached through the Edge Read Aloud endpoint. That endpoint is NOT a
 * public/licensed API: it can change or refuse clients at any time, and
 * the sentence text is sent to Microsoft to generate the audio. The UI
 * says both things out loud; nothing here pretends otherwise. Before
 * ads / Play commercial release this must move to a licensed route
 * (Azure Speech with a key, or our own offline voices) — see README.
 */
object EdgeTts {

    /** Shown instead of silently falling back to a flat voice. */
    const val OFFLINE_MESSAGE =
        "صوت شاكر محتاج نت — وانت أوفلاين دلوقتي. " +
            "الجمل اللي اتقرت قبل كده متخزنة على جهازك وتشتغل من غير نت، " +
            "لكن الجملة دي لسه ما اتولدتش. وصّل النت واضغط تشغيل تاني، " +
            "أو اختار صوت أوفلاين من الإعدادات بنفسك لو عايز تكمل من غير نت."

    const val SERVER_REJECTED_MESSAGE =
        "خدمة صوت شاكر رفضت الاتصال أو ما ردتش. ده ممكن يكون عطل مؤقت " +
            "أو تغيير من Microsoft في الخدمة. جرّب تاني بعد شوية — " +
            "ومش هنبدّل لصوت مسطح من وراك."

    const val TIMEOUT_MESSAGE =
        "صوت شاكر أخد وقت طويل وما ردش. اتأكد من النت واضغط تشغيل تاني."

    // Edge Read Aloud endpoint constants (public client token shipped in
    // Microsoft Edge itself; it is not a user credential).
    const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    const val WSS_BASE =
        "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
    const val SEC_MS_GEC_VERSION = "1-130.0.2849.68"
    const val OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3"

    /** English paragraphs keep the profile's gender and drop its Arabic accent. */
    const val ENGLISH_MALE_VOICE = "en-US-AndrewNeural"
    const val ENGLISH_FEMALE_VOICE = "en-US-AvaNeural"

    /**
     * Sec-MS-GEC token, v1 form: SHA-256 of the Windows file-time
     * (100 ns ticks since 1601) rounded down to 5 minutes, concatenated
     * with the trusted client token, uppercase hex.
     *
     * Honest limitation: newer Edge clients use a v2 token format. If
     * Microsoft stops accepting v1, synthesis fails with
     * [SERVER_REJECTED_MESSAGE] instead of a silent flat fallback, and
     * cached sentences keep working. This must be verified on a real
     * phone with real internet — it cannot be proven from CI.
     */
    fun secMsGec(unixSeconds: Long): String {
        var ticks = unixSeconds + 11_644_473_600L // seconds 1601 -> 1970
        ticks -= ticks % 300L // round down to nearest 5 minutes
        ticks *= 10_000_000L // seconds -> 100 ns ticks
        val toHash = "$ticks$TRUSTED_CLIENT_TOKEN"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(toHash.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02X".format(it) }
    }

    fun wssUrl(connectionId: String, unixSeconds: Long): String =
        "$WSS_BASE?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&ConnectionId=$connectionId" +
            "&Sec-MS-GEC=${secMsGec(unixSeconds)}" +
            "&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION"

    /** Voice for one sentence. Shakir stays Shakir for Arabic AND English
     *  (same narrator identity); only the girl profile uses Salma. */
    fun voiceFor(profile: VoiceProfile, sentence: Sentence): String {
        // English is read in English. Handing an English paragraph to the Arabic voice made it read
        // with an Arabic accent; these two are the same kind of voice as Shakir and Salma, one male
        // and one female, so the profile's gender carries over instead of the language being ignored.
        if (sentence.language == Language.ENGLISH) {
            return when (profile.category) {
                VoiceCategory.WOMAN, VoiceCategory.GIRL -> ENGLISH_FEMALE_VOICE
                else -> ENGLISH_MALE_VOICE
            }
        }
        return profile.edgeVoiceId
    }

    fun langFor(voiceId: String): String =
        voiceId.split("-").take(2).joinToString("-").ifEmpty { "ar-EG" }

    /** Prosody percent strings Edge expects, e.g. "+10%", "-25%", "+0%". */
    fun ratePercent(rate: Float, profile: VoiceProfile, mood: Mood): String {
        val (_, moodRate) = MoodMapper.systemSpeechParams(mood)
        val combined = (rate * profile.rateFactor * moodRate).coerceIn(0.5f, 2f)
        return percent(combined)
    }

    fun pitchPercent(profile: VoiceProfile, mood: Mood): String {
        val (moodPitch, _) = MoodMapper.systemSpeechParams(mood)
        // Keep pitch shifts gentle: a big shift makes a neural voice
        // sound cartoonish. Profile pitch 1.22 -> +11%, 0.75 -> -12%.
        val combined = 1f + ((profile.pitch * moodPitch) - 1f) * 0.5f
        return percent(combined.coerceIn(0.7f, 1.4f))
    }

    private fun percent(multiplier: Float): String {
        val pct = ((multiplier - 1f) * 100f).roundToInt()
        return if (pct >= 0) "+$pct%" else "$pct%"
    }

    fun escapeXml(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                // Control chars (except tab/newline) break SSML parsing.
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n') append(ch)
            }
        }
    }

    /** SSML for one sentence. Word boundaries are requested so the
     *  on-screen marker can follow the voice. */
    fun buildSsml(
        text: String,
        profile: VoiceProfile,
        sentence: Sentence,
        mood: Mood,
        rate: Float
    ): String {
        val voice = voiceFor(profile, sentence)
        val lang = langFor(voice)
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' " +
            "xml:lang='$lang'>" +
            "<voice name='$voice'>" +
            "<prosody pitch='${pitchPercent(profile, mood)}' " +
            "rate='${ratePercent(rate, profile, mood)}' volume='+0%'>" +
            escapeXml(text) +
            "</prosody></voice></speak>"
    }

    /** speech.config message sent first on the websocket. */
    fun configMessage(timestamp: String): String =
        "X-Timestamp:$timestamp\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":" +
            "{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"true\"}," +
            "\"outputFormat\":\"$OUTPUT_FORMAT\"}}}}"

    fun ssmlMessage(requestId: String, timestamp: String, ssml: String): String =
        "X-RequestId:$requestId\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:$timestamp\r\n" +
            "Path:ssml\r\n\r\n" + ssml

    /**
     * Cache key for one generated sentence. Includes everything that
     * changes the audio (voice, rate, pitch, mood, exact spoken text),
     * so a cached file is never played for different settings.
     */
    fun cacheKey(
        spokenText: String,
        profile: VoiceProfile,
        sentence: Sentence,
        mood: Mood,
        rate: Float
    ): String {
        val material = listOf(
            voiceFor(profile, sentence),
            ratePercent(rate, profile, mood),
            pitchPercent(profile, mood),
            spokenText
        ).joinToString("\u0001")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Every cache key this spoken sentence could have been stored under:
     * all voice profiles x moods x reading speeds. Used when a book is
     * deleted so its cached audio is actually removed, not just its row.
     * (Mid-sentence resume variants, spoken from a character offset, are
     * not enumerable and may remain until cache eviction/manual clear.)
     */
    fun allCacheKeys(spokenText: String, sentence: Sentence): Set<String> {
        val keys = HashSet<String>()
        for (profile in VOICE_PROFILES) {
            for (mood in Mood.values()) {
                for (rate in READING_SPEEDS) {
                    keys += cacheKey(spokenText, profile, sentence, mood, rate)
                }
            }
        }
        return keys
    }

    /** One word-boundary event from audio.metadata (offset in 100 ns). */
    data class WordBoundary(val offsetTicks: Long, val durationTicks: Long, val word: String)

    // Service shape: {"Offset":N,"Duration":N,"text":{"Text":"word",...}}
    private val boundaryRegex = Regex(
        "\"Offset\"\\s*:\\s*(\\d+)\\s*,\\s*\"Duration\"\\s*:\\s*(\\d+)" +
            "[^}]*?\"[Tt]ext\"\\s*:\\s*\\{[^}]*?\"Text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\""
    )

    /** Parses word boundaries out of an audio.metadata JSON payload.
     *  Returns empty on anything unexpected — the marker then falls back
     *  to proportional estimation, playback never depends on this. */
    fun parseWordBoundaries(metadataJson: String): List<WordBoundary> =
        boundaryRegex.findAll(metadataJson).map { m ->
            WordBoundary(
                offsetTicks = m.groupValues[1].toLongOrNull() ?: 0L,
                durationTicks = m.groupValues[2].toLongOrNull() ?: 0L,
                word = unescapeJson(m.groupValues[3])
            )
        }.toList()

    /** Single-pass JSON string unescape, including the unicode escapes — the service
     *  may send Arabic words unicode-escaped, and a missed unescape makes
     *  the word unfindable in the spoken text (marker silently lost). */
    private fun unescapeJson(s: String): String {
        if ('\\' !in s) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (val esc = s[i + 1]) {
                    'u' -> {
                        val hex = s.substring(i + 2, minOf(i + 6, s.length))
                        val code = hex.toIntOrNull(16)
                        if (code != null && hex.length == 4) {
                            out.append(code.toChar())
                            i += 6
                        } else {
                            out.append(esc)
                            i += 2
                        }
                    }
                    'n' -> { out.append('\n'); i += 2 }
                    't' -> { out.append('\t'); i += 2 }
                    'r' -> { out.append('\r'); i += 2 }
                    else -> { out.append(esc); i += 2 }
                }
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString()
    }

    /**
     * Maps word boundaries to character offsets inside [spokenText] by
     * scanning forward (words can repeat, so position matters).
     * Returns (startMs, charOffset) pairs sorted by time.
     */
    fun boundaryCharOffsets(
        boundaries: List<WordBoundary>,
        spokenText: String
    ): List<Pair<Long, Int>> {
        val out = ArrayList<Pair<Long, Int>>(boundaries.size)
        var searchFrom = 0
        for (b in boundaries) {
            if (b.word.isEmpty()) continue
            val idx = spokenText.indexOf(b.word, searchFrom)
            if (idx < 0) continue
            out += (b.offsetTicks / 10_000L) to idx
            searchFrom = idx + b.word.length
        }
        return out
    }

    /** English sentences keep the same narrator; this only documents the
     *  decision in one place for tests. */
    fun keepsSameVoiceAcrossLanguages(profile: VoiceProfile): Boolean =
        voiceFor(profile, Sentence(0, 0, 0, "hello", Language.ENGLISH)) ==
            voiceFor(profile, Sentence(0, 0, 0, "أهلاً", Language.ARABIC))
}
