package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
// with no other home, and the concept is a picture, and pictures drop things. The timer left the bar for
// the ghost chip in the chip row, which is where the concept puts it. Extracted from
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
    /** Null when a bundled voice ships: then there is no list of the phone voices to open. */
    onVoice: (() -> Unit)?,
    /** Search inside the book. Null only in a frame that has no book to search. */
    onSearch: (() -> Unit)? = null,
    /** Where the title's cut landed, when a frame needs to report the index rather than guess it. */
    onTitleFit: ((com.iamahmedgamal.reader.ui.WordFit.Cut) -> Unit)? = null,
) {
    TopAppBar(
        title = {
            Column {
                // the title is the book's name, cleaned of its file name (ui/Titles.kt); a long one still runs
                // past the icons, and FitText ends it at a space with the marker - the renderer's ellipsis
                // would cut the last word in half, which in Arabic reads as a broken screen
                com.iamahmedgamal.reader.ui.FitText(
                    com.iamahmedgamal.reader.ui.Titles.show(bookTitle), maxLines = 1, onFit = onTitleFit,
                )
                // which chapter, and how far into the book, as one line of information under the title:
                // a percentage in the icon cluster reads as a fourth control, and it is not one
                val sub = listOfNotNull(
                    // Latin digits in the chrome, like every other number the app shows
                    if (chapterCount > 0) java.lang.String.format(java.util.Locale.US,
                        stringResource(R.string.chapter_of), chapterIdx + 1, chapterCount) else null,
                    if (pct >= 0) java.lang.String.format(java.util.Locale.US, stringResource(R.string.pct), pct) else null,
                ).joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(sub, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        },
        navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        actions = {
            IconButton(onChapters) { Icon(Icons.Default.List, stringResource(R.string.chapters)) }
            if (onSearch != null) IconButton(onSearch) { Icon(Icons.Default.Search, stringResource(R.string.search_book)) }
            if (onVoice != null) IconButton(onVoice) { Icon(Icons.Default.RecordVoiceOver, stringResource(R.string.voice_title)) }
        })
}

/**
 * What reads the book, under the controls. With a bundled voice there is nothing to choose, so the line
 * states it; without one the picker stays, because a build with no voice needs a way to pick the phone voices.
 * Its own composable so a frame can show both states.
 */
@Composable
internal fun VoiceLine(bundled: Boolean, current: String?, onPick: () -> Unit) {
    if (bundled) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.voice_bundled), style = MaterialTheme.typography.labelMedium)
        }
    } else {
        androidx.compose.material3.TextButton(onPick) {
            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(current ?: stringResource(R.string.voice_default), style = MaterialTheme.typography.labelMedium)
        }
    }
}

// The row above the controls, from the approved concept: the speed he is on at one end, the sleep timer
// as a ghost chip at the other. The timer's dialog and its intents are untouched; only the way in moved,
// from a bar icon to here, where the concept puts it next to the other thing he sets for the night.
@Composable
internal fun ReaderChips(rateLabel: String, onSpeed: () -> Unit, onSleep: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        OutlinedButton(onSpeed) { Text(rateLabel) }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onSleep) {
            Text(stringResource(R.string.before_sleep), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// The text controls, on their own line under the speed and the timer: a reader changes the size while
// reading, not in a settings screen three taps away, and the size and the leading have to be one glance
// apart because they are the same decision made twice.
//
// The number between the buttons is the size the page is actually drawn at, not the one this row set: the
// phone's own text size multiplies it, and there is a ceiling on the product (ui/TextSize.CAP). A row that
// says 200% over a page drawn at 250% is a lie the reader has no way to check, and when the ceiling is what
// is holding it there the row says so and the increase button is off - a button that does nothing visible
// is worse than a button that is visibly spent.
@Composable
internal fun TextChips(
    effPct: Int,
    capped: Boolean,
    onSmaller: () -> Unit,
    onLarger: () -> Unit,
    onSpacing: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            // Start, not End: the speed chip of the row above sits at the start of the line, and the size
            // is the same decision continued under it. End would push it to the opposite edge in Arabic.
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onSmaller,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) { Text(stringResource(R.string.text_smaller), style = MaterialTheme.typography.titleMedium) }
            // Latin digits, like the rest of the app's numbers: the percent sign is the Arabic one, the
            // digits are not, and a single row of mixed digits reads as two different numbers
            Text(
                java.lang.String.format(java.util.Locale.US, stringResource(R.string.pct), effPct),
                Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onLarger,
                enabled = !capped,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) { Text(stringResource(R.string.text_larger), style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.width(10.dp))
            // the short label on purpose: «تباعد الأسطر» wraps to two lines on a narrow phone as soon as
            // the text is large, and a chip that grows taller than its neighbours breaks the row
            OutlinedButton(
                onClick = onSpacing,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            ) {
                Text(stringResource(R.string.text_spacing), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (capped) {
            Text(
                stringResource(R.string.text_cap_note),
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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
