package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The only always-visible player controls. Display, timer and detailed recovery don't steal page height. */
@Composable
internal fun ReaderPlayerRail(
    playing: Boolean,
    rateLabel: String,
    timerLabel: String? = null,
    onNarratorSetup: (() -> Unit)? = null,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onSpeed: () -> Unit,
    onTimer: () -> Unit,
    onDisplay: () -> Unit,
    onDetails: () -> Unit,
) {
    val speedLabel = stringResource(R.string.speed) + " " + rateLabel
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly) {
                if (onNarratorSetup != null) {
                    Text(stringResource(R.string.reader_narrator_setup),
                        modifier = Modifier.weight(1f).padding(end = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    TextButton(onSpeed, Modifier.heightIn(min = 48.dp).semantics { contentDescription = speedLabel }) {
                        Text(rateLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onTimer, Modifier.size(48.dp)) {
                        Icon(Icons.Default.Timer,
                            listOfNotNull(stringResource(R.string.before_sleep), timerLabel).joinToString(" · "),
                            tint = if (timerLabel == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onDisplay, Modifier.size(48.dp)) { Icon(Icons.Default.Settings, stringResource(R.string.reader_display)) }
                IconButton(onDetails, Modifier.size(48.dp)) { Icon(Icons.Default.Info, stringResource(R.string.reader_details)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onPrevious, Modifier.size(56.dp)) { Icon(Icons.Default.SkipPrevious, stringResource(R.string.previous), Modifier.size(36.dp)) }
                if (onNarratorSetup != null) {
                    OutlinedButton(onNarratorSetup, Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.reader_setup_audio),
                            style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    FilledIconButton(onToggle, Modifier.size(72.dp)) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            stringResource(if (playing) R.string.pause else R.string.play), Modifier.size(44.dp))
                    }
                }
                IconButton(onNext, Modifier.size(56.dp)) { Icon(Icons.Default.SkipNext, stringResource(R.string.next), Modifier.size(36.dp)) }
            }
        }
    }
}
