package nz.wellingtonevents.app.alerts

import androidx.annotation.StringRes
import nz.wellingtonevents.app.R

/** What a snackbar's button does. */
enum class AlertAction(@param:StringRes val label: Int) {
    OpenSettings(R.string.settings),
    Retry(R.string.retry),
}

/** The messages of iOS `AlertMessages`, shown as a one-line snackbar; some offer an [action]. */
enum class AlertMessage(@param:StringRes val message: Int, val action: AlertAction? = null) {
    DeleteCalendarFail(R.string.sorry_the_event_could_not_be_deleted_from_your_c),
    AddCalendarFail(R.string.sorry_the_event_could_not_be_added_to_your_calen),
    CalendarDenied(R.string.sorry_the_event_could_not_be_added_to_your_calen_2, AlertAction.OpenSettings),
    LocationDenied(R.string.location_denied, AlertAction.OpenSettings),
    OpenWebPageFailed(R.string.couldn_t_open_the_page),
    RefreshFailed(R.string.couldn_t_refresh, AlertAction.Retry),
    AddCalendarSuccess(R.string.event_succesfully_added_to_your_calendar_some_ev),
    EditCalendarSuccess(R.string.event_succesfully_edited_in_your_calendar),
    EditCalendarFailed(R.string.failed_to_edit_event),
    DeleteCalendarSuccess(R.string.event_succesfully_removed_from_your_calendar),
    DeleteFavoritesFail(R.string.sorry_the_event_could_not_be_removed_from_favour),
    AddFavoritesFail(R.string.sorry_the_event_could_not_be_added_to_favourites),
}
