package nz.wellingtonevents.app.burger.list

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.BurgerActionsManager
import nz.wellingtonevents.app.actions.BurgerCalendarEdit
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.burger.BurgerRepositoryError
import nz.wellingtonevents.app.calendar.CalendarEditRequest
import nz.wellingtonevents.app.calendar.calendarDraft
import nz.wellingtonevents.app.filters.BurgerDistanceFilter
import nz.wellingtonevents.app.filters.BurgerFilterId
import nz.wellingtonevents.app.filters.ChipTitle
import nz.wellingtonevents.app.filters.FilterChipModel
import nz.wellingtonevents.app.filters.selectedFilter
import nz.wellingtonevents.app.network.CachePolicy
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.testing.FakeBurgerRepository
import nz.wellingtonevents.app.testing.FakeCalendarManager
import nz.wellingtonevents.app.testing.FakeLocationProvider
import nz.wellingtonevents.app.testing.FavouritesFailure
import nz.wellingtonevents.app.testing.LatitudeKmCalculator
import nz.wellingtonevents.app.testing.MainDispatcherRule
import nz.wellingtonevents.app.testing.burgerResponse
import nz.wellingtonevents.app.testing.calendarEntry
import nz.wellingtonevents.app.testing.testBurger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/** Loading, chips, sheets, favourites and the calendar on the burger list. */
class BurgerListViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeBurgerRepository()
    private val calendarManager = FakeCalendarManager()
    private val actionsManager = BurgerActionsManager(repository, calendarManager)
    private val locationProvider = FakeLocationProvider()

    private fun viewModel() = BurgerListViewModel(repository, actionsManager, locationProvider, LatitudeKmCalculator)

    private fun TestScope.loadedViewModel(vararg burgers: BurgerModel): BurgerListViewModel {
        repository.response = burgerResponse(burgers.toList())
        return viewModel().also { advanceUntilIdle() }
    }

    private val BurgerListViewModel.burgerIds get() = uiState.value.burgers.map { it.id }
    private val BurgerListViewModel.route get() = uiState.value.route

    @Test
    fun firstLoadShowsLoadingForAtLeastTheMinimum() = runTest(main.testDispatcher) {
        val viewModel = viewModel()
        runCurrent()
        assertTrue(viewModel.uiState.value.isLoading)

        advanceTimeBy(BurgerListViewModel.MINIMUM_LOADING_DURATION.inWholeMilliseconds - 1)
        assertTrue(viewModel.uiState.value.isLoading)

        advanceTimeBy(2)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun failedRefreshKeepsTheBurgersAndOffersARetry() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger(id = "1"))
        repository.fetchFailure = BurgerRepositoryError.FailedToFetchResponse(IOException("offline"))

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("1"), viewModel.burgerIds)
        assertEquals(BurgerListDestination.Alert(AlertMessage.RefreshFailed), viewModel.route)
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun failedFirstLoadIsMarkedAsFailedUntilARetryWorks() = runTest(main.testDispatcher) {
        repository.fetchFailure = BurgerRepositoryError.FailedToFetchResponse(IOException("offline"))
        val viewModel = viewModel().also { advanceUntilIdle() }
        assertTrue(viewModel.uiState.value.loadFailed)
        assertNull(viewModel.route)

        repository.fetchFailure = null
        repository.response = burgerResponse(listOf(testBurger(id = "1")))
        viewModel.retry()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.loadFailed)
        assertEquals(listOf("1"), viewModel.burgerIds)
    }

    @Test
    fun refreshKeepsTheFiltersAndAppliesThemToTheNewBurgers() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger(id = "1", sidesIncluded = true), testBurger(id = "2"))
        viewModel.onChipTapped(BurgerFilterId.SidesIncluded)
        repository.response = burgerResponse(listOf(testBurger(id = "3"), testBurger(id = "4", sidesIncluded = true)))

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.selectedFilters.size)
        assertEquals(listOf("4"), viewModel.burgerIds)
    }

    @Test
    fun refreshKeepsTheSearchApplied() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger(id = "1"), testBurger(id = "2", name = "Other Sandwich"))
        viewModel.onSearchTextChanged("Other Sandwich")
        advanceUntilIdle()
        assertEquals(listOf("2"), viewModel.burgerIds)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("2"), viewModel.burgerIds)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf("2"), viewModel.burgerIds)
    }

    @Test
    fun onlyPullToRefreshIgnoresTheCache() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger(id = "1"))

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(CachePolicy.UseCacheIfFresh, CachePolicy.ReloadIgnoringCache), repository.requestedPolicies)
    }

    @Test
    fun aBurgerListedTwiceShowsOnce() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger(id = "1"), testBurger(id = "1"), testBurger(id = "2"))

        assertEquals(listOf("1", "2"), viewModel.burgerIds)
    }

    @Test
    fun grantingCalendarAccessMarksTheBurgersAlreadyInTheCalendar() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger(id = "1"), testBurger(id = "2"))
        calendarManager.burgerEntries["2"] = calendarEntry()

        viewModel.calendarAccessGranted()
        advanceUntilIdle()

        assertEquals(setOf("2"), actionsManager.burgersInCalendar.value)
    }

    @Test
    fun loadingReadsFavouritesAndWhichBurgersAreInTheCalendar() = runTest(main.testDispatcher) {
        val favourite = testBurger(id = "1")
        repository.favourites += favourite
        calendarManager.burgerEntries["2"] = calendarEntry()

        loadedViewModel(favourite, testBurger(id = "2"))

        assertEquals(listOf(favourite), actionsManager.favourites.value)
        assertEquals(setOf("2"), actionsManager.burgersInCalendar.value)
    }

    @Test
    fun locationAccessDeniedPointsToSettings() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger())

        viewModel.locationAccessDenied()

        assertEquals(BurgerListDestination.Alert(AlertMessage.LocationDenied), viewModel.route)
    }

    @Test
    fun searchTextIsRestoredFromSavedStateAndApplied() = runTest(main.testDispatcher) {
        repository.response = burgerResponse(listOf(testBurger(id = "1", name = "Wagyu Stack"), testBurger(id = "2", name = "Tofu Tower")))
        val savedState = SavedStateHandle()
        BurgerListViewModel(repository, actionsManager, locationProvider, LatitudeKmCalculator, savedStateHandle = savedState)
            .onSearchTextChanged("Wagyu")

        val restored = BurgerListViewModel(repository, actionsManager, locationProvider, LatitudeKmCalculator, savedStateHandle = savedState)
        advanceUntilIdle()

        assertEquals("Wagyu", restored.uiState.value.searchText)
        assertEquals(listOf("1"), restored.burgerIds)
    }

    @Test
    fun failedRefreshLeavesAnOpenSheetAlone() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger(id = "1"))
        viewModel.onChipTapped(BurgerFilterId.Distance)
        val sheet = viewModel.route
        assertTrue(sheet is BurgerListDestination.Distance)
        repository.fetchFailure = BurgerRepositoryError.FailedToFetchResponse(IOException("offline"))

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(sheet, viewModel.route)
    }

    @Test
    fun chipsFollowIosOrder() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger())

        val ids = viewModel.uiState.value.chips.map { it.id }

        assertEquals(
            listOf(
                BurgerFilterId.DietaryRestrictions,
                BurgerFilterId.Protein,
                BurgerFilterId.Distance,
                BurgerFilterId.Price,
                BurgerFilterId.BeerMatches,
                BurgerFilterId.SidesIncluded,
            ),
            ids,
        )
    }

    @Test
    fun chipTitlesShowTheAppliedFilters() = runTest(main.testDispatcher) {
        locationProvider.location = Location(lat = 0.0, long = 0.0)
        val viewModel = loadedViewModel(testBurger())
        viewModel.didSelectFilterValues(listOf("Gluten Free Available"), BurgerFilterId.DietaryRestrictions)
        viewModel.didSelectFilterValues(listOf("Beef", "Chicken"), BurgerFilterId.Protein)
        viewModel.didSelectDistance(37.6)
        viewModel.didSelectPrice(22.5)
        advanceUntilIdle()

        assertEquals(
            listOf(
                FilterChipModel(BurgerFilterId.DietaryRestrictions, ChipTitle.Single("Gluten Free Available"), true, hasOptions = true),
                FilterChipModel(BurgerFilterId.Protein, ChipTitle.Count(R.string.proteins, 2), true, hasOptions = true),
                FilterChipModel(BurgerFilterId.Distance, ChipTitle.Distance(37), true, hasOptions = true),
                FilterChipModel(BurgerFilterId.Price, ChipTitle.MaxPrice(22.5), true, hasOptions = true),
                FilterChipModel(BurgerFilterId.BeerMatches, ChipTitle.Plain(R.string.beers), false, hasOptions = true),
                FilterChipModel(BurgerFilterId.SidesIncluded, ChipTitle.Plain(R.string.with_sides_2), false, hasOptions = false),
            ),
            viewModel.uiState.value.chips,
        )
    }

    @Test
    fun optionChipsOpenTheirSheetWithTheFeedValuesAndSelection() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger())
        viewModel.didSelectFilterValues(listOf("IPA"), BurgerFilterId.BeerMatches)

        viewModel.onChipTapped(BurgerFilterId.BeerMatches)

        assertEquals(BurgerListDestination.FilterOptions(BurgerFilterId.BeerMatches, listOf("Pale Ale", "IPA"), listOf("IPA")), viewModel.route)
    }

    @Test
    fun optionChipWithNoFeedValuesOpensNothing() = runTest(main.testDispatcher) {
        repository.response = burgerResponse(listOf(testBurger())).let { it.copy(filters = it.filters.copy(proteins = emptyList())) }
        val viewModel = viewModel().also { advanceUntilIdle() }

        viewModel.onChipTapped(BurgerFilterId.Protein)

        assertNull(viewModel.route)
    }

    @Test
    fun priceSheetOpensOnTheFeedMaximumThenTheAppliedPrice() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger())

        viewModel.onChipTapped(BurgerFilterId.Price)
        assertEquals(BurgerListDestination.Price(selectedPrice = 30.0, min = 15.0, max = 30.0), viewModel.route)

        viewModel.didSelectPrice(20.0)
        viewModel.onChipTapped(BurgerFilterId.Price)
        assertEquals(BurgerListDestination.Price(selectedPrice = 20.0, min = 15.0, max = 30.0), viewModel.route)
    }

    @Test
    fun priceSheetWithoutAFeedOpensAtZero() = runTest(main.testDispatcher) {
        repository.fetchFailure = BurgerRepositoryError.FailedToFetchResponse(IOException("offline"))
        val viewModel = viewModel().also { advanceUntilIdle() }

        viewModel.onChipTapped(BurgerFilterId.Price)

        assertEquals(BurgerListDestination.Price(selectedPrice = 0.0, min = 0.0, max = 0.0), viewModel.route)
    }

    @Test
    fun applyingADistanceShowsItIsLocatingUntilTheFixArrives() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger())
        locationProvider.delay = 10.seconds

        viewModel.didSelectDistance(5.0)
        runCurrent()
        assertTrue(viewModel.uiState.value.isLocating)

        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLocating)
    }

    @Test
    fun refreshKeepsADistanceStillWaitingForALocation() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger())
        locationProvider.delay = 10.seconds

        viewModel.didSelectDistance(5.0)
        runCurrent()
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(5.0, viewModel.uiState.value.selectedFilters.selectedFilter<BurgerDistanceFilter>()?.distanceKm)
    }

    @Test
    fun distanceSheetOpensOnTheAppliedDistance() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger())
        viewModel.onChipTapped(BurgerFilterId.Distance)
        assertEquals(BurgerListDestination.Distance(0.0), viewModel.route)

        viewModel.didSelectDistance(5.0)
        advanceUntilIdle()
        viewModel.onChipTapped(BurgerFilterId.Distance)

        assertEquals(BurgerListDestination.Distance(5.0), viewModel.route)
    }

    @Test
    fun distanceFilterKeepsBurgersWithinRangeOfTheUser() = runTest(main.testDispatcher) {
        locationProvider.location = Location(lat = 0.0, long = 0.0)
        val viewModel = loadedViewModel(
            testBurger(id = "near", coordinates = Location(lat = 4.0, long = 0.0)),
            testBurger(id = "far", coordinates = Location(lat = 6.0, long = 0.0)),
        )

        viewModel.didSelectDistance(5.0)
        advanceUntilIdle()

        assertEquals(listOf("near"), viewModel.burgerIds)
    }

    @Test
    fun distanceFilterWithNoLocationMatchesNothing() = runTest(main.testDispatcher) {
        val viewModel = loadedViewModel(testBurger(id = "1"))

        viewModel.didSelectDistance(5.0)
        advanceUntilIdle()

        assertEquals(emptyList<String>(), viewModel.burgerIds)
    }

    @Test
    fun unFavouritingWithTheFavouritesFilterOnRemovesTheBurger() = runTest(main.testDispatcher) {
        val b1 = testBurger(id = "1")
        val b2 = testBurger(id = "2")
        repository.favourites += listOf(b1, b2)
        val viewModel = loadedViewModel(b1, b2, testBurger(id = "3"))
        viewModel.didTapFavouritesFilter()

        viewModel.onFavouriteTapped(b1)
        advanceUntilIdle()

        assertEquals(listOf("2"), viewModel.burgerIds)
    }

    @Test
    fun failedFavouriteShowsTheError() = runTest(main.testDispatcher) {
        val burger = testBurger()
        val viewModel = loadedViewModel(burger)
        repository.favouritesFailure = FavouritesFailure

        viewModel.onFavouriteTapped(burger)
        advanceUntilIdle()

        assertEquals(BurgerListDestination.Alert(AlertMessage.AddFavoritesFail), viewModel.route)
    }

    @Test
    fun calendarOpensANewEventWhenTheBurgerIsNotInTheCalendar() = runTest(main.testDispatcher) {
        val burger = testBurger()
        val viewModel = loadedViewModel(burger)

        viewModel.onCalendarTapped(burger)
        advanceUntilIdle()

        val expected = BurgerCalendarEdit(burger, CalendarEditRequest.Insert(burger.calendarDraft()))
        assertEquals(BurgerListDestination.EditCalendar(expected), viewModel.route)
    }

    @Test
    fun calendarEditsTheBurgersEventWhenThereIsOne() = runTest(main.testDispatcher) {
        val burger = testBurger()
        val entry = calendarEntry(title = burger.name)
        calendarManager.burgerEntries[burger.id] = entry
        val viewModel = loadedViewModel(burger)

        viewModel.onCalendarTapped(burger)
        advanceUntilIdle()

        assertEquals(BurgerListDestination.EditCalendar(BurgerCalendarEdit(burger, CalendarEditRequest.Edit(entry))), viewModel.route)
    }

    @Test
    fun savingTheNewEventShowsSuccessAndMarksTheBurger() = runTest(main.testDispatcher) {
        val burger = testBurger()
        val viewModel = loadedViewModel(burger)
        viewModel.onCalendarTapped(burger)
        advanceUntilIdle()
        viewModel.didLaunchCalendar()
        calendarManager.burgerEntries[burger.id] = calendarEntry(title = burger.name)

        viewModel.onCalendarEditorClosed()
        advanceUntilIdle()

        assertEquals(BurgerListDestination.Alert(AlertMessage.EditCalendarSuccess), viewModel.route)
        assertEquals(setOf(burger.id), actionsManager.burgersInCalendar.value)
    }

    @Test
    fun cancellingTheNewEventClosesQuietly() = runTest(main.testDispatcher) {
        val burger = testBurger()
        val viewModel = loadedViewModel(burger)
        viewModel.onCalendarTapped(burger)
        advanceUntilIdle()
        viewModel.didLaunchCalendar()

        viewModel.onCalendarEditorClosed()
        advanceUntilIdle()

        assertNull(viewModel.route)
        assertEquals(emptySet<String>(), actionsManager.burgersInCalendar.value)
    }

    @Test
    fun resumingBeforeTheCalendarAppOpenedDoesNothing() = runTest(main.testDispatcher) {
        val burger = testBurger()
        val viewModel = loadedViewModel(burger)
        viewModel.onCalendarTapped(burger)
        advanceUntilIdle()
        val opening = viewModel.route

        viewModel.onCalendarEditorClosed()
        advanceUntilIdle()

        assertEquals(opening, viewModel.route)
    }

    @Test
    fun calendarAppThatCannotOpenShowsTheEditError() = runTest(main.testDispatcher) {
        val burger = testBurger()
        val viewModel = loadedViewModel(burger)
        viewModel.onCalendarTapped(burger)
        advanceUntilIdle()

        viewModel.calendarLaunchFailed()

        assertEquals(BurgerListDestination.Alert(AlertMessage.EditCalendarFailed), viewModel.route)
    }

    @Test
    fun burgerLooksUpTheLoadedFeed() = runTest(main.testDispatcher) {
        val burger = testBurger(id = "1")
        val viewModel = loadedViewModel(burger)

        assertEquals(burger, viewModel.burger("1"))
        assertNull(viewModel.burger("2"))
    }
}
