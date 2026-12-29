package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// The reader's bar, from the approved concept: the book's name with the chapter he is in under it, and
// the cursor position within that chapter. Chapters and voice stay in the bar - they are features
// with no other home, and the concept is a picture, and pictures drop things. The timer left the bar for
// the ghost chip in the chip row, which is where the concept puts it. Extracted from
// MainActivity.ReaderScreen so a frame can render it without a running service.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderBar(
    bookTitle: String,
    chapterIdx: Int,
    chapterCount: Int,
    /** Cursor position within this chapter, not time listened; -1 while no sentence exists. */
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
    val title = com.iamahmedgamal.reader.ui.Titles.show(bookTitle)
    val sub = listOfNotNull(
        if (chapterCount > 0) java.lang.String.format(java.util.Locale.US,
            stringResource(R.string.chapter_of), chapterIdx + 1, chapterCount) else null,
        if (pct >= 0) java.lang.String.format(java.util.Locale.US, stringResource(R.string.reader_chapter_position), pct) else null,
    ).joinToString(" · ")
    if (LocalDensity.current.fontScale >= 1.5f) {
        // The fixed 64dp TopAppBar cannot fit a 200%-scaled title AND metadata. Give actions their
        // own compact row, then lay out the real title/subtitle in a height-adaptive column. Do not
        // shrink the reader's chosen font or hide the controls to make a screenshot fit.
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack, Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                    Spacer(Modifier.weight(1f))
                    ReaderBarActions(onChapters, onSearch, onVoice)
                }
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    } else TopAppBar(
        title = {
            Column {
                com.iamahmedgamal.reader.ui.FitText(title, maxLines = 1, onFit = onTitleFit)
                if (sub.isNotEmpty()) {
                    Text(sub, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        },
        navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        actions = { ReaderBarActions(onChapters, onSearch, onVoice) },
    )

}

@Composable
private fun ReaderBarActions(onChapters: () -> Unit, onSearch: (() -> Unit)?, onVoice: (() -> Unit)?) {
    IconButton(onChapters, Modifier.size(48.dp)) { Icon(Icons.Default.List, stringResource(R.string.chapters)) }
    if (onSearch != null) IconButton(onSearch, Modifier.size(48.dp)) { Icon(Icons.Default.Search, stringResource(R.string.search_book)) }
    if (onVoice != null) IconButton(onVoice, Modifier.size(48.dp)) { Icon(Icons.Default.RecordVoiceOver, stringResource(R.string.voice_title)) }
}

/**
 * What reads the book, under the controls. With a bundled voice there is nothing to choose, so the line
 * states it; without one the picker stays, because a build with no voice needs a way to pick the phone voices.
 * Its own composable so a frame can show both states.
 */
@Composable
internal fun VoiceLine(label: String, onPick: () -> Unit) {
    // The line names the voice that is actually reading, and nothing else. It used to say "the bundled
    // voice, reads offline" whenever a bundled engine was installed, which was wrong twice: it hid the
    // name of the voice he chose, and it promised offline reading that only the cached sentences keep.
    androidx.compose.material3.TextButton(onPick) {
        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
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
                Text(stringResource(R.string.reader_display), style = MaterialTheme.typography.labelMedium,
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
