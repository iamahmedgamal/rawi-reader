package com.rawi.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TealPrimary = Color(0xFF00696D)
private val TealContainer = Color(0xFFBFE9E6)
private val AmberAccent = Color(0xFFFFB300)
private val MarkerYellow = Color(0xFFFFF176)

private val LightColors = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealContainer,
    onPrimaryContainer = Color(0xFF002021),
    secondary = Color(0xFF4A6364),
    tertiary = AmberAccent
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6ED3CB),
    onPrimary = Color(0xFF003637),
    primaryContainer = Color(0xFF004F52),
    onPrimaryContainer = TealContainer,
    secondary = Color(0xFFB0CCCD),
    tertiary = AmberAccent
)

/** Highlight colors for the reader (same in both themes). */
object ReaderHighlightColors {
    /** Current sentence: translucent yellow marker. */
    val current = MarkerYellow.copy(alpha = 0.45f)
    /** Already-read sentences: lighter mark that stays. */
    val read = Color(0xFFB0BEC5).copy(alpha = 0.25f)
}

@Composable
fun RawiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
