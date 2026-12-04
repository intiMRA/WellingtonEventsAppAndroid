package nz.wellingtonevents.app.calendar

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

/** Asks for the calendar permissions when needed before a calendar action. */
fun interface CalendarAccess {
    /** Reports the result for [eventId] to the screen's handler, after the prompt when one is shown. */
    fun request(eventId: String)
}

/**
 * The calendar permissions are asked the first time a calendar action is used, as iOS asks for calendar
 * access, and [onResult] gets the event the action was for and whether they're granted. The pending event
 * is saved, so a result that arrives after the activity is recreated still reaches [onResult]. When the user
 * has declined for good, Android shows no prompt and reports denied.
 */
@Composable
fun rememberCalendarAccess(onResult: (eventId: String, granted: Boolean) -> Unit): CalendarAccess {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    var pendingEventId by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val eventId = pendingEventId ?: return@rememberLauncherForActivityResult
        pendingEventId = null
        currentOnResult(eventId, results.isNotEmpty() && results.values.all { it })
    }
    return remember(context, launcher) {
        CalendarAccess { eventId ->
            if (context.hasCalendarPermissions()) {
                currentOnResult(eventId, true)
            } else {
                pendingEventId = eventId
                launcher.launch(CALENDAR_PERMISSIONS.toTypedArray())
            }
        }
    }
}
