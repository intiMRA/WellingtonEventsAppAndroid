package nz.wellingtonevents.app.actions

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.calendar.CalendarEditRequest
import nz.wellingtonevents.app.calendar.CalendarError
import nz.wellingtonevents.app.calendar.calendarDraft
import nz.wellingtonevents.app.testing.CalendarFailure
import nz.wellingtonevents.app.testing.FakeBurgerRepository
import nz.wellingtonevents.app.testing.FakeCalendarManager
import nz.wellingtonevents.app.testing.FavouritesFailure
import nz.wellingtonevents.app.testing.calendarEntry
import nz.wellingtonevents.app.testing.testBurger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Port of iOS `BurgerActionsManager`, plus the edit-or-insert calendar flow of the burger view models. */
class BurgerActionsManagerTest {
    private val repository = FakeBurgerRepository()
    private val calendarManager = FakeCalendarManager()
    private val manager = BurgerActionsManager(repository, calendarManager)
    private val burger = testBurger()
    private val errors = mutableListOf<AlertMessage>()

    @Test
    fun togglingAFavouriteTwiceAtOnceStoresItOnce() = runTest {
        repository.favouriteGate = CompletableDeferred()
        val first = launch { manager.toggleFavourite(burger, errors::add) }
        runCurrent()

        manager.toggleFavourite(burger, errors::add)
        repository.favouriteGate?.complete(Unit)
        first.join()

        assertEquals(listOf(burger), repository.favourites)
    }

    @Test
    fun toggleFavouriteAddsThenRemoves() = runTest {
        manager.toggleFavourite(burger, errors::add)
        assertEquals(listOf(burger), manager.favourites.value)
        assertEquals(listOf(burger), repository.favourites)

        manager.toggleFavourite(burger, errors::add)
        assertEquals(emptyList<Any>(), manager.favourites.value)
        assertEquals(emptyList<Any>(), repository.favourites)
        assertEquals(emptyList<AlertMessage>(), errors)
    }

    @Test
    fun failedFavouriteReportsTheIosMessageAndKeepsTheState() = runTest {
        repository.favouritesFailure = FavouritesFailure

        manager.toggleFavourite(burger, errors::add)

        assertEquals(listOf(AlertMessage.AddFavoritesFail), errors)
        assertEquals(emptyList<Any>(), manager.favourites.value)
    }

    @Test
    fun failedUnfavouriteReportsTheDeleteMessage() = runTest {
        manager.toggleFavourite(burger, errors::add)
        repository.favouritesFailure = FavouritesFailure

        manager.toggleFavourite(burger, errors::add)

        assertEquals(listOf(AlertMessage.DeleteFavoritesFail), errors)
        assertEquals(listOf(burger), manager.favourites.value)
    }

    @Test
    fun loadFavouritesReadsTheStoreAndKeepsThemWhenItFails() = runTest {
        repository.favourites += burger
        manager.loadFavourites()
        assertEquals(listOf(burger), manager.favourites.value)

        repository.favouritesFailure = FavouritesFailure
        manager.loadFavourites()
        assertEquals(listOf(burger), manager.favourites.value)
    }

    @Test
    fun refreshCalendarUpdatesOnlyTheSearchedBurgers() = runTest {
        val other = testBurger(id = "other")
        calendarManager.burgerEntries[other.id] = calendarEntry()
        manager.refreshCalendar(listOf(other))

        calendarManager.burgerEntries[burger.id] = calendarEntry()
        calendarManager.burgerEntries.remove(other.id)
        manager.refreshCalendar(listOf(burger))

        assertEquals(setOf(other.id, burger.id), manager.burgersInCalendar.value)
    }

    @Test
    fun refreshCalendarWithoutAccessCountsAsNotInTheCalendar() = runTest {
        calendarManager.burgerEntries[burger.id] = calendarEntry()
        manager.refreshCalendar(listOf(burger))

        calendarManager.failure = CalendarError.AccessDenied()
        manager.refreshCalendar(listOf(burger))

        assertEquals(emptySet<String>(), manager.burgersInCalendar.value)
    }

    @Test
    fun editRequestIsTheFoundEventElseANewOne() = runTest {
        assertEquals(CalendarEditRequest.Insert(burger.calendarDraft()), manager.calendarEditRequest(burger))

        val entry = calendarEntry(title = burger.name)
        calendarManager.burgerEntries[burger.id] = entry
        assertEquals(CalendarEditRequest.Edit(entry), manager.calendarEditRequest(burger))
    }

    @Test
    fun editRequestWithoutAccessIsANewEvent() = runTest {
        calendarManager.burgerEntries[burger.id] = calendarEntry()
        calendarManager.failure = CalendarError.AccessDenied()

        assertEquals(CalendarEditRequest.Insert(burger.calendarDraft()), manager.calendarEditRequest(burger))
    }

    @Test
    fun editedEventIsSaved() = runTest {
        val entry = calendarEntry(title = burger.name)
        calendarManager.currentEntry = entry.copy(location = "Elsewhere")

        val message = manager.calendarEditFinished(burger, CalendarEditRequest.Edit(entry))

        assertEquals(AlertMessage.EditCalendarSuccess, message)
        assertEquals(setOf(burger.id), manager.burgersInCalendar.value)
    }

    @Test
    fun untouchedEventIsCancelledAndStaysInTheCalendar() = runTest {
        val entry = calendarEntry(title = burger.name)
        calendarManager.currentEntry = entry

        assertNull(manager.calendarEditFinished(burger, CalendarEditRequest.Edit(entry)))
        assertEquals(setOf(burger.id), manager.burgersInCalendar.value)
    }

    @Test
    fun deletedEventLeavesTheCalendar() = runTest {
        calendarManager.burgerEntries[burger.id] = calendarEntry()
        manager.refreshCalendar(listOf(burger))
        calendarManager.currentEntry = null

        val message = manager.calendarEditFinished(burger, CalendarEditRequest.Edit(calendarEntry()))

        assertEquals(AlertMessage.DeleteCalendarSuccess, message)
        assertEquals(emptySet<String>(), manager.burgersInCalendar.value)
    }

    @Test
    fun unreadableEditedEventShowsTheEditError() = runTest {
        calendarManager.failure = CalendarFailure

        assertEquals(AlertMessage.EditCalendarFailed, manager.calendarEditFinished(burger, CalendarEditRequest.Edit(calendarEntry())))
    }

    @Test
    fun insertedEventFoundOnReturnIsSaved() = runTest {
        calendarManager.burgerEntries[burger.id] = calendarEntry()

        val message = manager.calendarEditFinished(burger, CalendarEditRequest.Insert(burger.calendarDraft()))

        assertEquals(AlertMessage.EditCalendarSuccess, message)
        assertEquals(setOf(burger.id), manager.burgersInCalendar.value)
    }

    @Test
    fun insertNotFoundOnReturnWasCancelled() = runTest {
        assertNull(manager.calendarEditFinished(burger, CalendarEditRequest.Insert(burger.calendarDraft())))
        assertEquals(emptySet<String>(), manager.burgersInCalendar.value)
    }
}
