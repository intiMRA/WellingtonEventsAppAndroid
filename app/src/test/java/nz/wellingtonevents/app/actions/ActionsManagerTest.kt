package nz.wellingtonevents.app.actions

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.calendar.CalendarError
import nz.wellingtonevents.app.testing.CalendarFailure
import nz.wellingtonevents.app.testing.FakeCalendarManager
import nz.wellingtonevents.app.testing.FakeEventsRepository
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.Tomorrow
import nz.wellingtonevents.app.testing.testEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port of iOS `ActionsManagerTests`, plus the calendar actions. */
class ActionsManagerTest {
    private val repository = FakeEventsRepository()
    private val calendarManager = FakeCalendarManager()
    private val manager = ActionsManager(repository, calendarManager, FixedClock)
    private var reportedError: AlertMessage? = null
    private val onError: (AlertMessage) -> Unit = { reportedError = it }

    @Test
    fun setUpDeletesSavedEventsThatLeftTheFeed() = runTest {
        val kept = testEvent("kept")
        val gone = testEvent("gone")
        repository.favourites += listOf(kept, gone)
        repository.calendar += gone

        manager.setUp(listOf(kept))

        assertEquals(listOf(listOf("gone")), repository.deletedFavouriteIds)
        assertEquals(listOf(listOf("gone")), repository.deletedCalendarIds)
    }

    @Test
    fun setUpDropsEventsThatLeftTheFeedFromMemory() = runTest {
        val kept = testEvent("kept")
        val gone = testEvent("gone")
        repository.favourites += listOf(kept, gone)
        repository.calendar += listOf(kept, gone)

        manager.setUp(listOf(kept))

        assertTrue(manager.isEventFavourited("kept"))
        assertFalse(manager.isEventFavourited("gone"))
        assertTrue(manager.isEventInCalendar("kept"))
        assertFalse(manager.isEventInCalendar("gone"))
    }

    @Test
    fun setUpLoadsFavouritesAndCalendarState() = runTest {
        val favourite = testEvent("favourite")
        val inCalendar = testEvent("in-calendar")
        repository.favourites += favourite
        repository.calendar += inCalendar

        manager.setUp(listOf(favourite, inCalendar))

        assertTrue(manager.isEventFavourited("favourite"))
        assertTrue(manager.isEventInCalendar("in-calendar"))
        assertFalse(manager.isEventFavourited("in-calendar"))
    }

    @Test
    fun setUpWithEmptyFeedKeepsSavedEvents() = runTest {
        repository.favourites += testEvent("saved")
        repository.calendar += testEvent("saved")

        manager.setUp(emptyList())

        assertEquals(emptyList<List<String>>(), repository.deletedFavouriteIds)
        assertEquals(emptyList<List<String>>(), repository.deletedCalendarIds)
    }

    @Test
    fun savingFavouriteUpdatesStateWithoutError() = runTest {
        val saved = manager.saveToFavorites(testEvent("1"), onError)

        assertTrue(saved)
        assertTrue(manager.isEventFavourited("1"))
        assertEquals(listOf("1"), repository.favourites.map { it.id })
        assertNull(reportedError)
    }

    @Test
    fun failedFavouriteSaveReportsErrorAndLeavesStateUnchanged() = runTest {
        repository.failFavouriteCalls = true

        val saved = manager.saveToFavorites(testEvent("1"), onError)

        assertFalse(saved)
        assertFalse(manager.isEventFavourited("1"))
        assertEquals(AlertMessage.AddFavoritesFail, reportedError)
    }

    @Test
    fun deletingFavouriteRemovesIt() = runTest {
        val event = testEvent("1")
        repository.favourites += event
        manager.setUp(listOf(event))

        val deleted = manager.deleteFromFavorites(event, onError)

        assertTrue(deleted)
        assertFalse(manager.isEventFavourited("1"))
        assertEquals(emptyList<String>(), repository.favourites.map { it.id })
    }

    @Test
    fun failedFavouriteDeleteReportsErrorAndKeepsIt() = runTest {
        val event = testEvent("1")
        repository.favourites += event
        manager.setUp(listOf(event))
        repository.failFavouriteCalls = true

        val deleted = manager.deleteFromFavorites(event, onError)

        assertFalse(deleted)
        assertTrue(manager.isEventFavourited("1"))
        assertEquals(AlertMessage.DeleteFavoritesFail, reportedError)
    }

    @Test
    fun savingSingleDateEventAddsItsDateAndRecordsIt() = runTest {
        val event = testEvent("1")

        val result = manager.saveToCalendar(event, onError)

        assertEquals(SaveToCalendarResult.Saved, result)
        assertEquals(listOf(event to Tomorrow), calendarManager.saved)
        assertEquals(listOf("1"), repository.calendar.map { it.id })
        assertTrue(manager.isEventInCalendar("1"))
        assertNull(reportedError)
    }

    @Test
    fun savingAFavouriteTwiceAtOnceSavesOnce() = runTest {
        val event = testEvent("1")
        repository.favouriteGate = CompletableDeferred()
        val first = async { manager.saveToFavorites(event) {} }
        runCurrent()

        assertFalse(manager.saveToFavorites(event) {})
        repository.favouriteGate?.complete(Unit)

        assertTrue(first.await())
        assertEquals(listOf(event), repository.favourites)
    }

