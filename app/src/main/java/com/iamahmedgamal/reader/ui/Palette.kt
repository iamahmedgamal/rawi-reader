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

    /**
     * The six cover shades, here rather than in the screen. They are on their way out: Codex's ruling is
     * that a cover is content, not chrome, so these flat swatches are replaced by real covers (the first
     * page of the PDF, or a per-book type treatment). The fourth is the cool purple and it stays - it was
     * never a palette defect, and recolouring content to match chrome was the wrong fix.
     */
    val coverShades: List<Pair<Color, Color>> = listOf(
        Color(0xFF8C4A2F) to Color(0xFF5A2E1D),
        Color(0xFF3F5A4C) to Color(0xFF22332B),
        Color(0xFF7A6A3C) to Color(0xFF4A3F22),
        Color(0xFF57513C) to Color(0xFF363222),
        Color(0xFF8A3B3B) to Color(0xFF4E2020),
        Color(0xFF344C50) to Color(0xFF203235),
    )

    private val terracotta = Color(0xFF9B4325)
    private val terracottaTint = Color(0xFFE8A07A)

    fun light(): ColorScheme = lightColorScheme(
        primary = terracotta,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF3DCCB),
        onPrimaryContainer = Color(0xFF3A1A08),
        inversePrimary = terracottaTint,
        secondary = Color(0xFF6B5B4B),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEDE4D3),
        onSecondaryContainer = Color(0xFF241C14),
        tertiary = Color(0xFF6E5A3A),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEFE2C8),
        onTertiaryContainer = Color(0xFF241C0A),
        background = Color(0xFFFAF6EF),
        onBackground = Color(0xFF1F1B16),
        surface = Color(0xFFFAF6EF),
        onSurface = Color(0xFF1F1B16),
        surfaceVariant = Color(0xFFEFE6D8),
        onSurfaceVariant = Color(0xFF6B5B4B),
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
        val bg = if (amoled) Color(0xFF000000) else Color(0xFF17130F)
        // Pure black is the page in amoled mode, so the sheet surface has to be a step above it or a sheet
        // stops reading as a sheet. The ladder also has to stay monotonic: lowest was lighter than low.
        val low = if (amoled) Color(0xFF14100C) else Color(0xFF1D1813)
        return darkColorScheme(
            primary = terracottaTint,
            onPrimary = Color(0xFF3A1A08),
            primaryContainer = Color(0xFF5A3420),
            onPrimaryContainer = Color(0xFFF3DCCB),
            inversePrimary = terracotta,
            secondary = Color(0xFFC7BBA9),
            onSecondary = Color(0xFF2A2118),
            secondaryContainer = Color(0xFF3A3128),
            onSecondaryContainer = Color(0xFFEFE4D2),
            tertiary = Color(0xFFC9B48A),
            onTertiary = Color(0xFF2A2113),
            tertiaryContainer = Color(0xFF4A3B22),
            onTertiaryContainer = Color(0xFFEFE2C8),
            background = bg,
            onBackground = Color(0xFFE9E1D6),
            surface = bg,
            onSurface = Color(0xFFE9E1D6),
            surfaceVariant = Color(0xFF3A3128),
            onSurfaceVariant = Color(0xFFC7BBA9),
            surfaceTint = terracottaTint,
            inverseSurface = Color(0xFFE9E1D6),
            inverseOnSurface = Color(0xFF332E27),
            surfaceContainerLowest = if (amoled) Color(0xFF0A0806) else Color(0xFF0F0C09),
            surfaceContainerLow = low,
            surfaceContainer = Color(0xFF221C16),
            surfaceContainerHigh = Color(0xFF2B241C),
            surfaceContainerHighest = Color(0xFF352C22),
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
