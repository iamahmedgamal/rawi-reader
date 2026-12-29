package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.DialogueCues
import com.iamahmedgamal.reader.extract.TextPrep

/**
 * Book-wide expressive multi-character audiobook casting engine for ReadVox.
 *
 * Designed to rival professional human-narrated audiobooks:
 * - Detects MSA narration, Egyptian Arabic dialogue/narration, and English text automatically.
 * - Identifies named characters across an entire book (Arabic & English) and assigns each character
 *   a consistent, distinct neural voice + pitch/rate timbre that persists throughout the whole novel.
 * - Keeps embedded English words inside Arabic speech in the EXACT SAME character/narrator voice
 *   (no jarring voice switches mid-sentence).
 * - Applies expressive prosody (questions, exclamations/shouting, whispers, sadness, excitement,
 *   conversational dialogue vs calm narration).
 *
 * Pure Kotlin with zero Android imports so it is 100% deterministic and unit-testable on JVM.
 */
object CharacterCast {

    enum class Expression {
        NARRATION,
        DIALOGUE,
        QUESTION,
        SHOUTING,
        WHISPER,
        EXCITED,
        SAD,
    }

    /** A neural voice + subtle vocal timbre shaping so every character sounds distinct. */
    data class VoiceProfile(
        val voiceId: String,
        val pitchHz: Int = 0,
        val rateOffsetPercent: Int = 0,
        val volumeOffsetPercent: Int = 0,
    )

    /** One synthesized segment of a sentence/paragraph with resolved voice, expression, and prosody. */
    data class CastSegment(
        val text: String,
        val voiceId: String,
        val dialect: TextPrep.Dialect,
        val speakerKey: String,
        val gender: DialogueCues.Gender,
        val isDialogue: Boolean,
        val expression: Expression,
        val pitchHz: Int,
        val rateOffsetPercent: Int,
        val volumeOffsetPercent: Int,
        val pauseMs: Int,
    )

    /** Curated free Microsoft Edge Neural Voices for ReadVox. */
    object Voices {
        const val AUTO = "auto"

        // Egyptian Arabic (authentic Cairo dialect)
        const val EGY_MALE_1 = "ar-EG-ShakirNeural"
        const val EGY_FEMALE_1 = "ar-EG-SalmaNeural"

        // Modern Standard Arabic & rich regional character timbres
        const val MSA_MALE_1 = "ar-SA-HamedNeural"
        const val MSA_FEMALE_1 = "ar-SA-ZariyahNeural"
        const val AR_MALE_2 = "ar-AE-HamdanNeural"
        const val AR_FEMALE_2 = "ar-AE-FatimaNeural"
        const val AR_MALE_3 = "ar-JO-TaimNeural"
        const val AR_FEMALE_3 = "ar-JO-SanaNeural"
        const val AR_MALE_4 = "ar-SY-LaithNeural"
        const val AR_FEMALE_4 = "ar-SY-AmanyNeural"
        const val AR_MALE_5 = "ar-LB-RamiNeural"
        const val AR_FEMALE_5 = "ar-LB-LaylaNeural"
        const val AR_MALE_6 = "ar-KW-FahedNeural"
        const val AR_FEMALE_6 = "ar-KW-NouraNeural"

        // English & Multilingual (speak English & Arabic seamlessly in the same voice)
        const val EN_MALE_1 = "en-US-AndrewMultilingualNeural"
        const val EN_FEMALE_1 = "en-US-AvaMultilingualNeural"
        const val EN_MALE_2 = "en-US-BrianMultilingualNeural"
        const val EN_FEMALE_2 = "en-US-EmmaMultilingualNeural"
        const val EN_MALE_3 = "en-GB-RyanNeural"
        const val EN_FEMALE_3 = "en-GB-SoniaNeural"

        val egyMalePool = listOf(
            VoiceProfile(EGY_MALE_1, pitchHz = 0, rateOffsetPercent = 0),
            VoiceProfile(EGY_MALE_1, pitchHz = -6, rateOffsetPercent = -3),
            VoiceProfile(AR_MALE_2, pitchHz = 0, rateOffsetPercent = 0),
            VoiceProfile(AR_MALE_3, pitchHz = 2, rateOffsetPercent = 2),
            VoiceProfile(AR_MALE_4, pitchHz = -3, rateOffsetPercent = -1),
            VoiceProfile(AR_MALE_5, pitchHz = 3, rateOffsetPercent = 2),
        )

