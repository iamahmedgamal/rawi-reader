package com.iamahmedgamal.reader.tools

import com.iamahmedgamal.reader.extract.NumberWords

/**
 * Pure Arabic text tools: text in, text out, no I/O, no Android, no network.
 * Everything here runs the same in the app and (transpiled) in the browser.
 */
object TextTools {

    // ---- tashkeel (harakat) ------------------------------------------------

    // Quranic annotation marks, fathatan..sukun family, superscript alef, and the small high marks
    private val harakat = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED]")

    /** Strips diacritics. Tatweel is not a diacritic; pass [andTatweel] to strip it too. */
    fun removeTashkeel(s: String, andTatweel: Boolean = false): String {
        val out = s.replace(harakat, "")
        return if (andTatweel) out.replace("ـ", "") else out
    }

    // ---- letter normalization ----------------------------------------------

    /**
     * Folds the alef family (أ إ آ ٱ) to bare alef and alef maqsura (ى) to yaa (ي).
     * Matching and search get much easier; nothing else is touched.
     */
    fun normalizeLetters(s: String): String = s.map { c ->
        when (c) {
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ى' -> 'ي'
            else -> c
        }
    }.joinToString("")

    // ---- digits --------------------------------------------------------------

    private val eastern = "٠١٢٣٤٥٦٧٨٩"
    private val persian = "۰۱۲۳۴۵۶۷۸۹"

    /** Latin digits to Arabic-Indic (٣٤٥). */
    fun digitsToEastern(s: String): String = s.map { c ->
        if (c in '0'..'9') eastern[c - '0'] else c
    }.joinToString("")

    /** Arabic-Indic (and Persian/Urdu extended) digits to Latin (345). */
    fun digitsToWestern(s: String): String = s.map { c ->
        val i = eastern.indexOf(c); val j = persian.indexOf(c)
        when {
            i >= 0 -> '0' + i
            j >= 0 -> '0' + j
            else -> c
        }
    }.joinToString("")

    // ---- numbers as words ------------------------------------------------------

    /** 2024 -> "ألفان و أربعة و عشرون". Own code, shared with the reader's voice path. */
    fun numberToWords(n: Long): String = NumberWords.spell(n)

    // ---- Hijri <-> Gregorian -----------------------------------------------------

    /**
     * Tabular (arithmetic) Islamic calendar, civil epoch. Astronomical calendars (Umalqura) can
     * differ by a day; the screen says so. Pure integer arithmetic both ways.
     */
    data class YMD(val y: Int, val m: Int, val d: Int)

    private const val ISLAMIC_EPOCH = 1948440 // Julian day of 1 Muharram 1 AH (civil)

    private fun gregorianToJd(y: Int, m: Int, d: Int): Int {
        val a = (14 - m) / 12
        val yy = y + 4800 - a
        val mm = m + 12 * a - 3
        return d + (153 * mm + 2) / 5 + 365 * yy + yy / 4 - yy / 100 + yy / 400 - 32045
    }

    private fun jdToGregorian(jd: Int): YMD {
        var l = jd + 68569
        val n = 4 * l / 146097
        l -= (146097 * n + 3) / 4
        val i = 4000 * (l + 1) / 1461001
        l -= 1461 * i / 4 - 31
        val j = 80 * l / 2447
        val d = l - 2447 * j / 80
        l = j / 11
        val m = j + 2 - 12 * l
        return YMD(100 * (n - 49) + i + l, m, d)
    }

    private fun hijriToJd(y: Int, m: Int, d: Int): Int =
        d + (59 * (m - 1) + 1) / 2 + (y - 1) * 354 + (3 + 11 * y) / 30 + ISLAMIC_EPOCH - 1

    private fun jdToHijri(jd: Int): YMD {
        val y = (30 * (jd - ISLAMIC_EPOCH) + 10646) / 10631
        var m = 1
        while (m < 12 && hijriToJd(y, m + 1, 1) <= jd) m++
        return YMD(y, m, jd - hijriToJd(y, m, 1) + 1)
    }

    fun gregorianToHijri(y: Int, m: Int, d: Int): YMD = jdToHijri(gregorianToJd(y, m, d))
    fun hijriToGregorian(y: Int, m: Int, d: Int): YMD = jdToGregorian(hijriToJd(y, m, d))
}
