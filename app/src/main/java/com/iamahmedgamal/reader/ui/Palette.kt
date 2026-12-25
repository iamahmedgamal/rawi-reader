package com.iamahmedgamal.reader.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The app's colours, in full.
 *
 * The theme used to set six slots and leave the rest at Material's defaults, which are lavender and a cool
 * purple-grey. Nothing showed it until a filled card did: a card sits on `surfaceVariant` and the
 * container colours, so the library's "last read" card came out Material purple inside a warm sand screen.
 * Every slot a surface, an outline or an inverse can land on is named here, from the app's own warm family,
 * and nothing is left to a default that was never chosen.
 */
object Palette {

    /** Flat per-book cover shades; imported cover images and book content retain their own identity. */
    val coverShades: List<Pair<Color, Color>> = listOf(
        Color(0xFF8C4A2F) to Color(0xFF5A2E1D),
        Color(0xFF3F5A4C) to Color(0xFF22332B),
        Color(0xFF7A6A3C) to Color(0xFF4A3F22),
        Color(0xFF57513C) to Color(0xFF363222),
        Color(0xFF8A3B3B) to Color(0xFF4E2020),
        Color(0xFF344C50) to Color(0xFF203235),
    )

    private val terracotta = Color(0xFF963D24)
    private val terracottaTint = Color(0xFFEFAE88)

    fun light(): ColorScheme = lightColorScheme(
        primary = terracotta,
        onPrimary = Color(0xFFFAF6F0),
        primaryContainer = Color(0xFFF3DCCB),
        onPrimaryContainer = Color(0xFF3A1A08),
        inversePrimary = terracottaTint,
        secondary = Color(0xFF645D55),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEDE4D3),
        onSecondaryContainer = Color(0xFF241C14),
        tertiary = Color(0xFF6E5A3A),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEFE2C8),
        onTertiaryContainer = Color(0xFF241C0A),
        background = Color(0xFFFAF6F0),
        onBackground = Color(0xFF241E1B),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF241E1B),
        surfaceVariant = Color(0xFFEFE6D8),
        onSurfaceVariant = Color(0xFF645D55),
        surfaceTint = terracotta,
        inverseSurface = Color(0xFF332E27),
        inverseOnSurface = Color(0xFFF6F0E6),
        surfaceContainerLowest = Color(0xFFFFFDF9),
        surfaceContainerLow = Color(0xFFF6F0E6),
        surfaceContainer = Color(0xFFF3ECE1),
        surfaceContainerHigh = Color(0xFFEDE4D5),
        surfaceContainerHighest = Color(0xFFE7DCCA),
        outline = Color(0xFF8A7A68),
        outlineVariant = Color(0xFFDCCFBB),
        // the last slots that were still Material's: an error is a warm brick, not a cold red, and the
        // scrim over a sheet is plain black rather than a tinted default
        error = Color(0xFFA93B2A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF6DCD4),
        onErrorContainer = Color(0xFF3E150E),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFFFDF9),
        surfaceDim = Color(0xFFE4DACC),
    )

    /** [amoled] is the black mode: the surfaces go to true black, everything else stays warm. */
    fun dark(amoled: Boolean = false): ColorScheme {
        val bg = if (amoled) Color(0xFF000000) else Color(0xFF171512)
        // Pure black is the page in amoled mode, so the sheet surface has to be a step above it or a sheet
        // stops reading as a sheet. The ladder also has to stay monotonic: lowest was lighter than low.
        val low = if (amoled) Color(0xFF13110F) else Color(0xFF211D19)
        return darkColorScheme(
            primary = terracottaTint,
            onPrimary = Color(0xFF171512),
            primaryContainer = Color(0xFF5A3420),
            onPrimaryContainer = Color(0xFFF3DCCB),
            inversePrimary = terracotta,
            secondary = Color(0xFFC1B5A6),
            onSecondary = Color(0xFF2A2118),
            secondaryContainer = Color(0xFF3A3128),
            onSecondaryContainer = Color(0xFFEFE4D2),
            tertiary = Color(0xFFC9B48A),
            onTertiary = Color(0xFF2A2113),
            tertiaryContainer = Color(0xFF4A3B22),
            onTertiaryContainer = Color(0xFFEFE2C8),
            background = bg,
            onBackground = Color(0xFFF4EEE6),
            surface = low,
            onSurface = Color(0xFFF4EEE6),
            surfaceVariant = Color(0xFF3A3128),
            onSurfaceVariant = Color(0xFFC1B5A6),
            surfaceTint = terracottaTint,
            inverseSurface = Color(0xFFF4EEE6),
            inverseOnSurface = Color(0xFF332E27),
            surfaceContainerLowest = if (amoled) Color(0xFF0A0806) else Color(0xFF171512),
            surfaceContainerLow = low,
            surfaceContainer = if (amoled) Color(0xFF191512) else Color(0xFF29231E),
            surfaceContainerHigh = Color(0xFF322923),
            surfaceContainerHighest = Color(0xFF3C3229),
            outline = Color(0xFF9A8C7A),
            outlineVariant = Color(0xFF4A4034),
            error = Color(0xFFF0B4A8),
            onError = Color(0xFF4A120A),
            errorContainer = Color(0xFF6E2418),
            onErrorContainer = Color(0xFFF6DCD4),
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFF3A322A),
            surfaceDim = Color(0xFF14100D),
        )
    }
}
