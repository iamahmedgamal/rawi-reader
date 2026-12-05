package com.iamahmedgamal.reader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iamahmedgamal.reader.R

/**
 * One voice as the picker shows it. The engine's `Voice` cannot be built off a phone, so the list body
 * works on this instead: it is what makes the picker renderable in the screenshot harness, and it keeps
 * the screen honest - every string a person reads is already resolved here.
 */
data class VoiceRow(
    val name: String,
    val label: String,
    val detail: String,
    val foreign: Boolean,
    val fav: Boolean,
    val chosen: Boolean,
)

/**
 * The picker's list, with no engine and no store: the screen decides nothing about TTS, and every
 * action it takes is a callback. `VoicePicker` is the thin wrapper that owns the engine and the store.
 */
@Composable
fun VoicePickerBody(
    rows: List<VoiceRow>,
    query: String,
    onQuery: (String) -> Unit,
    lang: String,
    onLang: (String) -> Unit,
    ready: Boolean,
    failed: Boolean,
    defaultChosen: Boolean,
    onDismiss: () -> Unit,
    onDefault: () -> Unit,
    onFav: (String) -> Unit,
    onPick: (String) -> Unit,
    onPreview: (String) -> Unit,
    onOpenTts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        OutlinedTextField(query, onQuery, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.voice_search)) }, singleLine = true)
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ar" to R.string.voice_arabic, "en" to R.string.voice_english, "all" to R.string.voice_all)
                .forEach { (tag, label) ->
                    FilterChip(selected = lang == tag, onClick = { onLang(tag) },
                        label = { Text(stringResource(label)) })
                }
        }
        if (!ready) {
            Text(stringResource(if (failed) R.string.voice_engine_failed else R.string.voice_loading),
                Modifier.padding(8.dp))
        } else if (rows.isEmpty()) {
            // "no voices match" is the right sentence for a search that found nothing, and the wrong one
            // for a phone that has no Arabic voice at all: that is a state he can act on, and the act is
            // installing one, so the sentence says it and the button goes there
            if (lang == "ar") {
                Text(stringResource(R.string.voice_no_arabic), Modifier.padding(8.dp))
                TextButton(onOpenTts, Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.open_tts))
                }
            } else {
                Text(stringResource(R.string.voice_none), Modifier.padding(8.dp))
            }
        }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.voice_default)) },
                    trailingContent = {
                        // a check, not a star: the star at the other end of a row already means
                        // "favourite", and two stars meaning two things is a row nobody can read
                        if (defaultChosen) Icon(Icons.Default.Check,
                            stringResource(R.string.voice_in_use),
                            tint = MaterialTheme.colorScheme.primary)
                    },
                    modifier = Modifier.clickable { onDefault() }
                )
                HorizontalDivider()
            }
            items(rows, key = { it.name }) { v ->
                ListItem(
                    headlineContent = { Text(v.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        // the engine's quality is a number from 100 to 500 with no unit; it is not
                        // something a person can act on, so the row says what the voice sounds like and
                        // whether it can read Arabic at all, and the rule itself is the footer
                        val bits = mutableListOf<String>()
                        if (v.detail.isNotBlank()) bits += v.detail
                        if (v.foreign) bits += stringResource(R.string.voice_no_arabic_row)
                        Text(bits.joinToString(" · "), maxLines = 2)
                    },
                    leadingContent = {
                        IconButton({ onFav(v.name) }) {
                            Icon(if (v.fav) Icons.Default.Star else Icons.Default.StarBorder,
                                stringResource(if (v.fav) R.string.fav_remove else R.string.fav_add))
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (v.chosen) Icon(Icons.Default.Check,
                                stringResource(R.string.voice_in_use),
                                tint = MaterialTheme.colorScheme.primary)
                            IconButton({ onPreview(v.name) }) {
                                Icon(Icons.Default.PlayArrow, stringResource(R.string.voice_sample))
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = if (v.chosen) MaterialTheme.colorScheme.primaryContainer
                        else androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.clickable { onPick(v.name) }
                )
                HorizontalDivider()
            }
        }
        Text(stringResource(R.string.voice_note), style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center)
        Text(stringResource(R.string.voice_foreign_note), style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
    }
}
