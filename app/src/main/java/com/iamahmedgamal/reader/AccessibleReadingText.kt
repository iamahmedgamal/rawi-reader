package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iamahmedgamal.reader.extract.PageText

/** Actual selectable screen-reader text, never fabricated from a page that has no saved OCR text. */
@Composable
internal fun AccessibleReadingText(text: String?, sourcePage: Int?, scale: Float, modifier: Modifier = Modifier) {
    val approximate = stringResource(R.string.page_text_approximate)
    val missing = stringResource(R.string.page_text_missing)
    val visible = text?.let {
        PageText.withMarkNotices(it) { q, page ->
            if (q == PageText.Quality.APPROXIMATE) approximate
            else java.lang.String.format(java.util.Locale.US, missing, page)
        }
    }.orEmpty()
    val fontScale = LocalDensity.current.fontScale
    val size = (scale * fontScale).coerceAtMost(com.iamahmedgamal.reader.ui.TextSize.CAP / 100f) / fontScale
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (sourcePage != null) Text(
            stringResource(R.string.reader_extracted_page, sourcePage),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (visible.isBlank()) Text(
            stringResource(R.string.reader_text_not_ready),
            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium
        )
        else SelectionContainer {
            Text(visible, fontSize = 19.sp * size, lineHeight = 32.sp * size,
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
