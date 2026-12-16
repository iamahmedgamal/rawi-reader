package com.rawi.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Paper and ink. Two surfaces only — ink-dark (the default) and cream — one accent, terracotta, used
 * for actions and nothing else. No teal, no amber, no filled cards: a reader should look like a book,
 * not a dashboard.
 */
private val Ink = Color(0xFF1E1A17)
private val InkSoft = Color(0xFF5A5048)
private val Cream = Color(0xFFF6F1E7)
private val CreamRaised = Color(0xFFEFE7D8)
private val Hairline = Color(0xFFD6CBB8)
private val Terracotta = Color(0xFFB4552D)

private val NightPaper = Color(0xFF141110)
private val NightRaised = Color(0xFF1D1917)
private val NightInk = Color(0xFFEDE4D8)
private val NightInkSoft = Color(0xFFB5A99A)
private val NightHairline = Color(0xFF3A322C)

private val LightColors = lightColorScheme(
    primary = Terracotta,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF0DCD1),
    onPrimaryContainer = Color(0xFF3A1A0C),
    secondary = InkSoft,
    onSecondary = Color.White,
    tertiary = Terracotta,
    background = Cream,
    onBackground = Ink,
    surface = Cream,
    onSurface = Ink,
    surfaceVariant = CreamRaised,
    onSurfaceVariant = InkSoft,
    outline = Hairline,
    outlineVariant = Hairline,
    error = Color(0xFF8C2F1F),
    onError = Color.White,
    errorContainer = Color(0xFFF3D9D2),
    onErrorContainer = Color(0xFF4A150C)
)

private val DarkColors = darkColorScheme(
    primary = Terracotta,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1A0C),
    onPrimaryContainer = Color(0xFFF0DCD1),
    secondary = NightInkSoft,
    onSecondary = NightPaper,
    tertiary = Terracotta,
    background = NightPaper,
    onBackground = NightInk,
    surface = NightPaper,
    onSurface = NightInk,
    surfaceVariant = NightRaised,
    onSurfaceVariant = NightInkSoft,
    outline = NightHairline,
    outlineVariant = NightHairline,
    error = Color(0xFFE8A08F),
    onError = Color(0xFF3A0F06),
    errorContainer = Color(0xFF3A0F06),
    onErrorContainer = Color(0xFFF3D9D2)
)

/** Serif for headings: the app reads like a book, not like a feed. Body stays the system sans. */
private val RawiTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 28.sp
        ),
        headlineSmall = base.headlineSmall.copy(
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp
        ),
        titleLarge = base.titleLarge.copy(
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold
        ),
        titleMedium = base.titleMedium.copy(
            fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium
        )
    )
}

/** Highlight colours for the reader: a faint pencil underline, no yellow marker. */
object ReaderHighlightColors {
    val currentLight = Color(0x24B4552D)
    val readLight = Color.Transparent
    val currentDark = Color(0x2EB4552D)
    val readDark = Color.Transparent

    fun current(dark: Boolean): Color = if (dark) currentDark else currentLight
    fun read(dark: Boolean): Color = if (dark) readDark else readLight
}

@Composable
fun RawiTheme(
    // Dark is the default: a lit page at night tires the eye, and the listener reads at night.
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = RawiTypography,
        content = content
    )
}
