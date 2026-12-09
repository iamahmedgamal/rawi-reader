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
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.pdf_password_title)) },
        text = { PdfPasswordBody(password, wrong, onPassword) },
        confirmButton = { TextButton(onOpen) { Text(stringResource(R.string.pdf_password_open)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * The body on its own, so it can be rendered where a dialog cannot: the dialog's own window is a second
 * window, and a frame that cannot see it would report the field as fine without ever drawing it.
 */
@Composable
internal fun PdfPasswordBody(
    password: String,
    wrong: Boolean,
    onPassword: (String) -> Unit,
) {
    Column {
                Text(stringResource(R.string.pdf_password_body), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    password, onPassword,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                )
        if (wrong) {
            Text(
                stringResource(R.string.pdf_password_wrong),
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
