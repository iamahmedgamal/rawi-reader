package com.iamahmedgamal.reader.ui

/**
 * The copy rule's digits, in one place: Arabic-Indic (١٢٣) in Arabic copy, Latin in English copy
 * (docs/ARABIC-COPY.md). Strings formatted with %d already follow the phone's locale; a number drawn
 * on a canvas does not, so the page footer goes through here.
 */
object Digits {
    private const val EASTERN = "٠١٢٣٤٥٦٧٨٩"

    /** The number in Arabic-Indic digits, for Arabic UI. */
    fun eastern(n: Int): String = n.toString().map { c ->
        if (c in '0'..'9') EASTERN[c - '0'] else c
    }.joinToString("")
}
