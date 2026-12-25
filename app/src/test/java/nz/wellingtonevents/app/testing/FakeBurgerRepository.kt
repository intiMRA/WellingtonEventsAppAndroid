package nz.wellingtonevents.app.testing

import kotlinx.coroutines.CompletableDeferred
import nz.wellingtonevents.app.burger.BurgerFilters
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.burger.BurgerRepository
import nz.wellingtonevents.app.burger.BurgerResponse
import nz.wellingtonevents.app.burger.DietaryRequirement
import nz.wellingtonevents.app.burger.PriceRange
import nz.wellingtonevents.app.network.CachePolicy
import nz.wellingtonevents.app.network.Location
import java.io.IOException

/** Answers [response], or throws [fetchFailure]; favourites live in memory and fail with [favouritesFailure]. */
class FakeBurgerRepository(
    var response: BurgerResponse = burgerResponse(),
    var fetchFailure: Exception? = null,
) : BurgerRepository {
    val favourites = mutableListOf<BurgerModel>()
    var favouritesFailure: Exception? = null
    val requestedPolicies = mutableListOf<CachePolicy>()

    override suspend fun fetchBurgers(cachePolicy: CachePolicy): BurgerResponse {
        requestedPolicies += cachePolicy
        fetchFailure?.let { throw it }
        return response
    }

    override suspend fun getFavoriteBurgers(): List<BurgerModel> {
        favouritesFailure?.let { throw it }
        return favourites.toList()
    }

    /** When set, [addFavoriteBurger] waits for it to complete, so a test can see the save in flight. */
    var favouriteGate: CompletableDeferred<Unit>? = null

    override suspend fun addFavoriteBurger(burger: BurgerModel) {
        favouriteGate?.await()
        favouritesFailure?.let { throw it }
        favourites += burger
    }

    override suspend fun removeFavoriteBurger(burger: BurgerModel) {
        favouritesFailure?.let { throw it }
        favourites.removeAll { it.id == burger.id }
    }
}

/** iOS test `makeBurger`, with its defaults. */
fun testBurger(
    id: String = "burger-1",
    name: String = "Test Burger",
    venue: String = "Test Venue",
    price: Double = 18.0,
    beerMatchPrice: Double? = null,
    beerMatch: String = "Pale Ale",
    sidesIncluded: Boolean = false,
    mainProtein: String = "Beef",
    dietaryRequirements: List<DietaryRequirement> = emptyList(),
    coordinates: Location = Location(lat = -41.29, long = 174.78),
    description: String = "A test burger",
    url: String = "https://example.com/burger",
) = BurgerModel(
    id = id,
    name = name,
    image = "https://example.com/image.jpg",
    description = description,
    price = price,
    beerMatchPrice = beerMatchPrice,
    mealAvailable = "Lunch & Dinner",
    beerMatch = beerMatch,
    venue = venue,
    coordinates = coordinates,
    sidesIncluded = sidesIncluded,
    mainProtein = mainProtein,
    dietaryRequirements = dietaryRequirements,
    url = url,
)

fun burgerResponse(
    burgers: List<BurgerModel> = emptyList(),
    filters: BurgerFilters = BurgerFilters(
        dietaryRequirements = listOf("Vegan Available", "Gluten Free Available"),
        priceRange = PriceRange(min = 15.0, max = 30.0),
        beerMatch = listOf("Pale Ale", "IPA"),
        proteins = listOf("Beef", "Chicken"),
    ),
) = BurgerResponse(burgers = burgers, filters = filters)

val FavouritesFailure = IOException("store down")
