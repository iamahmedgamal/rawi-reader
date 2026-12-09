package com.iamahmedgamal.reader.extract

/** Spells digits as Arabic words before speaking, so every engine reads numbers the same way. Own code, no library. */
object NumberWords {
    private val ones = arrayOf("", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة", "عشرة",
        "أحد عشر", "اثنا عشر", "ثلاثة عشر", "أربعة عشر", "خمسة عشر", "ستة عشر", "سبعة عشر", "ثمانية عشر", "تسعة عشر")
    private val tens = arrayOf("", "", "عشرون", "ثلاثون", "أربعون", "خمسون", "ستون", "سبعون", "ثمانون", "تسعون")
    private val hundreds = arrayOf("", "مائة", "مئتان", "ثلاثمائة", "أربعمائة", "خمسمائة", "ستمائة", "سبعمائة", "ثمانمائة", "تسعمائة")
    // singular, dual, plural (3-10), accusative singular (11+)
    private val scales = listOf(
        arrayOf("ألف", "ألفان", "آلاف", "ألفا"),
        arrayOf("مليون", "مليونان", "ملايين", "مليونا"),
        arrayOf("مليار", "ملياران", "مليارات", "مليارا"))

    private fun below1000(n: Int): String {
        val parts = ArrayList<String>()
        val h = n / 100; val r = n % 100
        if (h > 0) parts.add(hundreds[h])
        if (r in 1..19) parts.add(ones[r])
        else if (r >= 20) { val o = r % 10; if (o > 0) parts.add(ones[o]); parts.add(tens[r / 10]) }
        return parts.joinToString(" و")
    }

    fun spell(n: Long): String {
        if (n == 0L) return "صفر"
        val groups = ArrayList<Int>(); var x = n
        while (x > 0) { groups.add((x % 1000).toInt()); x /= 1000 }
        if (groups.size > 4) return n.toString()
        val parts = ArrayList<String>()
        for (i in groups.indices.reversed()) {
            val g = groups[i]; if (g == 0) continue
            if (i == 0) { parts.add(below1000(g)); continue }
            val s = scales[i - 1]
            val last = g % 100
            parts.add(when {
                g == 1 -> s[0]
                g == 2 -> s[1]
                last in 3..10 -> below1000(g) + " " + s[2]
                last >= 11 -> below1000(g) + " " + s[3]
                else -> below1000(g) + " " + s[0]   // 100, 200, 301, 302...: counted noun stays singular
            })
        }
        return parts.joinToString(" و")
    }

    private val digitsMap = "٠١٢٣٤٥٦٧٨٩"
    private fun ascii(s: String) = s.map { c -> val i = digitsMap.indexOf(c); if (i >= 0) ('0' + i) else c }.joinToString("")
    private val timeRx = Regex("(?<![0-9٠-٩])([01]?[0-9]|2[0-3])[:٫]([0-5][0-9])(?![0-9٠-٩])")
    // The space is not part of a number. An earlier version matched it and replaced it with the word,
    // so "9 ديسمبر" came out "تسعةديسمبر": one word, read as one word, and the number disappeared into
    // the noun after it. The space is only eaten when a percent sign follows, where it belongs to the sign.
    private val rx = Regex("([0-9٠-٩]+)(?:[.٫,]([0-9٠-٩]+))?(?:\\s*([%٪]))?")
    // "بـ10" carries a tatweel between the letter and the digit: "بعشرة" is how it is said, and the
    // tatweel is not a letter, so it goes before the digits are spelled.
    private val tatweelBeforeDigits = Regex("ـ(?=\\s?[0-9٠-٩])")

    /** True when the sentence holds digits or is Arabic: only then is spelling numbers worth it. */
    fun shouldSpell(s: String): Boolean = Text.arabicRatio(s) > 0.3 || s.any { it in digitsMap }

    /** Egyptian colloquial forms, applied to the standard spelling when the user asks for them. */
    private val egy = listOf(
        "اثنان" to "اتنين", "اثنين" to "اتنين", "مائتان" to "ميتين", "مئتان" to "ميتين",
        "مائة" to "ميت", "ثلاثمائة" to "تلتمية", "أربعمائة" to "ربعمية", "خمسمائة" to "خمسمية",
        "ستمائة" to "ستمية", "سبعمائة" to "سبعمية", "ثمانمائة" to "تمنمية", "تسعمائة" to "تسعمية",
        "ألفان" to "ألفين", "مليونان" to "مليونين", "ملياران" to "مليارين",
    )

    private fun egyptian(s: String): String {
        var out = s
        for ((a, b) in egy) out = out.replace(a, b)
        return out
    }

    /** Replaces every number in an Arabic sentence with its words. Numbers too long to spell are left alone. */
    fun apply(s: String, egyNumbers: Boolean = false): String {
        val spelled = applyStandard(s)
        return if (egyNumbers) egyptian(spelled) else spelled
    }

    private fun applyStandard(s: String): String = rx.replace(
        timeRx.replace(tatweelBeforeDigits.replace(ascii(s), "")) { t ->
        val h = spell(t.groupValues[1].toLong()); val m = t.groupValues[2].toInt()
        when (m) { 0 -> h; 15 -> "$h والربع"; 30 -> "$h والنصف"; else -> "$h و${spell(m.toLong())} دقيقة" }
    }) { m ->
        val whole = ascii(m.groupValues[1])
        if (whole.length > 15) return@replace m.value
        val w = spell(whole.toLong())
        val frac = m.groupValues[2]
        var out = w
        if (frac.isNotEmpty()) out += " فاصلة " + ascii(frac).map { if (it == '0') "صفر" else ones[it - '0'] }.joinToString(" ")
        if (m.groupValues[3].isNotEmpty()) out += " بالمائة"
        out
    }
}
