package nz.wellingtonevents.app.burger

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.network.AppJson
import nz.wellingtonevents.app.network.CachePolicy
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.network.PreferencesStore
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.failingStore
import nz.wellingtonevents.app.testing.testStore
import nz.wellingtonevents.app.utils.cacheDayString
import nz.wellingtonevents.app.testing.runCatchingSuspend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

private const val RESPONSE_KEY = "burgersResponseCache"
private const val CACHE_DATE_KEY = "burgersCacheDate"

class DefaultBurgerRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var remoteCalls = 0
    private var remoteResult: () -> BurgerResponse = { response("remote") }

    private fun TestScope.repository(store: PreferencesStore = testStore(folder)) = DefaultBurgerRepository(
        remote = {
            remoteCalls++
            remoteResult()
        },
        store = store,
        clock = FixedClock,
    )

    @Test
    fun storageFailureIsReportedAsStorageError() = runTest {
        val error = runCatchingSuspend { repository(failingStore()).fetchBurgers(CachePolicy.UseCacheIfFresh) }

        assertTrue(error is BurgerRepositoryError.Storage)
    }

    @Test
    fun decodesBurgersAndDropsUnknownDietaryRequirements() {
        val json = """
            {"burgers":[{"id":"b1","name":"Big One","image":"i","description":"d","price":25.5,
            "mealAvailable":"Lunch","beerMatch":"Pale Ale","venue":"Meow","coordinates":{"lat":-41.29,"long":174.78},
            "sidesIncluded":true,"mainProtein":"Beef","dietaryRequirements":["Vegan Available","Keto Available"],
            "url":"https://example.com"}],
            "filters":{"dietaryRequirements":[],"priceRange":{"min":10,"max":40},"beerMatch":[],"proteins":["Beef"]}}
        """.trimIndent()

        val burger = AppJson.decodeFromString(BurgerResponse.serializer(), json).burgers.single()

        assertEquals(listOf(DietaryRequirement.Vegan), burger.dietaryRequirements)
        assertNull(burger.beerMatchPrice)
    }

    @Test
    fun encodingWritesRawDietaryStringsAndOmitsMissingBeerMatchPrice() {
        val json = AppJson.encodeToString(BurgerModel.serializer(), burger("b1"))

        assertTrue(json.contains("\"dietaryRequirements\":[\"Gluten Free Available\"]"))
        assertFalse(json.contains("beerMatchPrice"))
    }

    @Test
    fun fetchesFromRemoteThenUsesTodaysCache() = runTest {
        val store = testStore(folder)
        repository(store).fetchBurgers(CachePolicy.UseCacheIfFresh)

        val second = repository(store).fetchBurgers(CachePolicy.UseCacheIfFresh)

        assertEquals(listOf("remote"), second.burgers.map { it.id })
        assertEquals(1, remoteCalls)
    }

    @Test
    fun reloadIgnoringCacheCallsRemoteEvenWithTodaysCache() = runTest {
        val store = testStore(folder)
        store.seedCache(cacheDayString(FixedClock))

        val response = repository(store).fetchBurgers(CachePolicy.ReloadIgnoringCache)

        assertEquals(listOf("remote"), response.burgers.map { it.id })
        assertEquals(1, remoteCalls)
        val cached = AppJson.decodeFromString(BurgerResponse.serializer(), checkNotNull(store.getString(RESPONSE_KEY)))
        assertEquals(listOf("remote"), cached.burgers.map { it.id })
    }

    @Test
    fun fallsBackToCacheWhenRemoteFails() = runTest {
        val store = testStore(folder)
        store.seedCache("01-01-2000")
        remoteResult = { throw IOException("offline") }

        val response = repository(store).fetchBurgers(CachePolicy.UseCacheIfFresh)

        assertEquals(listOf("cached"), response.burgers.map { it.id })
        assertEquals(1, remoteCalls)
    }

    @Test
    fun throwsFailedToFetchWhenRemoteFailsAndNothingIsCached() = runTest {
        remoteResult = { throw IOException("offline") }

        val error = runCatchingSuspend { repository().fetchBurgers(CachePolicy.UseCacheIfFresh) }

        assertTrue(error is BurgerRepositoryError.FailedToFetchResponse)
        assertTrue(error?.cause is IOException)
    }

    @Test
    fun cancellationIsNotHiddenByCache() = runTest {
        val store = testStore(folder)
        store.seedCache("01-01-2000")
        remoteResult = { throw CancellationException("cancelled") }

        val error = runCatchingSuspend { repository(store).fetchBurgers(CachePolicy.UseCacheIfFresh) }

        assertTrue(error is CancellationException)
    }

    @Test
    fun unreadableTodaysCacheIsRefetched() = runTest {
        val store = testStore(folder)
        store.putStrings(RESPONSE_KEY to "not json", CACHE_DATE_KEY to cacheDayString(FixedClock))

        val response = repository(store).fetchBurgers(CachePolicy.UseCacheIfFresh)

        assertEquals(listOf("remote"), response.burgers.map { it.id })
        assertEquals(1, remoteCalls)
    }

    @Test
    fun todaysCacheKeyMatchesIos() = runTest {
        val store = testStore(folder)
        repository(store).fetchBurgers(CachePolicy.UseCacheIfFresh)

        assertEquals(cacheDayString(FixedClock), store.getString("burgersCacheDate"))
    }

    @Test
    fun favouritesAreAddedAndRemovedById() = runTest {
        val repository = repository()
        repository.addFavoriteBurger(burger("keep"))
        repository.addFavoriteBurger(burger("drop"))

        repository.removeFavoriteBurger(burger("drop"))

        assertEquals(listOf("keep"), repository.getFavoriteBurgers().map { it.id })
    }

    private suspend fun PreferencesStore.seedCache(day: String) = putStrings(
        RESPONSE_KEY to AppJson.encodeToString(BurgerResponse.serializer(), response("cached")),
        CACHE_DATE_KEY to day,
    )

    private fun response(id: String) = BurgerResponse(
        burgers = listOf(burger(id)),
        filters = BurgerFilters(
            dietaryRequirements = emptyList(),
            priceRange = PriceRange(min = 10.0, max = 40.0),
            beerMatch = emptyList(),
            proteins = listOf("Beef"),
        ),
    )

    private fun burger(id: String) = BurgerModel(
        id = id,
        name = "Burger $id",
        image = "https://example.com/$id.jpg",
        description = "Tasty",
        price = 25.0,
        mealAvailable = "Lunch",
        beerMatch = "Pale Ale",
        venue = "Meow",
        coordinates = Location(lat = -41.29, long = 174.78),
        sidesIncluded = true,
        mainProtein = "Beef",
        dietaryRequirements = listOf(DietaryRequirement.GlutenFree),
        url = "https://example.com/$id",
    )
}
