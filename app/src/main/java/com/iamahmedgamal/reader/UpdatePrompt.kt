package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * The update prompt, as one composable: title, what changed, and the two answers.
 *
 * It is its own file because no build can reach it. There is no update feed, so the dialog never appears -
 * which makes it a state that only a frame can show, and a frame cannot compose a private dialog body out
 * of an Activity. The alert that hosts it is a separate window and does not render in the harness, so the
 * frame composes this over a dialog-shaped surface instead.
 */
@Composable
internal fun UpdatePrompt(
    versionName: String,
    notes: String,
    /** -1 while nothing is downloading, 0..100 once it is. */
    progress: Int,
    failed: Boolean,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp)) {
        Text(stringResource(R.string.update_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            when {
                failed -> stringResource(R.string.update_failed_plain)
                progress >= 0 -> stringResource(R.string.update_downloading, progress)
                else -> buildString {
                    append(stringResource(R.string.update_body, versionName))
                    append("\n\n")
                    // what changed belongs in the prompt: an update that does not say what it changes asks
                    // him to take it on trust
                    if (notes.isNotBlank()) {
                        append(stringResource(R.string.update_whats_new)).append("\n").append(notes)
                    } else {
                        append(stringResource(R.string.update_no_notes))
                    }
                }
            },
            Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (progress < 0) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onLater) { Text(stringResource(R.string.update_later)) }
                TextButton(onUpdate) { Text(stringResource(if (failed) R.string.update_retry else R.string.update_now)) }
            }
        }
    }
}
