package nz.wellingtonevents.app.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.network.EventsJsonFixture.event
import nz.wellingtonevents.app.network.EventsJsonFixture.responseDto
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.runCatchingSuspend
import nz.wellingtonevents.app.testing.failingStore
import nz.wellingtonevents.app.testing.testStore
import nz.wellingtonevents.app.utils.cacheDayString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

/** Port of iOS `DefaultEventsRepositoryTests`. */
class DefaultEventsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class FakeRemote(var result: () -> EventsResponseDto) : EventsRemoteSource {
        var callCount = 0
        override suspend fun fetchEvents(): EventsResponseDto {
            callCount++
            return result()
        }
    }

    private val keys = EventsStorageKeys.Default
    private val remote = FakeRemote { responseDto(event(id = "remote")) }

    private fun TestScope.repository(store: PreferencesStore = testStore(folder)) =
        DefaultEventsRepository(
            remote = remote,
            store = store,
            reporter = {},
            clock = FixedClock,
            decodingDispatcher = StandardTestDispatcher(testScheduler),
        )

    private suspend fun PreferencesStore.seedCache(day: String) = putStrings(
        keys.response to AppJson.encodeToString(EventsResponseDto.serializer(), responseDto(event(id = "cached"))),
        keys.date to day,
    )

    @Test
    fun fetchesFromRemoteAndCachesWhenNothingIsCached() = runTest {
        val store = testStore(folder)
        val repository = repository(store)

        val response = repository.fetchEvents(CachePolicy.UseCacheIfFresh)

        assertEquals(listOf("remote"), response.events.map { it.id })
        assertEquals(1, remote.callCount)
        assertTrue(repository.canFetchFromCache())
        assertNotNull(store.getString(keys.response))
    }

    @Test
    fun usesTodaysCacheWithoutCallingRemote() = runTest {
        val store = testStore(folder)
        store.seedCache(cacheDayString(FixedClock))

        val response = repository(store).fetchEvents(CachePolicy.UseCacheIfFresh)

        assertEquals(listOf("cached"), response.events.map { it.id })
        assertEquals(0, remote.callCount)
    }

    @Test
    fun reloadIgnoringCacheCallsRemoteEvenWithTodaysCache() = runTest {
        val store = testStore(folder)
        store.seedCache(cacheDayString(FixedClock))

        val response = repository(store).fetchEvents(CachePolicy.ReloadIgnoringCache)

        assertEquals(listOf("remote"), response.events.map { it.id })
        assertEquals(1, remote.callCount)
        val cached = AppJson.decodeFromString(EventsResponseDto.serializer(), checkNotNull(store.getString(keys.response)))
        assertEquals(listOf("remote"), cached.events.map { it.id })
    }

    @Test
    fun reloadIgnoringCacheFallsBackToCacheWhenRemoteFails() = runTest {
        val store = testStore(folder)
        store.seedCache(cacheDayString(FixedClock))
        remote.result = { throw IOException("offline") }

        val response = repository(store).fetchEvents(CachePolicy.ReloadIgnoringCache)

        assertEquals(listOf("cached"), response.events.map { it.id })
        assertEquals(1, remote.callCount)
    }

    @Test
    fun refetchesWhenCacheIsFromAnotherDay() = runTest {
        val store = testStore(folder)
        store.seedCache("01-01-2000")
        val repository = repository(store)
        assertFalse(repository.canFetchFromCache())

        val response = repository.fetchEvents(CachePolicy.UseCacheIfFresh)

        assertEquals(listOf("remote"), response.events.map { it.id })
        assertEquals(1, remote.callCount)
    }

    @Test
    fun fallsBackToStaleCacheWhenRemoteFails() = runTest {
        val store = testStore(folder)
        store.seedCache("01-01-2000")
        remote.result = { throw IOException("offline") }

        val response = repository(store).fetchEvents(CachePolicy.UseCacheIfFresh)

        assertEquals(listOf("cached"), response.events.map { it.id })
        assertEquals(1, remote.callCount)
    }

    @Test
    fun throwsFailedToFetchWhenRemoteFailsAndNothingIsCached() = runTest {
        remote.result = { throw IOException("offline") }
        val repository = repository()

        val error = runCatchingSuspend { repository.fetchEvents(CachePolicy.UseCacheIfFresh) }

        assertTrue(error is EventsRepositoryError.FailedToFetchResponse)
    }

    @Test
    fun storageFailureIsReportedAsStorageError() = runTest {
        val error = runCatchingSuspend { repository(failingStore()).fetchEvents(CachePolicy.UseCacheIfFresh) }

        assertTrue(error is EventsRepositoryError.Storage)
    }

    @Test
    fun cacheCheckStorageFailureIsReportedAsStorageError() = runTest {
        val error = runCatchingSuspend { repository(failingStore()).canFetchFromCache() }

        assertTrue(error is EventsRepositoryError.Storage)
    }

    @Test
    fun cancellationIsNotHiddenByStaleCache() = runTest {
        val store = testStore(folder)
        store.seedCache("01-01-2000")
        remote.result = { throw CancellationException("cancelled") }
        val repository = repository(store)

        val error = runCatchingSuspend { repository.fetchEvents(CachePolicy.UseCacheIfFresh) }

        assertTrue(error is CancellationException)
    }

    @Test
    fun favouritesAreSavedAndDeletedByIds() = runTest {
        val repository = repository()
        val decoder = EventDecoder(FixedClock)
        repository.saveToFavorites(decoder.decode(responseDto(event(id = "keep"))).events.single())
        repository.saveToFavorites(decoder.decode(responseDto(event(id = "drop"))).events.single())

        repository.deleteFromFavorites(listOf("drop"))

        assertEquals(listOf("keep"), repository.retrieveFavorites().map { it.id })
    }

    @Test
    fun calendarEventsAreSavedAndDeleted() = runTest {
        val repository = repository()
        val saved = EventDecoder(FixedClock).decode(responseDto(event(id = "in-calendar"))).events.single()

        repository.didSaveToCalendar(saved)
        assertEquals(listOf("in-calendar"), repository.retrieveSavedToCalendar().map { it.id })

        repository.didDeleteFromCalendar(saved)
        assertEquals(emptyList<String>(), repository.retrieveSavedToCalendar().map { it.id })
    }

    @Test
    fun unreadableCalendarThrowsDecodingButUnreadableFavouritesReadAsNone() = runTest {
        val store = testStore(folder)
        store.putStrings(keys.calendar to "not json", keys.favourites to "not json")
        val repository = repository(store)

        assertEquals(emptyList<EventInfo>(), repository.retrieveFavorites())
        assertTrue(runCatchingSuspend { repository.retrieveSavedToCalendar() } is EventsRepositoryError.Decoding)
    }

    @Test
    fun savingAFavouriteOverUnreadableFavouritesReplacesThem() = runTest {
        val store = testStore(folder)
        store.putStrings(keys.favourites to "not json")
        val repository = repository(store)

        repository.saveToFavorites(EventDecoder(FixedClock).decode(responseDto(event(id = "new"))).events.single())

        assertEquals(listOf("new"), repository.retrieveFavorites().map { it.id })
    }

    @Test
    fun savingToAnUnreadableCalendarThrowsDecoding() = runTest {
        val store = testStore(folder)
        store.putStrings(keys.calendar to "not json")
        val repository = repository(store)
        val event = EventDecoder(FixedClock).decode(responseDto(event(id = "new"))).events.single()

        assertTrue(runCatchingSuspend { repository.didSaveToCalendar(event) } is EventsRepositoryError.Decoding)
    }

    @Test
    fun festivalKeysUseTheFestivalIdPrefix() {
        val keys = EventsStorageKeys.festival("42Roxy")
        assertEquals(
            EventsStorageKeys("42RoxyResponse", "42RoxyDate", "42RoxyFavoriteEvents", "42RoxyCalendar"),
            keys,
        )
    }
}
