package com.iamahmedgamal.reader

import android.content.Context
import android.content.Intent
import android.speech.tts.Voice
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.player.TtsAdapter
import com.iamahmedgamal.reader.player.TtsQueue
import com.iamahmedgamal.reader.player.openAndroidTts

/**
 * Picks the system TTS voice. The engine's own voice list is the truth: names differ per phone and
 * per installed engine, so nothing is hardcoded beyond the language filter.
 *
 * Favourites are stored on the device (Store.favVoices) and listed first, because a good Arabic voice
 * is hard to find again among hundreds of entries.
 */
@Composable
fun VoicePicker(ctx: Context, store: Store, dismiss: () -> Unit) {
    var engine by remember { mutableStateOf<TtsAdapter<Voice>?>(null) }
    var ready by remember { mutableStateOf(false) }
    // an engine that never initialises must not leave the screen saying "loading" for ever: that is a
    // state a person reads as a hang, and it is the one place a raw engine string used to surface
    var failed by remember { mutableStateOf(false) }
    var voices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var lang by remember { mutableStateOf("ar") }
    var favs by remember { mutableStateOf(store.favVoices) }
    var chosen by remember { mutableStateOf(store.voice) }

    DisposableEffect(Unit) {
        val tts = openAndroidTts(ctx) { success ->
            ready = success
            failed = !success
        }
        engine = tts
        onDispose {
            runCatching { tts.stop() }
            runCatching { tts.shutdown() }
        }
    }

    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        voices = runCatching { engine?.voices?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .sortedWith(compareBy({ it.locale.toLanguageTag() }, { it.name }))
    }

    val shown = remember(voices, query, lang, favs) {
        val q = query.trim().lowercase()
        voices.filter { v ->
            (lang == "all" || v.locale.language.equals(lang, true)) &&
                (q.isEmpty() || v.name.lowercase().contains(q) || v.locale.displayName.lowercase().contains(q))
        }.sortedWith(compareByDescending<Voice> { it.name in favs }.thenBy { it.locale.toLanguageTag() })
    }

    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.voice_title)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.voice_search)) }, singleLine = true)
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ar" to R.string.voice_arabic, "en" to R.string.voice_english, "all" to R.string.voice_all).forEach { (tag, label) ->
                        FilterChip(selected = lang == tag, onClick = { lang = tag }, label = { Text(stringResource(label)) })
                    }
                }
                if (!ready) {
                    Text(stringResource(if (failed) R.string.voice_engine_failed else R.string.voice_loading),
                        Modifier.padding(8.dp))
                } else if (shown.isEmpty()) {
                    // "no voices match" is the right sentence for a search that found nothing, and the
                    // wrong one for a phone that has no Arabic voice at all: that is a state he can act
                    // on, and the act is installing one, so the sentence says it and the button goes there
                    if (lang == "ar") {
                        Text(stringResource(R.string.voice_no_arabic), Modifier.padding(8.dp))
                        TextButton({
                            runCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
                        }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.open_tts)) }
                    } else {
                        Text(stringResource(R.string.voice_none), Modifier.padding(8.dp))
                    }
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    item {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.voice_default)) },
                            trailingContent = {
                                if (chosen == null) Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.primary)
                            },
                            modifier = Modifier.clickable { store.voice = null; chosen = null; dismiss() }
                        )
                        HorizontalDivider()
                    }
                    items(shown, key = { it.name }) { v ->
                        val fav = v.name in favs
                        val label = readableLabel(v.locale.toLanguageTag(), v.locale.displayName)
                        val detail = com.iamahmedgamal.reader.player.VoiceLabel.detail(
                            v.features,
                            stringResource(R.string.voice_male),
                            stringResource(R.string.voice_female))
                        val sampleText = stringResource(R.string.voice_sample_text)
                        ListItem(
                            headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                val bits = mutableListOf<String>()
                                if (detail.isNotBlank()) bits += detail
                                bits += stringResource(R.string.voice_quality, v.quality)
                                if (com.iamahmedgamal.reader.player.VoiceLabel.kind(v.locale.toLanguageTag()) ==
                                    com.iamahmedgamal.reader.player.VoiceLabel.Kind.OTHER)
                                    bits += stringResource(R.string.voice_foreign_note)
                                Text(bits.joinToString(" · "), maxLines = 2)
                            },
                            leadingContent = {
                                IconButton({
                                    favs = if (fav) favs - v.name else favs + v.name
                                    store.favVoices = favs
                                }) { Icon(if (fav) Icons.Default.Star else Icons.Default.StarBorder,
                                    stringResource(if (fav) R.string.fav_remove else R.string.fav_add)) }
                            },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (chosen == v.name) Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.primary)
                                    IconButton({ preview(engine, v, sampleText) }) {
                                        Icon(Icons.Default.PlayArrow, stringResource(R.string.voice_sample))
                                    }
                                }
                            },
                            colors = ListItemDefaults.colors(
                                containerColor = if (chosen == v.name) MaterialTheme.colorScheme.primaryContainer
                                else androidx.compose.ui.graphics.Color.Transparent),
                            modifier = Modifier.clickable {
                                // the temporary engine here never spoke a word; the service owns playback,
                                // so tell it to pick the new voice up instead of setting a language on a throwaway
                                store.voice = v.name; chosen = v.name
                                com.iamahmedgamal.reader.player.Reader.send(ctx, com.iamahmedgamal.reader.player.Reader.ACTION_VOICE)
                                dismiss()
                            }
                        )
                        HorizontalDivider()
                    }
                }
                Text(stringResource(R.string.voice_note), style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(stringResource(R.string.voice_foreign_note), style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    )
}

/**
 * The name a person reads. The engine's voice id is never shown: it is an implementation name, not a
 * choice anybody can make sense of.
 */
@Composable
private fun readableLabel(tag: String, localeDisplayName: String): String {
    val fusha = stringResource(R.string.voice_fusha_name)
    // the words are read here, where the resources are available, and handed to the shared rule
    val region = com.iamahmedgamal.reader.player.VoiceLabel.regionOf(tag)
    val regional = if (region == null) "" else stringResource(
        R.string.voice_regional_name, java.util.Locale("", region).displayCountry.ifBlank { region })
    return com.iamahmedgamal.reader.player.VoiceLabel.label(
        tag = tag,
        localeDisplayName = localeDisplayName,
        fusha = fusha,
        regional = { regional }
    )
}

/** Says one short sentence in the voice being considered, on the picker's own throwaway engine. */
private fun preview(engine: TtsAdapter<Voice>?, v: android.speech.tts.Voice, sample: String) {
    runCatching {
        engine ?: return
        engine.selectVoice(v)
        engine.setLanguage(v.locale)
        engine.speak(sample, TtsQueue.FLUSH, "preview")
    }
}
