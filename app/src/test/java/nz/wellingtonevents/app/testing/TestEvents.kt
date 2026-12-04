package nz.wellingtonevents.app.testing

import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.Location
import java.time.LocalDateTime

/** Tomorrow at noon relative to [FixedClock]. */
val Tomorrow: LocalDateTime = LocalDateTime.now(FixedClock).plusDays(1).withHour(12).withMinute(0)

/** Port of the iOS test helper `makeEvent`. */
fun testEvent(
    id: String,
    name: String = "Test Event",
    venue: String = "Test Venue",
    source: String = "TestSource",
    labels: List<String> = listOf("Concert"),
    dates: List<LocalDateTime> = listOf(Tomorrow),
    location: Location? = Location(lat = -41.29, long = 174.78),
) = EventInfo(
    id = id,
    name = name,
    description = "Description",
    imageUrl = null,
    venue = venue,
    dates = dates,
    displayDate = "Fri 04 Dec",
    url = "https://example.com/$id",
    source = source,
    labels = labels,
    location = location,
)
