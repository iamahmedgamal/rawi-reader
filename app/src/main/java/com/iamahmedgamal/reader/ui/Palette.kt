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
    private val terracotta = Color(0xFFB4532A)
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
    )

    /** [amoled] is the black mode: the surfaces go to true black, everything else stays warm. */
    fun dark(amoled: Boolean = false): ColorScheme {
        val bg = if (amoled) Color(0xFF000000) else Color(0xFF17130F)
        val low = if (amoled) Color(0xFF0A0806) else Color(0xFF1D1813)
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
            surfaceContainerLowest = Color(0xFF0F0C09),
            surfaceContainerLow = low,
            surfaceContainer = Color(0xFF221C16),
            surfaceContainerHigh = Color(0xFF2B241C),
            surfaceContainerHighest = Color(0xFF352C22),
            outline = Color(0xFF9A8C7A),
            outlineVariant = Color(0xFF4A4034),
        )
    }
}
