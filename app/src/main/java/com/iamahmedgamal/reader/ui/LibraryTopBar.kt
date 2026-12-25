package com.iamahmedgamal.reader.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.iamahmedgamal.reader.BuildConfig
import com.iamahmedgamal.reader.R

/**
 * The library's top bar, apart from the Activity so a frame can render it.
 *
 * It carried the theme icon until the settings sheet replaced it. The actions are the same four the
 * screen had, with the gear last: tools, language, replacements, settings.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun LibraryTopBar(
    onTools: () -> Unit,
    onLang: () -> Unit,
    onReplacements: () -> Unit,
    onSettings: () -> Unit,
    showDeveloperActions: Boolean = BuildConfig.DEBUG && !BuildConfig.ISOLATED_LAB,
) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.readvoxa_mark), contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(com.iamahmedgamal.reader.AppIdentity.labelResource),
                    style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Ltr))
            }
        },
        actions = {
            // Developer controls stay in debug builds. Tools, replacements and a language toggle are not
            // things a reader should meet on the shelf; the settings gear is the only action that ships.
            if (showDeveloperActions) {
                IconButton(onTools) { Icon(Icons.Default.Build, stringResource(R.string.tools_title)) }
                IconButton(onLang) { Icon(Icons.Default.Translate, stringResource(R.string.lang_toggle)) }
                IconButton(onReplacements) { Icon(Icons.Default.Edit, stringResource(R.string.replacements_title)) }
            }
            IconButton(onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings_cd)) }
        },
    )
}