        val egyFemalePool = listOf(
            VoiceProfile(EGY_FEMALE_1, pitchHz = 0, rateOffsetPercent = 0),
            VoiceProfile(EGY_FEMALE_1, pitchHz = 5, rateOffsetPercent = 3),
            VoiceProfile(MSA_FEMALE_1, pitchHz = 0, rateOffsetPercent = 0),
            VoiceProfile(AR_FEMALE_2, pitchHz = -2, rateOffsetPercent = 0),
            VoiceProfile(AR_FEMALE_3, pitchHz = 2, rateOffsetPercent = 2),
            VoiceProfile(AR_FEMALE_4, pitchHz = -3, rateOffsetPercent = -1),
        )

        val msaMalePool = listOf(
            VoiceProfile(AR_MALE_2, pitchHz = 0, rateOffsetPercent = 0),
            VoiceProfile(AR_MALE_3, pitchHz = 2, rateOffsetPercent = 1),
            VoiceProfile(AR_MALE_4, pitchHz = -3, rateOffsetPercent = -1),
            VoiceProfile(AR_MALE_6, pitchHz = -2, rateOffsetPercent = 0),
            VoiceProfile(AR_MALE_5, pitchHz = 3, rateOffsetPercent = 2),
            VoiceProfile(EGY_MALE_1, pitchHz = -2, rateOffsetPercent = 0),
        )

        val msaFemalePool = listOf(
            VoiceProfile(MSA_FEMALE_1, pitchHz = 0, rateOffsetPercent = 0),
            VoiceProfile(AR_FEMALE_2, pitchHz = -2, rateOffsetPercent = 0),
            VoiceProfile(AR_FEMALE_3, pitchHz = 2, rateOffsetPercent = 2),
            VoiceProfile(AR_FEMALE_4, pitchHz = -3, rateOffsetPercent = -1),
            VoiceProfile(AR_FEMALE_5, pitchHz = 3, rateOffsetPercent = 2),
            VoiceProfile(EGY_FEMALE_1, pitchHz = 0, rateOffsetPercent = 0),
        )

        val enMalePool = listOf(
            VoiceProfile(EN_MALE_2, pitchHz = 0, rateOffsetPercent = 0),
            VoiceProfile(EN_MALE_3, pitchHz = -2, rateOffsetPercent = 0),
            VoiceProfile(EN_MALE_1, pitchHz = -4, rateOffsetPercent = -2),
        )

        val enFemalePool = listOf(
            VoiceProfile(EN_FEMALE_1, pitchHz = 0, rateOffsetPercent = 0),
            VoiceProfile(EN_FEMALE_2, pitchHz = 2, rateOffsetPercent = 2),
            VoiceProfile(EN_FEMALE_3, pitchHz = -2, rateOffsetPercent = 0),
        )
    }

    // ---- Named speaker extraction (Arabic + English) ----

    private val arTitles = setOf(
        "العم", "الشيخ", "الدكتور", "الدكتورة", "الاستاذ", "الأستاذ", "الاستاذة", "الأستاذة",
        "الحاج", "الحاجة", "المعلم", "السيد", "السيدة", "الأم", "الام", "الأب", "الاب", "أبو", "ابو", "أم", "ام"
    )

    private val arSpeechVerbsMasc = setOf(
        "قال", "رد", "أجاب", "اجاب", "صرخ", "صاح", "همس", "سأل", "سال", "أضاف", "اضاف", "تابع",
        "علق", "نادى", "تمتم", "ضحك", "ابتسم", "تساءل", "تكلم", "اتكلم", "قاطع", "اعترض",
        "هتف", "زأر", "بكى", "استطرد", "واصل", "أكد", "اكد", "أوضح", "اوضح", "أعلن", "اعلن", "تنهد"
    )
    private val arSpeechVerbsFem = arSpeechVerbsMasc.map { it + "ت" }.toSet() + setOf(
        "قالت", "ردت", "أجابت", "اجابت", "صرخت", "صاحت", "همست", "سألت", "سالت", "أضافت", "اضافت",
        "تابعت", "علقت", "نادت", "تمتمت", "ضحكت", "ابتسمت", "تساءلت", "تكلمت", "اتكلمت", "قاطعت",
        "اعترضت", "هتفت", "بكت", "استطردت", "واصلت", "أكدت", "اكدت", "أوضحت", "اوضحت", "أعلنت", "اعلنت", "تنهدت"
    )

