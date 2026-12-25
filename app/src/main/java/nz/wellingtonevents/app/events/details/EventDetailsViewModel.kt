package nz.wellingtonevents.app.events.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.actions.SaveToCalendarResult
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.calendar.CalendarEntry
import nz.wellingtonevents.app.calendar.CalendarError
import nz.wellingtonevents.app.calendar.CalendarManager
import nz.wellingtonevents.app.location.GeocodingError
import nz.wellingtonevents.app.location.VenueGeocoder
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.utils.StartProximity
import nz.wellingtonevents.app.utils.displayAsAllDay
import nz.wellingtonevents.app.utils.firstValidDate
import nz.wellingtonevents.app.utils.shareableUrl
import nz.wellingtonevents.app.utils.startProximity
import java.time.Clock
import java.time.LocalDateTime

sealed interface EventDetailsDestination {
    data class WebPage(val url: String) : EventDetailsDestination

    /** The date picker for an event with several dates. */
    data object CalendarDates : EventDetailsDestination

    data class Alert(val message: AlertMessage) : EventDetailsDestination

    /**
     * Editing [entry] in the calendar app; [launched] once the app was opened. [entry] is the event as it was
     * before, to tell on return whether it was saved, deleted or left alone.
     */
    data class EditEvent(val entry: CalendarEntry, val launched: Boolean = false) : EventDetailsDestination
}

data class EventDetailsUiState(
    /** Where the map points: the event's coordinates, else its geocoded venue. */
    val location: Location? = null,
    val isLoadingLocation: Boolean = false,
    val route: EventDetailsDestination? = null,
)

/** The first upcoming date as the details screen shows it. */
data class EventDate(val date: LocalDateTime, val isAllDay: Boolean)

/** Port of iOS `EventDetailsViewModel`. */
class EventDetailsViewModel(
    val event: EventInfo,
    private val actionsManager: ActionsManager,
    private val calendarManager: CalendarManager,
    private val geocoder: VenueGeocoder,
    clock: Clock,
) : ViewModel() {
    private val _uiState = MutableStateFlow(EventDetailsUiState())
    val uiState: StateFlow<EventDetailsUiState> = _uiState.asStateFlow()

    private val firstValidDate = event.dates.firstValidDate(clock)

    /** Now or soon, from the first upcoming date when the screen opened. */
    val startProximity: StartProximity = firstValidDate?.startProximity(clock) ?: StartProximity.Later

    val eventDate: EventDate? = firstValidDate?.let { EventDate(it, it.displayAsAllDay) }

    val hasMultipleDates: Boolean = event.dates.size > 1

    /**
     * iOS turns "!\n" into ".\n", splits on ".\n" dropping empty pieces, and ends a piece that has no "." or
     * "!" with a ".".
     */
    val paragraphs: List<String> = event.description
        .replace("!\n", ".\n")
        .split(".\n")
        .filter { it.isNotEmpty() }
        .map { if ('.' in it || '!' in it) it else "$it." }

    init {
        locateVenue()
    }

    fun onFavouriteTapped() {
        viewModelScope.launch {
            if (actionsManager.isEventFavourited(event.id)) {
                actionsManager.deleteFromFavorites(event, ::showErrorAlert)
            } else {
                actionsManager.saveToFavorites(event, ::showErrorAlert)
            }
        }
    }

    /** Calendar permissions granted: edits the event when it's in the calendar, else adds it. */
    fun onCalendarTapped() {
        viewModelScope.launch {
            if (actionsManager.isEventInCalendar(event.id)) presentEditCalendar() else saveToCalendar()
        }
    }

    /** The user declined the calendar permissions. */
    fun calendarAccessDenied() = showErrorAlert(AlertMessage.CalendarDenied)

    /** A date was picked in the multiple-dates picker. */
    fun didPickCalendarDate(date: LocalDateTime) {
        resetRoute()
        viewModelScope.launch {
            if (actionsManager.addToCalendar(event, date, ::showErrorAlert)) showAlert(AlertMessage.AddCalendarSuccess)
        }
    }

    /** iOS `showWebView`; an event whose URL isn't a web URL shows the couldn't-open message. */
    fun showWebPage() {
        val url = shareableUrl(event.url) ?: return showAlert(AlertMessage.OpenWebPageFailed)
        route(EventDetailsDestination.WebPage(url))
    }

    /** The page opened, or no installed app could open it. */
    fun webPageFinished(opened: Boolean) = if (opened) resetRoute() else showAlert(AlertMessage.OpenWebPageFailed)

    fun showErrorAlert(message: AlertMessage) = showAlert(message)

    fun resetRoute() {
        _uiState.update { it.copy(route = null) }
    }

    /** The calendar app was opened to edit the event. */
    fun didLaunchEdit() {
        val edit = _uiState.value.route as? EventDetailsDestination.EditEvent ?: return
        route(edit.copy(launched = true))
    }

    /** No app could open the event for editing. */
    fun editLaunchFailed() = showErrorAlert(AlertMessage.EditCalendarFailed)

    /** Back from the calendar app: deleted, changed or untouched, as iOS's editor reports it. */
    fun onEditFinished() {
        val edit = _uiState.value.route as? EventDetailsDestination.EditEvent ?: return
        if (!edit.launched) return
        viewModelScope.launch {
            val current = try {
                calendarManager.entry(edit.entry.id)
            } catch (_: CalendarError) {
                showErrorAlert(AlertMessage.EditCalendarFailed)
                return@launch
            }
            when (current) {
                null -> if (actionsManager.calendarEventWasDeleted(event, ::showErrorAlert)) {
                    showAlert(AlertMessage.DeleteCalendarSuccess)
                }
                edit.entry -> resetRoute()
                else -> showAlert(AlertMessage.EditCalendarSuccess)
            }
        }
    }

    private suspend fun saveToCalendar() {
        when (actionsManager.saveToCalendar(event, ::showErrorAlert)) {
            SaveToCalendarResult.NeedsDate -> route(EventDetailsDestination.CalendarDates)
            SaveToCalendarResult.Saved -> showAlert(AlertMessage.AddCalendarSuccess)
            SaveToCalendarResult.NotSaved -> Unit
        }
    }

    /** iOS `presentEditCalendar`; when the calendar no longer has the event, its record is dropped instead. */
    private suspend fun presentEditCalendar() {
        val entry = try {
            calendarManager.find(event)
        } catch (_: CalendarError) {
            showErrorAlert(AlertMessage.EditCalendarFailed)
            return
        }
        if (entry == null) {
            actionsManager.calendarEventWasDeleted(event, ::showErrorAlert)
            return
        }
        route(EventDetailsDestination.EditEvent(entry))
    }

    /** iOS `generateSnapshot`: the coordinates, else the geocoded venue; a failed lookup leaves no map. */
    private fun locateVenue() {
        val coordinates = event.location
        if (coordinates != null) {
            _uiState.update { it.copy(location = coordinates) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLocation = true) }
            val location = try {
                geocoder.location(event.venue)
            } catch (_: GeocodingError) {
                null
            }
            _uiState.update { it.copy(location = location, isLoadingLocation = false) }
        }
    }

    private fun showAlert(message: AlertMessage) = route(EventDetailsDestination.Alert(message))

    private fun route(destination: EventDetailsDestination) {
        _uiState.update { it.copy(route = destination) }
    }
}
