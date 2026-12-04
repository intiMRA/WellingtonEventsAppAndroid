package nz.wellingtonevents.app.calendar

import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract.Events
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.utils.startActivityIfAble

/** A new calendar event's fields, for the calendar app to fill in before the user saves it. */
data class CalendarDraft(val title: String, val notes: String, val location: String)

/** iOS `newEKEvent(for:)`: the burger's name, description and URL, and venue. */
fun BurgerModel.calendarDraft(): CalendarDraft =
    CalendarDraft(title = name, notes = calendarNotes(description, url), location = venue)

/** What the calendar app is opened to do. */
sealed interface CalendarEditRequest {
    /** Edit [entry]; it is the event as it was before, to tell on return what the user did. */
    data class Edit(val entry: CalendarEntry) : CalendarEditRequest

    /** Add a new event prefilled from [draft]. */
    data class Insert(val draft: CalendarDraft) : CalendarEditRequest
}

/**
 * Opens the calendar app for [request] once per request, then reports [onLaunched], or [onLaunchFailed] when
 * no app can handle it. Android has no in-app event editor and the calendar app reports no result, so callers
 * check the calendar again when the screen resumes.
 */
@Composable
fun LaunchCalendarEditor(request: CalendarEditRequest, onLaunched: () -> Unit, onLaunchFailed: () -> Unit) {
    val context = LocalContext.current
    val currentOnLaunched by rememberUpdatedState(onLaunched)
    val currentOnLaunchFailed by rememberUpdatedState(onLaunchFailed)
    LaunchedEffect(request) {
        if (context.startActivityIfAble(request.intent())) currentOnLaunched() else currentOnLaunchFailed()
    }
}

private fun CalendarEditRequest.intent(): Intent = when (this) {
    is CalendarEditRequest.Edit -> Intent(Intent.ACTION_EDIT, ContentUris.withAppendedId(Events.CONTENT_URI, entry.id))
    is CalendarEditRequest.Insert -> Intent(Intent.ACTION_INSERT, Events.CONTENT_URI)
        .putExtra(Events.TITLE, draft.title)
        .putExtra(Events.DESCRIPTION, draft.notes)
        .putExtra(Events.EVENT_LOCATION, draft.location)
}
