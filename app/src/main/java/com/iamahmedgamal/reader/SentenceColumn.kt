package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iamahmedgamal.reader.extract.Text
import com.iamahmedgamal.reader.ui.ReadingWindow

/**
 * The reading surface for a book with no page image: the sentence being read sits in the top third, the two
 * sentences before it dimmed above, and the word the voice is on in the accent colour. The lower part of the
 * screen stays empty on purpose - it is a reading surface, not a control panel.
 *
 * A scanned book still shows its own page: this is for text that has no page to show.
 */
@Composable
fun SentenceColumn(
    text: String,
    sentence: String,
    word: Int,
    modifier: Modifier = Modifier,
    /** The reader's text size, 1f = the size this surface was designed at (ui/TextSize). */
    scale: Float = 1f,
    /** The reader's leading on top of that size, 1f = the designed line. */
    leading: Float = 1f,
) {
    val sentences = remember(text) { Text.sentences(text) }
    val index = remember(sentences, sentence) { ReadingWindow.indexOf(sentences, sentence) }
    val current = if (index >= 0) sentences[index] else sentence
    val above = remember(sentences, index) { ReadingWindow.previous(sentences, index) }
    val scheme = MaterialTheme.colorScheme
    // sp already carries the phone's text size, so the cap has to be applied to the product and then
    // divided back out: a size set here is never the only thing deciding how large the words are drawn
    val sys = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val s = com.iamahmedgamal.reader.ui.TextSize.composeScale(scale, sys)

    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp)) {
        for (line in above) {
            Text(line, fontSize = 16.sp * s, lineHeight = 30.sp * s * leading,
                fontFamily = FontFamily.Serif, textAlign = TextAlign.Start,
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp * s))
        }
        Text(
            buildAnnotatedString {
                val parts = current.split(' ').filter { it.isNotBlank() }
                parts.forEachIndexed { i, w ->
                    if (i == word) withStyle(SpanStyle(color = scheme.primary, fontWeight = FontWeight.Bold)) { append(w) }
                    else append(w)
                    if (i < parts.lastIndex) append(' ')
                }
            },
            fontSize = 22.sp * s, lineHeight = 40.sp * s * leading, color = scheme.onSurface,
            fontFamily = FontFamily.Serif, textAlign = TextAlign.Start,
            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
        )
    }
}
