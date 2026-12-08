package nz.wellingtonevents.app.location

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.utils.PermissionRationaleDialog

/** The feature location access is asked for; saved while the system prompt is up. */
enum class LocationReason { DistanceFilter, MyLocation }

/** Asks for location access when a feature needs it. */
fun interface LocationAccess {
    fun request(reason: LocationReason)
}

/**
 * Location is asked for when a feature is used, not at launch. [onGranted] gets the reason once access is
 * granted, at once when it already is. When Android expects a rationale it is shown first.
 * [onDeniedForGood] is called when Android no longer shows its prompt, so the screen can point to Settings.
 */
@Composable
fun rememberLocationAccess(onGranted: (LocationReason) -> Unit, onDeniedForGood: () -> Unit): LocationAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val currentOnGranted by rememberUpdatedState(onGranted)
    val currentOnDeniedForGood by rememberUpdatedState(onDeniedForGood)
    var pendingReason by rememberSaveable { mutableStateOf<LocationReason?>(null) }
    var showRationale by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val reason = pendingReason ?: return@rememberLauncherForActivityResult
        pendingReason = null
        if (context.hasLocationPermission()) {
            currentOnGranted(reason)
        } else if (activity?.expectsLocationRationale() != true) {
            currentOnDeniedForGood()
        }
    }
    if (showRationale) {
        PermissionRationaleDialog(
            text = stringResource(R.string.location_usage_description),
            onConfirm = {
                showRationale = false
                launcher.launch(LOCATION_PERMISSIONS)
            },
            onDismiss = {
                showRationale = false
                pendingReason = null
            },
        )
    }
    return remember(context, activity, launcher) {
        LocationAccess { reason ->
            if (context.hasLocationPermission()) return@LocationAccess currentOnGranted(reason)
            pendingReason = reason
            if (activity?.expectsLocationRationale() == true) showRationale = true else launcher.launch(LOCATION_PERMISSIONS)
        }
    }
}

private fun Activity.expectsLocationRationale(): Boolean =
    LOCATION_PERMISSIONS.any { ActivityCompat.shouldShowRequestPermissionRationale(this, it) }

/** Whether location access is granted, re-checked on every resume, without asking for it. */
@Composable
fun rememberHasLocationPermission(): Boolean {
    val context = LocalContext.current
    var isAuthorised by remember { mutableStateOf(context.hasLocationPermission()) }
    LifecycleResumeEffect(context) {
        isAuthorised = context.hasLocationPermission()
        onPauseOrDispose {}
    }
    return isAuthorised
}
