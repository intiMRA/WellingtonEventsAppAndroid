package nz.wellingtonevents.app.utils

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

/** Explains with [text], the iOS usage description, why a permission the user declined is asked for again. */
@Composable
fun PermissionRationaleDialog(
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Preview(name = "PermissionRationaleDialog light")
@Preview(name = "PermissionRationaleDialog dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PermissionRationaleDialogPreview() {
    WellingtonEventsTheme {
        PermissionRationaleDialog(
            text = stringResource(R.string.calendar_usage_description),
            onConfirm = {},
            onDismiss = {},
        )
    }
}
