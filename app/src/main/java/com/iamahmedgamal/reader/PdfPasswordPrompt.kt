package com.iamahmedgamal.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/**
 * A protected local file gets a focused step, not a second Android window over a changing route.
 * The caller keeps this gate as the only app content until cancel or a completed import. The
 * password is never persisted; real controls retain focus, masking, disabled/busy and back semantics.
 */
@Composable
internal fun PdfPasswordPrompt(
    password: String,
    wrong: Boolean,
    onPassword: (String) -> Unit,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    busy: Boolean = false,
) {
    BackHandler { if (!busy) onCancel() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 24.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Width-limited on tablets, scrollable with the keyboard or large text on narrow phones.
            // No automatic keyboard/focus request: the reader chooses whether to enter a password.
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(vertical = 28.dp),
            ) {
                Icon(Icons.Default.Lock, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.heightIn(min = 12.dp))
                Text(stringResource(R.string.pdf_password_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                Spacer(Modifier.heightIn(min = 16.dp))
                PdfPasswordBody(password, wrong, busy, onPassword)
                Spacer(Modifier.heightIn(min = 24.dp))
                PdfPasswordOpenAction(password, busy, onOpen, Modifier.fillMaxWidth().heightIn(min = 48.dp))
                PdfPasswordCancelAction(busy, onCancel, Modifier.fillMaxWidth().heightIn(min = 48.dp))
            }
        }
    }
}

/** Actual gate actions, also shared by the controlled single-root Compose regression. */
@Composable
internal fun PdfPasswordOpenAction(password: String, busy: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.Button(onClick = onOpen, modifier = modifier, enabled = password.isNotEmpty() && !busy) {
        Text(stringResource(R.string.pdf_password_open))
    }
}

@Composable
internal fun PdfPasswordCancelAction(busy: Boolean, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onCancel, modifier = modifier, enabled = !busy) { Text(stringResource(R.string.cancel)) }
}

/** The same actual masked field, busy state and refusal message used on the protected-file gate. */
@Composable
internal fun PdfPasswordBody(
    password: String,
    wrong: Boolean,
    busy: Boolean = false,
    onPassword: (String) -> Unit,
) {
    Column {
        Text(stringResource(R.string.pdf_password_body), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            password, onPassword,
            singleLine = true,
            label = { Text(stringResource(R.string.pdf_password_label)) },
            visualTransformation = PasswordVisualTransformation(),
            isError = wrong && !busy,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
        if (busy) Text(stringResource(R.string.importing), Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.labelMedium)
        else if (wrong) {
            Text(
                stringResource(R.string.pdf_password_wrong),
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
