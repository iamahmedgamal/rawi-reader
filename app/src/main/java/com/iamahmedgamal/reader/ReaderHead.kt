package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// The reader's bar, from the approved concept: the book's name with the chapter he is in under it, and
// how far through the book he is at the far end. Chapters and voice stay in the bar - they are features
// with no other home, and the concept is a picture, and pictures drop things. Extracted from
// MainActivity.ReaderScreen so a frame can render it without a running service.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderBar(
    bookTitle: String,
    chapterIdx: Int,
    chapterCount: Int,
    /** 0..100, or -1 while the book has no sentences and a number would be a guess. */
    pct: Int,
    onBack: () -> Unit,
    onChapters: () -> Unit,
    onTimer: () -> Unit,
    onVoice: () -> Unit,
) {
    TopAppBar(
        title = {
            Column {
                Text(com.iamahmedgamal.reader.ui.Titles.display(bookTitle), maxLines = 1)
                if (chapterCount > 0) {
                    Text(stringResource(R.string.chapter_of, chapterIdx + 1, chapterCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        },
        navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        actions = {
            IconButton(onChapters) { Icon(Icons.Default.List, stringResource(R.string.chapters)) }
            IconButton(onTimer) { Icon(Icons.Default.Bedtime, stringResource(R.string.sleep_timer)) }
            IconButton(onVoice) { Icon(Icons.Default.RecordVoiceOver, stringResource(R.string.voice_title)) }
            if (pct >= 0) {
                Text(stringResource(R.string.pct, pct),
                    Modifier.align(Alignment.CenterVertically).padding(start = 4.dp, end = 12.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        })
}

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
