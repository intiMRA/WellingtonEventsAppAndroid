package nz.wellingtonevents.app.network

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import nz.wellingtonevents.app.utils.cacheDayString
import nz.wellingtonevents.app.utils.isCacheDayToday
import java.io.IOException
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException

/**
 * Port of iOS `DefaultEventsRepository` (and, with [EventsStorageKeys.festival], of
 * `FestivalEventsRepository`): caches the whole feed per calendar day and falls back to the cache
 * when the network fails. Cancellation is never turned into a fallback.
 */
class DefaultEventsRepository(
    private val remote: EventsRemoteSource,
    private val store: PreferencesStore,
    private val reporter: CategoryReporter,
    private val clock: Clock,
    private val keys: EventsStorageKeys = EventsStorageKeys.Default,
    private val json: Json = AppJson,
    private val decodingDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : EventsRepository {
    private val decoder = EventDecoder(clock)
    private val eventListSerializer = ListSerializer(EventInfoDto.serializer())

    override suspend fun fetchEvents(cachePolicy: CachePolicy): EventsResponse = withContext(decodingDispatcher) {
        try {
            fetchEventsDecoding(cachePolicy)
        } catch (e: IOException) {
            throw EventsRepositoryError.Storage(e)
        }
    }

    private suspend fun fetchEventsDecoding(cachePolicy: CachePolicy): EventsResponse {
        if (cachePolicy == CachePolicy.UseCacheIfFresh && canFetchFromCache()) cachedResponse()?.let { return it }
        val dto = try {
            remote.fetchEvents()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return cachedResponse() ?: throw EventsRepositoryError.FailedToFetchResponse(e)
        }
        val response = decoder.decode(dto)
        store.putStrings(
            keys.response to json.encodeToString(EventsResponseDto.serializer(), decoder.encode(response)),
            keys.date to cacheDayString(clock),
        )
        return response
    }

    override suspend fun report(category: CategoryReport) = reporter.report(category)

    /** Unreadable favourites are overwritten, as iOS saves on top of `retrieveFavorites()`. */
    override suspend fun saveToFavorites(event: EventInfo) = append(keys.favourites, event, lenient = true)

    /** Unreadable favourites read as none, as on iOS. */
    override suspend fun retrieveFavorites(): List<EventInfo> = try {
        readEvents(keys.favourites)
    } catch (_: EventsRepositoryError.Decoding) {
        emptyList()
    }

    override suspend fun deleteFromFavorites(event: EventInfo) = deleteFromFavorites(listOf(event.id))

    override suspend fun deleteFromFavorites(eventIds: List<String>) =
        remove(keys.favourites, eventIds, lenient = true)

    override suspend fun didSaveToCalendar(event: EventInfo) = append(keys.calendar, event, lenient = false)

    override suspend fun retrieveSavedToCalendar(): List<EventInfo> = readEvents(keys.calendar)

    override suspend fun didDeleteFromCalendar(event: EventInfo) = didDeleteFromCalendar(listOf(event.id))

    override suspend fun didDeleteFromCalendar(eventIds: List<String>) =
        remove(keys.calendar, eventIds, lenient = false)

    override suspend fun canFetchFromCache(): Boolean = try {
        isCacheDayToday(store.getString(keys.date), clock)
    } catch (e: IOException) {
        throw EventsRepositoryError.Storage(e)
    }

    /** The cached feed, or null when there is none or it can't be read (a fresh fetch replaces it). */
    private suspend fun cachedResponse(): EventsResponse? {
        val cached = store.getString(keys.response) ?: return null
        return try {
            decoder.decode(json.decodeFromString(EventsResponseDto.serializer(), cached))
        } catch (_: IllegalArgumentException) { // SerializationException is one
            null
        }
    }

    private suspend fun readEvents(key: String): List<EventInfo> {
        val stored = store.getString(key) ?: return emptyList()
        return withContext(decodingDispatcher) { decodeList(stored).map(decoder::decode) }
    }

    /** [lenient]: unreadable stored data is treated as an empty list instead of throwing. */
    private suspend fun append(key: String, event: EventInfo, lenient: Boolean) {
        store.update(key) { stored ->
            val events = readStored(stored, lenient) + decoder.encode(event)
            json.encodeToString(eventListSerializer, events)
        }
    }

    private suspend fun remove(key: String, eventIds: List<String>, lenient: Boolean) {
        store.update(key) { stored ->
            val events = readStored(stored, lenient).filterNot { it.id in eventIds }
            json.encodeToString(eventListSerializer, events)
        }
    }

    private fun readStored(stored: String?, lenient: Boolean): List<EventInfoDto> {
        if (stored == null) return emptyList()
        return try {
            decodeList(stored)
        } catch (e: EventsRepositoryError.Decoding) {
            if (lenient) emptyList() else throw e
        }
    }

    private fun decodeList(stored: String): List<EventInfoDto> = try {
        json.decodeFromString(eventListSerializer, stored)
    } catch (e: IllegalArgumentException) { // SerializationException is one
        throw EventsRepositoryError.Decoding(e)
    }
}
