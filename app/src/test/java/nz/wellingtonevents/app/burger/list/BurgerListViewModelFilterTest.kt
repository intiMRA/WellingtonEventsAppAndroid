package nz.wellingtonevents.app.burger.list

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.actions.BurgerActionsManager
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.burger.DietaryRequirement
import nz.wellingtonevents.app.filters.BurgerFilterId
import nz.wellingtonevents.app.testing.FakeBurgerRepository
import nz.wellingtonevents.app.testing.FakeCalendarManager
import nz.wellingtonevents.app.testing.FakeLocationProvider
import nz.wellingtonevents.app.testing.LatitudeKmCalculator
import nz.wellingtonevents.app.testing.MainDispatcherRule
import nz.wellingtonevents.app.testing.burgerResponse
import nz.wellingtonevents.app.testing.testBurger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Port of iOS `BurgerListViewModelFilterTests`, case for case. */
class BurgerListViewModelFilterTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeBurgerRepository()

    /** iOS `makeViewModel`: the list loaded with [burgers]; [favourites] are the stored favourites. */
    private fun TestScope.viewModel(vararg burgers: BurgerModel, favourites: List<BurgerModel> = emptyList()): BurgerListViewModel {
        repository.response = burgerResponse(burgers.toList())
        repository.favourites += favourites
        val actionsManager = BurgerActionsManager(repository, FakeCalendarManager())
        return BurgerListViewModel(repository, actionsManager, FakeLocationProvider(), LatitudeKmCalculator)
            .also { advanceUntilIdle() }
    }

    private val BurgerListViewModel.burgerIds get() = uiState.value.burgers.map { it.id }

    private fun BurgerListViewModel.typeSearch(text: String, scope: TestScope) {
        onSearchTextChanged(text)
        scope.advanceUntilIdle()
    }

    // Sides

    @Test
    fun sidesFilterShowsOnlyBurgersWithSides() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", sidesIncluded = true),
            testBurger(id = "2", sidesIncluded = false),
            testBurger(id = "3", sidesIncluded = true),
        )

        viewModel.onChipTapped(BurgerFilterId.SidesIncluded)

        assertEquals(listOf("1", "3"), viewModel.burgerIds)
    }

    @Test
    fun sidesFilterTogglesOff() = runTest(main.testDispatcher) {
        val viewModel = viewModel(testBurger(id = "1", sidesIncluded = true), testBurger(id = "2", sidesIncluded = false))

        viewModel.onChipTapped(BurgerFilterId.SidesIncluded)
        assertEquals(1, viewModel.burgerIds.size)

        viewModel.onChipTapped(BurgerFilterId.SidesIncluded)
        assertEquals(2, viewModel.burgerIds.size)
    }

    // Price

    @Test
    fun priceFilterShowsBurgersUnderMax() = runTest(main.testDispatcher) {
        val viewModel = viewModel(testBurger(id = "1", price = 15.0), testBurger(id = "2", price = 20.0), testBurger(id = "3", price = 18.0))

        viewModel.didSelectPrice(18.0)

        assertEquals(listOf("1", "3"), viewModel.burgerIds)
    }

    @Test
    fun priceFilterShowsAllWhenHighMax() = runTest(main.testDispatcher) {
        val viewModel = viewModel(testBurger(id = "1", price = 15.0), testBurger(id = "2", price = 20.0))

        viewModel.didSelectPrice(100.0)

        assertEquals(2, viewModel.burgerIds.size)
    }

    // Dietary restrictions

    @Test
    fun dietaryRestrictionsFilterShowsMatchingBurgers() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", dietaryRequirements = listOf(DietaryRequirement.GlutenFree)),
            testBurger(id = "2", dietaryRequirements = listOf(DietaryRequirement.Vegan)),
            testBurger(id = "3", dietaryRequirements = listOf(DietaryRequirement.GlutenFree, DietaryRequirement.DairyFree)),
        )

        viewModel.didSelectFilterValues(listOf("Gluten Free Available"), BurgerFilterId.DietaryRestrictions)

        assertEquals(listOf("1", "3"), viewModel.burgerIds)
    }

    @Test
    fun dietaryRestrictionsFilterMultipleValues() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", dietaryRequirements = listOf(DietaryRequirement.GlutenFree)),
            testBurger(id = "2", dietaryRequirements = listOf(DietaryRequirement.Vegan)),
            testBurger(id = "3", dietaryRequirements = emptyList()),
        )

        viewModel.didSelectFilterValues(listOf("Gluten Free Available", "Vegan Available"), BurgerFilterId.DietaryRestrictions)

        assertEquals(listOf("1", "2"), viewModel.burgerIds)
    }

    // Beer matches

    @Test
    fun beerMatchesFilterShowsMatchingBurgers() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", beerMatch = "Pale Ale"),
            testBurger(id = "2", beerMatch = "IPA"),
            testBurger(id = "3", beerMatch = "Pale Ale"),
        )

        viewModel.didSelectFilterValues(listOf("Pale Ale"), BurgerFilterId.BeerMatches)

        assertEquals(listOf("1", "3"), viewModel.burgerIds)
    }

    @Test
    fun beerMatchesFilterMultipleBeers() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", beerMatch = "Pale Ale"),
            testBurger(id = "2", beerMatch = "IPA"),
            testBurger(id = "3", beerMatch = "Stout"),
        )

        viewModel.didSelectFilterValues(listOf("Pale Ale", "IPA"), BurgerFilterId.BeerMatches)

        assertEquals(listOf("1", "2"), viewModel.burgerIds)
    }

    // Protein

    @Test
    fun proteinFilterShowsMatchingBurgers() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", mainProtein = "Beef"),
            testBurger(id = "2", mainProtein = "Chicken"),
            testBurger(id = "3", mainProtein = "Wagyu Beef"),
        )

        viewModel.didSelectFilterValues(listOf("Beef"), BurgerFilterId.Protein)

        assertEquals(listOf("1", "3"), viewModel.burgerIds)
    }

    @Test
    fun proteinFilterMultipleProteins() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", mainProtein = "Beef"),
            testBurger(id = "2", mainProtein = "Chicken"),
            testBurger(id = "3", mainProtein = "Lamb"),
        )

        viewModel.didSelectFilterValues(listOf("Beef", "Chicken"), BurgerFilterId.Protein)

        assertEquals(listOf("1", "2"), viewModel.burgerIds)
    }

    // Favourites

    @Test
    fun favouritesFilterShowsOnlyFavourites() = runTest(main.testDispatcher) {
        val b1 = testBurger(id = "1")
        val b3 = testBurger(id = "3")
        val viewModel = viewModel(b1, testBurger(id = "2"), b3, favourites = listOf(b1, b3))

        viewModel.didTapFavouritesFilter()

        assertEquals(listOf("1", "3"), viewModel.burgerIds)
    }

    @Test
    fun favouritesFilterTogglesOff() = runTest(main.testDispatcher) {
        val b1 = testBurger(id = "1")
        val viewModel = viewModel(b1, testBurger(id = "2"), favourites = listOf(b1))

        viewModel.didTapFavouritesFilter()
        assertEquals(1, viewModel.burgerIds.size)

        viewModel.didTapFavouritesFilter()
        assertEquals(2, viewModel.burgerIds.size)
    }

    // Search

    @Test
    fun searchFilterByNamePrefix() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", name = "Wagyu Deluxe"),
            testBurger(id = "2", name = "Classic Burger"),
            testBurger(id = "3", name = "Wagyu Special"),
        )

        viewModel.typeSearch("Wagyu", this)

        assertEquals(listOf("1", "3"), viewModel.burgerIds)
    }

    @Test
    fun searchFilterByVenue() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", name = "Burger A", venue = "Cuba St Bar"),
            testBurger(id = "2", name = "Burger B", venue = "Courtney Place"),
        )

        viewModel.typeSearch("Cuba", this)

        assertEquals(listOf("1"), viewModel.burgerIds)
    }

    @Test
    fun searchFilterClearsWhenEmpty() = runTest(main.testDispatcher) {
        val viewModel = viewModel(testBurger(id = "1", name = "Wagyu Deluxe"), testBurger(id = "2", name = "Classic Burger"))

        viewModel.typeSearch("Wagyu", this)
        assertEquals(1, viewModel.burgerIds.size)

        viewModel.typeSearch("", this)
        assertEquals(2, viewModel.burgerIds.size)
    }

    // Clearing filters

    @Test
    fun clearFilterRestoresAllBurgers() = runTest(main.testDispatcher) {
        val viewModel = viewModel(testBurger(id = "1", sidesIncluded = true), testBurger(id = "2", sidesIncluded = false))
        viewModel.onChipTapped(BurgerFilterId.SidesIncluded)
        assertEquals(1, viewModel.burgerIds.size)

        viewModel.clearFilters(listOf(BurgerFilterId.SidesIncluded))

        assertEquals(2, viewModel.burgerIds.size)
    }

    @Test
    fun clearMultipleFiltersRestoresAllBurgers() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", sidesIncluded = true, mainProtein = "Beef"),
            testBurger(id = "2", sidesIncluded = false, mainProtein = "Chicken"),
        )
        viewModel.onChipTapped(BurgerFilterId.SidesIncluded)
        viewModel.didSelectFilterValues(listOf("Beef"), BurgerFilterId.Protein)
        assertEquals(1, viewModel.burgerIds.size)

        viewModel.clearFilters(listOf(BurgerFilterId.SidesIncluded, BurgerFilterId.Protein))

        assertEquals(2, viewModel.burgerIds.size)
    }

    // Combined filters

    @Test
    fun combiningFiltersNarrowsResults() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", price = 15.0, sidesIncluded = true),
            testBurger(id = "2", price = 25.0, sidesIncluded = true),
            testBurger(id = "3", price = 15.0, sidesIncluded = false),
        )

        viewModel.onChipTapped(BurgerFilterId.SidesIncluded)
        assertEquals(2, viewModel.burgerIds.size)

        viewModel.didSelectPrice(20.0)
        assertEquals(listOf("1"), viewModel.burgerIds)
    }

    @Test
    fun proteinPlusBeerFilterCombines() = runTest(main.testDispatcher) {
        val viewModel = viewModel(
            testBurger(id = "1", beerMatch = "Pale Ale", mainProtein = "Beef"),
            testBurger(id = "2", beerMatch = "IPA", mainProtein = "Beef"),
            testBurger(id = "3", beerMatch = "Pale Ale", mainProtein = "Chicken"),
        )

        viewModel.didSelectFilterValues(listOf("Beef"), BurgerFilterId.Protein)
        viewModel.didSelectFilterValues(listOf("Pale Ale"), BurgerFilterId.BeerMatches)

        assertEquals(listOf("1"), viewModel.burgerIds)
    }

    @Test
    fun sidesPlusFavouritesFilterCombines() = runTest(main.testDispatcher) {
        val b1 = testBurger(id = "1", sidesIncluded = true)
        val viewModel = viewModel(
            b1,
            testBurger(id = "2", sidesIncluded = true),
            testBurger(id = "3", sidesIncluded = false),
            favourites = listOf(b1),
        )

        viewModel.onChipTapped(BurgerFilterId.SidesIncluded)
        viewModel.didTapFavouritesFilter()

        assertEquals(listOf("1"), viewModel.burgerIds)
    }
}
