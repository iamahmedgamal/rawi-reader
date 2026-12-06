package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// The top of the reader: the chapter he is in, whether the book resumed where he left it, any voice
// notice, and the way back to the first sentence. Extracted from MainActivity.ReaderScreen so a frame
// can render it without a running service; the screen keeps the state, this keeps the layout.
@Composable
internal fun ReaderHead(
    chapterTitle: String,
    showResume: Boolean,
    showVoiceNotice: Boolean,
    onFromStart: () -> Unit,
) {
    Text(chapterTitle, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    if (showResume) {
        Text(stringResource(R.string.resume_here), Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    if (showVoiceNotice) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.import_no_voice), style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center)
    }
    TextButton(onFromStart) {
        Icon(Icons.Default.FirstPage, contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.from_start), style = MaterialTheme.typography.labelLarge)
    }
}
