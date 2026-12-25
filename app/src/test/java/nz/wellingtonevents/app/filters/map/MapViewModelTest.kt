package nz.wellingtonevents.app.filters.map

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.filters.ChipTitle
import nz.wellingtonevents.app.filters.DatesSelection
import nz.wellingtonevents.app.filters.FilterChipModel
import nz.wellingtonevents.app.filters.FilterId
import nz.wellingtonevents.app.filters.QuickDateType
import nz.wellingtonevents.app.filters.SEARCH_DEBOUNCE
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsResponse
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.testing.FakeCalendarManager
import nz.wellingtonevents.app.testing.FakeEventsRepository
import nz.wellingtonevents.app.testing.FakeLocationProvider
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.LatitudeKmCalculator
import nz.wellingtonevents.app.testing.MainDispatcherRule
import nz.wellingtonevents.app.testing.MutableClock
import nz.wellingtonevents.app.testing.Tomorrow
import nz.wellingtonevents.app.testing.testEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

/** iOS has no `MapViewModel` tests; these cover its fetch, grouping, filters and card actions. */
class MapViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeEventsRepository()
    private val locationProvider = FakeLocationProvider()
    private val calendarManager = FakeCalendarManager()
    private val actionsManager = ActionsManager(repository, calendarManager, FixedClock)

    private val today: LocalDateTime = LocalDate.now(FixedClock).atTime(18, 0)
    private val tePapa = Location(lat = -41.2905, long = 174.7821)
    private val cubaStreet = Location(lat = -41.2950, long = 174.7745)

    private fun viewModel() = MapViewModel(
        repository = repository,
        actionsManager = actionsManager,
        locationProvider = locationProvider,
        distanceCalculator = LatitudeKmCalculator,
        clock = FixedClock,
    )

    private fun TestScope.loadedViewModel(vararg events: EventInfo): MapViewModel {
        repository.response = EventsResponse(events.toList(), filters = null)
        return viewModel().also { advanceUntilIdle() }
    }

    private fun MapViewModel.pinnedIds(): List<List<String>> = uiState.value.pins.map { pin -> pin.events.map { it.id } }

    @Test
    fun startsOnTodaysEvents() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("today", dates = listOf(today), location = tePapa),
            testEvent("tomorrow", dates = listOf(Tomorrow), location = cubaStreet),
        )

        assertEquals(listOf(listOf("today")), viewModel.pinnedIds())
        assertEquals(
            FilterChipModel(FilterId.Date, ChipTitle.QuickDate(QuickDateType.Today), isSelected = true, hasOptions = true),
            viewModel.uiState.value.chips.first(),
        )
    }

    @Test
    fun loadsUntilTheFetchFinishes() = runTest(main.testDispatcher) {
        repository.response = EventsResponse(listOf(testEvent("1", dates = listOf(today))), filters = null)
        val viewModel = viewModel()

        assertTrue(viewModel.uiState.value.isLoading)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun eventsAtTheSameLocationShareAPinInFeedOrder() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("late", dates = listOf(today.plusHours(2)), location = tePapa),
            testEvent("cuba", dates = listOf(today.plusHours(1)), location = cubaStreet),
            testEvent("early", dates = listOf(today), location = tePapa),
        )

        assertEquals(listOf(listOf("early", "late"), listOf("cuba")), viewModel.pinnedIds())
        val group = viewModel.uiState.value.pins.first()
        assertEquals(tePapa, group.location)
        assertFalse(group.isOneEvent)
        assertTrue(viewModel.uiState.value.pins.last().isOneEvent)
    }

    @Test
    fun eventsWithoutALocationOrADateAreNotPinned() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("pinned", dates = listOf(today), location = tePapa),
            testEvent("no-location", dates = listOf(today), location = null),
            testEvent("no-date", dates = emptyList(), location = cubaStreet),
        )
        viewModel.clearFilters(listOf(FilterId.Date))

        assertEquals(listOf(listOf("pinned")), viewModel.pinnedIds())
    }

    @Test
    fun failedFetchLeavesTheMapEmptyAndOffersARetry() = runTest(main.testDispatcher) {
        repository.fetchFails = true
        val viewModel = viewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.pins.isEmpty())
        assertEquals(MapDestination.Alert(AlertMessage.RefreshFailed), viewModel.uiState.value.route)
    }

    @Test
    fun retryAfterAFailedFetchPinsTheEvents() = runTest(main.testDispatcher) {
        repository.fetchFails = true
        val viewModel = viewModel()
        advanceUntilIdle()
        repository.fetchFails = false
        repository.response = EventsResponse(listOf(testEvent("1", dates = listOf(today), location = tePapa)), filters = null)

        viewModel.retry()
        advanceUntilIdle()

        assertEquals(listOf(listOf("1")), viewModel.pinnedIds())
    }

    @Test
    fun comingBackWithTodaysCacheDoesNotRefetch() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(today), location = tePapa))
        repository.cacheIsToday = true

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(1, repository.fetchCount)
    }

    @Test
    fun comingBackOnALaterDayRefetchesEvenWhenAnotherScreenRefreshedTheCache() = runTest(main.testDispatcher) {
        val clock = MutableClock()
        val viewModel = MapViewModel(repository, actionsManager, locationProvider, LatitudeKmCalculator, clock)
        advanceUntilIdle()
        repository.cacheIsToday = true
        clock.advanceBy(Duration.ofDays(1))

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(2, repository.fetchCount)
    }

    @Test
    fun loadingThePinsLoadsTheSavedFavourites() = runTest(main.testDispatcher) {
        val event = testEvent("1", dates = listOf(today), location = tePapa)
        repository.favourites += event

        loadedViewModel(event)

        assertTrue(actionsManager.isEventFavourited("1"))
    }

    @Test
    fun comingBackWithAStaleCacheRefetches() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(today), location = tePapa))

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(2, repository.fetchCount)
    }

    @Test
    fun searchTextIsRestoredFromSavedStateAndApplied() = runTest(main.testDispatcher) {
        repository.response = EventsResponse(
            listOf(
                testEvent("1", name = "Jazz Night", dates = listOf(today), location = tePapa),
                testEvent("2", name = "Rock Show", dates = listOf(today), location = cubaStreet),
            ),
            filters = null,
        )
        val savedState = SavedStateHandle()
        MapViewModel(repository, actionsManager, locationProvider, LatitudeKmCalculator, FixedClock, savedState).onSearchTextChanged("Jazz")

        val restored = MapViewModel(repository, actionsManager, locationProvider, LatitudeKmCalculator, FixedClock, savedState)
        advanceUntilIdle()

        assertEquals("Jazz", restored.uiState.value.searchText)
        assertEquals(listOf(listOf("1")), restored.pinnedIds())
    }

    @Test
    fun failedRefetchLeavesAnOpenSheetAlone() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(today), location = tePapa))
        viewModel.onChipTapped(FilterId.Date)
        val sheet = viewModel.uiState.value.route
        assertTrue(sheet is MapDestination.Dates)
        repository.fetchFails = true

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(sheet, viewModel.uiState.value.route)
    }

    @Test
    fun locationAccessDeniedPointsToSettings() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel()

        viewModel.locationAccessDenied()

        assertEquals(MapDestination.Alert(AlertMessage.LocationDenied), viewModel.uiState.value.route)
    }

    @Test
    fun comingBackAfterAFailedFetchRefetchesAndKeepsTheFilters() = runTest(main.testDispatcher) {
        repository.fetchFails = true
        val viewModel = loadedViewModel()
        viewModel.clearFilters(listOf(FilterId.Date))
        repository.fetchFails = false
        repository.response = EventsResponse(listOf(testEvent("1", dates = listOf(Tomorrow), location = tePapa)), filters = null)
        repository.cacheIsToday = true

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(listOf(listOf("1")), viewModel.pinnedIds())
        assertEquals(2, repository.fetchCount)
    }

    @Test
    fun clearingDatesClearsTheQuickDate() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("today", dates = listOf(today), location = tePapa),
            testEvent("tomorrow", dates = listOf(Tomorrow), location = cubaStreet),
        )

        viewModel.clearFilters(listOf(FilterId.Date))

        assertEquals(listOf(listOf("today"), listOf("tomorrow")), viewModel.pinnedIds())
        assertTrue(viewModel.uiState.value.selectedFilters.isEmpty())
    }

    @Test
    fun searchNarrowsAndReordersEachPinAndHidesEmptyOnes() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("venue-match", name = "Quiz", venue = "Jazz Club", dates = listOf(today), location = tePapa),
            testEvent("name-match", name = "Jazz Night", dates = listOf(today.plusHours(1)), location = tePapa),
            testEvent("no-match", name = "Comedy", dates = listOf(today), location = cubaStreet),
        )

        viewModel.onSearchTextChanged("jazz")
        advanceTimeBy(SEARCH_DEBOUNCE.inWholeMilliseconds + 1)

        assertEquals(listOf(listOf("name-match", "venue-match")), viewModel.pinnedIds())

        viewModel.onSearchTextChanged("")
        advanceTimeBy(SEARCH_DEBOUNCE.inWholeMilliseconds + 1)

        assertEquals(listOf(listOf("venue-match", "name-match"), listOf("no-match")), viewModel.pinnedIds())
    }

    @Test
    fun selectingDatesReplacesTheQuickDate() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("today", dates = listOf(today), location = tePapa),
            testEvent("tomorrow", dates = listOf(Tomorrow), location = cubaStreet),
        )
        val tomorrow = Tomorrow.toLocalDate()

        viewModel.onChipTapped(FilterId.Date)
        assertEquals(MapDestination.Dates(DatesSelection(today.toLocalDate(), today.toLocalDate(), QuickDateType.Today)), viewModel.uiState.value.route)

        viewModel.didSelectDates(tomorrow, tomorrow, quickDate = null)

        assertNull(viewModel.uiState.value.route)
        assertEquals(listOf(listOf("tomorrow")), viewModel.pinnedIds())
    }

    @Test
    fun applyingADistanceShowsItIsLocatingUntilTheFixArrives() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(today), location = tePapa))
        locationProvider.delay = 10.seconds

        viewModel.didSelectDistance(5.0)
        runCurrent()
        assertTrue(viewModel.uiState.value.isLocating)

        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLocating)
    }

    @Test
    fun distanceAppliesFromTheUsersLocationAndShowsItsChip() = runTest(main.testDispatcher) {
        locationProvider.location = Location(lat = tePapa.lat, long = tePapa.long)
        val viewModel = loadedViewModel(
            testEvent("near", dates = listOf(today), location = tePapa),
            testEvent("far", dates = listOf(today), location = Location(lat = tePapa.lat + 10, long = tePapa.long)),
        )

        viewModel.onChipTapped(FilterId.Distance)
        assertEquals(MapDestination.Distance(0.0), viewModel.uiState.value.route)

        viewModel.didSelectDistance(5.0)
        advanceUntilIdle()

        assertEquals(listOf(listOf("near")), viewModel.pinnedIds())
        assertEquals(
            FilterChipModel(FilterId.Distance, ChipTitle.Distance(5), isSelected = true, hasOptions = true),
            viewModel.uiState.value.chips.last(),
        )
    }

    @Test
    fun distanceWithoutALocationPinsNothing() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(today), location = tePapa))

        viewModel.didSelectDistance(5.0)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.pins.isEmpty())
    }

    @Test
    fun chipsAreDatesThenDistance() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel()

        val plainDistance = FilterChipModel(FilterId.Distance, ChipTitle.Plain(R.string.distance), isSelected = false, hasOptions = true)
        assertEquals(listOf(FilterId.Date, FilterId.Distance), viewModel.uiState.value.chips.map { it.id })
        assertEquals(plainDistance, viewModel.uiState.value.chips.last())
    }

    @Test
    fun groupPinOpensItsCardsWhichFollowTheFilters() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("a", name = "Jazz", dates = listOf(today), location = tePapa),
            testEvent("b", name = "Comedy", dates = listOf(today), location = tePapa),
        )
        val pinId = viewModel.uiState.value.pins.single().id

        viewModel.didTapGroupPin(pinId)
        assertEquals(listOf("a", "b"), viewModel.uiState.value.cardsEvents?.map { it.id })

        viewModel.onSearchTextChanged("jazz")
        advanceTimeBy(SEARCH_DEBOUNCE.inWholeMilliseconds + 1)
        assertEquals(listOf("a"), viewModel.uiState.value.cardsEvents?.map { it.id })

        viewModel.onSearchTextChanged("opera")
        advanceTimeBy(SEARCH_DEBOUNCE.inWholeMilliseconds + 1)
        assertNull(viewModel.uiState.value.cardsEvents)
    }

    @Test
    fun favouritesFilterIsASnapshotAndDropsUnfavouritedEvents() = runTest(main.testDispatcher) {
        val kept = testEvent("kept", dates = listOf(today), location = tePapa)
        val dropped = testEvent("dropped", dates = listOf(today), location = cubaStreet)
        val viewModel = loadedViewModel(kept, dropped, testEvent("other", dates = listOf(today), location = tePapa))
        viewModel.onFavouriteTapped(kept)
        viewModel.onFavouriteTapped(dropped)
        advanceUntilIdle()

        viewModel.didTapFavouritesFilter()
        assertTrue(viewModel.uiState.value.isFavouritesFilterOn)
        assertEquals(listOf(listOf("kept"), listOf("dropped")), viewModel.pinnedIds())

        viewModel.onFavouriteTapped(dropped)
        advanceUntilIdle()

        assertEquals(listOf(listOf("kept")), viewModel.pinnedIds())

        viewModel.retry()
        advanceUntilIdle()

        assertEquals(listOf(listOf("kept")), viewModel.pinnedIds())
    }

    @Test
    fun calendarAddsASingleDateEventAndAsksForADateOtherwise() = runTest(main.testDispatcher) {
        val single = testEvent("single", dates = listOf(today), location = tePapa)
        val multiple = testEvent("multiple", dates = listOf(today, Tomorrow), location = cubaStreet)
        val viewModel = loadedViewModel(single, multiple)

        viewModel.onCalendarTapped(single)
        advanceUntilIdle()
        assertEquals(MapDestination.Alert(AlertMessage.AddCalendarSuccess), viewModel.uiState.value.route)
        assertEquals(listOf(single to today), calendarManager.saved)

        viewModel.onCalendarTapped(multiple)
        advanceUntilIdle()
        assertEquals(MapDestination.CalendarDates(multiple), viewModel.uiState.value.route)

        viewModel.didPickCalendarDate(multiple, Tomorrow)
        advanceUntilIdle()
        assertEquals(MapDestination.Alert(AlertMessage.AddCalendarSuccess), viewModel.uiState.value.route)
        assertEquals(multiple to Tomorrow, calendarManager.saved.last())
    }

    @Test
    fun removingFromTheCalendarSaysSo() = runTest(main.testDispatcher) {
        val event = testEvent("1", dates = listOf(today), location = tePapa)
        val viewModel = loadedViewModel(event)
        viewModel.onCalendarTapped(event)
        advanceUntilIdle()

        viewModel.onCalendarTapped(event)
        advanceUntilIdle()

        assertEquals(MapDestination.Alert(AlertMessage.DeleteCalendarSuccess), viewModel.uiState.value.route)
        assertEquals(listOf(event), calendarManager.removed)
    }

    @Test
    fun deniedCalendarAccessShowsItsMessage() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel()

        viewModel.calendarAccessDenied()

        assertEquals(MapDestination.Alert(AlertMessage.CalendarDenied), viewModel.uiState.value.route)
    }

    @Test
    fun eventLooksUpAnyPinnedEventWhateverTheFilters() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("tomorrow", dates = listOf(Tomorrow), location = tePapa))

        assertTrue(viewModel.uiState.value.pins.isEmpty())
        assertEquals("tomorrow", viewModel.event("tomorrow")?.id)
        assertNull(viewModel.event("missing"))
    }
}
