package com.iamahmedgamal.reader

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.player.CharacterCast
import com.iamahmedgamal.reader.player.EdgeTts
import com.iamahmedgamal.reader.player.Reader
import com.iamahmedgamal.reader.ui.VoicePickerBody
import com.iamahmedgamal.reader.ui.VoiceRow

/**
 * Picks ReadVox's expressive neural narrator and multi-character novel casting settings,
 * with optional offline device voices available as a secondary fallback.
 */
@Composable
fun VoicePicker(ctx: Context, store: Store, dismiss: () -> Unit) {
    var neuralOn by remember { mutableStateOf(store.neuralOn) }
    var neuralVoice by remember { mutableStateOf(store.neuralVoice) }
    var multiCast by remember { mutableStateOf(store.multiCharacterCast) }
    var expressive by remember { mutableStateOf(store.expressiveMode) }
    var showOffline by remember { mutableStateOf(!store.neuralOn && BuildConfig.DEVICE_TTS) }

    var engine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var voices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    val bookLang = remember(store.lastDocId) {
        val sample = Reader.state.value.sentence.ifBlank {
            store.lastDocId?.let { store.load(it) }?.chapters?.firstOrNull { it.text.isNotBlank() }?.text.orEmpty().take(1000)
        }
        if (sample.isBlank()) "ar" else if (com.iamahmedgamal.reader.extract.Text.arabicRatio(sample) > 0.3) "ar" else "en"
    }
    var lang by remember { mutableStateOf(bookLang) }
    var favs by remember { mutableStateOf(store.favVoices) }
    var chosen by remember { mutableStateOf(store.voice) }

    DisposableEffect(showOffline) {
        if (!showOffline) return@DisposableEffect onDispose {}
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

    LaunchedEffect(ready, showOffline) {
        if (!ready || !showOffline) return@LaunchedEffect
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
            readsBook = v.locale.language.equals(bookLang, true),
            fav = v.name in favs,
            chosen = !neuralOn && store.phoneVoiceChosen && chosen == v.name,
        )
    }

    val neuralOptions = listOf(
        CharacterCast.Voices.AUTO to R.string.voice_neural_auto,
        EdgeTts.VOICE_SHAKIR to R.string.voice_neural_shakir,
        EdgeTts.VOICE_SALMA to R.string.voice_neural_salma,
        EdgeTts.VOICE_HAMED to R.string.voice_neural_hamed,
        EdgeTts.VOICE_ZARIYAH to R.string.voice_neural_zariyah,
        EdgeTts.VOICE_ANDREW to R.string.voice_neural_andrew,
        EdgeTts.VOICE_AVA to R.string.voice_neural_ava,
    )

    val arabicSample = "ده مثال على صوت القراءة."
    val englishSample = "This is a short reading voice sample."

    AlertDialog(
        onDismissRequest = dismiss,
        confirmButton = { TextButton(dismiss) { Text(stringResource(R.string.cancel)) } },
        title = {
            Column {
                Text(stringResource(R.string.voice_title))
                Text(
                    stringResource(R.string.voice_neural_section),
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Multi-character novel casting toggle
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            multiCast = !multiCast
                            store.multiCharacterCast = multiCast
                            Reader.send(ctx, Reader.ACTION_VOICE)
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(stringResource(R.string.voice_cast_toggle), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.voice_cast_desc), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = multiCast,
                        onCheckedChange = {
                            multiCast = it
                            store.multiCharacterCast = it
                            Reader.send(ctx, Reader.ACTION_VOICE)
                        }
                    )
                }

                // Expressive storytelling toggle
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            expressive = !expressive
                            store.expressiveMode = expressive
                            Reader.send(ctx, Reader.ACTION_VOICE)
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(stringResource(R.string.voice_expressive_toggle), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.voice_expressive_desc), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = expressive,
                        onCheckedChange = {
                            expressive = it
                            store.expressiveMode = it
                            Reader.send(ctx, Reader.ACTION_VOICE)
                        }
                    )
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                // Curated ReadVox Neural Voices
                neuralOptions.forEach { (id, labelRes) ->
                    val selected = neuralOn && neuralVoice == id
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                neuralOn = true
                                neuralVoice = id
                                store.neuralOn = true
                                store.neuralVoice = id
                                store.phoneVoiceChosen = false
                                Reader.send(ctx, Reader.ACTION_VOICE)
                                dismiss()
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(labelRes), fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                            if (selected) {
                                Text(stringResource(R.string.voice_in_use), fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                if (BuildConfig.DEVICE_TTS) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    TextButton(
                        onClick = { showOffline = !showOffline },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.voice_device_section), fontSize = 15.sp)
                    }
                    if (showOffline) {
                        VoicePickerBody(
                            rows = rows,
                            query = query,
                            onQuery = { query = it },
                            lang = lang,
                            onLang = { lang = it },
                            ready = ready,
                            failed = failed,
                            defaultChosen = !neuralOn && store.phoneVoiceChosen && chosen == null,
                            onDismiss = dismiss,
                            onDefault = {
                                neuralOn = false
                                store.voice = null; store.neuralOn = false; store.phoneVoiceChosen = true; chosen = null
                                Reader.send(ctx, Reader.ACTION_VOICE)
                                dismiss()
                            },
                            onFav = { name ->
                                favs = if (name in favs) favs - name else favs + name
                                store.favVoices = favs
                            },
                            onPick = { name ->
                                neuralOn = false
                                store.neuralOn = false; store.phoneVoiceChosen = true; store.voice = name; chosen = name
                                Reader.send(ctx, Reader.ACTION_VOICE)
                                dismiss()
                            },
                            onPreview = { name -> rows.firstOrNull { it.name == name }?.let { row ->
                                val v = voices.firstOrNull { it.name == name }
                                preview(engine, row, if (v?.locale?.language == "en") englishSample else arabicSample)
                            } },
                            onOpenTts = { runCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) } },
                            modifier = Modifier.heightIn(max = 320.dp),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun readableLabel(tag: String, localeDisplayName: String): String {
    val fusha = stringResource(R.string.voice_fusha_name)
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

private fun preview(engine: android.speech.tts.TextToSpeech?, row: VoiceRow, sample: String) {
    runCatching {
        engine ?: return
        val v = engine.voices?.firstOrNull { it.name == row.name && !it.isNetworkConnectionRequired } ?: return
        if (engine.setVoice(v) != TextToSpeech.SUCCESS) return
        engine.speak(sample, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "preview")
    }
}
