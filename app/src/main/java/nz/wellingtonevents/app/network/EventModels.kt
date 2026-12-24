package nz.wellingtonevents.app.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import java.time.LocalDateTime

/** The events feed: events plus the filter values the scraper found. */
data class EventsResponse(
    val events: List<EventInfo>,
    val filters: Filters?,
)

@Serializable
data class Filters(
    val eventTypes: List<String>,
    val sources: List<String>,
)

@Serializable
data class Location(
    val lat: Double,
    val long: Double,
)

/**
 * One event. [dates] are upcoming wall-clock times in the device time zone, de-duplicated and in feed
 * order (see [EventDecoder]).
 */
data class EventInfo(
    val id: String,
    val name: String,
    val description: String,
    val imageUrl: String?,
    val venue: String,
    val dates: List<LocalDateTime>,
    val displayDate: String,
    val url: String,
    val source: String,
    val labels: List<String>,
    val location: Location?,
)

/** Events that still have a date, one per id, sorted by their first date, as the iOS list shows them. */
fun List<EventInfo>.upcomingSorted(): List<EventInfo> =
    filter { it.dates.isNotEmpty() }.distinctBy { it.id }.sortedBy { it.dates.first() }

/** The feed's wire format for [EventsResponse]; also the cache format. */
@Serializable
data class EventsResponseDto(
    val events: List<EventInfoDto>,
    val filters: Filters? = null,
)

/** The feed's wire format for [EventInfo]; `location` is sent as `coordinates`. */
@Serializable
data class EventInfoDto(
    val id: String,
    val name: String,
    val description: String,
    val imageUrl: String? = null,
    val venue: String,
    val dates: List<String>? = null,
    val displayDate: String,
    val url: String,
    val source: String,
    @Serializable(with = LenientLabelsSerializer::class) val labels: List<String> = emptyList(),
    @SerialName("coordinates") val location: Location? = null,
)

/** As on iOS, `labels` that is null or isn't a list of strings decodes as no labels instead of failing the feed. */
internal object LenientLabelsSerializer : JsonTransformingSerializer<List<String>>(ListSerializer(String.serializer())) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        (element as? JsonArray)?.takeIf { labels -> labels.all { it is JsonPrimitive && it.isString } }
            ?: JsonArray(emptyList())
}
