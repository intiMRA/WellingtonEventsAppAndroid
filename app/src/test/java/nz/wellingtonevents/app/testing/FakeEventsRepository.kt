package nz.wellingtonevents.app.testing

import kotlinx.coroutines.CompletableDeferred
import nz.wellingtonevents.app.network.CachePolicy
import nz.wellingtonevents.app.network.CategoryReport
import nz.wellingtonevents.app.network.CategoryReportError
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepository
import nz.wellingtonevents.app.network.EventsRepositoryError
import nz.wellingtonevents.app.network.EventsResponse
import java.io.IOException

/** An in-memory [EventsRepository] that records the id-list deletes (iOS `RecordingEventsRepository`). */
class FakeEventsRepository(
    var response: EventsResponse = EventsResponse(events = emptyList(), filters = null),
) : EventsRepository {
    var fetchFails = false
    var cacheIsToday = false
    var cacheCheckError: EventsRepositoryError? = null
    val requestedPolicies = mutableListOf<CachePolicy>()
    val fetchCount: Int get() = requestedPolicies.size
    var failFavouriteCalls = false

    val favourites = mutableListOf<EventInfo>()
    val calendar = mutableListOf<EventInfo>()
    val deletedFavouriteIds = mutableListOf<List<String>>()
    val deletedCalendarIds = mutableListOf<List<String>>()

    /** When set, [fetchEvents] waits for it to complete, so a test can see the fetch in flight. */
    var fetchGate: CompletableDeferred<Unit>? = null

    override suspend fun fetchEvents(cachePolicy: CachePolicy): EventsResponse {
        requestedPolicies += cachePolicy
        fetchGate?.await()
        if (fetchFails) throw EventsRepositoryError.FailedToFetchResponse(IOException("offline"))
        return response
    }

    /** Every report sent, in order, including ones that then failed. */
    val reports = mutableListOf<CategoryReport>()
    var reportFails = false

    /** When set, [report] waits for it to complete, so a test can see the send in flight. */
    var reportGate: CompletableDeferred<Unit>? = null

    override suspend fun report(category: CategoryReport) {
        reports += category
        reportGate?.await()
        if (reportFails) throw CategoryReportError.Failed()
    }

    /** When set, [saveToFavorites] waits for it to complete, so a test can see the save in flight. */
    var favouriteGate: CompletableDeferred<Unit>? = null

    override suspend fun saveToFavorites(event: EventInfo) {
        favouriteGate?.await()
        if (failFavouriteCalls) throw IOException("save failed")
        favourites += event
    }

    override suspend fun retrieveFavorites(): List<EventInfo> = favourites.toList()

    override suspend fun deleteFromFavorites(event: EventInfo) {
        if (failFavouriteCalls) throw IOException("delete failed")
        favourites.removeAll { it.id == event.id }
    }

    override suspend fun deleteFromFavorites(eventIds: List<String>) {
        deletedFavouriteIds += eventIds
        favourites.removeAll { it.id in eventIds }
    }

    override suspend fun didSaveToCalendar(event: EventInfo) {
        calendar += event
    }

    override suspend fun retrieveSavedToCalendar(): List<EventInfo> = calendar.toList()

    override suspend fun didDeleteFromCalendar(event: EventInfo) {
        calendar.removeAll { it.id == event.id }
    }

    override suspend fun didDeleteFromCalendar(eventIds: List<String>) {
        deletedCalendarIds += eventIds
        calendar.removeAll { it.id in eventIds }
    }

    override suspend fun canFetchFromCache(): Boolean {
        cacheCheckError?.let { throw it }
        return cacheIsToday
    }
}
