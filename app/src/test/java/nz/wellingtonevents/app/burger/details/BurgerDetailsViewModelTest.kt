package nz.wellingtonevents.app.burger.details

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.actions.BurgerActionsManager
import nz.wellingtonevents.app.actions.BurgerCalendarEdit
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.calendar.CalendarEditRequest
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.testing.FakeBurgerRepository
import nz.wellingtonevents.app.testing.FakeCalendarManager
import nz.wellingtonevents.app.testing.MainDispatcherRule
import nz.wellingtonevents.app.testing.calendarEntry
import nz.wellingtonevents.app.testing.testBurger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/**
 * Port of iOS `BurgerDetailsViewModelTests`. The map is drawn live from the burger's coordinates, so the
 * snapshot cases (image and loading flag) have no Android counterpart; the web view and alert cases are here.
 */
class BurgerDetailsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeBurgerRepository()
    private val calendarManager = FakeCalendarManager()
    private val actionsManager = BurgerActionsManager(repository, calendarManager)

    /** iOS `makeBurger`, with its defaults. */
    private val burger = testBurger(
        coordinates = Location(lat = -41.2865, long = 174.7762),
        description = "A delicious test burger",
        beerMatch = "",
    )

    private fun viewModel() = BurgerDetailsViewModel(burger, actionsManager)

    @Test
    fun showWebPageSetsRoute() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.showWebPage()

        assertEquals(BurgerDetailsDestination.WebPage("https://example.com/burger"), viewModel.route.value)
    }

    @Test
    fun showWebPageWithoutAWebUrlShowsAMessage() = runTest(main.testDispatcher) {
        val viewModel = BurgerDetailsViewModel(burger.copy(url = "not a url"), actionsManager)

        viewModel.showWebPage()

        assertEquals(BurgerDetailsDestination.Alert(AlertMessage.OpenWebPageFailed), viewModel.route.value)
    }

    @Test
    fun webPageThatCouldNotOpenShowsAMessage() = runTest(main.testDispatcher) {
        val viewModel = viewModel()
        viewModel.showWebPage()

        viewModel.webPageFinished(opened = false)

        assertEquals(BurgerDetailsDestination.Alert(AlertMessage.OpenWebPageFailed), viewModel.route.value)
    }

    @Test
    fun resetRouteClearsRoute() = runTest(main.testDispatcher) {
        val viewModel = viewModel()
        viewModel.showWebPage()
        assertEquals(BurgerDetailsDestination.WebPage("https://example.com/burger"), viewModel.route.value)

        viewModel.resetRoute()

        assertNull(viewModel.route.value)
    }

    @Test
    fun showErrorAlertSetsAlertRoute() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.showErrorAlert(AlertMessage.AddFavoritesFail)

        assertEquals(BurgerDetailsDestination.Alert(AlertMessage.AddFavoritesFail), viewModel.route.value)
    }

    @Test
    fun beerTopUpIsTheBeerMatchPriceOverTheBurger() {
        assertNull(viewModel().beerTopUp)
        assertEquals(7.0, BurgerDetailsViewModel(burger.copy(beerMatchPrice = 25.0), actionsManager).beerTopUp)
    }

    @Test
    fun openingSearchesTheCalendarForTheBurger() = runTest(main.testDispatcher) {
        calendarManager.burgerEntries[burger.id] = calendarEntry()

        viewModel()
        advanceUntilIdle()

        assertEquals(setOf(burger.id), actionsManager.burgersInCalendar.value)
    }

    @Test
    fun favouriteTogglesTheSharedFavourites() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.onFavouriteTapped()
        advanceUntilIdle()

        assertEquals(listOf(burger), actionsManager.favourites.value)
    }

    @Test
    fun deletingTheEventInTheCalendarAppShowsTheDeleteMessage() = runTest(main.testDispatcher) {
        val entry = calendarEntry(title = burger.name)
        calendarManager.burgerEntries[burger.id] = entry
        val viewModel = viewModel()
        viewModel.onCalendarTapped()
        advanceUntilIdle()
        assertEquals(BurgerDetailsDestination.EditCalendar(BurgerCalendarEdit(burger, CalendarEditRequest.Edit(entry))), viewModel.route.value)
        viewModel.didLaunchCalendar()
        calendarManager.currentEntry = null

        viewModel.onCalendarEditorClosed()
        advanceUntilIdle()

        assertEquals(BurgerDetailsDestination.Alert(AlertMessage.DeleteCalendarSuccess), viewModel.route.value)
        assertEquals(emptySet<String>(), actionsManager.burgersInCalendar.value)
    }
}
