package com.iamahmedgamal.reader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iamahmedgamal.reader.R
import com.iamahmedgamal.reader.player.SupertonicDownload
import com.iamahmedgamal.reader.player.SupertonicPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NarratorPackDialog(onDismiss: () -> Unit, onReady: () -> Unit, onDeviceVoice: (() -> Unit)? = null) {
    val context = LocalContext.current
    val dl = remember { SupertonicDownload(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(SupertonicDownload.State(SupertonicDownload.Phase.ABSENT)) }
    var accepted by remember { mutableStateOf(false) }
    val prefs = remember { context.getSharedPreferences("supertonic_pack", android.content.Context.MODE_PRIVATE) }
    var preset by remember { mutableIntStateOf(prefs.getInt("preset", 0).coerceIn(0,9)) }
    var terms by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(true) }
    var license by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            state = withContext(Dispatchers.IO) { dl.status() }
            processing = false
            delay(if (state.phase == SupertonicDownload.Phase.DOWNLOADING) 800 else 2500)
        }
    }
    LaunchedEffect(terms) {
        if (terms) license = withContext(Dispatchers.IO) { context.assets.open("licenses/Supertonic3-OpenRAIL-M.txt").bufferedReader().use { it.readText() } }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pack_title)) },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.pack_description))
                Text(stringResource(R.string.pack_privacy), color = MaterialTheme.colorScheme.onSurfaceVariant)
                when (state.phase) {
                    SupertonicDownload.Phase.INSTALLED -> {
                        Text(stringResource(R.string.pack_ready), color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.pack_preset))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (0..9).forEach { id ->
                                FilterChip(selected = preset == id, onClick = { preset = id }, label = { Text((id+1).toString()) })
                            }
                        }
                    }
                    SupertonicDownload.Phase.DOWNLOADING -> {
                        LinearProgressIndicator(progress = { state.done.toFloat() / SupertonicPack.BYTES }, modifier = Modifier.fillMaxWidth())
                        Text(java.lang.String.format(java.util.Locale.US, stringResource(R.string.pack_progress), (100 * state.done / SupertonicPack.BYTES).toInt()))
                        TextButton({ scope.launch { state = withContext(Dispatchers.IO) { dl.cancel() } } }) { Text(stringResource(R.string.cancel)) }
                    }
                    else -> {
                        if (state.phase == SupertonicDownload.Phase.FAILED) Text(stringResource(R.string.pack_failed), color = MaterialTheme.colorScheme.error)
                        TextButton({ terms = !terms }) { Text(stringResource(R.string.pack_license)) }
                        if (terms) Text(license)
                        Row { Checkbox(accepted, { accepted = it }); Text(stringResource(R.string.pack_accept), Modifier.padding(top = 12.dp)) }
                    }
                }
            }
        },
        confirmButton = {
            when (state.phase) {
                SupertonicDownload.Phase.INSTALLED -> Button({ prefs.edit().putInt("preset", preset).apply(); onReady(); onDismiss() }) { Text(stringResource(R.string.pack_use)) }
                SupertonicDownload.Phase.DOWNLOADING -> TextButton(onDismiss) { Text(stringResource(R.string.ok)) }
                else -> Button({
                    processing = true
                    scope.launch { state = withContext(Dispatchers.IO) { dl.start(accepted) }; processing = false }
                }, enabled = accepted && !processing) { Text(stringResource(R.string.pack_download)) }
            }
        },
        dismissButton = {
            Column {
                if (onDeviceVoice != null) TextButton({ onDismiss(); onDeviceVoice() }) { Text(stringResource(R.string.voice_model_action)) }
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}
