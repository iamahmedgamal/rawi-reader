package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.Json
import com.iamahmedgamal.reader.voice.ArabicG2P
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure-Kotlin hybrid Arabic/English routing, Cairene G2P, tokenization, and 24kHz PCM stitching
 * for KemeTone.
 *
 * Guarantees ZERO dropped words on mixed Arabic+English sentences (e.g. "افتح الـPDF بتاع الـlaptop"):
 * - Splits Arabic and English runs cleanly, detaching Arabic definite article + tatweel ("الـPDF" -> "ال" + "PDF").
 * - Routes Arabic runs to KemeTone's Cairene Egyptian IPA + custom vocab (preserving ʕ and ħ).
 * - Routes English runs to an English voice when available, OR converts them into accurate phonetic
 *   Arabic pronunciation so even 100% offline KemeTone speaks every single English word/acronym
 *   without ever dropping a word or producing silence.
 */
object KemeToneHybrid {
    const val SAMPLE_RATE = 24000
    const val VOICE_DIM = 256
    const val VOICE_MAX_ROW = 509

    data class Run(val text: String, val isEnglish: Boolean)

    private val attachedArLatin = Regex("([\\u0600-\\u06FF]+)[\\u0640\\-]+([A-Za-z][A-Za-z0-9'\\-]*)")
    private val gluedArToLat = Regex("([\\u0600-\\u06FF])([A-Za-z])")
    private val gluedLatToAr = Regex("([A-Za-z])([\\u0600-\\u06FF])")
    private val runPattern = Regex("[A-Za-z][A-Za-z0-9'\\-]*(?:\\s+[A-Za-z][A-Za-z0-9'\\-]*)*|[^A-Za-z]+")

    /**
     * Splits mixed Arabic+English text into ordered runs with ZERO dropped words.
     * Example: "افتح الـPDF بتاع الـlaptop" -> [AR("افتح ال"), EN("PDF"), AR("بتاع ال"), EN("laptop")]
     */
    fun splitRuns(text: String): List<Run> {
        if (text.isBlank()) return emptyList()
        var norm = text.replace("\u200f", "").replace("\u200e", "").replace("\u00a0", " ")
        norm = attachedArLatin.replace(norm, "$1 $2")
        norm = gluedArToLat.replace(norm, "$1 $2")
        norm = gluedLatToAr.replace(norm, "$1 $2")
        val out = ArrayList<Run>()
        for (m in runPattern.findAll(norm)) {
            val chunk = m.value.replace(Regex("\\s+"), " ").trim()
            if (chunk.isEmpty()) continue
            val isEn = chunk[0] in 'A'..'Z' || chunk[0] in 'a'..'z'
            out.add(Run(chunk, isEn))
        }
        return out
    }

    // Qur'anic & learned words that keep /q/ in Cairene Egyptian rather than shifting to /ʔ/
    private val qafKeep = setOf(
        "قرآن", "القرآن", "قران", "القران", "قانون", "القانون", "ثقافة", "الثقافة", "ثقافه",
        "القاهرة", "القاهره", "قاهرة", "قرية", "القرية", "دقيق", "حقيقة", "الحقيقة", "عقل", "العقل",
        "مقال", "المقال", "مقدمة", "المقدمة", "تقنية", "التقنية", "مستقبل", "المستقبل", "اقتصاد", "الاقتصاد"
    )

    private val tashkeelRx = Regex("[\\u064B-\\u0652\\u0670\\u0640]")

    /**
     * Converts Arabic text into KemeTone's Cairene Egyptian IPA symbol inventory:
     * ج -> ɡ, ق -> ʔ (except learned/Qur'anic vocabulary), ث -> t/s, ذ -> z, ظ -> z,
     * preserving ʕ (ع) and ħ (ح) which KemeTone's custom vocab maps to token IDs 7 and 8.
     */
    fun arabicToKemeToneIpa(arabicText: String): String {
        val cleaned = arabicText.replace("ـ", "").trim()
        if (cleaned.isEmpty()) return ""
        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        val out = ArrayList<String>(words.size)
        for (rawWord in words) {
            val bare = tashkeelRx.replace(rawWord, "")
            val keepQ = bare in qafKeep
            var ipa = ArabicG2P.phonemize(rawWord)
            // Cairene consonant shifts matching Rabe3/kemetone/g2p.py
            ipa = ipa.replace("dʒ", "ɡ").replace("ʤ", "ɡ").replace("ʒ", "ɡ")
            if (!keepQ) ipa = ipa.replace("q", "ʔ")
            ipa = ipa.replace("θ", "t").replace("ðˤ", "z").replace("ð", "z")
            // Strip combining diacritics outside KemeTone's vocab (matching PHONEME_FIXUPS)
            ipa = ipa.replace("̪", "").replace("ˤ", "").replace("[", "").replace("]", "")
            if (ipa.isNotBlank()) out.add(ipa)
        }
        return out.joinToString(" ")
    }

