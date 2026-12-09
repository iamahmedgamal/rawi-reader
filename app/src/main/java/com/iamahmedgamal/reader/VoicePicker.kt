package com.iamahmedgamal.reader

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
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
import androidx.compose.ui.unit.sp
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.ui.VoicePickerBody
import com.iamahmedgamal.reader.ui.VoiceRow

/**
 * Picks the system TTS voice. The engine's own voice list is the truth: names differ per phone and
 * per installed engine, so nothing is hardcoded beyond the language filter.
 *
 * Favourites are stored on the device (Store.favVoices) and listed first, because a good Arabic voice
 * is hard to find again among hundreds of entries.
 */
@Composable
fun VoicePicker(ctx: Context, store: Store, dismiss: () -> Unit) {
    var engine by remember { mutableStateOf<TextToSpeech?>(null) }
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
        val tts = TextToSpeech(ctx) { status ->
            ready = status == TextToSpeech.SUCCESS
            failed = status != TextToSpeech.SUCCESS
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

    // the list body is a pure composable so the harness can render it; this is the engine and the store
    // around it, and the only thing it decides is which voice a row stands for
    // built in composition, not in remember: the labels come from stringResource, which is a composable
    // call and has no business inside a remember calculation
    // The two voices the app itself reads with come first: they are the product, and a list of the
    // phone's engine voices underneath is the fallback for a phone that has no connection at all.
    val neuralChosen = store.neuralOn
    val neuralRows = listOf(
        VoiceRow(
            name = com.iamahmedgamal.reader.player.EdgeTts.VOICE_SHAKIR,
            label = stringResource(R.string.voice_neural_shakir),
            detail = stringResource(R.string.voice_neural_detail),
            foreign = false,
            fav = false,
            chosen = neuralChosen && store.neuralVoice == com.iamahmedgamal.reader.player.EdgeTts.VOICE_SHAKIR,
        ),
        VoiceRow(
            name = com.iamahmedgamal.reader.player.EdgeTts.VOICE_HAMED,
            label = stringResource(R.string.voice_neural_hamed),
            detail = stringResource(R.string.voice_neural_detail),
            foreign = false,
            fav = false,
            chosen = neuralChosen && store.neuralVoice == com.iamahmedgamal.reader.player.EdgeTts.VOICE_HAMED,
        ),
    )
    val rows = neuralRows + shown.map { v ->
        VoiceRow(
            name = v.name,
            label = readableLabel(v.locale.toLanguageTag(), v.locale.displayName),
            detail = com.iamahmedgamal.reader.player.VoiceLabel.detail(
                v.features,
                stringResource(R.string.voice_male),
                stringResource(R.string.voice_female)),
            foreign = com.iamahmedgamal.reader.player.VoiceLabel.kind(v.locale.toLanguageTag()) ==
                com.iamahmedgamal.reader.player.VoiceLabel.Kind.OTHER,
            // The all-voices list stays the full list: a voice that cannot read the open book is marked,
            // not hidden, because this is the one screen that tells a phone what it actually has
            readsBook = v.locale.language.equals(com.iamahmedgamal.reader.ui.LocaleChoice.AR, true),
            fav = v.name in favs,
            chosen = !neuralChosen && chosen == v.name,
        )
    }
    // The preview reads the book he has open, not a sentence about books: the only question a preview can
    // answer is what this voice sounds like reading this text. No open book, and it falls back to the sample.
    val sampleText = remember(store.lastDocId) {
        store.lastDocId?.let { store.load(it) }?.chapters
            ?.firstOrNull { it.text.isNotBlank() }
            ?.let { c -> com.iamahmedgamal.reader.extract.Text.sentences(c.text).firstOrNull() }
            ?.takeIf { it.isNotBlank() }
            ?: ctx.getString(R.string.voice_sample_text)
    }

    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
        title = {
            Column {
                Text(stringResource(R.string.voice_title))
                // the one line that keeps the promise honest: fetched once, then no connection needed
                Text(
                    stringResource(R.string.voice_note),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        text = {
            VoicePickerBody(
                rows = rows,
                query = query,
                onQuery = { query = it },
                lang = lang,
                onLang = { lang = it },
                ready = ready,
                failed = failed,
                defaultChosen = chosen == null,
                onDismiss = dismiss,
                onDefault = { store.voice = null; store.neuralOn = false; chosen = null; dismiss() },
                onFav = { name ->
                    favs = if (name in favs) favs - name else favs + name
                    store.favVoices = favs
                },
                onPick = { name ->
                    // the temporary engine here never spoke a word; the service owns playback, so tell it
                    // to pick the new voice up instead of setting a language on a throwaway
                    if (name == com.iamahmedgamal.reader.player.EdgeTts.VOICE_SHAKIR ||
                        name == com.iamahmedgamal.reader.player.EdgeTts.VOICE_HAMED) {
                        store.neuralVoice = name; store.neuralOn = true
                    } else {
                        store.neuralOn = false; store.voice = name; chosen = name
                    }
                    com.iamahmedgamal.reader.player.Reader.send(
                        ctx, com.iamahmedgamal.reader.player.Reader.ACTION_VOICE)
                    dismiss()
                },
                onPreview = { name -> rows.firstOrNull { it.name == name }?.let { preview(engine, it, sampleText) } },
                onOpenTts = { runCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } },
                modifier = Modifier.heightIn(max = 520.dp),
            )
        },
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
private fun preview(engine: android.speech.tts.TextToSpeech?, row: VoiceRow, sample: String) {
    runCatching {
        engine ?: return
        val v = engine.voices?.firstOrNull { it.name == row.name } ?: return
        engine.setVoice(v)
        engine.setLanguage(v.locale)
        engine.speak(sample, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "preview")
    }
}
