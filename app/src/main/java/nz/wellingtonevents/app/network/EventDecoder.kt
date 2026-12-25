package nz.wellingtonevents.app.network

import nz.wellingtonevents.app.utils.DateFormats
import nz.wellingtonevents.app.utils.isAllDayFrom
import nz.wellingtonevents.app.utils.toFeedDate
import nz.wellingtonevents.app.utils.toFeedString
import java.time.Clock
import java.time.LocalDateTime
import java.util.Locale

/**
 * Applies the iOS `EventInfo` decoding rules: unreadable and past dates are dropped (an all-day date
 * is kept through its day), duplicates are removed keeping the first, and a " + more" display date
 * is rebuilt as `EEE dd MMM` when only one date is left. Events without dates are kept;
 * [upcomingSorted] removes them for display.
 */
class EventDecoder(
    private val clock: Clock,
    private val locale: Locale = Locale.getDefault(),
) {
    fun decode(dto: EventsResponseDto): EventsResponse =
        EventsResponse(events = dto.events.map(::decode), filters = dto.filters)

    fun decode(dto: EventInfoDto): EventInfo {
        val now = LocalDateTime.now(clock)
        val dates = dto.dates.orEmpty()
            .mapNotNull { it.toFeedDate() }
            .filter { it.isAfter(now) || it.isAllDayFrom(now) }
            .distinct()
        val displayDate = if (dates.size == 1 && dto.displayDate.contains(MORE_SUFFIX)) {
            dates.first().format(DateFormats.shortDisplay(locale))
        } else {
            dto.displayDate
        }
        return EventInfo(
            id = dto.id,
            name = dto.name,
            description = dto.description,
            imageUrl = dto.imageUrl,
            venue = dto.venue,
            dates = dates,
            displayDate = displayDate,
            url = dto.url,
            source = dto.source,
            labels = dto.labels,
            location = dto.location,
        )
    }

    fun encode(response: EventsResponse): EventsResponseDto =
        EventsResponseDto(events = response.events.map(::encode), filters = response.filters)

    fun encode(event: EventInfo): EventInfoDto = EventInfoDto(
        id = event.id,
        name = event.name,
        description = event.description,
        imageUrl = event.imageUrl,
        venue = event.venue,
        dates = event.dates.map { it.toFeedString() },
        displayDate = event.displayDate,
        url = event.url,
        source = event.source,
        labels = event.labels,
        location = event.location,
    )

    private companion object {
        const val MORE_SUFFIX = " + more"
    }
}