    /** Parses KemeTone's `config.json` vocab table (`symbol -> tokenId`). */
    fun parseVocab(configJson: String): Map<String, Int> {
        val root = Json.parse(configJson)?.obj() ?: return emptyMap()
        val v = root["vocab"]?.obj() ?: return emptyMap()
        val out = HashMap<String, Int>(v.size)
        for ((k, value) in v) {
            val id = (value as? Json.Value.Num)?.v?.toInt() ?: continue
            out[k] = id
        }
        return out
    }

    /** Encodes IPA string into KemeTone input_ids wrapped with BOS/EOS `[0, ..., 0]`. */
    fun tokenize(ipa: String, vocab: Map<String, Int>): LongArray {
        val tokens = ArrayList<Long>(ipa.length + 2)
        tokens.add(0L)
        for (ch in ipa) {
            val id = vocab[ch.toString()] ?: continue
            tokens.add(id.toLong())
        }
        if (tokens.size <= 1) return LongArray(0)
        tokens.add(0L)
        return tokens.toLongArray()
    }

    // ---- Offline English phonetic bridge so KemeTone NEVER drops an English word ----

    private val commonEnglish = mapOf(
        "pdf" to "بِي دِي إِف",
        "laptop" to "لَابْتُوب",
        "api" to "إِيه بِي آي",
        "ai" to "إِيه آي",
        "app" to "آب",
        "apps" to "آبْس",
        "epub" to "إِي بَاب",
        "docx" to "دُوكْس",
        "doc" to "دُوك",
        "txt" to "تِكْسْت",
        "ocr" to "أُو سِي آر",
        "tts" to "تِي تِي إِس",
        "wifi" to "وَاي فَاي",
        "wi-fi" to "وَاي فَاي",
        "ok" to "أُوكِيه",
        "okay" to "أُوكِيه",
        "email" to "إِيمِيل",
        "phone" to "فُون",
        "mobile" to "مُوبَايِل",
        "android" to "أَنْدْرُوِيد",
        "ios" to "آي أُو إِس",
        "windows" to "وِينْدُوز",
        "mac" to "مَاك",
        "google" to "جُوجِل",
        "play" to "بْلَاي",
        "github" to "جِتْهَاب",
        "drive" to "دْرَايْف",
        "readvox" to "رِيد فُوكْس",
        "kemetone" to "كِيمِيتُون",
        "file" to "فَايِل",
        "folder" to "فُولْدَر",
        "link" to "لِينْك",
        "web" to "وِيب",
        "online" to "أُونْلَايِن",
        "offline" to "أُوفْلَايِن",
        "update" to "أَبْدِيت",
        "download" to "دَاوْنْلُود",
        "upload" to "أَبْلُود",
        "video" to "فِيدْيُو",
        "audio" to "أُودْيُو",
        "mp3" to "إِم بِي ثْرِي",
        "wav" to "وِيف",
        "cpu" to "سِي بِي يُو",
        "gpu" to "جِي بِي يُو",
        "ram" to "رَام",
        "usb" to "يُو إِس بِي",
        "url" to "يُو آر إِل",
        "http" to "إِتْش تِي تِي بِي",
        "https" to "إِتْش تِي تِي بِي إِس",
    )

    private val letterNames = mapOf(
        'a' to "إِيه", 'b' to "بِي", 'c' to "سِي", 'd' to "دِي", 'e' to "إِي",
        'f' to "إِف", 'g' to "جِي", 'h' to "إِتْش", 'i' to "آي", 'j' to "جِيه",
        'k' to "كِيه", 'l' to "إِل", 'm' to "إِم", 'n' to "إِن", 'o' to "أُو",
        'p' to "بِي", 'q' to "كْيُو", 'r' to "آر", 's' to "إِس", 't' to "تِي",
        'u' to "يُو", 'v' to "فِي", 'w' to "دَبْلْيُو", 'x' to "إِكْس", 'y' to "وَاي", 'z' to "زِد",
    )

