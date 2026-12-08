package nz.wellingtonevents.app.ui

import java.time.Duration
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.festivals.Festival
import nz.wellingtonevents.app.testing.FakeFestivalsRepository
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.MainDispatcherRule
import nz.wellingtonevents.app.testing.MutableClock
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ContentViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @Test
    fun festivalsTabJoinsWhenFestivalsAreRunning() = runTest(main.testDispatcher) {
        val viewModel = ContentViewModel(FakeFestivalsRepository(festivals = listOf(Festival.BurgerWellington)), FixedClock)
        assertEquals(listOf(AppTab.Events, AppTab.Map), viewModel.tabs.value)

        advanceUntilIdle()

        assertEquals(listOf(AppTab.Events, AppTab.Map, AppTab.Festivals), viewModel.tabs.value)
    }

    @Test
    fun noRunningFestivalsHidesTheFestivalsTab() = runTest(main.testDispatcher) {
        val viewModel = ContentViewModel(FakeFestivalsRepository(festivals = emptyList()), FixedClock)

        advanceUntilIdle()

        assertEquals(listOf(AppTab.Events, AppTab.Map), viewModel.tabs.value)
    }

    @Test
    fun failedFetchHidesTheFestivalsTab() = runTest(main.testDispatcher) {
        val repository = FakeFestivalsRepository(festivals = listOf(Festival.BurgerWellington)).apply { fetchFails = true }
        val viewModel = ContentViewModel(repository, FixedClock)

        advanceUntilIdle()

        assertEquals(listOf(AppTab.Events, AppTab.Map), viewModel.tabs.value)
    }

    @Test
    fun comingBackAfterAFailedFetchTriesAgain() = runTest(main.testDispatcher) {
        val repository = FakeFestivalsRepository(festivals = listOf(Festival.BurgerWellington)).apply { fetchFails = true }
        val viewModel = ContentViewModel(repository, FixedClock)
        advanceUntilIdle()
        repository.fetchFails = false

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(listOf(AppTab.Events, AppTab.Map, AppTab.Festivals), viewModel.tabs.value)
    }

    @Test
    fun comingBackTheSameDayDoesNotFetchAgain() = runTest(main.testDispatcher) {
        val repository = FakeFestivalsRepository(festivals = emptyList())
        val viewModel = ContentViewModel(repository, FixedClock)
        advanceUntilIdle()
        repository.festivals = listOf(Festival.BurgerWellington)

        viewModel.appBecameActive()
        advanceUntilIdle()

        assertEquals(listOf(AppTab.Events, AppTab.Map), viewModel.tabs.value)
    }

    @Test
    fun comingBackOnALaterDayChecksAgain() = runTest(main.testDispatcher) {
        val clock = MutableClock()
        val repository = FakeFestivalsRepository(festivals = listOf(Festival.BurgerWellington))
        val viewModel = ContentViewModel(repository, clock)
        advanceUntilIdle()
        assertEquals(listOf(AppTab.Events, AppTab.Map, AppTab.Festivals), viewModel.tabs.value)

        clock.advanceBy(Duration.ofDays(1))
        repository.festivals = emptyList()
        viewModel.appBecameActive()
        advanceUntilIdle()
        assertEquals(listOf(AppTab.Events, AppTab.Map), viewModel.tabs.value)

        clock.advanceBy(Duration.ofDays(1))
        repository.festivals = listOf(Festival.BurgerWellington)
        viewModel.appBecameActive()
        advanceUntilIdle()
        assertEquals(listOf(AppTab.Events, AppTab.Map, AppTab.Festivals), viewModel.tabs.value)
    }
}
