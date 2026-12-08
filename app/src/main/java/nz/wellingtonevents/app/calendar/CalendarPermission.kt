package nz.wellingtonevents.app.calendar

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
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.utils.PermissionRationaleDialog

/** Asks for the calendar permissions when needed before a calendar action. */
fun interface CalendarAccess {
    /** Reports the result for [eventId] to the screen's handler, after the prompt when one is shown. */
    fun request(eventId: String)
}

/**
 * The calendar permissions are asked the first time a calendar action is used, as iOS asks for calendar
 * access, and [onResult] gets the event the action was for and whether they're granted. The pending event
 * is saved, so a result that arrives after the activity is recreated still reaches [onResult]. When Android
 * expects a rationale, the iOS usage text is shown first, and cancelling it reports denied. When the user has
 * declined for good, Android shows no prompt and reports denied.
 */
@Composable
fun rememberCalendarAccess(onResult: (eventId: String, granted: Boolean) -> Unit): CalendarAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val currentOnResult by rememberUpdatedState(onResult)
    var pendingEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var showRationale by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val eventId = pendingEventId ?: return@rememberLauncherForActivityResult
        pendingEventId = null
        currentOnResult(eventId, results.isNotEmpty() && results.values.all { it })
    }
    if (showRationale) {
        PermissionRationaleDialog(
            text = stringResource(R.string.calendar_usage_description),
            onConfirm = {
                showRationale = false
                launcher.launch(CALENDAR_PERMISSIONS.toTypedArray())
            },
            onDismiss = {
                showRationale = false
                pendingEventId?.let { currentOnResult(it, false) }
                pendingEventId = null
            },
        )
    }
    return remember(context, activity, launcher) {
        CalendarAccess { eventId ->
            if (context.hasCalendarPermissions()) return@CalendarAccess currentOnResult(eventId, true)
            pendingEventId = eventId
            val needsRationale = activity != null &&
                CALENDAR_PERMISSIONS.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
            if (needsRationale) showRationale = true else launcher.launch(CALENDAR_PERMISSIONS.toTypedArray())
        }
    }
}
