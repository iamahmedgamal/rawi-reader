package com.iamahmedgamal.reader

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iamahmedgamal.reader.data.Store

/**
 * Hear the voice that is selected, without starting the book.
 *
 * He should not have to press play, wait for a paragraph, and then find out what the voice sounds like:
 * the reading screen carries one control that speaks one short sentence in whatever voice is selected. It
 * runs on its own throwaway engine, so the sample never interrupts playback or moves his position, and it
 * shows no engine string in any state: if the engine cannot start, it says so in plain words.
 */
@Composable
fun VoiceSampleButton(store: Store, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val sample = stringResource(R.string.voice_sample_text)
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val engine = remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(Unit) {
        val t = TextToSpeech(ctx) { status ->
            ready = status == TextToSpeech.SUCCESS
            failed = status != TextToSpeech.SUCCESS
        }
        engine.value = t
        onDispose {
            runCatching { t.stop() }
            runCatching { t.shutdown() }
        }
    }

    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton({
            failed = false
            val t = engine.value
            if (t == null || !ready) { failed = true; return@TextButton }
            runCatching {
                // the voice he picked, when the engine still has it; otherwise the engine's own default
                val selected = t.voices?.firstOrNull { it.name == store.voice && !it.isNetworkConnectionRequired }
                    ?: t.voices?.firstOrNull { it.locale.language == "ar" && !it.isNetworkConnectionRequired }
                    ?: error("No offline voice")
                check(t.setVoice(selected) == TextToSpeech.SUCCESS)
                check(t.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "sample") == TextToSpeech.SUCCESS)
            }.onFailure { failed = true }
        }) {
            Icon(Icons.Default.VolumeUp, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.hear_voice), style = MaterialTheme.typography.labelLarge)
        }
        if (failed) Text(stringResource(R.string.sample_failed), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error)
    }
}