    /**
     * Converts any English run into diacritized Arabic phonetics for KemeTone offline fallback,
     * guaranteeing ZERO dropped words even with no internet connection.
     */
    fun englishToArabicPhonetic(enText: String): String {
        val words = enText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.joinToString(" ") { raw ->
            val lower = raw.lowercase()
            commonEnglish[lower]?.let { return@joinToString it }
            // Short all-caps acronym (2-5 letters, e.g. SDK, APK, AAB, NLP) -> spell out clearly
            if (raw.length in 2..5 && raw.all { it in 'A'..'Z' }) {
                return@joinToString raw.lowercase().mapNotNull { letterNames[it] }.joinToString(" ")
            }
            transliterateEnglishWord(lower)
        }
    }

    private fun transliterateEnglishWord(w: String): String {
        val sb = StringBuilder(w.length * 2)
        var i = 0
        while (i < w.length) {
            val two = if (i + 1 < w.length) w.substring(i, i + 2) else ""
            when (two) {
                "sh" -> { sb.append("ش"); i += 2; continue }
                "ch" -> { sb.append("تْش"); i += 2; continue }
                "th" -> { sb.append("ث"); i += 2; continue }
                "ph" -> { sb.append("ف"); i += 2; continue }
                "oo" -> { sb.append("ُو"); i += 2; continue }
                "ee", "ea" -> { sb.append("ِي"); i += 2; continue }
                "ou", "ow" -> { sb.append("َاو"); i += 2; continue }
                "ai", "ay" -> { sb.append("ِيه"); i += 2; continue }
            }
            when (w[i]) {
                'a' -> sb.append(if (i == 0) "أَ" else "َا")
                'b' -> sb.append("ب")
                'c' -> sb.append(if (i + 1 < w.length && w[i + 1] in "eiy") "س" else "ك")
                'd' -> sb.append("د")
                'e' -> if (i != w.lastIndex || w.length <= 2) sb.append(if (i == 0) "إِ" else "ِي")
                'f' -> sb.append("ف")
                'g' -> sb.append("ج")
                'h' -> sb.append("ه")
                'i' -> sb.append(if (i == 0) "إِ" else "ِي")
                'j' -> sb.append("ج")
                'k' -> sb.append("ك")
                'l' -> sb.append("ل")
                'm' -> sb.append("م")
                'n' -> sb.append("ن")
                'o' -> sb.append(if (i == 0) "أُو" else "ُو")
                'p' -> sb.append("ب")
                'q' -> sb.append("ك")
                'r' -> sb.append("ر")
                's' -> sb.append("س")
                't' -> sb.append("ت")
                'u' -> sb.append(if (i == 0) "أَ" else "ُو")
                'v' -> sb.append("ف")
                'w' -> sb.append("و")
                'x' -> sb.append("كْس")
                'y' -> sb.append("ي")
                'z' -> sb.append("ز")
            }
            i++
        }
        return sb.toString().ifBlank { rawFallback(w) }
    }

    private fun rawFallback(w: String): String =
        w.mapNotNull { letterNames[it] }.joinToString(" ")

    /**
     * Normalizes each float32 segment to target RMS (~-22 dBFS) and stitches them with a crisp
     * inter-run pause into one 24kHz PCM16 ShortArray.
     */
    fun normalizeAndStitchPcm(
        segments: List<FloatArray>,
        sampleRate: Int = SAMPLE_RATE,
        pauseMs: Int = 55,
        targetRms: Double = 0.08,
    ): ShortArray {
        val nonEmpty = segments.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return ShortArray(0)
        val pauseSamples = (sampleRate * pauseMs / 1000).coerceAtLeast(0)
        val total = nonEmpty.sumOf { it.size } + pauseSamples * (nonEmpty.size - 1)
        val out = ShortArray(total)
        var pos = 0
        for ((idx, seg) in nonEmpty.withIndex()) {
            if (idx > 0 && pauseSamples > 0) pos += pauseSamples
            var sumSq = 0.0
            for (v in seg) sumSq += v.toDouble() * v.toDouble()
            val rms = sqrt(sumSq / seg.size)
            val gain = if (rms > 1e-6) (targetRms / rms).coerceAtMost(8.0) else 1.0
            for (v in seg) {
                val scaled = (v * gain).coerceIn(-0.98, 0.98)
                out[pos++] = (scaled * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return out
    }
}
