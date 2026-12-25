package nz.wellingtonevents.app.events.list

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.filters.ChipTitle
import nz.wellingtonevents.app.filters.DatesSelection
import nz.wellingtonevents.app.filters.SEARCH_DEBOUNCE
import nz.wellingtonevents.app.filters.FilterId
import nz.wellingtonevents.app.filters.QuickDateType
import nz.wellingtonevents.app.filters.distanceKm
import nz.wellingtonevents.app.network.CachePolicy
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepositoryError
import nz.wellingtonevents.app.network.EventsResponse
import nz.wellingtonevents.app.network.Filters
import nz.wellingtonevents.app.testing.CalendarFailure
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
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

/** Port of iOS `ListViewModelFilterTests`, plus loading, search and the filter sheets. */
class ListViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeEventsRepository()
    private val locationProvider = FakeLocationProvider()
    private val calendarManager = FakeCalendarManager()
    private val actionsManager = ActionsManager(repository, calendarManager, FixedClock)

    private fun viewModel() = ListViewModel(
        repository = repository,
        actionsManager = actionsManager,
        locationProvider = locationProvider,
        distanceCalculator = LatitudeKmCalculator,
        clock = FixedClock,
    )

    private fun TestScope.loadedViewModel(
        vararg events: EventInfo,
        filters: Filters? = Filters(eventTypes = listOf("Concert"), sources = listOf("TestSource")),
    ): ListViewModel {
        repository.response = EventsResponse(events.toList(), filters)
        return viewModel().also { advanceUntilIdle() }
    }

    private val now = LocalDateTime.now(FixedClock)
    private val today = LocalDate.now(FixedClock)

    private val ListViewModel.eventIds get() = uiState.value.events.map { it.id }

    @Test
    fun firstLoadShowsLoadingForAtLeastTheMinimum() = runTest(main.testDispatcher) {
        viewModel().let { viewModel ->
            runCurrent()
            assertTrue(viewModel.uiState.value.isLoading)
            advanceTimeBy(ListViewModel.MINIMUM_LOADING_DURATION.inWholeMilliseconds - 1)
            assertTrue(viewModel.uiState.value.isLoading)
            advanceTimeBy(2)
            assertFalse(viewModel.uiState.value.isLoading)
        }
    }

    @Test
    fun firstLoadKeepsLoadingUntilASlowFetchEnds() = runTest(main.testDispatcher) {
        repository.fetchGate = CompletableDeferred()
        val viewModel = viewModel()

        advanceTimeBy(ListViewModel.MINIMUM_LOADING_DURATION.inWholeMilliseconds + 1)
        assertTrue(viewModel.uiState.value.isLoading)

        repository.fetchGate?.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun refreshWithAFilterOnKeepsFavouritesTheFilterHides() = runTest(main.testDispatcher) {
        val hidden = testEvent("2", dates = listOf(Tomorrow, Tomorrow.plusDays(1)))
        repository.favourites += hidden
        val viewModel = loadedViewModel(testEvent("1"), hidden)
        viewModel.onChipTapped(FilterId.OneOf)
        assertEquals(listOf("1"), viewModel.eventIds)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(hidden), repository.favourites)
        assertTrue(actionsManager.isEventFavourited("2"))
        assertTrue(repository.deletedFavouriteIds.all { it.isEmpty() })
    }

    @Test
    fun refreshEndsWhenTheFetchDoes() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))

        viewModel.refresh()
        runCurrent()

        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun refreshShowsTheRefreshIndicatorNotTheLoadingScreen() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        repository.fetchGate = CompletableDeferred()

        viewModel.refresh()
        runCurrent()
        assertTrue(viewModel.uiState.value.isRefreshing)
        assertFalse(viewModel.uiState.value.isLoading)

        repository.fetchGate?.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun refreshKeepsTheFiltersAndAppliesThemToTheNewEvents() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), testEvent("2", dates = listOf(Tomorrow, Tomorrow.plusDays(1))))
        viewModel.onChipTapped(FilterId.OneOf)
        assertEquals(listOf("1"), viewModel.eventIds)
        repository.response = EventsResponse(
            listOf(testEvent("3"), testEvent("4", dates = listOf(Tomorrow, Tomorrow.plusDays(1)))),
            filters = null,
        )

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.selectedFilters.size)
        assertEquals(listOf("3"), viewModel.eventIds)
    }

    @Test
    fun fetchDropsEventsWithoutDatesSortsByDateAndAddsFeedChips() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("later", dates = listOf(Tomorrow.plusDays(3))),
            testEvent("no-dates", dates = emptyList()),
            testEvent("sooner"),
        )

        assertEquals(listOf("sooner", "later"), viewModel.eventIds)
        assertTrue(FilterId.EventType in viewModel.uiState.value.displayFilters)
        assertTrue(FilterId.Source in viewModel.uiState.value.displayFilters)
    }

    @Test
    fun failedFirstLoadIsMarkedAsFailedAndStopsLoading() = runTest(main.testDispatcher) {
        repository.fetchFails = true

        val viewModel = viewModel().also { advanceUntilIdle() }

        assertEquals(emptyList<String>(), viewModel.eventIds)
        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.loadFailed)
        assertNull(viewModel.uiState.value.route)
    }

    @Test
    fun retryAfterAFailedFirstLoadShowsTheEvents() = runTest(main.testDispatcher) {
        repository.fetchFails = true
        val viewModel = viewModel().also { advanceUntilIdle() }
        repository.fetchFails = false
        repository.response = EventsResponse(listOf(testEvent("1")), filters = null)

        viewModel.setup()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loadFailed)
        assertEquals(listOf("1"), viewModel.eventIds)
    }

    @Test
    fun failedRefreshKeepsTheEventsAndOffersARetry() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), testEvent("2"))
        repository.fetchFails = true

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("1", "2"), viewModel.eventIds)
        assertFalse(viewModel.uiState.value.loadFailed)
        assertEquals(ListDestination.Alert(AlertMessage.RefreshFailed), viewModel.uiState.value.route)
    }

    @Test
    fun refetchKeepsTheSearchAndItsResults() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", name = "Jazz Night"), testEvent("2", name = "Rock Show"))
        viewModel.onSearchTextChanged("Jazz")
        advanceUntilIdle()

        viewModel.setup()
        advanceUntilIdle()

        assertEquals("Jazz", viewModel.uiState.value.searchText)
        assertEquals(listOf("1"), viewModel.eventIds)
    }

    @Test
    fun searchTextIsRestoredFromSavedStateAndApplied() = runTest(main.testDispatcher) {
        repository.response = EventsResponse(listOf(testEvent("1", name = "Jazz Night"), testEvent("2", name = "Rock Show")), filters = null)
        val savedState = SavedStateHandle()
        ListViewModel(repository, actionsManager, locationProvider, LatitudeKmCalculator, FixedClock, savedStateHandle = savedState)
            .onSearchTextChanged("Jazz")

        val restored = ListViewModel(repository, actionsManager, locationProvider, LatitudeKmCalculator, FixedClock, savedStateHandle = savedState)
        advanceUntilIdle()

        assertEquals("Jazz", restored.uiState.value.searchText)
        assertEquals(listOf("1"), restored.eventIds)
    }

    @Test
    fun searchIsNotReappliedWhenTheDebouncedTextMatchesTheLastApplied() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", name = "Jazz Night"), testEvent("2", name = "Rock Show"))
        viewModel.onSearchTextChanged("Jazz")
        advanceUntilIdle()
        val scrollRequests = viewModel.uiState.value.scrollToTopRequests

        viewModel.onSearchTextChanged("Jaz")
        viewModel.onSearchTextChanged("Jazz")
        advanceUntilIdle()

        assertEquals(scrollRequests, viewModel.uiState.value.scrollToTopRequests)
        assertEquals(listOf("1"), viewModel.eventIds)
    }

    @Test
    fun favouritingWithTheFavouritesFilterOnDoesNotAddTheEvent() = runTest(main.testDispatcher) {
        val events = arrayOf(testEvent("1"), testEvent("2"))
        repository.favourites += events[0]
        val viewModel = loadedViewModel(*events)
        viewModel.didTapFavouritesFilter()

        viewModel.onFavouriteTapped(events[1])
        advanceUntilIdle()

        assertEquals(listOf("1"), viewModel.eventIds)
    }

    @Test
    fun eventTypesFilterShowsMatchingTypes() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("1", labels = listOf("Concert")),
            testEvent("2", labels = listOf("Comedy")),
            testEvent("3", labels = listOf("Concert")),
        )

        viewModel.didSelectFilterValues(listOf("Concert"), FilterId.EventType)

        assertEquals(listOf("1", "3"), viewModel.eventIds)
    }

    @Test
    fun eventTypesFilterMultipleTypesShowsAll() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("1", labels = listOf("Concert")),
            testEvent("2", labels = listOf("Comedy")),
            testEvent("3", labels = listOf("Theatre")),
        )

        viewModel.didSelectFilterValues(listOf("Concert", "Comedy"), FilterId.EventType)

        assertEquals(listOf("1", "2"), viewModel.eventIds)
    }

    @Test
    fun sourcesFilterShowsMatchingSources() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("1", source = "Eventfinda"),
            testEvent("2", source = "Humanitix"),
            testEvent("3", source = "Eventfinda"),
        )

        viewModel.didSelectFilterValues(listOf("Eventfinda"), FilterId.Source)

        assertEquals(listOf("1", "3"), viewModel.eventIds)
    }

    @Test
    fun oneOfFilterShowsSingleDateEventsOnlyAndTogglesOff() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), testEvent("2", dates = listOf(Tomorrow, Tomorrow.plusDays(1))))

        viewModel.onChipTapped(FilterId.OneOf)
        assertEquals(listOf("1"), viewModel.eventIds)

        viewModel.onChipTapped(FilterId.OneOf)
        assertEquals(listOf("1", "2"), viewModel.eventIds)
    }

    @Test
    fun multipleDatesFilterShowsMultiDateEventsOnlyAndTogglesOff() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), testEvent("2", dates = listOf(Tomorrow, Tomorrow.plusDays(1))))

        viewModel.onChipTapped(FilterId.MultipleDates)
        assertEquals(listOf("2"), viewModel.eventIds)

        viewModel.onChipTapped(FilterId.MultipleDates)
        assertEquals(listOf("1", "2"), viewModel.eventIds)
    }

    @Test
    fun favouritesFilterShowsOnlyFavouritesAndTogglesOff() = runTest(main.testDispatcher) {
        val events = arrayOf(testEvent("1"), testEvent("2"), testEvent("3"))
        repository.favourites += listOf(events[0], events[2])
        val viewModel = loadedViewModel(*events)

        viewModel.didTapFavouritesFilter()
        assertEquals(listOf("1", "3"), viewModel.eventIds)
        assertTrue(viewModel.uiState.value.isFavouritesFilterOn)

        viewModel.didTapFavouritesFilter()
        assertEquals(listOf("1", "2", "3"), viewModel.eventIds)
    }

    @Test
    fun unfavouritingWithTheFavouritesFilterOnRemovesTheEvent() = runTest(main.testDispatcher) {
        val events = arrayOf(testEvent("1"), testEvent("2"))
        repository.favourites += events
        val viewModel = loadedViewModel(*events)
        viewModel.didTapFavouritesFilter()

        viewModel.onFavouriteTapped(events[0])
        advanceUntilIdle()

        assertEquals(listOf("2"), viewModel.eventIds)
    }

    @Test
    fun unfavouritedEventStaysOutAfterARefresh() = runTest(main.testDispatcher) {
        val events = arrayOf(testEvent("1"), testEvent("2"))
        repository.favourites += events
        val viewModel = loadedViewModel(*events)
        viewModel.didTapFavouritesFilter()
        viewModel.onFavouriteTapped(events[0])
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("2"), viewModel.eventIds)
    }

    @Test
    fun failedFavouriteShowsAnErrorMessage() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        repository.failFavouriteCalls = true

        viewModel.onFavouriteTapped(testEvent("1"))
        advanceUntilIdle()

        assertEquals(ListDestination.Alert(AlertMessage.AddFavoritesFail), viewModel.uiState.value.route)
    }

    @Test
    fun searchFilterByNamePrefixAfterTheDebounce() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("1", name = "Jazz Night"),
            testEvent("2", name = "Rock Show"),
            testEvent("3", name = "Jazz Festival"),
        )

        viewModel.onSearchTextChanged("Jazz")
        advanceTimeBy(SEARCH_DEBOUNCE.inWholeMilliseconds - 1)
        assertEquals(listOf("1", "2", "3"), viewModel.eventIds)

        advanceUntilIdle()
        assertEquals(listOf("1", "3"), viewModel.eventIds)
    }

    @Test
    fun searchFilterByVenue() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", venue = "Cuba St Bar"), testEvent("2", venue = "Courtney Place"))

        viewModel.onSearchTextChanged("Cuba")
        advanceUntilIdle()

        assertEquals(listOf("1"), viewModel.eventIds)
    }

    @Test
    fun searchFilterClearsWhenEmpty() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", name = "Jazz Night"), testEvent("2", name = "Rock Show"))

        viewModel.onSearchTextChanged("Jazz")
        advanceUntilIdle()
        assertEquals(listOf("1"), viewModel.eventIds)

        viewModel.onSearchTextChanged("")
        advanceUntilIdle()
        assertEquals(listOf("1", "2"), viewModel.eventIds)
    }

    @Test
    fun clearFilterRestoresAllEvents() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", labels = listOf("Concert")), testEvent("2", labels = listOf("Comedy")))
        viewModel.didSelectFilterValues(listOf("Concert"), FilterId.EventType)

        viewModel.clearFilters(listOf(FilterId.EventType))

        assertEquals(listOf("1", "2"), viewModel.eventIds)
    }

    @Test
    fun clearAllFiltersRestoresAllEvents() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("1", labels = listOf("Concert"), source = "Eventfinda"),
            testEvent("2", labels = listOf("Comedy"), source = "Humanitix"),
        )
        viewModel.didSelectFilterValues(listOf("Concert"), FilterId.EventType)
        viewModel.didSelectFilterValues(listOf("Eventfinda"), FilterId.Source)
        assertEquals(listOf("1"), viewModel.eventIds)

        viewModel.clearFilters(listOf(FilterId.EventType, FilterId.Source))

        assertEquals(listOf("1", "2"), viewModel.eventIds)
    }

    @Test
    fun combiningFiltersNarrowsResults() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("1", labels = listOf("Concert"), source = "Eventfinda"),
            testEvent("2", labels = listOf("Concert"), source = "Humanitix"),
            testEvent("3", labels = listOf("Comedy"), source = "Eventfinda"),
        )

        viewModel.didSelectFilterValues(listOf("Concert"), FilterId.EventType)
        assertEquals(listOf("1", "2"), viewModel.eventIds)

        viewModel.didSelectFilterValues(listOf("Eventfinda"), FilterId.Source)
        assertEquals(listOf("1"), viewModel.eventIds)
    }

    @Test
    fun oneOfPlusEventTypeFilterCombines() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("1", labels = listOf("Concert")),
            testEvent("2", labels = listOf("Concert"), dates = listOf(Tomorrow, Tomorrow.plusDays(1))),
            testEvent("3", labels = listOf("Comedy")),
        )

        viewModel.onChipTapped(FilterId.OneOf)
        viewModel.didSelectFilterValues(listOf("Concert"), FilterId.EventType)

        assertEquals(listOf("1"), viewModel.eventIds)
    }

    @Test
    fun applyingFiltersRequestsAScrollToTop() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        val before = viewModel.uiState.value.scrollToTopRequests

        viewModel.onChipTapped(FilterId.OneOf)

        assertEquals(before + 1, viewModel.uiState.value.scrollToTopRequests)
    }

    @Test
    fun chipTitlesShowTheSelection() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        viewModel.didSelectFilterValues(listOf("Concert"), FilterId.EventType)
        viewModel.didSelectFilterValues(listOf("A", "B", "C"), FilterId.Source)

        val chips = viewModel.uiState.value.chips.associateBy { it.id }

        assertEquals(ChipTitle.Single("Concert"), chips.getValue(FilterId.EventType).title)
        assertEquals(ChipTitle.Count(R.string.sources, 3), chips.getValue(FilterId.Source).title)
        assertEquals(ChipTitle.Plain(R.string.dates), chips.getValue(FilterId.Date).title)
        assertEquals(ChipTitle.Plain(R.string.distance), chips.getValue(FilterId.Distance).title)
    }

    @Test
    fun locationAccessDeniedPointsToSettings() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))

        viewModel.locationAccessDenied()

        assertEquals(ListDestination.Alert(AlertMessage.LocationDenied), viewModel.uiState.value.route)
    }

    @Test
    fun chipOrderMatchesIos() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))

        val ids = viewModel.uiState.value.chips.map { it.id }

        assertEquals(
            listOf(FilterId.Date, FilterId.EventType, FilterId.Distance, FilterId.Source, FilterId.OneOf, FilterId.MultipleDates),
            ids,
        )
    }

    @Test
    fun onlyPullToRefreshIgnoresTheCache() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))

        viewModel.refresh()
        advanceUntilIdle()
        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(
            listOf(CachePolicy.UseCacheIfFresh, CachePolicy.ReloadIgnoringCache, CachePolicy.UseCacheIfFresh),
            repository.requestedPolicies,
        )
    }

    @Test
    fun appBecameActiveRefetchesOnlyWhenTheCacheIsStale() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        repository.cacheIsToday = true

        viewModel.appBecameActive()
        advanceUntilIdle()
        assertEquals(1, repository.fetchCount)

        repository.cacheIsToday = false
        viewModel.appBecameActive()
        advanceUntilIdle()
        assertEquals(2, repository.fetchCount)
    }

    @Test
    fun appBecameActiveOnALaterDayRefetchesEvenWhenAnotherScreenRefreshedTheCache() = runTest(main.testDispatcher) {
        val clock = MutableClock()
        repository.response = EventsResponse(listOf(testEvent("1")), filters = null)
        val viewModel = ListViewModel(
            repository = repository,
            actionsManager = actionsManager,
            locationProvider = locationProvider,
            distanceCalculator = LatitudeKmCalculator,
            clock = clock,
        )
        advanceUntilIdle()
        repository.cacheIsToday = true
        clock.advanceBy(Duration.ofDays(1))

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(2, repository.fetchCount)
    }

    @Test
    fun failedResumeRefetchLeavesAnOpenSheetAlone() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        viewModel.onChipTapped(FilterId.Date)
        val sheet = viewModel.uiState.value.route
        assertTrue(sheet is ListDestination.Dates)
        repository.fetchFails = true

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(sheet, viewModel.uiState.value.route)
    }

    @Test
    fun appBecameActiveRefetchesALoadedListAsARefresh() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        repository.fetchGate = CompletableDeferred()

        viewModel.appBecameActive()
        runCurrent()

        assertTrue(viewModel.uiState.value.isRefreshing)
        assertFalse(viewModel.uiState.value.isLoading)
        repository.fetchGate?.complete(Unit)
    }

    @Test
    fun appBecameActiveKeepsTheListWhenTheCacheDateCannotBeRead() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        repository.cacheCheckError = EventsRepositoryError.Storage(IOException("disk"))

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(1, repository.fetchCount)
        assertEquals(listOf("1"), viewModel.uiState.value.events.map { it.id })
    }

    @Test
    fun dateFilterShowsOnlyEventsInRange() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(
            testEvent("1", dates = listOf(now)),
            testEvent("2", dates = listOf(now.plusDays(1))),
            testEvent("3", dates = listOf(now.plusDays(7))),
        )

        viewModel.didSelectDates(today, today.plusDays(1), null)

        assertEquals(listOf("1", "2"), viewModel.eventIds)
    }

    @Test
    fun dateFilterShowsNoEventsWhenNoneMatch() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(now.plusDays(30))))

        viewModel.didSelectDates(today, today, null)

        assertEquals(emptyList<String>(), viewModel.eventIds)
    }

    @Test
    fun quickDateTodayShowsOnlyTodaysEvents() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(now)), testEvent("2", dates = listOf(now.plusDays(7))))

        viewModel.didSelectDates(today, today, QuickDateType.Today)

        assertEquals(listOf("1"), viewModel.eventIds)
    }

    @Test
    fun selectingDatesReplacesTheQuickDateAndClosesTheSheet() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(now)), testEvent("2", dates = listOf(now.plusDays(1))))
        viewModel.onChipTapped(FilterId.Date)
        viewModel.didSelectDates(today, today, QuickDateType.Today)

        viewModel.onChipTapped(FilterId.Date)
        viewModel.didSelectDates(today.plusDays(1), today.plusDays(1), null)

        assertEquals(listOf("2"), viewModel.eventIds)
        assertEquals(listOf(FilterId.Date), viewModel.uiState.value.selectedFilters.map { it.id })
        assertEquals(null, viewModel.uiState.value.route)
    }

    @Test
    fun clearingDatesAlsoClearsTheQuickDate() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1", dates = listOf(now)), testEvent("2", dates = listOf(now.plusDays(7))))
        viewModel.didSelectDates(today, today, QuickDateType.Today)

        viewModel.clearFilters(listOf(FilterId.Date))

        assertEquals(listOf("1", "2"), viewModel.eventIds)
    }

    @Test
    fun datesChipOpensTheSheetOnTheAppliedRangeOrToday() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))

        viewModel.onChipTapped(FilterId.Date)
        assertEquals(ListDestination.Dates(DatesSelection(today, today, null)), viewModel.uiState.value.route)

        viewModel.didSelectDates(today.plusDays(1), today.plusDays(3), null)
        viewModel.onChipTapped(FilterId.Date)
        assertEquals(ListDestination.Dates(DatesSelection(today.plusDays(1), today.plusDays(3), null)), viewModel.uiState.value.route)

        viewModel.didSelectDates(today, today, QuickDateType.ThisWeekend)
        viewModel.onChipTapped(FilterId.Date)
        assertEquals(ListDestination.Dates(DatesSelection(today, today, QuickDateType.ThisWeekend)), viewModel.uiState.value.route)
    }

    @Test
    fun optionChipsOpenTheSheetWithTheFeedValuesAndTheSelection() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), filters = Filters(eventTypes = listOf("Concert", "Comedy"), sources = listOf("A", "B")))
        viewModel.didSelectFilterValues(listOf("B"), FilterId.Source)

        viewModel.onChipTapped(FilterId.Source)
        assertEquals(ListDestination.FilterOptions(FilterId.Source, listOf("A", "B"), listOf("B")), viewModel.uiState.value.route)

        viewModel.onChipTapped(FilterId.EventType)
        assertEquals(ListDestination.FilterOptions(FilterId.EventType, listOf("Concert", "Comedy"), emptyList()), viewModel.uiState.value.route)
    }

    @Test
    fun optionChipListsARepeatedFeedValueOnce() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), filters = Filters(eventTypes = listOf("Concert"), sources = listOf("A", "B", "A")))

        viewModel.onChipTapped(FilterId.Source)

        assertEquals(ListDestination.FilterOptions(FilterId.Source, listOf("A", "B"), emptyList()), viewModel.uiState.value.route)
    }

    @Test
    fun anEventListedTwiceShowsOnce() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), testEvent("1"), testEvent("2"))

        assertEquals(listOf("1", "2"), viewModel.eventIds.sorted())
    }

    @Test
    fun optionChipOpensNothingWhenTheFeedHasNoValues() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), filters = Filters(eventTypes = emptyList(), sources = emptyList()))

        viewModel.onChipTapped(FilterId.Source)

        assertEquals(null, viewModel.uiState.value.route)
    }

    @Test
    fun distanceChipOpensTheSheetOnTheAppliedDistance() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))

        viewModel.onChipTapped(FilterId.Distance)
        assertEquals(ListDestination.Distance(0.0), viewModel.uiState.value.route)

        viewModel.didSelectDistance(37.5)
        advanceUntilIdle()
        viewModel.onChipTapped(FilterId.Distance)
        assertEquals(ListDestination.Distance(37.5), viewModel.uiState.value.route)
    }

    @Test
    fun distanceFilterKeepsEventsWithinTheDistanceOfTheUser() = runTest(main.testDispatcher) {
        locationProvider.location = Location(lat = 0.0, long = 0.0)
        val viewModel = loadedViewModel(
            testEvent("near", location = Location(lat = 5.0, long = 0.0)),
            testEvent("far", location = Location(lat = 20.0, long = 0.0)),
            testEvent("nowhere", location = null),
        )
        viewModel.onChipTapped(FilterId.Distance)

        viewModel.didSelectDistance(10.0)
        assertEquals(null, viewModel.uiState.value.route)
        advanceUntilIdle()

        assertEquals(listOf("near"), viewModel.eventIds)
        assertEquals(1, locationProvider.requests)
    }

    @Test
    fun aNewerDistanceWinsOverOneStillWaitingForALocation() = runTest(main.testDispatcher) {
        locationProvider.location = Location(lat = 0.0, long = 0.0)
        val viewModel = loadedViewModel(
            testEvent("near", location = Location(lat = 3.0, long = 0.0)),
            testEvent("mid", location = Location(lat = 30.0, long = 0.0)),
        )
        locationProvider.delay = 10.seconds

        viewModel.didSelectDistance(50.0)
        runCurrent()
        locationProvider.delay = 1.seconds
        viewModel.didSelectDistance(5.0)
        advanceUntilIdle()

        assertEquals(listOf("near"), viewModel.eventIds)
    }

    @Test
    fun applyingADistanceShowsItIsLocatingUntilTheFixArrives() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        locationProvider.delay = 10.seconds

        viewModel.didSelectDistance(50.0)
        runCurrent()
        assertTrue(viewModel.uiState.value.isLocating)

        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLocating)
    }

    @Test
    fun aNewerDistanceKeepsLocatingAndClearingItStops() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        locationProvider.delay = 10.seconds
        viewModel.didSelectDistance(50.0)
        runCurrent()

        viewModel.didSelectDistance(5.0)
        runCurrent()
        assertTrue(viewModel.uiState.value.isLocating)

        viewModel.clearFilters(listOf(FilterId.Distance))
        runCurrent()
        assertFalse(viewModel.uiState.value.isLocating)
    }

    @Test
    fun refreshKeepsADistanceStillWaitingForALocation() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        locationProvider.delay = 10.seconds

        viewModel.didSelectDistance(5.0)
        runCurrent()
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(5.0, viewModel.uiState.value.selectedFilters.distanceKm)
    }

    @Test
    fun distanceFilterWithNoUserLocationShowsNoEvents() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))

        viewModel.didSelectDistance(10.0)
        advanceUntilIdle()

        assertEquals(emptyList<String>(), viewModel.eventIds)
    }

    @Test
    fun dateAndDistanceChipTitlesShowTheSelection() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))
        fun chips() = viewModel.uiState.value.chips.associateBy { it.id }

        viewModel.didSelectDates(today, today.plusDays(7), null)
        assertEquals(ChipTitle.Dates(today, today.plusDays(7)), chips().getValue(FilterId.Date).title)

        viewModel.didSelectDates(today, today, null)
        assertEquals(ChipTitle.Dates(today, null), chips().getValue(FilterId.Date).title)

        viewModel.didSelectDates(today, today, QuickDateType.ThisWeekend)
        assertEquals(ChipTitle.QuickDate(QuickDateType.ThisWeekend), chips().getValue(FilterId.Date).title)
        assertTrue(chips().getValue(FilterId.Date).isSelected)

        viewModel.didSelectDistance(37.9)
        advanceUntilIdle()
        assertEquals(ChipTitle.Distance(37), chips().getValue(FilterId.Distance).title)
        assertTrue(chips().getValue(FilterId.Distance).isSelected)
    }

    @Test
    fun calendarTapAddsASingleDateEvent() = runTest(main.testDispatcher) {
        val event = testEvent("1")
        val viewModel = loadedViewModel(event)

        viewModel.onCalendarTapped(event)
        advanceUntilIdle()

        assertEquals(listOf(event to Tomorrow), calendarManager.saved)
        assertEquals(ListDestination.Alert(AlertMessage.AddCalendarSuccess), viewModel.uiState.value.route)
    }

    @Test
    fun calendarTapOnAMultiDateEventOpensThePicker() = runTest(main.testDispatcher) {
        val event = testEvent("1", dates = listOf(Tomorrow, Tomorrow.plusDays(1)))
        val viewModel = loadedViewModel(event)

        viewModel.onCalendarTapped(event)
        advanceUntilIdle()

        assertEquals(ListDestination.CalendarDates(event), viewModel.uiState.value.route)
    }

    @Test
    fun pickedDateIsAdded() = runTest(main.testDispatcher) {
        val event = testEvent("1", dates = listOf(Tomorrow, Tomorrow.plusDays(1)))
        val viewModel = loadedViewModel(event)

        viewModel.didPickCalendarDate(event, Tomorrow.plusDays(1))
        advanceUntilIdle()

        assertEquals(listOf(event to Tomorrow.plusDays(1)), calendarManager.saved)
        assertEquals(ListDestination.Alert(AlertMessage.AddCalendarSuccess), viewModel.uiState.value.route)
    }

    @Test
    fun calendarTapOnAnEventInTheCalendarRemovesIt() = runTest(main.testDispatcher) {
        val event = testEvent("1")
        repository.calendar += event
        val viewModel = loadedViewModel(event)

        viewModel.onCalendarTapped(event)
        advanceUntilIdle()

        assertEquals(listOf(event), calendarManager.removed)
        assertFalse(actionsManager.isEventInCalendar("1"))
        assertEquals(ListDestination.Alert(AlertMessage.DeleteCalendarSuccess), viewModel.uiState.value.route)
    }

    @Test
    fun failedRemoveShowsTheError() = runTest(main.testDispatcher) {
        val event = testEvent("1")
        repository.calendar += event
        val viewModel = loadedViewModel(event)
        calendarManager.failure = CalendarFailure

        viewModel.onCalendarTapped(event)
        advanceUntilIdle()

        assertEquals(ListDestination.Alert(AlertMessage.DeleteCalendarFail), viewModel.uiState.value.route)
    }

    @Test
    fun declinedCalendarPermissionShowsTheAccessMessage() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"))

        viewModel.calendarAccessDenied()

        assertEquals(ListDestination.Alert(AlertMessage.CalendarDenied), viewModel.uiState.value.route)
    }

    @Test
    fun eventIsFoundByIdInTheFeedEvenWhenFilteredOut() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testEvent("1"), testEvent("2", name = "Other"))
        viewModel.onSearchTextChanged("Other")
        advanceUntilIdle()

        assertEquals("1", viewModel.event("1")?.id)
        assertEquals(null, viewModel.event("missing"))
    }

    @Test
    fun reportTapOffersEveryCategoryOnceSorted() = runTest(main.testDispatcher) {
        val jazz = testEvent("1", labels = listOf("Music", "Outdoors"))
        val viewModel = loadedViewModel(
            jazz,
            testEvent("2", labels = listOf("Comedy", "Music")),
            filters = Filters(eventTypes = listOf("Theatre", "Comedy"), sources = emptyList()),
        )

        viewModel.onReportTapped(jazz)

        assertEquals(
            ListDestination.ReportCategory(jazz, listOf("Comedy", "Music", "Outdoors", "Theatre")),
            viewModel.uiState.value.route,
        )
    }

    @Test
    fun reportTapWithoutFeedFiltersOffersTheEventsLabels() = runTest(main.testDispatcher) {
        val jazz = testEvent("1", labels = listOf("Music"))
        val viewModel = loadedViewModel(jazz, filters = null)

        viewModel.onReportTapped(jazz)

        assertEquals(ListDestination.ReportCategory(jazz, listOf("Music")), viewModel.uiState.value.route)
    }
}
