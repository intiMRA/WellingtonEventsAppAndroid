package nz.wellingtonevents.app.actions

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.burger.BurgerRepository
import nz.wellingtonevents.app.calendar.CalendarEditRequest
import nz.wellingtonevents.app.calendar.CalendarError
import nz.wellingtonevents.app.calendar.CalendarManager
import nz.wellingtonevents.app.calendar.calendarDraft
import kotlin.coroutines.cancellation.CancellationException

/**
 * Port of iOS `BurgerActionsManager`, plus the calendar state iOS keeps in each burger view model: the
 * favourites and which burgers are in the calendar, shared by the burger list and details. Calendar searches
 * that fail, access denied included, count as not in the calendar, as iOS reads them with `try?`.
 */
class BurgerActionsManager(
    private val repository: BurgerRepository,
    private val calendarManager: CalendarManager,
) {
    private val _favourites = MutableStateFlow<List<BurgerModel>>(emptyList())
    val favourites: StateFlow<List<BurgerModel>> = _favourites.asStateFlow()

    private val _burgersInCalendar = MutableStateFlow<Set<String>>(emptySet())
    val burgersInCalendar: StateFlow<Set<String>> = _burgersInCalendar.asStateFlow()

    private val busyFavourites = mutableSetOf<String>()

    fun isBurgerFavourited(id: String): Boolean = _favourites.value.any { it.id == id }

    /** iOS `loadFavourites`; an unreadable store keeps the favourites already loaded. */
    suspend fun loadFavourites() {
        try {
            _favourites.value = repository.getFavoriteBurgers()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** The favourite button: removes [burger] from favourites when it is one, else adds it. */
    suspend fun toggleFavourite(burger: BurgerModel, onError: (AlertMessage) -> Unit) {
        // A second tap while the first is still saving would store the burger twice; main thread only.
        if (!busyFavourites.add(burger.id)) return
        try {
            changeFavourite(burger, onError)
        } finally {
            busyFavourites.remove(burger.id)
        }
    }

    private suspend fun changeFavourite(burger: BurgerModel, onError: (AlertMessage) -> Unit) {
        if (isBurgerFavourited(burger.id)) {
            attempt(AlertMessage.DeleteFavoritesFail, onError) {
                repository.removeFavoriteBurger(burger)
                _favourites.update { favourites -> favourites.filterNot { it.id == burger.id } }
            }
        } else {
            attempt(AlertMessage.AddFavoritesFail, onError) {
                repository.addFavoriteBurger(burger)
                _favourites.update { it + burger }
            }
        }
    }

    /** Searches the calendar again for [burgers]; the others keep their state. */
    suspend fun refreshCalendar(burgers: List<BurgerModel>) {
        val found = calendarOrNull { calendarManager.burgersInCalendar(burgers) }.orEmpty()
        val searched = burgers.mapTo(HashSet()) { it.id }
        _burgersInCalendar.update { it - searched + found }
    }

    /** iOS `ekEvent(for:)`: edit [burger]'s calendar event when there is one, else add a new one. */
    suspend fun calendarEditRequest(burger: BurgerModel): CalendarEditRequest =
        calendarOrNull { calendarManager.findBurger(burger) }?.let { CalendarEditRequest.Edit(it) }
            ?: CalendarEditRequest.Insert(burger.calendarDraft())

    /**
     * Back from the calendar app opened for [request]: updates whether [burger] is in the calendar and returns
     * the message iOS shows for what its editor reported (saved, deleted), or null when nothing changed.
     */
    suspend fun calendarEditFinished(burger: BurgerModel, request: CalendarEditRequest): AlertMessage? {
        val inCalendar = when (request) {
            is CalendarEditRequest.Edit -> {
                val current = try {
                    calendarManager.entry(request.entry.id)
                } catch (_: CalendarError) {
                    return AlertMessage.EditCalendarFailed
                }
                if (current == request.entry) {
                    _burgersInCalendar.update { it + burger.id }
                    return null
                }
                current != null
            }
            is CalendarEditRequest.Insert -> calendarOrNull { calendarManager.findBurger(burger) } != null
        }
        _burgersInCalendar.update { if (inCalendar) it + burger.id else it - burger.id }
        return when {
            inCalendar -> AlertMessage.EditCalendarSuccess
            request is CalendarEditRequest.Edit -> AlertMessage.DeleteCalendarSuccess
            else -> null
        }
    }

    private suspend fun <T> calendarOrNull(search: suspend () -> T): T? = try {
        search()
    } catch (_: CalendarError) {
        null
    }

    private suspend fun attempt(failure: AlertMessage, onError: (AlertMessage) -> Unit, action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onError(failure)
        }
    }
}

/** The process's [BurgerActionsManager], provided to the Burger Wellington screens. */
val LocalBurgerActionsManager = staticCompositionLocalOf<BurgerActionsManager> { error("No BurgerActionsManager provided") }

/** The calendar app opened for [burger] with [request]; [launched] once it was opened. */
data class BurgerCalendarEdit(val burger: BurgerModel, val request: CalendarEditRequest, val launched: Boolean = false)
