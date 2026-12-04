package com.iamahmedgamal.reader.extract

/**
 * Dialogue and gender cues, in one place as the design requires: quoted spans, speech verbs,
 * gendered verb endings and a name list. Pure heuristic, deterministic, no Android imports.
 * The player never reads text meaning; this file is the only one that does.
 */
object DialogueCues {
    enum class Gender { MALE, FEMALE, UNKNOWN }

    /** A quoted span found in a sentence, with the resolved gender of its speaker. */
    data class Quote(val start: Int, val end: Int, val speaker: Gender)

    val quoted = Regex("(«[^»]*»|\"[^\"]*\"|“[^”]*”)")

    // Perfect-tense speech verbs. The trailing ت makes the speaker feminine; without it, masculine.
    // Imperfect forms (يقول/تقول) are ambiguous, so they are not used.
    private val saidMasc = setOf(
        "قال", "رد", "أجاب", "اجاب", "صرخ", "صاح", "همس", "سأل", "سال", "أضاف", "اضاف", "تابع",
        "علّق", "علق", "نادى", "نادا", "تمتم", "ضحك", "ابتسم", "تساءل", "تكلم", "اتكلم", "قاطع", "اعترض",
        "هتف", "زأر", "بكى", "استطرد", "استدرك", "واصل", "أكد", "اكد", "أوضح", "اوضح", "اعلن", "أعلن", "انتهز"
    )
    private val saidFem = saidMasc.map { it.trimEnd('ى', 'ا', 'ك', 'م', 'د', 'ل', 'ر', 'ث', 'ح', 'ص', 'ف', 'ق', 'ب', 'ن', 'س', 'ط', 'ع', 'ز', 'و') }
        .zip(saidMasc).map { it.second + "ت" }.toSet() // قالت، ردت، ...

    // Common names. Only used when no verb settles the gender ("قال أحمد" already does).
    private val maleNames = setOf(
        "محمد", "أحمد", "احمد", "علي", "حسن", "حسين", "محمود", "عمر", "عثمان", "خالد", "طارق", "سامي", "كريم",
        "يوسف", "إبراهيم", "ابراهيم", "مصطفى", "مصطفي", "عبد الله", "عبدالله", "سعيد", "حمادة", "رمضان", "إسماعيل",
        "اسماعيل", "عادل", "فاروق", "شريف", "هشام", "وليد", "أشرف", "اشرف", "جمال", "رامي", "كمال", "صلاح", "عمرو"
    )
    private val femaleNames = setOf(
        "فاطمة", "فاطمه", "مريم", "عائشة", "عايشة", "خديجة", "خديجه", "زينب", "سارة", "ساره", "هالة", "منى",
        "مني", "نور", "أمل", "امل", "سوسن", "هدى", "هدي", "رقية", "رقيه", "سمية", "سميه", "آمنة", "امنة", "امنه",
        "ليلى", "ليلي", "نادية", "ناديه", "سعاد", "كريمة", "كريمه", "فريدة", "فريده", "داليا", "رانيا", "ياسمين"
    )

    private val wordRx = Regex("[ء-ي]+")

    /** Gender of the speaker of one quote, from the narration immediately around it. */
    fun speakerOf(quote: String, context: String): Gender {
        // 1) speech verb in the narration: قالت / قال واضحة
        val words = wordRx.findAll(context).map { it.value }.toList()
        for (i in words.indices.reversed()) { // nearest verb to the quote wins
            val w = words[i]
            if (w in saidFem) return Gender.FEMALE
            if (w in saidMasc) {
                // "قال أحمد" / "قالت مريم": the name after the verb can settle it too
                val name = words.getOrNull(i + 1)
                if (name != null) {
                    if (name in femaleNames) return Gender.FEMALE
                    if (name in maleNames) return Gender.MALE
                }
                return Gender.MALE
            }
        }
        // 2) no verb: a known name in the narration
        for (w in words.asReversed()) {
            if (w in femaleNames) return Gender.FEMALE
            if (w in maleNames) return Gender.MALE
        }
        // 3) the quote itself: addressed forms point at the listener, not the speaker, so they are ignored.
        return Gender.UNKNOWN
    }

    /** All quoted spans in one sentence, in order, each with its speaker's gender. */
    fun quotes(sentence: String): List<Quote> {
        val out = ArrayList<Quote>()
        for (m in quoted.findAll(sentence)) {
            val context = sentence.substring(0, m.range.first).takeLast(80)
            out.add(Quote(m.range.first, m.range.last + 1, speakerOf(m.value, context)))
        }
        return out
    }
}
