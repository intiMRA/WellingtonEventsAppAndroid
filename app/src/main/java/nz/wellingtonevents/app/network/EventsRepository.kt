package nz.wellingtonevents.app.network

/** Events, favourites and calendar bookkeeping for one feed (the main feed or a festival). */
interface EventsRepository {
    /**
     * Today's cached feed when [cachePolicy] allows it and there is one, else the network feed, else whatever
     * is cached.
     */
    suspend fun fetchEvents(cachePolicy: CachePolicy): EventsResponse

    suspend fun report(category: CategoryReport)

    suspend fun saveToFavorites(event: EventInfo)

    suspend fun retrieveFavorites(): List<EventInfo>

    suspend fun deleteFromFavorites(event: EventInfo)

    suspend fun deleteFromFavorites(eventIds: List<String>)

    suspend fun didSaveToCalendar(event: EventInfo)

    suspend fun retrieveSavedToCalendar(): List<EventInfo>

    suspend fun didDeleteFromCalendar(event: EventInfo)

    suspend fun didDeleteFromCalendar(eventIds: List<String>)

    /** Whether the cached feed was saved today. */
    suspend fun canFetchFromCache(): Boolean
}

sealed class EventsRepositoryError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The network failed and there was no cached feed to fall back to. */
    class FailedToFetchResponse(cause: Throwable) : EventsRepositoryError("Couldn't fetch events", cause)

    /** Stored data couldn't be read back. */
    class Decoding(cause: Throwable) : EventsRepositoryError("Couldn't read stored events", cause)

    /** The device storage failed while reading or writing the cached feed. */
    class Storage(cause: Throwable) : EventsRepositoryError("Couldn't access stored events", cause)
}

/** The iOS `UserDefaults` keys an events repository stores under. */
data class EventsStorageKeys(
    val response: String,
    val date: String,
    val favourites: String,
    val calendar: String,
) {
    companion object {
        /** The main feed: `eventsResponse`, `date`, `favouriteEvents`, `calendar`. */
        val Default = EventsStorageKeys(
            response = "eventsResponse",
            date = "date",
            favourites = "favouriteEvents",
            calendar = "calendar",
        )

        /** A festival's feed, where [festivalId] is `"$id$name"` (iOS `FestivalEventsRepository`). */
        fun festival(festivalId: String) = EventsStorageKeys(
            response = "${festivalId}Response",
            date = "${festivalId}Date",
            favourites = "${festivalId}FavoriteEvents",
            calendar = "${festivalId}Calendar",
        )
    }
}
