package com.iamahmedgamal.reader.extract

/**
 * OCR two-track design, pure logic level. The Android wiring (WorkManager: re-OCR on wifi+charging,
 * swap a chapter's text only when the better pass wins) comes later; every decision it will make is
 * testable here.
 *
 * Track 1 is the instant Tesseract pass the importer already does. Track 2 is a slower, better pass
 * (candidate engines in docs/RESEARCH.md). A chapter is replaced only when [betterThan] says the new
 * text is clearly better, so a worse model can never silently degrade a book.
 */
object OcrScore {

    /** The three signals and their composite, all in 0..1. */
    data class Quality(val arabicRatio: Double, val meanWordLen: Double, val dictHit: Double) {
        /** Dictionary hit weighs most: real words are the point of OCR. */
        val composite: Double
            get() = (0.30 * arabicRatio + 0.25 * meanWordLen + 0.45 * dictHit).coerceIn(0.0, 1.0)
    }

    // Small embedded list of very common Arabic words, enough to score a page of prose.
    // A bigger dictionary can be passed to [quality] once the app ships one.
    private val common = setOf(
        "في", "من", "على", "إلى", "الى", "عن", "أن", "ان", "إن", "كان", "كانت", "قال", "قالت", "هذا", "هذه",
        "ذلك", "التي", "الذي", "لم", "لن", "لا", "ما", "هو", "هي", "هم", "مع", "كل", "بعد", "قبل", "عند",
        "حتى", "ثم", "قد", "لقد", "بين", "فوق", "تحت", "أمام", "امام", "وراء", "لكن", "أو", "او", "إذا", "اذا",
        "كيف", "ماذا", "متى", "أين", "اين", "الناس", "الوقت", "اليوم", "الليل", "البيت", "الطريق", "الكتاب",
        "الرجل", "المرأة", "المراة", "الولد", "البنت", "المدينة", "البلد", "العمل", "الحياة", "العالم", "القلب",
        "العين", "اليد", "رأس", "راس", "يوم", "ليلة", "ليله", "صباح", "مساء", "ذهب", "ذهبت", "جاء", "جاءت",
        "خرج", "خرجت", "دخل", "دخلت", "رأى", "راى", "سمع", "سمعت", "عرف", "عرفت", "أراد", "اراد", "أخذ", "اخذ",
        "الكبير", "الكبيرة", "الصغير", "الصغيرة", "الجديد", "القديم", "الأول", "الاول", "الأخير", "الاخير",
        "واحد", "اثنان", "ثلاثة", "كثير", "كثيرة", "قليل", "قليلة", "كل شيء", "شيء", "شي", "ليس", "ليست"
    )

    private val wordRx = Regex("[ء-ي]{2,}")

    // Harakat and tatweel sit inside words and break both the word split and the dictionary lookup,
    // so they are removed before scoring: a vocalized page is not a worse page.
    private val marks = Regex("[\u0640\u064B-\u0652\u0670]")

    /**
     * Score an OCR'd page or chapter. [extraDict] widens the dictionary (app word list, book vocab).
     * meanWordLen is normalized: Arabic prose averages ~4 letters per word; 1.0 at 4.5, 0 at <= 1.5.
     */
    fun quality(text: String, extraDict: Set<String> = emptySet()): Quality {
        val plain = marks.replace(text, "")
        val words = wordRx.findAll(plain).map { it.value }.toList()
        if (words.isEmpty()) return Quality(0.0, 0.0, 0.0)
        val letters = words.sumOf { it.length }
        val dict = if (extraDict.isEmpty()) common else common + extraDict
        val hits = words.count { strip(it) in dict }
        val meanLen = letters.toDouble() / words.size
        return Quality(
            arabicRatio = Text.arabicRatio(plain),
            meanWordLen = ((meanLen - 1.5) / 3.0).coerceIn(0.0, 1.0),
            dictHit = hits.toDouble() / words.size,
        )
    }

    // Light normalization for lookup: strip definite article and normalize alef/ya/taa marbuta.
    private fun strip(w: String): String {
        var x = w
        if (x.length > 4 && x.startsWith("ال")) x = x.substring(2)
        return x.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
    }

    /** Replace the chapter only when the new pass is clearly better, not just a hair above noise. */
    fun betterThan(new: Quality, old: Quality, margin: Double = 0.05): Boolean =
        new.composite - old.composite >= margin

    /**
     * Two-column detection, a separate step before either track: given word boxes as [left, right]
     * pairs (pixel x on the page), return the gutter x where the page splits, or null for one column.
     * A page is two-column when a gutter exists in the middle third that almost no word crosses and
     * both sides hold a real share of the words.
     */
    fun gutterOf(boxes: List<IntArray>, pageWidth: Int): Int? {
        if (boxes.size < 20 || pageWidth <= 0) return null
        var bestG = -1; var bestCross = Int.MAX_VALUE
        var g = (pageWidth * 0.33).toInt()
        val gEnd = (pageWidth * 0.67).toInt()
        while (g <= gEnd) {
            val cross = boxes.count { it[0] < g && it[1] > g }
            if (cross < bestCross) { bestCross = cross; bestG = g }
            g += pageWidth / 100
        }
        if (bestCross > boxes.size / 50) return null // more than ~2% of words cross: not a clean gutter
        val right = boxes.count { it[0] >= bestG }
        if (right < boxes.size / 5 || boxes.size - right < boxes.size / 5) return null
        return bestG
    }
}
