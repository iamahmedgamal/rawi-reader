package com.iamahmedgamal.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iamahmedgamal.reader.R

/**
 * The one sheet the settings gear opens, replacing the theme icon that used to sit in the library bar.
 *
 * It is a sheet and not a screen: one decision, four rows, dismissable by pulling it down. The chosen
 * value is the same stored `themeMode` the app already reads at launch (0 follows the phone, 1 light,
 * 2 dark, 3 pure black), so nothing about the reading path changes.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun SettingsSheet(
    mode: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    diacritizer: com.iamahmedgamal.reader.player.Diacritizer.Status? = null,
    onDiacritizer: () -> Unit = {},
    onPlayStore: (() -> Unit)? = null,
    onNarratorPack: (() -> Unit)? = null,
    onLanguage: (() -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) { SettingsSheetBody(mode, onPick, diacritizer, onDiacritizer, onPlayStore, onNarratorPack, onLanguage) }
}

/** The sheet's content, apart from the sheet that shows it, so a test frame renders what he sees. */
@Composable
internal fun SettingsSheetBody(
    mode: Int,
    onPick: (Int) -> Unit,
    diacritizer: com.iamahmedgamal.reader.player.Diacritizer.Status? = null,
    onDiacritizer: () -> Unit = {},
    onPlayStore: (() -> Unit)? = null,
    onNarratorPack: (() -> Unit)? = null,
    onLanguage: (() -> Unit)? = null,
) {
    // the gesture bar is not in the harness, so the note is kept off the sheet's edge by the system inset
    // plus a small fixed margin: a one-line note clipped by a gesture bar is the kind of thing only a device
    // shows, and this makes the device and the frame agree
    Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
        Box(
            Modifier.padding(top = 10.dp, bottom = 12.dp).align(Alignment.CenterHorizontally)
                .width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
        )
        Text(
            stringResource(R.string.theme),
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
        )
        Column(Modifier.selectableGroup()) {
        themes.forEach { (value, label) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected = mode == value, role = Role.RadioButton, onClick = { onPick(value) })
                    .padding(start = 12.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // the radio is the state, the whole row is the target: a 48 dp row is what a thumb expects
                RadioButton(selected = mode == value, onClick = null)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(label), fontSize = 15.sp)
            }
        }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            stringResource(R.string.theme_note),
            Modifier.padding(start = 20.dp, end = 20.dp),
            fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onNarratorPack != null) {
            androidx.compose.material3.TextButton(onNarratorPack, Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.settings_voice_open), fontSize = 15.sp)
            }
        }
        if (onLanguage != null) {
            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            androidx.compose.material3.TextButton(onLanguage, Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.lang_title), fontSize = 15.sp)
            }
        }
        if (onPlayStore != null) {
            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            androidx.compose.material3.TextButton(onPlayStore, Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.play_store), fontSize = 15.sp)
            }
        }
        // The optional model lives here and nowhere else: no prompt on launch, no badge, no nag. The
        // line states the size before the tap, what it buys, and that the app reads without it.
        if (diacritizer != null) {
            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.fillMaxWidth().clickable { onDiacritizer() }
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 6.dp)) {
                Text(stringResource(R.string.diacritizer_title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    when (diacritizer.state) {
                        com.iamahmedgamal.reader.player.Diacritizer.State.INSTALLED -> stringResource(R.string.diacritizer_installed)
                        com.iamahmedgamal.reader.player.Diacritizer.State.DOWNLOADING ->
                            stringResource(R.string.diacritizer_progress, (diacritizer.fraction * 100).toInt())
                        com.iamahmedgamal.reader.player.Diacritizer.State.FAILED -> stringResource(R.string.diacritizer_failed)
                        com.iamahmedgamal.reader.player.Diacritizer.State.ABSENT ->
                            stringResource(R.string.diacritizer_line, com.iamahmedgamal.reader.player.Diacritizer.SIZE_LABEL)
                    },
                    fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The four modes in the order the sheet shows them, matching `Store.theme`. */
internal val themes = listOf(
    0 to R.string.theme_follow,
    1 to R.string.theme_light,
    2 to R.string.theme_dark,
    3 to R.string.theme_black,
)
