package nz.wellingtonevents.app.ui

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.festivals.Festival
import nz.wellingtonevents.app.testing.FakeFestivalsRepository
import nz.wellingtonevents.app.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ContentViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @Test
    fun festivalsTabJoinsWhenFestivalsAreRunning() = runTest(main.testDispatcher) {
        val viewModel = ContentViewModel(FakeFestivalsRepository(festivals = listOf(Festival.BurgerWellington)))
        assertEquals(listOf(AppTab.Events, AppTab.Map), viewModel.tabs.value)

        advanceUntilIdle()

        assertEquals(listOf(AppTab.Events, AppTab.Map, AppTab.Festivals), viewModel.tabs.value)
    }

    @Test
    fun noRunningFestivalsHidesTheFestivalsTab() = runTest(main.testDispatcher) {
        val viewModel = ContentViewModel(FakeFestivalsRepository(festivals = emptyList()))

        advanceUntilIdle()

        assertEquals(listOf(AppTab.Events, AppTab.Map), viewModel.tabs.value)
    }

    @Test
    fun failedFetchHidesTheFestivalsTab() = runTest(main.testDispatcher) {
        val repository = FakeFestivalsRepository(festivals = listOf(Festival.BurgerWellington)).apply { fetchFails = true }
        val viewModel = ContentViewModel(repository)

        advanceUntilIdle()

        assertEquals(listOf(AppTab.Events, AppTab.Map), viewModel.tabs.value)
    }
}