    private val arStopWords = setOf(
        "له", "لها", "لهم", "لي", "لنا", "بهدوء", "بصوت", "بسرعة", "ببطء", "بغضب", "بفرح",
        "بحزن", "مبتسما", "مبتسمة", "ضاحكا", "ضاحكة", "متسائلا", "متسائلة", "ثم", "وهو", "وهي",
        "في", "من", "على", "إلى", "الى", "عن", "مع", "بعد", "قبل", "أن", "ان", "إن", "لا", "ما"
    )

    private val enSpeechVerbs = setOf(
        "said", "replied", "answered", "asked", "whispered", "shouted", "yelled",
        "cried", "laughed", "murmured", "added", "continued", "exclaimed", "sighed", "interrupted"
    )

    private val enFemaleNames = setOf(
        "sarah", "sara", "mary", "emily", "emma", "anna", "sophia", "olivia", "claire", "alice",
        "laila", "layla", "mariam", "fatima", "nour", "salma", "nadia", "hana", "mona", "dalia"
    )
    private val enMaleNames = setOf(
        "john", "michael", "david", "james", "robert", "william", "daniel", "mark", "paul", "adam",
        "ahmed", "omar", "ali", "hassan", "khaled", "karim", "youssef", "tarek", "sami", "sherif"
    )

    private val arWordRx = Regex("[\\u0621-\\u064A]+")
    private val enColonSpeakerRx = Regex("^([A-Z][a-z]{1,20})(?:\\s+[A-Z][a-z]{1,20})?\\s*:")
    private val arColonSpeakerRx = Regex("^([\\u0621-\\u064A]{2,20}(?:\\s+[\\u0621-\\u064A]{2,20})?)\\s*:")
    private val tashkeelRx = Regex("[\\u064B-\\u0652\\u0670\\u0640]")

    data class SpeakerInfo(val key: String, val gender: DialogueCues.Gender)

    /** Normalizes Arabic/English speaker names so variants map to the exact same character. */
    fun normalizeName(raw: String): String {
        val cleaned = tashkeelRx.replace(raw.trim(), "")
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
            .replace('ة', 'ه').replace('ى', 'ي')
            .lowercase()
        return cleaned.replace(Regex("\\s+"), " ").trim()
    }

    /** Extracts a named character + gender from narration context immediately before/around a quote. */
    fun extractSpeaker(context: String, quote: String): SpeakerInfo {
        val ctx = context.trim()
        if (ctx.isEmpty()) return SpeakerInfo("", DialogueCues.Gender.UNKNOWN)

        // 1) Arabic script/novel colon format: "أحمد:" or "الدكتور طارق:"
        arColonSpeakerRx.find(ctx)?.let { m ->
            val candidate = m.groupValues[1].trim()
            val words = candidate.split(" ").filter { it.isNotBlank() }
            if (words.size in 1..2 && words.all { it !in arStopWords && it !in arSpeechVerbsMasc && it !in arSpeechVerbsFem }) {
                val gender = DialogueCues.speakerOf(quote, candidate)
                return SpeakerInfo("char:" + normalizeName(candidate), gender)
            }
        }

        // 2) Arabic verb + speaker name: "قال أحمد" / "قالت مريم" / "همس الدكتور طارق"
        val words = arWordRx.findAll(ctx).map { it.value }.toList()
        for (i in words.indices.reversed()) {
            val w = words[i]
            val verbGender = when {
                w in arSpeechVerbsFem -> DialogueCues.Gender.FEMALE
                w in arSpeechVerbsMasc -> DialogueCues.Gender.MALE
                else -> null
            } ?: continue

            var nameIdx = i + 1
            if (nameIdx < words.size && words[nameIdx] in arTitles) nameIdx++
            val name = words.getOrNull(nameIdx)
            if (name != null && name.length >= 2 && name !in arStopWords && name !in arSpeechVerbsMasc && name !in arSpeechVerbsFem) {
                val inferredGender = DialogueCues.speakerOf(quote, name).let {
                    if (it != DialogueCues.Gender.UNKNOWN) it else verbGender
                }
                return SpeakerInfo("char:" + normalizeName(name), inferredGender)
            }
            return SpeakerInfo("", verbGender)
        }

        // 3) English colon format: "Sarah:" or "John:"
        enColonSpeakerRx.find(ctx)?.let { m ->
            val name = m.groupValues[1]
            val lower = name.lowercase()
            val gender = when {
                lower in enFemaleNames -> DialogueCues.Gender.FEMALE
                lower in enMaleNames -> DialogueCues.Gender.MALE
                else -> DialogueCues.Gender.UNKNOWN
            }
            return SpeakerInfo("char:$lower", gender)
        }

        // 4) English verb + name: "said John" / "Sarah whispered"
        val enWords = Regex("[A-Za-z]+").findAll(ctx).map { it.value }.toList()
        for (i in enWords.indices.reversed()) {
            val lower = enWords[i].lowercase()
            if (lower in enSpeechVerbs) {
                val after = enWords.getOrNull(i + 1)
                val before = enWords.getOrNull(i - 1)
                val pick = when {
                    after != null && after[0].isUpperCase() -> after
                    before != null && before[0].isUpperCase() -> before
                    else -> null
                }
                if (pick != null) {
                    val pl = pick.lowercase()
                    val g = when {
                        pl in enFemaleNames -> DialogueCues.Gender.FEMALE
                        pl in enMaleNames -> DialogueCues.Gender.MALE
                        else -> DialogueCues.Gender.UNKNOWN
                    }
                    return SpeakerInfo("char:$pl", g)
                }
            }
        }

        // 5) Fallback to DialogueCues gender only
        return SpeakerInfo("", DialogueCues.speakerOf(quote, ctx))
    }

