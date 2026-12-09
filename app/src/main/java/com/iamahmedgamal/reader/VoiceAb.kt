package com.iamahmedgamal.reader

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Two voices, one sentence, two buttons.
 *
 * The same recorded sentence is played twice: once as the shipped voice reads it, once as the new one
 * does. Nothing is synthesised here and nothing is decided here - the point is a comparison in one place,
 * in a few seconds, instead of six files and a player.
 *
 * It sits behind [ENABLED] because it is a question for one person, not a screen the app offers. Both
 * clips are the app's own phonemiser and the model's own graph, rendered on a host and shipped as assets,
 * so what he heard was the same audio the listening files carried.
 *
 * The question was answered, so the clips are out of the build: assets/ab is gone and this is off.
 * Turning it on without putting the two files back leaves two buttons that play nothing - the copies
 * are in /downloads/listen3 (1.mp3 is the shipped voice, 4.mp3 is the new one).
 */
object VoiceAb {
    /** The comparison screen. Off in a normal build; the flag is the only thing that turns it on. */
    const val ENABLED = false
}

@Composable
fun VoiceAbButton(modifier: Modifier = Modifier) {
    if (!VoiceAb.ENABLED) return
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier) {
        Text(stringResource(R.string.ab_compare), style = MaterialTheme.typography.labelLarge)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {},
            title = { Text(stringResource(R.string.ab_title)) },
            text = { VoiceAbBody() },
        )
    }
}

@Composable
private fun VoiceAbBody() {
    val ctx = LocalContext.current
    var playing by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val player = remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(Unit) {
        onDispose { runCatching { player.value?.release() } }
    }

    fun play(asset: String, which: String) {
        failed = false
        runCatching { player.value?.release() }
        player.value = null
        val p = open(ctx, asset)
        if (p == null) {
            failed = true
            playing = ""
            return
        }
        playing = which
        p.setOnCompletionListener {
            playing = ""
            runCatching { it.release() }
        }
        p.setOnErrorListener { mp, _, _ ->
            playing = ""
            failed = true
            runCatching { mp.release() }
            true
        }
        p.start()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.ab_sentence),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { play("current.mp3", "a") },
            enabled = playing != "a",
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.ab_current)) }
        Button(
            onClick = { play("new.mp3", "b") },
            enabled = playing != "b",
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.ab_new)) }
        if (failed) {
            Text(
                stringResource(R.string.sample_failed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * A prepared player for one bundled clip, or null.
 *
 * The clip is copied out of the assets into the cache first: an asset that the build compressed cannot be
 * handed to the player as a file descriptor, and a comparison screen that fails on one phone model is
 * worse than no comparison screen.
 */
private fun open(ctx: Context, asset: String): MediaPlayer? = runCatching {
    val file = java.io.File(ctx.cacheDir, "ab-$asset")
    if (!file.exists() || file.length() == 0L) {
        ctx.assets.open("ab/$asset").use { input -> file.outputStream().use { input.copyTo(it) } }
    }
    MediaPlayer().apply {
        setDataSource(file.absolutePath)
        prepare()
    }
}.getOrNull()
