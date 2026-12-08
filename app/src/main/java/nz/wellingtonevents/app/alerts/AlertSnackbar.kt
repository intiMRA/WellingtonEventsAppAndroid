package nz.wellingtonevents.app.alerts

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import nz.wellingtonevents.app.utils.openAppSettings

/**
 * Shows [alert] as a snackbar, runs its action when the button is tapped ([onRetry] for a retry), then calls
 * [onFinished].
 */
@Composable
fun AlertSnackbarEffect(
    alert: AlertMessage?,
    snackbarHostState: SnackbarHostState,
    onFinished: () -> Unit,
    onRetry: () -> Unit = {},
) {
    val context = LocalContext.current
    val message = alert?.let { stringResource(it.message) }
    val actionLabel = alert?.action?.let { stringResource(it.label) }
    val currentOnFinished by rememberUpdatedState(onFinished)
    val currentOnRetry by rememberUpdatedState(onRetry)
    LaunchedEffect(alert) {
        if (alert == null || message == null) return@LaunchedEffect
        val duration = if (actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Long
        val result = snackbarHostState.showSnackbar(message, actionLabel, duration = duration)
        currentOnFinished()
        if (result == SnackbarResult.ActionPerformed) {
            when (alert.action) {
                AlertAction.OpenSettings -> context.openAppSettings()
                AlertAction.Retry -> currentOnRetry()
                null -> Unit
            }
        }
    }
}