    // ---- Expressive Emotion & Prosody Detection ----

    private val shoutVerbs = setOf("صرخ", "صرخت", "صاح", "صاحت", "هتف", "هتفت", "زأر", "زأرت", "shouted", "yelled", "exclaimed")
    private val whisperVerbs = setOf("همس", "همست", "تمتم", "تمتمت", "whispered", "murmured")
    private val excitedVerbs = setOf("ضحك", "ضحكت", "ابتسم", "ابتسمت", "فرح", "فرحت", "laughed", "smiled")
    private val sadVerbs = setOf("بكى", "بكت", "تنهد", "تنهدت", "حزن", "حزنت", "cried", "sighed")
    private val questionVerbs = setOf("سأل", "سالت", "سألت", "تساءل", "تساءلت", "asked")

    fun detectExpression(text: String, narrationContext: String, isDialogue: Boolean): Expression {
        val trimmed = text.trim()
        val ctxWords = Regex("[\\u0621-\\u064AA-Za-z]+").findAll(narrationContext).map { it.value.lowercase() }.toList().takeLast(6)

        if (ctxWords.any { it in whisperVerbs } || (trimmed.startsWith("(") && trimmed.endsWith(")"))) {
            return Expression.WHISPER
        }
        if (ctxWords.any { it in shoutVerbs } || trimmed.endsWith("!")) {
            return Expression.SHOUTING
        }
        if (trimmed.endsWith("؟") || trimmed.endsWith("?") || ctxWords.any { it in questionVerbs }) {
            return Expression.QUESTION
        }
        if (ctxWords.any { it in excitedVerbs }) {
            return Expression.EXCITED
        }
        if (ctxWords.any { it in sadVerbs } || trimmed.endsWith("…") || trimmed.endsWith("...")) {
            return Expression.SAD
        }
        return if (isDialogue) Expression.DIALOGUE else Expression.NARRATION
    }

    fun prosodyFor(expression: Expression): Triple<Int, Int, Int> = when (expression) {
        // Triple(pitchHz, rateOffsetPercent, volumeOffsetPercent)
        Expression.NARRATION -> Triple(0, 0, 0)
        Expression.DIALOGUE -> Triple(1, 2, 0)
        Expression.QUESTION -> Triple(4, 2, 0)
        Expression.SHOUTING -> Triple(4, 6, 12)
        Expression.WHISPER -> Triple(-3, -10, -18)
        Expression.EXCITED -> Triple(5, 5, 5)
        Expression.SAD -> Triple(-4, -8, -8)
    }

