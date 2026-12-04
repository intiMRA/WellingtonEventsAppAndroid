package nz.wellingtonevents.app.alerts

import androidx.annotation.StringRes
import nz.wellingtonevents.app.R

/** Port of iOS `AlertMessages`, shown as a snackbar. Android snackbars carry the message only. */
enum class AlertMessage(@param:StringRes val message: Int) {
    DeleteCalendarFail(R.string.sorry_the_event_could_not_be_deleted_from_your_c),
    AddCalendarFail(R.string.sorry_the_event_could_not_be_added_to_your_calen),
    CalendarDenied(R.string.sorry_the_event_could_not_be_added_to_your_calen_2),
    AddCalendarSuccess(R.string.event_succesfully_added_to_your_calendar_some_ev),
    EditCalendarSuccess(R.string.event_succesfully_edited_in_your_calendar),
    EditCalendarFailed(R.string.failed_to_edit_event),
    DeleteCalendarSuccess(R.string.event_succesfully_removed_from_your_calendar),
    DeleteFavoritesFail(R.string.sorry_the_event_could_not_be_removed_from_favour),
    AddFavoritesFail(R.string.sorry_the_event_could_not_be_added_to_favourites),
}
