package nz.wellingtonevents.app.festivals

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.testing.FakeFestivalsRepository
import nz.wellingtonevents.app.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class FestivalsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val burgers = FestivalDetails(id = "BurgerWellington", name = "BurgerWellington", url = "b", icon = "something")
    private val heritage = FestivalDetails(id = "7", name = "Heritage Festival", url = "h", icon = "heritage")

    @Test
    fun burgerWellingtonGetsItsOwnRowAndOtherFestivalsOpenTheirListing() = runTest(main.testDispatcher) {
        val viewModel = FestivalsViewModel(FakeFestivalsRepository(details = listOf(burgers, heritage)))

        viewModel.screenAppeared()
        advanceUntilIdle()

        assertEquals(listOf(FestivalRow.Burgers, FestivalRow.Listing(heritage)), viewModel.rows.value)
    }

    @Test
    fun failedFetchShowsNoFestivals() = runTest(main.testDispatcher) {
        val repository = FakeFestivalsRepository(details = listOf(heritage)).apply { fetchFails = true }
        val viewModel = FestivalsViewModel(repository)

        viewModel.screenAppeared()
        advanceUntilIdle()

        assertEquals(emptyList<FestivalRow>(), viewModel.rows.value)
    }

    @Test
    fun aLaterAppearanceFetchesAgainAfterAFailedFetch() = runTest(main.testDispatcher) {
        val repository = FakeFestivalsRepository(details = listOf(heritage)).apply { fetchFails = true }
        val viewModel = FestivalsViewModel(repository)
        viewModel.screenAppeared()
        advanceUntilIdle()

        repository.fetchFails = false
        viewModel.screenAppeared()
        advanceUntilIdle()

        assertEquals(listOf(FestivalRow.Listing(heritage)), viewModel.rows.value)
    }

    @Test
    fun loadedFestivalsAreNotFetchedAgain() = runTest(main.testDispatcher) {
        val repository = FakeFestivalsRepository(details = listOf(heritage))
        val viewModel = FestivalsViewModel(repository)
        viewModel.screenAppeared()
        advanceUntilIdle()

        repository.details = listOf(burgers)
        viewModel.screenAppeared()
        advanceUntilIdle()

        assertEquals(listOf(FestivalRow.Listing(heritage)), viewModel.rows.value)
    }

    @Test
    fun aFestivalListedTwiceShowsOnce() = runTest(main.testDispatcher) {
        val viewModel = FestivalsViewModel(FakeFestivalsRepository(details = listOf(heritage, heritage.copy(id = "8"))))

        viewModel.screenAppeared()
        advanceUntilIdle()

        assertEquals(listOf(FestivalRow.Listing(heritage)), viewModel.rows.value)
    }

    @Test
    fun listingIconIsTheBundledImageForTheFeedName() {
        assertEquals(R.drawable.heritage, FestivalRow.Listing(heritage).icon)
        assertNull(FestivalRow.Listing(heritage.copy(icon = "fireworks")).icon)
    }
}
