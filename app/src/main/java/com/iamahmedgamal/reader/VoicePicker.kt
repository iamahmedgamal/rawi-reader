package com.iamahmedgamal.reader

import android.content.Context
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
import com.iamahmedgamal.reader.player.KemeToneDownload
import com.iamahmedgamal.reader.player.KemeToneEngine
import com.iamahmedgamal.reader.player.Reader

/**
 * Picks ReadVox's voice engine:
 * 1. KemeTone Egyptian Arabic Offline Voice (82M, 24kHz) — downloaded ONCE on demand (~120 MB)
 *    with hybrid Arabic+English synthesis (zero dropped words).
 * 2. ReadVox Expressive Multi-Character Neural Voices (MSA + Egyptian + English).
 *
 * Never offers robotic Android system TTS fallback.
 */
@Composable
fun VoicePicker(ctx: Context, store: Store, dismiss: () -> Unit) {
    var useKemeTone by remember { mutableStateOf(store.useKemeTone && KemeToneEngine.installed(ctx)) }
    var neuralOn by remember { mutableStateOf(store.neuralOn) }
    var neuralVoice by remember { mutableStateOf(store.neuralVoice) }
    var multiCast by remember { mutableStateOf(store.multiCharacterCast) }
    var expressive by remember { mutableStateOf(store.expressiveMode) }

    val kemetoneState by KemeToneDownload.progress.collectAsState()
    LaunchedEffect(Unit) { KemeToneDownload.refresh(ctx) }

    val neuralOptions = listOf(
        CharacterCast.Voices.AUTO to R.string.voice_neural_auto,
        EdgeTts.VOICE_SHAKIR to R.string.voice_neural_shakir,
        EdgeTts.VOICE_SALMA to R.string.voice_neural_salma,
        EdgeTts.VOICE_HAMED to R.string.voice_neural_hamed,
        EdgeTts.VOICE_ZARIYAH to R.string.voice_neural_zariyah,
        EdgeTts.VOICE_ANDREW to R.string.voice_neural_andrew,
        EdgeTts.VOICE_AVA to R.string.voice_neural_ava,
    )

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
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // 1. Primary Egyptian Arabic Offline Voice: KemeTone (on-demand 120 MB download)
                Surface(
                    color = if (useKemeTone) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.kemetone_title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.kemetone_desc), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        when (kemetoneState.phase) {
                            KemeToneDownload.Phase.INSTALLED -> {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            useKemeTone = true
                                            store.useKemeTone = true
                                            store.phoneVoiceChosen = false
                                            Reader.send(ctx, Reader.ACTION_MODEL_REFRESH)
                                            dismiss()
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = useKemeTone, onClick = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        stringResource(if (useKemeTone) R.string.voice_in_use else R.string.kemetone_ready),
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            KemeToneDownload.Phase.DOWNLOADING -> {
                                LinearProgressIndicator(
                                    progress = { kemetoneState.fraction },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    java.lang.String.format(
                                        java.util.Locale.US,
                                        stringResource(R.string.kemetone_downloading),
                                        (kemetoneState.fraction * 100f).toInt(),
                                    ),
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            else -> {
                                if (kemetoneState.phase == KemeToneDownload.Phase.FAILED) {
                                    Text(stringResource(R.string.kemetone_failed), fontSize = 15.sp, color = MaterialTheme.colorScheme.error)
                                }
                                Button(
                                    onClick = {
                                        KemeToneDownload.start(ctx) {
                                            store.useKemeTone = true
                                            store.phoneVoiceChosen = false
                                            Reader.send(ctx, Reader.ACTION_MODEL_REFRESH)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Text(stringResource(R.string.kemetone_download))
                                }
                            }
                        }
                    }
                }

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

                // Curated ReadVox Neural Voices (online multi-character)
                neuralOptions.forEach { (id, labelRes) ->
                    val selected = !useKemeTone && neuralOn && neuralVoice == id
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                useKemeTone = false
                                neuralOn = true
                                neuralVoice = id
                                store.useKemeTone = false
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
            }
        },
    )
}
