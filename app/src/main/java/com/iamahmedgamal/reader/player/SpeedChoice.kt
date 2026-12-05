package com.iamahmedgamal.reader.player

/**
 * The speeds the picker offers, and how one of them is written on the chip.
 *
 * The chip is the only speed control on the reading screen now, so its label has to read like the rest of
 * the app's Arabic: Arabic-Indic digits, the Arabic decimal separator, and the multiplication sign after
 * the number rather than an "x" borrowed from another alphabet.
 */
object SpeedChoice {
    val ALL = listOf(0.7f, 0.8f, 0.9f, 1.0f, 1.1f, 1.2f, 1.3f, 1.4f, 1.5f, 1.75f, 2.0f)

    private const val EASTERN = "٠١٢٣٤٥٦٧٨٩"

    fun label(rate: Float): String {
        val plain = String.format(java.util.Locale.US, "%.2f", rate).trimEnd('0').trimEnd('.')
        val arabic = plain.map { c ->
            when {
                c in '0'..'9' -> EASTERN[c - '0']
                c == '.' -> '٫'
                else -> c
            }
        }.joinToString("")
        return arabic + "×"
    }
}
