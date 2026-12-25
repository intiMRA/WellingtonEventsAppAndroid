package nz.wellingtonevents.app.actions

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.calendar.CalendarError
import nz.wellingtonevents.app.calendar.CalendarManager
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepository
import nz.wellingtonevents.app.utils.firstValidDate
import java.time.Clock
import java.time.LocalDateTime
import kotlin.coroutines.cancellation.CancellationException

/**
 * Port of iOS `ActionsManager`: the favourites and calendar state shared by the events screens of one
 * feed. Failures are reported through `onError`, as iOS does with its `errorHandler`.
 */
class ActionsManager(
    private val repository: EventsRepository,
    private val calendarManager: CalendarManager,
    private val clock: Clock,
) {
    private val _favourites = MutableStateFlow<List<EventInfo>>(emptyList())
    val favourites: StateFlow<List<EventInfo>> = _favourites.asStateFlow()

    private val _eventsInCalendar = MutableStateFlow<List<EventInfo>>(emptyList())
    val eventsInCalendar: StateFlow<List<EventInfo>> = _eventsInCalendar.asStateFlow()

    /** Ids with a favourite or calendar change in flight, so a second tap can't repeat it; main thread only. */
    private val busyFavourites = mutableSetOf<String>()
    private val busyCalendar = mutableSetOf<String>()

    fun isEventFavourited(id: String): Boolean = _favourites.value.any { it.id == id }

    fun isEventInCalendar(id: String): Boolean = _eventsInCalendar.value.any { it.id == id }

    /** Returns whether the event was saved. */
    suspend fun saveToFavorites(event: EventInfo, onError: (AlertMessage) -> Unit): Boolean =
        once(busyFavourites, event.id) {
            attempt(AlertMessage.AddFavoritesFail, onError) {
                repository.saveToFavorites(event)
                _favourites.update { it + event }
            }
        }

    /** Returns whether the event was removed. */
    suspend fun deleteFromFavorites(event: EventInfo, onError: (AlertMessage) -> Unit): Boolean =
        attempt(AlertMessage.DeleteFavoritesFail, onError) {
            repository.deleteFromFavorites(event)
            _favourites.update { favourites -> favourites.filterNot { it.id == event.id } }
        }

    /** The card's favourite button: removes [event] from favourites when it is one, else adds it. */
    suspend fun toggleFavourite(event: EventInfo, onError: (AlertMessage) -> Unit) {
        if (isEventFavourited(event.id)) deleteFromFavorites(event, onError) else saveToFavorites(event, onError)
    }

    /** The card's calendar button: removes [event] from the calendar when it's there, else [saveToCalendar]s it. */
    suspend fun toggleCalendar(event: EventInfo, onError: (AlertMessage) -> Unit): CalendarToggleResult {
        if (isEventInCalendar(event.id)) {
            return if (deleteFromCalendar(event, onError)) CalendarToggleResult.Removed else CalendarToggleResult.Unchanged
        }
        return when (saveToCalendar(event, onError)) {
            SaveToCalendarResult.NeedsDate -> CalendarToggleResult.NeedsDate
            SaveToCalendarResult.Saved -> CalendarToggleResult.Added
            SaveToCalendarResult.NotSaved -> CalendarToggleResult.Unchanged
        }
    }

    /**
     * The calendar button when [event] isn't in the calendar: an event with several dates needs a date
     * picked first; otherwise its first upcoming date is added. With no upcoming date nothing is added.
     */
    suspend fun saveToCalendar(event: EventInfo, onError: (AlertMessage) -> Unit): SaveToCalendarResult {
        if (event.dates.size > 1) return SaveToCalendarResult.NeedsDate
        val date = event.dates.firstValidDate(clock) ?: return SaveToCalendarResult.NotSaved
        return if (addToCalendar(event, date, onError)) SaveToCalendarResult.Saved else SaveToCalendarResult.NotSaved
    }

    /** Adds [event] at [date] to the device calendar and records it. Returns whether it was added. */
    suspend fun addToCalendar(event: EventInfo, date: LocalDateTime, onError: (AlertMessage) -> Unit): Boolean =
        once(busyCalendar, event.id) {
            attemptCalendar(AlertMessage.AddCalendarFail, onError) {
                calendarManager.save(event, date)
                repository.didSaveToCalendar(event)
                _eventsInCalendar.value = repository.retrieveSavedToCalendar()
            }
        }

    /** Removes [event] from the device calendar and its record. Returns whether it was removed. */
    suspend fun deleteFromCalendar(event: EventInfo, onError: (AlertMessage) -> Unit): Boolean =
        attemptCalendar(AlertMessage.DeleteCalendarFail, onError) {
            if (calendarManager.remove(event)) repository.didDeleteFromCalendar(event)
            _eventsInCalendar.value = repository.retrieveSavedToCalendar()
        }

    /** The user deleted [event] in the calendar app: drops its record. Returns whether that worked. */
    suspend fun calendarEventWasDeleted(event: EventInfo, onError: (AlertMessage) -> Unit): Boolean =
        attempt(AlertMessage.DeleteCalendarFail, onError) {
            repository.didDeleteFromCalendar(event)
            _eventsInCalendar.update { events -> events.filterNot { it.id == event.id } }
        }

    /**
     * Loads the saved favourites and calendar events, and deletes stored ones that are no longer in
     * [events], from storage and from memory. With an empty feed nothing is deleted or loaded, and
     * unreadable lists load as empty.
     */
    suspend fun setUp(events: List<EventInfo>) {
        val favourites = loadOrEmpty { repository.retrieveFavorites() }
        val calendar = loadOrEmpty { repository.retrieveSavedToCalendar() }
        if (events.isEmpty()) return
        val feedIds = events.mapTo(HashSet()) { it.id }
        ignoringFailure { repository.deleteFromFavorites(favourites.map { it.id }.filterNot { it in feedIds }) }
        ignoringFailure { repository.didDeleteFromCalendar(calendar.map { it.id }.filterNot { it in feedIds }) }
        _eventsInCalendar.value = calendar.filter { it.id in feedIds }
        _favourites.value = favourites.filter { it.id in feedIds }
    }

    /** Runs [action] unless one for [id] is already running; a repeat returns false and reports nothing. */
    private suspend fun once(busy: MutableSet<String>, id: String, action: suspend () -> Boolean): Boolean {
        if (!busy.add(id)) return false
        return try {
            action()
        } finally {
            busy.remove(id)
        }
    }

    private suspend fun attempt(failure: AlertMessage, onError: (AlertMessage) -> Unit, action: suspend () -> Unit): Boolean =
        try {
            action()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onError(failure)
            false
        }

    /** As iOS: denied access has its own message, any other failure gets [failure]. */
    private suspend fun attemptCalendar(failure: AlertMessage, onError: (AlertMessage) -> Unit, action: suspend () -> Unit): Boolean =
        try {
            action()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: CalendarError.AccessDenied) {
            onError(AlertMessage.CalendarDenied)
            false
        } catch (_: Exception) {
            onError(failure)
            false
        }

    /** iOS loads saved events with `try?`: an unreadable list counts as empty. */
    private suspend fun loadOrEmpty(load: suspend () -> List<EventInfo>): List<EventInfo> = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    /** iOS cleans up stale entries with `try?`: a failed clean-up is retried on the next set-up. */
    private suspend fun ignoringFailure(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}

/** What [ActionsManager.saveToCalendar] did. */
enum class SaveToCalendarResult { NeedsDate, Saved, NotSaved }

/** What [ActionsManager.toggleCalendar] did; [NeedsDate] means the caller asks for a date first. */
enum class CalendarToggleResult { Removed, Added, NeedsDate, Unchanged }

/** The [ActionsManager] for the feed the current screen shows; the Festivals tab provides its own. */
val LocalActionsManager = staticCompositionLocalOf<ActionsManager> { error("No ActionsManager provided") }
