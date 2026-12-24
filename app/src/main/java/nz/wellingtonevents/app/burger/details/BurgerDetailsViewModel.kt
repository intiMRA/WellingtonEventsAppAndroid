package nz.wellingtonevents.app.burger.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.actions.BurgerActionsManager
import nz.wellingtonevents.app.actions.BurgerCalendarEdit
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.utils.shareableUrl

sealed interface BurgerDetailsDestination {
    data class WebPage(val url: String) : BurgerDetailsDestination

    /** A snackbar message; the screen calls [BurgerDetailsViewModel.resetRoute] once it has been shown. */
    data class Alert(val message: AlertMessage) : BurgerDetailsDestination

    data class EditCalendar(val edit: BurgerCalendarEdit) : BurgerDetailsDestination
}

/** Port of iOS `BurgerDetailsViewModel`. The map shows the burger's coordinates, so there is nothing to look up. */
class BurgerDetailsViewModel(
    val burger: BurgerModel,
    private val actionsManager: BurgerActionsManager,
) : ViewModel() {
    private val _route = MutableStateFlow<BurgerDetailsDestination?>(null)
    val route: StateFlow<BurgerDetailsDestination?> = _route.asStateFlow()

    /** What adding the matched beer costs on top of the burger, when the feed prices it. */
    val beerTopUp: Double? = burger.beerMatchPrice?.minus(burger.price)

    init {
        viewModelScope.launch { actionsManager.refreshCalendar(listOf(burger)) }
    }

    fun onFavouriteTapped() {
        viewModelScope.launch { actionsManager.toggleFavourite(burger, ::showErrorAlert) }
    }

    /** iOS `presentEditCalendar`: opens the calendar app on the burger's event, or on a new one. */
    fun onCalendarTapped() {
        viewModelScope.launch {
            _route.value = BurgerDetailsDestination.EditCalendar(BurgerCalendarEdit(burger, actionsManager.calendarEditRequest(burger)))
        }
    }

    fun didLaunchCalendar() {
        val current = _route.value as? BurgerDetailsDestination.EditCalendar ?: return
        _route.value = current.copy(edit = current.edit.copy(launched = true))
    }

    fun calendarLaunchFailed() = showErrorAlert(AlertMessage.EditCalendarFailed)

    /** Back from the calendar app: searches again and shows what changed. */
    fun onCalendarEditorClosed() {
        val edit = (_route.value as? BurgerDetailsDestination.EditCalendar)?.edit ?: return
        if (!edit.launched) return
        viewModelScope.launch {
            _route.value = actionsManager.calendarEditFinished(edit.burger, edit.request)?.let { BurgerDetailsDestination.Alert(it) }
        }
    }

    /** iOS `showWebView`; a burger whose URL isn't a web URL shows the couldn't-open message. */
    fun showWebPage() {
        val url = shareableUrl(burger.url) ?: return showErrorAlert(AlertMessage.OpenWebPageFailed)
        _route.value = BurgerDetailsDestination.WebPage(url)
    }

    /** The page opened, or no installed app could open it. */
    fun webPageFinished(opened: Boolean) = if (opened) resetRoute() else showErrorAlert(AlertMessage.OpenWebPageFailed)

    fun showErrorAlert(message: AlertMessage) {
        _route.value = BurgerDetailsDestination.Alert(message)
    }

    fun resetRoute() {
        _route.value = null
    }
}
