package com.rawi.reader.data.model

/** Language of one paragraph / sentence. Detection is per-paragraph so a book
 *  that mixes Arabic and English reads each part in the right voice. */
enum class Language {
    ARABIC, ENGLISH, UNKNOWN;

    fun isArabic(): Boolean = this == ARABIC
}

/** Reading moods. Each mood maps to Audar expression tags AND to
 *  pitch/rate adjustments for the system TTS engine (see MoodMapper). */
enum class Mood {
    CALM, ROMANTIC, HORROR, EXCITED, DOCUMENTARY;

    fun arabicLabel(): String = when (this) {
        CALM -> "هادي"
        ROMANTIC -> "رومانسي"
        HORROR -> "رعب"
        EXCITED -> "حماسي"
        DOCUMENTARY -> "وثائقي"
    }

    fun englishLabel(): String = when (this) {
        CALM -> "Calm"
        ROMANTIC -> "Romantic"
        HORROR -> "Horror"
        EXCITED -> "Excited"
        DOCUMENTARY -> "Documentary"
    }
}

data class Paragraph(
    val index: Int,
    val text: String,
    val language: Language,
    val dialect: Dialect = Dialect.MSA
)

data class Sentence(
    val paragraphIndex: Int,
    val indexInParagraph: Int,
    /** Position in the whole book. This is the resume key. */
    val globalIndex: Int,
    val text: String,
    val language: Language,
    val dialect: Dialect = Dialect.MSA
)

/** MSA vs Egyptian vs English, detected per paragraph (see TextCleaner).
 *  The dialect picks the right voice/pronunciation: Egyptian text must not
 *  be read with a Gulf/MSA voice, and English must be read in English. */
enum class Dialect {
    MSA, EGYPTIAN, ENGLISH;

    fun arabicLabel(): String = when (this) {
        MSA -> "فصحى"
        EGYPTIAN -> "مصري"
        ENGLISH -> "إنجليزي"
    }
}

enum class VoiceCategory {
    OLD_MAN, CALM_MAN, MAN, WOMAN, YOUNG_MAN, BOY, GIRL;

    fun arabicLabel(): String = when (this) {
        OLD_MAN -> "راجل كبير"
        CALM_MAN -> "صوت هادي"
        MAN -> "راجل"
        WOMAN -> "ست"
        YOUNG_MAN -> "شاب"
        BOY -> "طفل ولد"
        GIRL -> "طفلة بنت"
    }
}

/**
 * One of the 6 built-in synthetic voices. Every voice is either:
 *  - an Audar ready-made SYNTHETIC voice (created by interpolating speakers,
 *    does not resemble any real person — never a clone of a real human), or
 *  - a Piper open voice, or
 *  - the closest installed system voice, shifted by pitch/rate.
 *
 * Child voices are pitch/rate-shifted synthetic profiles, NOT recordings of
 * real children. No voice in this app imitates a real person.
 */
data class VoiceProfile(
    val id: String,
    val category: VoiceCategory,
    val arabicName: String,
    val description: String,
    /** Pitch multiplier on system TTS (0.5..2.0). */
    val pitch: Float,
    /** Rate multiplier relative to the user's speed setting. */
    val rateFactor: Float,
    /** Audar voice-profile id from the Audar registry (synthetic voices). */
    val audarVoiceId: String?,
    /** Piper voice id, e.g. "ar_JO-kareem-medium". Null = not available. */
    val piperVoiceId: String?,
    /** Hints to pick the closest installed system voice by name. */
    val systemVoiceHints: List<String> = emptyList(),
    /** Microsoft Edge neural voice id (online). Default profile = Shakir. */
    val edgeVoiceId: String = "ar-EG-ShakirNeural"
)

/** The default voice: Shakir, Egyptian neural (online, needs internet
 *  unless the sentence audio is already cached on the device). */
