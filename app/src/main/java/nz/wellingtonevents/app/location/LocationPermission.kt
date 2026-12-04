package nz.wellingtonevents.app.location

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import nz.wellingtonevents.app.R

/**
 * Asks for location once per launch while it isn't granted, as iOS asks when the list first loads, and
 * returns whether it is granted, re-checked on every resume. When Android expects a rationale, the iOS
 * usage text is shown first; after the user declines twice Android stops showing the prompt.
 */
@Composable
fun rememberLocationAuthorisation(): Boolean {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var isAuthorised by rememberLocationPermissionState()
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    var showRationale by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        isAuthorised = context.hasLocationPermission()
    }
    LaunchedEffect(Unit) {
        if (hasAsked || isAuthorised) return@LaunchedEffect
        hasAsked = true
        val needsRationale = activity != null &&
            LOCATION_PERMISSIONS.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        if (needsRationale) showRationale = true else launcher.launch(LOCATION_PERMISSIONS)
    }
    if (showRationale) {
        AlertDialog(
            onDismissRequest = { showRationale = false },
            text = { Text(stringResource(R.string.location_usage_description)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRationale = false
                        launcher.launch(LOCATION_PERMISSIONS)
                    },
                ) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { showRationale = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    return isAuthorised
}

/** Whether location access is granted, re-checked on every resume, without asking for it. */
@Composable
fun rememberHasLocationPermission(): Boolean = rememberLocationPermissionState().value

@Composable
private fun rememberLocationPermissionState(): MutableState<Boolean> {
    val context = LocalContext.current
    val isAuthorised = remember { mutableStateOf(context.hasLocationPermission()) }
    LifecycleResumeEffect(context) {
        isAuthorised.value = context.hasLocationPermission()
        onPauseOrDispose {}
    }
    return isAuthorised
}
