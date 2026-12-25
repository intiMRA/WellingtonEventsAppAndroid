package nz.wellingtonevents.app.events.details

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.calendar.CalendarError
import nz.wellingtonevents.app.location.GeocodingError
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.testing.CalendarFailure
import nz.wellingtonevents.app.testing.FakeCalendarManager
import nz.wellingtonevents.app.testing.FakeEventsRepository
import nz.wellingtonevents.app.testing.FakeVenueGeocoder
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.MainDispatcherRule
import nz.wellingtonevents.app.testing.Tomorrow
import nz.wellingtonevents.app.testing.calendarEntry
import nz.wellingtonevents.app.testing.testEvent
import nz.wellingtonevents.app.utils.StartProximity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

/**
 * Port of iOS `EventDetailsViewModelTests`, plus the timing, description and calendar flows. iOS's
 * `generateSnapshotSetsImage` has no counterpart: the map renders live from the location.
 */
class EventDetailsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeEventsRepository()
    private val calendarManager = FakeCalendarManager()
    private val actionsManager = ActionsManager(repository, calendarManager, FixedClock)
    private val geocoder = FakeVenueGeocoder()
    private val now = LocalDateTime.now(FixedClock)

    /** iOS `makeEvent`: coordinates only when both are given. */
    private fun makeEvent(
        lat: Double? = null,
        long: Double? = null,
        venue: String = "Test Venue, Wellington",
        dates: List<LocalDateTime> = listOf(Tomorrow),
        description: String = "A test event description",
    ): EventInfo = testEvent(
        id = "event-1",
        venue = venue,
        dates = dates,
        location = if (lat != null && long != null) Location(lat, long) else null,
    ).copy(description = description, url = "https://example.com/event")

    private fun viewModel(event: EventInfo = makeEvent()) = EventDetailsViewModel(
        event = event,
        actionsManager = actionsManager,
        calendarManager = calendarManager,
        geocoder = geocoder,
        clock = FixedClock,
    )

    private val EventDetailsViewModel.route get() = uiState.value.route

    @Test
    fun locationComesFromTheCoordinates() = runTest(main.testDispatcher) {
        val viewModel = viewModel(makeEvent(lat = -41.29, long = 174.78))
        advanceUntilIdle()

        assertEquals(Location(-41.29, 174.78), viewModel.uiState.value.location)
        assertTrue(geocoder.queries.isEmpty())
    }

    @Test
    fun venueIsGeocodedWithoutCoordinates() = runTest(main.testDispatcher) {
        geocoder.result = Result.success(Location(-41.2865, 174.7762))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(listOf("Test Venue, Wellington"), geocoder.queries)
        assertEquals(Location(-41.2865, 174.7762), viewModel.uiState.value.location)
    }

    @Test
    fun failedGeocodingLeavesNoLocation() = runTest(main.testDispatcher) {
        geocoder.result = Result.failure(GeocodingError("offline"))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.location)
        assertFalse(viewModel.uiState.value.isLoadingLocation)
    }

    @Test
    fun geocodingTogglesTheLoadingFlag() = runTest(main.testDispatcher) {
        val answer = CompletableDeferred<Unit>()
        val slowGeocoder = FakeVenueGeocoder(Result.success(Location(-41.2865, 174.7762)), answer)
        val viewModel = EventDetailsViewModel(makeEvent(), actionsManager, calendarManager, slowGeocoder, FixedClock)
        assertFalse(viewModel.uiState.value.isLoadingLocation)

        runCurrent()
        assertTrue(viewModel.uiState.value.isLoadingLocation)

        answer.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoadingLocation)
    }

    @Test
    fun showWebPageSetsRoute() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.showWebPage()

        assertEquals(EventDetailsDestination.WebPage("https://example.com/event"), viewModel.route)
    }

    @Test
    fun showWebPageWithAnInvalidUrlShowsAMessage() = runTest(main.testDispatcher) {
        val viewModel = viewModel(makeEvent().copy(url = "not a url"))

        viewModel.showWebPage()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.OpenWebPageFailed), viewModel.route)
    }

    @Test
    fun webPageThatOpenedClearsTheRoute() = runTest(main.testDispatcher) {
        val viewModel = viewModel()
        viewModel.showWebPage()

        viewModel.webPageFinished(opened = true)

        assertNull(viewModel.route)
    }

    @Test
    fun webPageThatCouldNotOpenShowsAMessage() = runTest(main.testDispatcher) {
        val viewModel = viewModel()
        viewModel.showWebPage()

        viewModel.webPageFinished(opened = false)

        assertEquals(EventDetailsDestination.Alert(AlertMessage.OpenWebPageFailed), viewModel.route)
    }

    @Test
    fun resetRouteClearsRoute() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.showWebPage()
        assertTrue(viewModel.route != null)
        viewModel.resetRoute()
        assertNull(viewModel.route)
    }

    @Test
    fun showErrorAlertSetsAlertRoute() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.showErrorAlert(AlertMessage.AddCalendarFail)

        assertEquals(EventDetailsDestination.Alert(AlertMessage.AddCalendarFail), viewModel.route)
    }

    @Test
    fun descriptionSplitsIntoParagraphsAsOnIos() {
        val viewModel = viewModel(makeEvent(description = "First part.\nSecond part!\nNo stop\n.\nHas a . inside"))

        assertEquals(listOf("First part.", "Second part.", "No stop\n.", "Has a . inside"), viewModel.paragraphs)
    }

    @Test
    fun paragraphWithoutAStopGetsOne() {
        assertEquals(listOf("Doors open at 7pm."), viewModel(makeEvent(description = "Doors open at 7pm")).paragraphs)
    }

    @Test
    fun firstUpcomingDateIsShownWithItsTime() {
        val viewModel = viewModel(makeEvent(dates = listOf(now.minusHours(2), Tomorrow)))

        assertEquals(EventDate(Tomorrow, isAllDay = false), viewModel.eventDate)
        assertTrue(viewModel.hasMultipleDates)
        assertEquals(StartProximity.Later, viewModel.startProximity)
    }

    @Test
    fun oneMinutePastOneShowsTheDayOnly() {
        val allDay = Tomorrow.withHour(1).withMinute(1)

        assertEquals(EventDate(allDay, isAllDay = true), viewModel(makeEvent(dates = listOf(allDay))).eventDate)
    }

    @Test
    fun eventStartingInFiveMinutesIsHappeningNow() {
        val viewModel = viewModel(makeEvent(dates = listOf(now.plusMinutes(5))))

        assertEquals(StartProximity.Now, viewModel.startProximity)
        assertFalse(viewModel.hasMultipleDates)
    }

    @Test
    fun eventWithNoUpcomingDateHasNoDate() {
        val viewModel = viewModel(makeEvent(dates = listOf(now.minusDays(1))))

        assertNull(viewModel.eventDate)
        assertEquals(StartProximity.Later, viewModel.startProximity)
    }

    @Test
    fun calendarTapAddsASingleDateEvent() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.onCalendarTapped()
        advanceUntilIdle()

        assertEquals(listOf(Tomorrow), calendarManager.saved.map { it.second })
        assertEquals(EventDetailsDestination.Alert(AlertMessage.AddCalendarSuccess), viewModel.route)
    }

    @Test
    fun calendarTapOnAMultiDateEventOpensThePicker() = runTest(main.testDispatcher) {
        val viewModel = viewModel(makeEvent(dates = listOf(Tomorrow, Tomorrow.plusDays(1))))

        viewModel.onCalendarTapped()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.CalendarDates, viewModel.route)
        assertTrue(calendarManager.saved.isEmpty())
    }

    @Test
    fun pickedDateIsAdded() = runTest(main.testDispatcher) {
        val viewModel = viewModel(makeEvent(dates = listOf(Tomorrow, Tomorrow.plusDays(1))))

        viewModel.didPickCalendarDate(Tomorrow.plusDays(1))
        advanceUntilIdle()

        assertEquals(listOf(Tomorrow.plusDays(1)), calendarManager.saved.map { it.second })
        assertEquals(EventDetailsDestination.Alert(AlertMessage.AddCalendarSuccess), viewModel.route)
    }

    @Test
    fun failedAddShowsTheError() = runTest(main.testDispatcher) {
        calendarManager.failure = CalendarFailure
        val viewModel = viewModel()

        viewModel.onCalendarTapped()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.AddCalendarFail), viewModel.route)
    }

    @Test
    fun declinedPermissionShowsTheAccessMessage() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.calendarAccessDenied()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.CalendarDenied), viewModel.route)
    }

    @Test
    fun calendarTapOnAnEventInTheCalendarOpensItForEditing() = runTest(main.testDispatcher) {
        val viewModel = viewModelInCalendar()
        val entry = calendarEntry(id = 9)
        calendarManager.foundEntry = entry

        viewModel.onCalendarTapped()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.EditEvent(entry), viewModel.route)
        assertTrue(calendarManager.saved.isEmpty())
    }

    @Test
    fun editWithNoMatchingEntryDropsTheCalendarRecord() = runTest(main.testDispatcher) {
        val viewModel = viewModelInCalendar()

        viewModel.onCalendarTapped()
        advanceUntilIdle()

        assertNull(viewModel.route)
        assertTrue(actionsManager.eventsInCalendar.value.isEmpty())
        assertTrue(repository.calendar.isEmpty())
    }

    @Test
    fun failedLookupForEditShowsEditFailed() = runTest(main.testDispatcher) {
        val viewModel = viewModelInCalendar()
        calendarManager.failure = CalendarError.AccessDenied()

        viewModel.onCalendarTapped()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.EditCalendarFailed), viewModel.route)
    }

    @Test
    fun noCalendarAppShowsEditFailed() = runTest(main.testDispatcher) {
        val viewModel = editingViewModel()

        viewModel.editLaunchFailed()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.EditCalendarFailed), viewModel.route)
    }

    @Test
    fun returningBeforeTheCalendarAppOpenedChangesNothing() = runTest(main.testDispatcher) {
        val viewModel = editingViewModel()

        viewModel.onEditFinished()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.EditEvent(calendarEntry(id = 9)), viewModel.route)
    }

    @Test
    fun unchangedEventAfterEditingIsLikeCancel() = runTest(main.testDispatcher) {
        val viewModel = editingViewModel()
        calendarManager.currentEntry = calendarEntry(id = 9)

        viewModel.didLaunchEdit()
        viewModel.onEditFinished()
        advanceUntilIdle()

        assertNull(viewModel.route)
    }

    @Test
    fun changedEventAfterEditingWasSaved() = runTest(main.testDispatcher) {
        val viewModel = editingViewModel()
        calendarManager.currentEntry = calendarEntry(id = 9, title = "Renamed")

        viewModel.didLaunchEdit()
        viewModel.onEditFinished()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.EditCalendarSuccess), viewModel.route)
        assertTrue(actionsManager.isEventInCalendar("event-1"))
    }

    @Test
    fun deletedEventAfterEditingDropsItsRecord() = runTest(main.testDispatcher) {
        val viewModel = editingViewModel()
        calendarManager.currentEntry = null

        viewModel.didLaunchEdit()
        viewModel.onEditFinished()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.DeleteCalendarSuccess), viewModel.route)
        assertFalse(actionsManager.isEventInCalendar("event-1"))
        assertTrue(repository.calendar.isEmpty())
    }

    @Test
    fun failedCheckAfterEditingShowsEditFailed() = runTest(main.testDispatcher) {
        val viewModel = editingViewModel()
        calendarManager.failure = CalendarFailure

        viewModel.didLaunchEdit()
        viewModel.onEditFinished()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.EditCalendarFailed), viewModel.route)
    }

    @Test
    fun favouriteTapTogglesTheFavourite() = runTest(main.testDispatcher) {
        val viewModel = viewModel()

        viewModel.onFavouriteTapped()
        advanceUntilIdle()
        assertTrue(actionsManager.isEventFavourited("event-1"))

        viewModel.onFavouriteTapped()
        advanceUntilIdle()
        assertFalse(actionsManager.isEventFavourited("event-1"))
    }

    @Test
    fun failedFavouriteShowsTheError() = runTest(main.testDispatcher) {
        repository.failFavouriteCalls = true
        val viewModel = viewModel()

        viewModel.onFavouriteTapped()
        advanceUntilIdle()

        assertEquals(EventDetailsDestination.Alert(AlertMessage.AddFavoritesFail), viewModel.route)
    }

    private suspend fun viewModelInCalendar(): EventDetailsViewModel {
        val event = makeEvent()
        repository.calendar += event
        actionsManager.setUp(listOf(event))
        return viewModel(event)
    }

    /** A view model with entry 9 open for editing, the calendar app not yet launched. */
    private suspend fun TestScope.editingViewModel(): EventDetailsViewModel {
        val viewModel = viewModelInCalendar()
        calendarManager.foundEntry = calendarEntry(id = 9)
        viewModel.onCalendarTapped()
        advanceUntilIdle()
        return viewModel
    }
}