const val DEFAULT_VOICE_PROFILE_ID = "shakir"
const val SHAKIR_EDGE_VOICE_ID = "ar-EG-ShakirNeural"
const val SALMA_EDGE_VOICE_ID = "ar-EG-SalmaNeural"

/**
 * Voices the user picks from — before reading and during reading.
 * Shakir is FIRST and is the default: a natural Egyptian neural voice.
 * The other profiles keep the 6 synthetic categories; on the Shakir
 * (Edge) engine they map to Shakir/Salma with pitch/rate shifts, on
 * Piper/system they map to the closest offline voice. Child profiles
 * are pitch-shifted, never recordings of real children.
 */
val VOICE_PROFILES: List<VoiceProfile> = listOf(
    VoiceProfile(
        id = DEFAULT_VOICE_PROFILE_ID, category = VoiceCategory.MAN,
        arabicName = "شاكر",
        description = "الصوت الافتراضي — مصري طبيعي معبّر (محتاج نت، والجمل اللي اتقرت بتتخزن على جهازك)",
        pitch = 1.0f, rateFactor = 1.0f,
        audarVoiceId = "demo_male_3", piperVoiceId = "ar_JO-kareem-medium",
        systemVoiceHints = listOf("male", "رجل", "man"),
        edgeVoiceId = SHAKIR_EDGE_VOICE_ID
    ),
    VoiceProfile(
        id = "old-man", category = VoiceCategory.OLD_MAN,
        arabicName = "راجل كبير", description = "صوت عميق وهادي، مناسب للكتب التاريخية والدينية",
        pitch = 0.75f, rateFactor = 0.92f,
        audarVoiceId = "demo_male_1", piperVoiceId = "ar_JO-kareem-medium",
        systemVoiceHints = listOf("male", "رجل", "man")
    ),
    VoiceProfile(
        id = "calm", category = VoiceCategory.CALM_MAN,
        arabicName = "صوت هادي", description = "صوت دافئ وبطيء شوية، مناسب قبل النوم",
        pitch = 0.95f, rateFactor = 0.95f,
        audarVoiceId = "demo_male_2", piperVoiceId = "ar_JO-kareem-medium",
        systemVoiceHints = listOf("male", "رجل", "man")
    ),
    VoiceProfile(
        id = "man", category = VoiceCategory.MAN,
        arabicName = "راجل", description = "صوت راجل أعمق شوية من شاكر، مناسب لمعظم الكتب",
        pitch = 0.9f, rateFactor = 1.0f,
        audarVoiceId = "demo_male_3", piperVoiceId = "ar_JO-kareem-medium",
        systemVoiceHints = listOf("male", "رجل", "man")
    ),
    VoiceProfile(
        id = "salma", category = VoiceCategory.WOMAN,
        arabicName = "سلمة", description = "صوت ست بالغة مصري طبيعي، مناسب للروايات وكتب الأطفال",
        pitch = 1.0f, rateFactor = 1.0f,
        audarVoiceId = "demo_female_2", piperVoiceId = null,
        systemVoiceHints = listOf("female", "أنثى", "woman"),
        edgeVoiceId = SALMA_EDGE_VOICE_ID
    ),
    VoiceProfile(
        id = "young-man", category = VoiceCategory.YOUNG_MAN,
        arabicName = "شاب", description = "صوت شاب حيوي، مناسب للروايات والمقالات",
        pitch = 1.15f, rateFactor = 1.05f,
        audarVoiceId = "demo_male_3", piperVoiceId = "ar_JO-SA_miro_V2-high",
        systemVoiceHints = listOf("male", "رجل", "man")
    ),
    VoiceProfile(
        id = "boy", category = VoiceCategory.BOY,
        arabicName = "طفل ولد", description = "صوت طفولي مرح — صوت اصطناعي معدل النبرة، مش تسجيل لطفل حقيقي",
        pitch = 1.22f, rateFactor = 1.1f,
        audarVoiceId = "demo_male_2", piperVoiceId = null,
        systemVoiceHints = listOf("male", "رجل", "man")
    ),
    VoiceProfile(
        id = "girl", category = VoiceCategory.GIRL,
        arabicName = "طفلة بنت", description = "صوت طفولي مرح — صوت اصطناعي معدل النبرة، مش تسجيل لطفلة حقيقية",
        pitch = 1.24f, rateFactor = 1.1f,
        audarVoiceId = "demo_female_1", piperVoiceId = null,
        systemVoiceHints = listOf("female", "أنثى", "woman"),
        edgeVoiceId = SALMA_EDGE_VOICE_ID
    )
)