    @Test
    fun addingToCalendarTwiceAtOnceSavesOnce() = runTest {
        val event = testEvent("1")
        calendarManager.saveGate = CompletableDeferred()
        val first = async { manager.addToCalendar(event, Tomorrow) {} }
        runCurrent()

        assertFalse(manager.addToCalendar(event, Tomorrow) {})
        calendarManager.saveGate?.complete(Unit)

        assertTrue(first.await())
        assertEquals(1, calendarManager.saved.size)
    }

    @Test
    fun savingMultiDateEventNeedsADate() = runTest {
        val result = manager.saveToCalendar(testEvent("1", dates = listOf(Tomorrow, Tomorrow.plusDays(1))), onError)

        assertEquals(SaveToCalendarResult.NeedsDate, result)
        assertTrue(calendarManager.saved.isEmpty())
    }

    @Test
    fun savingEventWithNoUpcomingDateAddsNothing() = runTest {
        val result = manager.saveToCalendar(testEvent("1", dates = listOf(Tomorrow.minusDays(3))), onError)

        assertEquals(SaveToCalendarResult.NotSaved, result)
        assertTrue(calendarManager.saved.isEmpty())
        assertNull(reportedError)
    }

    @Test
    fun deniedCalendarAccessHasItsOwnMessage() = runTest {
        calendarManager.failure = CalendarError.AccessDenied()

        val added = manager.addToCalendar(testEvent("1"), Tomorrow, onError)

        assertFalse(added)
        assertFalse(manager.isEventInCalendar("1"))
        assertEquals(AlertMessage.CalendarDenied, reportedError)
    }

    @Test
    fun failedCalendarAddReportsError() = runTest {
        calendarManager.failure = CalendarFailure

        assertFalse(manager.addToCalendar(testEvent("1"), Tomorrow, onError))
        assertEquals(AlertMessage.AddCalendarFail, reportedError)
        assertTrue(repository.calendar.isEmpty())
    }

    @Test
    fun deletingFromCalendarRemovesTheEntryAndRecord() = runTest {
        val event = testEvent("1")
        repository.calendar += event
        manager.setUp(listOf(event))

        val deleted = manager.deleteFromCalendar(event, onError)

        assertTrue(deleted)
        assertEquals(listOf(event), calendarManager.removed)
        assertFalse(manager.isEventInCalendar("1"))
        assertTrue(repository.calendar.isEmpty())
    }

    @Test
    fun deletingWhenTheCalendarCantBeSearchedKeepsTheRecord() = runTest {
        val event = testEvent("1")
        repository.calendar += event
        manager.setUp(listOf(event))
        calendarManager.canSearch = false

        assertTrue(manager.deleteFromCalendar(event, onError))
        assertTrue(manager.isEventInCalendar("1"))
    }

    @Test
    fun failedCalendarDeleteReportsError() = runTest {
        val event = testEvent("1")
        repository.calendar += event
        manager.setUp(listOf(event))
        calendarManager.failure = CalendarFailure

        assertFalse(manager.deleteFromCalendar(event, onError))
        assertEquals(AlertMessage.DeleteCalendarFail, reportedError)
        assertTrue(manager.isEventInCalendar("1"))
    }

    @Test
    fun deniedCalendarDeleteHasTheAccessMessage() = runTest {
        calendarManager.failure = CalendarError.AccessDenied()

        assertFalse(manager.deleteFromCalendar(testEvent("1"), onError))
        assertEquals(AlertMessage.CalendarDenied, reportedError)
    }

    @Test
    fun eventDeletedInTheCalendarAppDropsItsRecord() = runTest {
        val event = testEvent("1")
        repository.calendar += event
        manager.setUp(listOf(event))

        assertTrue(manager.calendarEventWasDeleted(event, onError))
        assertFalse(manager.isEventInCalendar("1"))
        assertTrue(repository.calendar.isEmpty())
    }

    @Test
    fun toggleFavouriteAddsThenRemoves() = runTest {
        val event = testEvent("1")

        manager.toggleFavourite(event, onError)
        assertTrue(manager.isEventFavourited("1"))

        manager.toggleFavourite(event, onError)
        assertFalse(manager.isEventFavourited("1"))
        assertNull(reportedError)
    }

    @Test
    fun toggleCalendarAddsAnEventNotInTheCalendar() = runTest {
        val event = testEvent("1")

        assertEquals(CalendarToggleResult.Added, manager.toggleCalendar(event, onError))
        assertEquals(listOf(event to Tomorrow), calendarManager.saved)
    }

    @Test
    fun toggleCalendarRemovesAnEventInTheCalendar() = runTest {
        val event = testEvent("1")
        repository.calendar += event
        manager.setUp(listOf(event))

        assertEquals(CalendarToggleResult.Removed, manager.toggleCalendar(event, onError))
        assertEquals(listOf(event), calendarManager.removed)
    }

    @Test
    fun toggleCalendarAsksForADateWhenTheEventHasSeveral() = runTest {
        val event = testEvent("1", dates = listOf(Tomorrow, Tomorrow.plusDays(1)))

        assertEquals(CalendarToggleResult.NeedsDate, manager.toggleCalendar(event, onError))
        assertTrue(calendarManager.saved.isEmpty())
    }

    @Test
    fun failedCalendarToggleLeavesItUnchangedAndReportsTheError() = runTest {
        val event = testEvent("1")
        repository.calendar += event
        manager.setUp(listOf(event))
        calendarManager.failure = CalendarFailure

        assertEquals(CalendarToggleResult.Unchanged, manager.toggleCalendar(event, onError))
        assertEquals(AlertMessage.DeleteCalendarFail, reportedError)
    }
}
