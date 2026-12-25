package nz.wellingtonevents.app.events.list

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.filters.distanceKm
import nz.wellingtonevents.app.network.EventsResponse
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.testing.FakeCalendarManager
import nz.wellingtonevents.app.testing.FakeEventsRepository
import nz.wellingtonevents.app.testing.FakeLocationProvider
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.LatitudeKmCalculator
import nz.wellingtonevents.app.testing.MainDispatcherRule
import nz.wellingtonevents.app.testing.testEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** The distance filter when the location is known at once, on a main dispatcher that runs a launch inline. */
@OptIn(ExperimentalCoroutinesApi::class)
class ListViewModelImmediateLocationTest {
    @get:Rule
    val main = MainDispatcherRule(UnconfinedTestDispatcher())

    @Test
    fun aDistanceWithALocationKnownAtOnceIsAppliedAndStopsLocating() = runTest(main.testDispatcher) {
        val repository = FakeEventsRepository(EventsResponse(listOf(testEvent("1", location = Location(lat = 3.0, long = 0.0))), filters = null))
        val viewModel = ListViewModel(
            repository = repository,
            actionsManager = ActionsManager(repository, FakeCalendarManager(), FixedClock),
            locationProvider = FakeLocationProvider(location = Location(lat = 0.0, long = 0.0)),
            distanceCalculator = LatitudeKmCalculator,
            clock = FixedClock,
        )
        advanceUntilIdle()

        viewModel.didSelectDistance(50.0)

        assertFalse(viewModel.uiState.value.isLocating)
        assertEquals(50.0, viewModel.uiState.value.selectedFilters.distanceKm)
    }
}