fun defaultVoiceProfile(): VoiceProfile =
    VOICE_PROFILES.firstOrNull { it.id == DEFAULT_VOICE_PROFILE_ID } ?: VOICE_PROFILES.first()

/** Reading speeds. Must be changeable mid-reading without restarting. */
val READING_SPEEDS: List<Float> = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** A book in the local library. No account, no cloud copy — the row only
 *  points at the user's own file (or at text the user pasted/shared). */
data class Book(
    val id: Long = 0,
    val title: String,
    val author: String? = null,
    val sourceName: String,
    val sourceUri: String? = null,
    val format: String,
    val totalSentences: Int,
    val totalChars: Int,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis(),
    /** Exact resume position — sentence + character offset inside it. */
    val progressSentence: Int = 0,
    val progressCharOffset: Int = 0,
    val progressUpdatedAt: Long = System.currentTimeMillis(),
    val lastMood: Mood = Mood.CALM,
    val coverColor: Int = 0
)

enum class EngineType {
    /** Shakir (Microsoft Edge neural, Egyptian). DEFAULT. Online: needs
     *  internet for sentences not already cached on the device. */
    SHAKIR,
    SYSTEM, PIPER, AUDAR;

    fun arabicLabel(): String = when (this) {
        SHAKIR -> "شاكر — مصري طبيعي (محتاج نت)"
        SYSTEM -> "صوت النظام (مسطح، احتياطي)"
        PIPER -> "Piper (أوفلاين)"
        AUDAR -> "Audar (تجريبي)"
    }

    /** True when this engine generates audio on a server. */
    fun needsInternet(): Boolean = this == SHAKIR
}

data class EngineStatus(
    val type: EngineType,
    val available: Boolean,
    /** Human-readable Arabic explanation shown in Settings. */
    val detail: String,
    val needsDownload: Boolean = false,
    val downloadSizeMb: Long = 0
)

enum class ImportError {
    EMPTY,
    CORRUPT,
    SCANNED_NO_TEXT,
    UNSUPPORTED,
    TOO_LARGE,
    IO_ERROR,
    NETWORK_ERROR,
    CANCELLED;

    fun arabicMessage(): String = when (this) {
        EMPTY -> "الملف فاضي أو مفيهوش نص قابل للقراءة."
        CORRUPT -> "الملف تالف ومش قادر أفتحه. جرّب نسخة تانية منه."
        SCANNED_NO_TEXT -> "ده ملف ممسوح ضوئياً (صور صفحات) ومفيهوش نص. جرّب نسخة فيها نص أو استخدم تطبيق OCR الأول."
        UNSUPPORTED -> "الصيغة دي مش مدعومة. المدعوم: PDF و EPUB و TXT و Markdown و DOCX."
        TOO_LARGE -> "الملف كبير أوي (أكتر من 50 ميجا أو 2 مليون حرف). قسّمه لملفات أصغر."
        IO_ERROR -> "مقدرتش أقرأ الملف. اتأكد إنه موجود وجرّب تاني."
        NETWORK_ERROR -> "مقدرتش أوصل للرابط. اتأكد من النت ومن الرابط وجرّب تاني."
        CANCELLED -> "تم إلغاء الاستيراد."
    }
}

sealed class ImportResult {
    data class Success(val bookId: Long, val title: String, val sentenceCount: Int) : ImportResult()
    data class Failure(val error: ImportError, val detail: String? = null) : ImportResult()
}
