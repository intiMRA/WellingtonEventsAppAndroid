package nz.wellingtonevents.app.filters

import nz.wellingtonevents.app.network.EventInfo

/** Port of iOS `FilterIds`. */
enum class FilterId { QuickDate, Date, Source, EventType, OneOf, MultipleDates, Favorited, Search, Distance }

/**
 * A selected filter on the events list (iOS `FilterObjectProtocol`). Selected filters are ANDed; a
 * multi-value filter matches when any of its values does.
 */
sealed interface EventFilter : SelectedFilter<FilterId> {
    fun matches(event: EventInfo): Boolean
}

data class SourcesFilter(val sources: List<String>) : EventFilter {
    override val id = FilterId.Source
    override fun matches(event: EventInfo) = event.source in sources
}

data class EventTypesFilter(val labels: List<String>) : EventFilter {
    override val id = FilterId.EventType
    override fun matches(event: EventInfo) = labels.any { it in event.labels }
}

/** "Happening once": events with at most one date. */
data object OneOfFilter : EventFilter {
    override val id = FilterId.OneOf
    override fun matches(event: EventInfo) = event.dates.size <= 1
}

data object MultipleDatesFilter : EventFilter {
    override val id = FilterId.MultipleDates
    override fun matches(event: EventInfo) = event.dates.size > 1
}

/** The favourites as they were when the filter was turned on (iOS takes the same snapshot). */
data class FavouritesFilter(val favouriteIds: Set<String>) : EventFilter {
    override val id = FilterId.Favorited
    override fun matches(event: EventInfo) = event.id in favouriteIds
}

/** Search narrows and reorders the list in [execute]; as a filter it matches everything. */
data class SearchFilter(val searchString: String) : EventFilter {
    override val id = FilterId.Search
    override fun matches(event: EventInfo) = true

    fun execute(items: List<EventInfo>): List<EventInfo> = items.searched(searchString, EventInfo::id, EventInfo::name, EventInfo::venue)
}

/**
 * Name-prefix matches first, then name-contains, then venue-contains; each group keeps the input order.
 * Case-insensitive, as iOS `SearchFilter.execute`, which events and burgers share.
 */
fun <T> List<T>.searched(searchString: String, id: (T) -> String, name: (T) -> String, venue: (T) -> String): List<T> {
    val query = searchString.lowercase()
    val prefix = filter { name(it).lowercase().startsWith(query) }
    val nameContains = filter { name(it).lowercase().contains(query) }
    val venueContains = filter { venue(it).lowercase().contains(query) }
    return (prefix + nameContains + venueContains).distinctBy(id)
}

/** iOS `applyFilters`: every non-search filter must match, then search narrows and reorders. */
fun List<EventInfo>.applying(filters: List<EventFilter>): List<EventInfo> {
    val matching = filter { event -> filters.all { it.id == FilterId.Search || it.matches(event) } }
    val search = filters.selectedFilter<SearchFilter>() ?: return matching
    return search.execute(matching)
}