    // ---- Book-Wide Character Registry ----

    /**
     * Holds the stable voice casting for a single book.
     * Every character name encountered in the book gets a deterministic VoiceProfile that remains
     * identical across all chapters and reading sessions.
     */
    class BookCast(
        val narratorVoice: String = Voices.AUTO,
        val multiCharacter: Boolean = true,
        val expressive: Boolean = true,
    ) {
        private val maleRoster = LinkedHashMap<String, Int>()
        private val femaleRoster = LinkedHashMap<String, Int>()
        private val unknownRoster = LinkedHashMap<String, Int>()

        /** Pre-scans chapter sentences so character slots are assigned in stable appearance order. */
        fun scan(sentences: List<String>) {
            for (s in sentences) {
                var lastNarration = ""
                for (seg in TextPrep.route(s)) {
                    if (!seg.speech) {
                        lastNarration = seg.text
                    } else {
                        val info = extractSpeaker(lastNarration, seg.text)
                        if (info.key.isNotEmpty()) register(info.key, info.gender)
                    }
                }
            }
        }

        private fun register(key: String, gender: DialogueCues.Gender): Pair<DialogueCues.Gender, Int> {
            maleRoster[key]?.let { return DialogueCues.Gender.MALE to it }
            femaleRoster[key]?.let { return DialogueCues.Gender.FEMALE to it }
            unknownRoster[key]?.let { return DialogueCues.Gender.UNKNOWN to it }
            return when (gender) {
                DialogueCues.Gender.MALE -> {
                    val idx = maleRoster.size
                    maleRoster[key] = idx
                    DialogueCues.Gender.MALE to idx
                }
                DialogueCues.Gender.FEMALE -> {
                    val idx = femaleRoster.size
                    femaleRoster[key] = idx
                    DialogueCues.Gender.FEMALE to idx
                }
                DialogueCues.Gender.UNKNOWN -> {
                    val idx = unknownRoster.size
                    unknownRoster[key] = idx
                    DialogueCues.Gender.UNKNOWN to idx
                }
            }
        }

        /** Resolves the narrator profile for the given dialect. */
        fun narratorProfile(dialect: TextPrep.Dialect): VoiceProfile {
            if (narratorVoice.isNotBlank() && narratorVoice != Voices.AUTO) {
                // If the user explicitly picked an Arabic voice but the segment is pure English,
                // keep the same Arabic neural voice if it's short code-switching, or use English multilingual for pure English paragraphs.
                if (dialect == TextPrep.Dialect.EN && narratorVoice.startsWith("ar-")) {
                    val isFem = narratorVoice.contains("Salma") || narratorVoice.contains("Zariyah") ||
                        narratorVoice.contains("Fatima") || narratorVoice.contains("Sana") ||
                        narratorVoice.contains("Amany") || narratorVoice.contains("Layla")
                    return VoiceProfile(if (isFem) Voices.EN_FEMALE_1 else Voices.EN_MALE_1)
                }
                return VoiceProfile(narratorVoice)
            }
            return when (dialect) {
                TextPrep.Dialect.EGY -> VoiceProfile(Voices.EGY_MALE_1, pitchHz = 0)
                TextPrep.Dialect.MSA -> VoiceProfile(Voices.MSA_MALE_1, pitchHz = -1)
                TextPrep.Dialect.EN -> VoiceProfile(Voices.EN_MALE_1, pitchHz = 0)
            }
        }

        /** Resolves the distinct neural voice profile for a character in the given dialect. */
        fun characterProfile(speaker: SpeakerInfo, dialect: TextPrep.Dialect): VoiceProfile {
            if (!multiCharacter) return narratorProfile(dialect)

            val (resolvedGender, slot) = if (speaker.key.isNotEmpty()) {
                register(speaker.key, speaker.gender)
            } else {
                speaker.gender to 0
            }

            val pool = when (dialect) {
                TextPrep.Dialect.EGY -> when (resolvedGender) {
                    DialogueCues.Gender.FEMALE -> Voices.egyFemalePool
                    DialogueCues.Gender.MALE -> Voices.egyMalePool
                    DialogueCues.Gender.UNKNOWN -> return narratorProfile(dialect)
                }
                TextPrep.Dialect.MSA -> when (resolvedGender) {
                    DialogueCues.Gender.FEMALE -> Voices.msaFemalePool
                    DialogueCues.Gender.MALE -> Voices.msaMalePool
                    DialogueCues.Gender.UNKNOWN -> return narratorProfile(dialect)
                }
                TextPrep.Dialect.EN -> when (resolvedGender) {
                    DialogueCues.Gender.FEMALE -> Voices.enFemalePool
                    DialogueCues.Gender.MALE -> Voices.enMalePool
                    DialogueCues.Gender.UNKNOWN -> return narratorProfile(dialect)
                }
            }
            return pool[slot % pool.size]
        }

        /**
         * Plans expressive multi-character segments for one sentence or paragraph.
         * Consecutive segments with the exact same voice & expression are merged cleanly
         * to minimize network round-trips and maximize natural flow.
         */
        fun plan(text: String): List<CastSegment> {
            val routed = TextPrep.route(text)
            if (routed.isEmpty()) return emptyList()
            val raw = ArrayList<CastSegment>(routed.size)
            var lastNarration = ""
            var activeSpeaker = SpeakerInfo("", DialogueCues.Gender.UNKNOWN)

            for (seg in routed) {
                if (!seg.speech) {
                    lastNarration = seg.text
                    activeSpeaker = SpeakerInfo("", DialogueCues.Gender.UNKNOWN)
                    val prof = narratorProfile(seg.dialect)
                    val expr = if (expressive) detectExpression(seg.text, "", isDialogue = false) else Expression.NARRATION
                    val (ep, er, ev) = if (expressive) prosodyFor(expr) else Triple(0, 0, 0)
                    raw.add(
                        CastSegment(
                            text = seg.text,
                            voiceId = prof.voiceId,
                            dialect = seg.dialect,
                            speakerKey = "narrator",
                            gender = DialogueCues.Gender.UNKNOWN,
                            isDialogue = false,
                            expression = expr,
                            pitchHz = (prof.pitchHz + ep).coerceIn(-12, 12),
                            rateOffsetPercent = (prof.rateOffsetPercent + er).coerceIn(-25, 25),
                            volumeOffsetPercent = (prof.volumeOffsetPercent + ev).coerceIn(-25, 20),
                            pauseMs = seg.pauseMs,
                        )
                    )
                } else {
                    if (activeSpeaker.key.isEmpty() && activeSpeaker.gender == DialogueCues.Gender.UNKNOWN) {
                        activeSpeaker = extractSpeaker(lastNarration, seg.text)
                    }
                    val prof = characterProfile(activeSpeaker, seg.dialect)
                    val expr = if (expressive) detectExpression(seg.text, lastNarration, isDialogue = true) else Expression.DIALOGUE
                    val (ep, er, ev) = if (expressive) prosodyFor(expr) else Triple(0, 0, 0)
                    raw.add(
                        CastSegment(
                            text = seg.text,
                            voiceId = prof.voiceId,
                            dialect = seg.dialect,
                            speakerKey = activeSpeaker.key.ifEmpty { "speaker:${activeSpeaker.gender.name.lowercase()}" },
                            gender = activeSpeaker.gender,
                            isDialogue = true,
                            expression = expr,
                            pitchHz = (prof.pitchHz + ep).coerceIn(-12, 12),
                            rateOffsetPercent = (prof.rateOffsetPercent + er).coerceIn(-25, 25),
                            volumeOffsetPercent = (prof.volumeOffsetPercent + ev).coerceIn(-25, 20),
                            pauseMs = seg.pauseMs,
                        )
                    )
                }
            }

            // Merge adjacent segments that share exact voice + prosody for smoother synthesis
            val merged = ArrayList<CastSegment>(raw.size)
            for (seg in raw) {
                val prev = merged.lastOrNull()
                if (prev != null &&
                    prev.voiceId == seg.voiceId &&
                    prev.pitchHz == seg.pitchHz &&
                    prev.rateOffsetPercent == seg.rateOffsetPercent &&
                    prev.volumeOffsetPercent == seg.volumeOffsetPercent &&
                    prev.text.length + seg.text.length < 400
                ) {
                    merged[merged.lastIndex] = prev.copy(
                        text = prev.text + " " + seg.text,
                        pauseMs = seg.pauseMs,
                    )
                } else {
                    merged.add(seg)
                }
            }
            return merged
        }
    }
}
