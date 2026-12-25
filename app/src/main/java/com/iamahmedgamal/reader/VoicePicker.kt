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
    val bookLang = remember(store.lastDocId) {
        val sample = com.iamahmedgamal.reader.player.Reader.state.value.sentence.ifBlank {
            store.lastDocId?.let { store.load(it) }?.chapters?.firstOrNull { it.text.isNotBlank() }?.text.orEmpty().take(1000)
        }
        if (sample.isBlank()) "ar" else if (com.iamahmedgamal.reader.extract.Text.arabicRatio(sample) > 0.3) "ar" else "en"
    }
    var lang by remember { mutableStateOf(bookLang) }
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
            .filter { !it.isNetworkConnectionRequired && it.locale.language in listOf("ar", "en") }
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
    // Only installed, offline platform voices are offered as an explicit fallback. A device voice
    // is not Rawi's experimental narrator, and network-required voices never get private text.
    val rows = shown.map { v ->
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
            readsBook = v.locale.language.equals(bookLang, true),
            fav = v.name in favs,
            chosen = store.phoneVoiceChosen && chosen == v.name,
        )
    }
    // Voice previews use a neutral built-in phrase, never a private book passage.
    val arabicSample = "ده مثال على صوت القراءة."
    val englishSample = "This is a short reading voice sample."

    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
        title = {
            Column {
                Text(stringResource(R.string.voice_title))
                // the one line that keeps the promise honest: fetched once, then no connection needed
                Text(
                    stringResource(R.string.voice_note),
                    fontSize = 15.sp,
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
                defaultChosen = store.phoneVoiceChosen && chosen == null,
                onDismiss = dismiss,
                onDefault = {
                    store.voice = null; store.neuralOn = false; store.phoneVoiceChosen = true; chosen = null
                    com.iamahmedgamal.reader.player.Reader.send(ctx, com.iamahmedgamal.reader.player.Reader.ACTION_VOICE)
                    dismiss()
                },
                onFav = { name ->
                    favs = if (name in favs) favs - name else favs + name
                    store.favVoices = favs
                },
                onPick = { name ->
                    // the temporary engine here never spoke a word; the service owns playback, so tell it
                    // to pick the new voice up instead of setting a language on a throwaway
                    store.neuralOn = false; store.phoneVoiceChosen = true; store.voice = name; chosen = name
                    com.iamahmedgamal.reader.player.Reader.send(
                        ctx, com.iamahmedgamal.reader.player.Reader.ACTION_VOICE)
                    dismiss()
                },
                onPreview = { name -> rows.firstOrNull { it.name == name }?.let { row ->
                    val v = voices.firstOrNull { it.name == name }
                    preview(engine, row, if (v?.locale?.language == "en") englishSample else arabicSample)
                } },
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
        val v = engine.voices?.firstOrNull { it.name == row.name && !it.isNetworkConnectionRequired } ?: return
        if (engine.setVoice(v) != TextToSpeech.SUCCESS) return
        engine.speak(sample, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "preview")
    }
}
