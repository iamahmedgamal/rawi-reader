package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Clean, clearly labeled audiobook player console.
 * At normal font scale, every action carries both an icon and a concise label so readers never
 * have to guess what a control does. At large accessibility font scales (>= 140%), controls
 * automatically switch to 48dp icon buttons so nothing clips or shrinks on compact 320dp screens.
 */
@Composable
internal fun ReaderPlayerRail(
    playing: Boolean,
    rateLabel: String,
    timerLabel: String? = null,
    voiceLoading: Boolean = false,
    onNarratorSetup: (() -> Unit)? = null,
    onVoice: (() -> Unit)? = null,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onSpeed: () -> Unit,
    onTimer: () -> Unit,
    onDisplay: () -> Unit,
    onDetails: () -> Unit,
) {
    val speedLabel = stringResource(R.string.speed) + " " + rateLabel
    val displayLabel = stringResource(R.string.reader_display)
    val timerDesc = listOfNotNull(stringResource(R.string.before_sleep), timerLabel).joinToString(" · ")
    val compact = LocalDensity.current.fontScale >= 1.4f
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (onNarratorSetup != null) {
                    Text(
                        stringResource(R.string.reader_narrator_setup),
                        modifier = Modifier.weight(1f).padding(end = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (compact) {
                    TextButton(onSpeed, Modifier.heightIn(min = 48.dp).semantics { contentDescription = speedLabel }) {
                        Text(rateLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onTimer, Modifier.size(48.dp)) {
                        Icon(
                            Icons.Default.Timer,
                            timerDesc,
                            tint = if (timerLabel == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    if (onVoice != null) {
                        TextButton(
                            onClick = onVoice,
                            modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.rail_voice), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(
                        onClick = onSpeed,
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = speedLabel },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(rateLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(
                        onClick = onTimer,
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = timerDesc },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (timerLabel == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            timerLabel ?: stringResource(R.string.rail_timer),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (timerLabel == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (compact) {
                    IconButton(onDisplay, Modifier.size(48.dp)) {
                        Icon(Icons.Default.TextFields, displayLabel)
                    }
                } else {
                    TextButton(
                        onClick = onDisplay,
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = displayLabel },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.rail_text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onDetails, Modifier.size(48.dp)) {
                    Icon(Icons.Default.Tune, stringResource(R.string.reader_details))
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onPrevious, Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipPrevious, stringResource(R.string.previous), Modifier.size(34.dp))
                }
                if (onNarratorSetup != null) {
                    OutlinedButton(onNarratorSetup, Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.reader_setup_audio), style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    FilledIconButton(onToggle, Modifier.size(68.dp)) {
                        if (voiceLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                stringResource(if (playing) R.string.pause else R.string.play),
                                Modifier.size(40.dp),
                            )
                        }
                    }
                }
                IconButton(onNext, Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipNext, stringResource(R.string.next), Modifier.size(34.dp))
                }
            }
        }
    }
}
