package com.iamahmedgamal.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
 * The field a locked PDF gets instead of a dead end.
 *
 * Its own composable so it can be rendered without a running import: a dialog with a masked field and an
 * error line is exactly the shape that breaks quietly - a field with no room for the message under it, or
 * a masked field that reads as broken to someone who cannot see the characters.
 *
 * The password is not stored anywhere: it goes from this field to the importer once, and the caller keeps
 * nothing but whether the last attempt was refused.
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
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text(stringResource(R.string.pdf_password_title)) },
        text = { PdfPasswordBody(password, wrong, busy, onPassword) },
        // the way in is the primary action and looks like one; cancel is a word, not a second button of
        // equal weight, because two equal buttons in a dialog make the reader stop and read both
        confirmButton = { PdfPasswordOpenAction(password, busy, onOpen) },
        dismissButton = { PdfPasswordCancelAction(busy, onCancel) },
    )
}

/** Actual dialog actions, also shared by the controlled single-root Compose regression. */
@Composable
internal fun PdfPasswordOpenAction(password: String, busy: Boolean, onOpen: () -> Unit) {
    androidx.compose.material3.Button(onClick = onOpen, enabled = password.isNotEmpty() && !busy) {
        Text(stringResource(R.string.pdf_password_open))
    }
}

@Composable
internal fun PdfPasswordCancelAction(busy: Boolean, onCancel: () -> Unit) {
    TextButton(onCancel, enabled = !busy) { Text(stringResource(R.string.cancel)) }
}

/**
 * The body on its own, so it can be rendered where a dialog cannot: the dialog's own window is a second
 * window, and a frame that cannot see it would report the field as fine without ever drawing it.
 */
@Composable
internal fun PdfPasswordBody(
    password: String,
    wrong: Boolean,
    busy: Boolean = false,
    onPassword: (String) -> Unit,
) {
    Column {
                Text(stringResource(R.string.pdf_password_body), style = MaterialTheme.typography.bodyMedium)
                // one line, and labelled as one: an unlabelled box that tall reads as "type a paragraph",
                // which is the wrong thing to ask for a password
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
