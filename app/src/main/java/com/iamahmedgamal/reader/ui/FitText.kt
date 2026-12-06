package com.iamahmedgamal.reader.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints

/**
 * Text that ends at a space instead of mid-word.
 *
 * The width it measures against is the one the parent hands it, not the width the text ends up wanting:
 * measuring against its own result would shrink the line, which would cut more, which would shrink it
 * again. [WordFit] does the cutting; this supplies the real paint and the two facts it needs - how many
 * lines there is room for, and how wide the line is.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = 1,
    onFit: ((WordFit.Cut) -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val cut = remember(text, width, style, maxLines) {
            if (width <= 0 || width == Constraints.Infinity) WordFit.Cut(text, text.length)
            else WordFit.fit(text) { candidate ->
                !measurer.measure(
                    candidate, style, maxLines = maxLines,
                    constraints = Constraints(maxWidth = width),
                ).hasVisualOverflow
            }
        }
        // the caller can be told where the cut landed, so a frame can report the index rather than a guess
        if (onFit != null) LaunchedEffect(cut) { onFit(cut) }
        Text(cut.text, style = style, maxLines = maxLines, overflow = TextOverflow.Clip)
    }
}
