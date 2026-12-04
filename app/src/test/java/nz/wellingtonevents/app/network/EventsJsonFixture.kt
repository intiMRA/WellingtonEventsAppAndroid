package nz.wellingtonevents.app.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Builds feed JSON for tests; port of iOS `EventsJSONFixture`. */
object EventsJsonFixture {
    const val FUTURE_DATE = "2099-03-14-19:30"
    const val LATER_FUTURE_DATE = "2099-03-20-10:00"
    const val PAST_DATE = "2000-01-01-10:00"

    fun event(
        id: String = "event-1",
        dates: List<String>? = listOf(FUTURE_DATE),
        displayDate: String = "Sat 14 Mar",
        labels: List<String>? = listOf("Music"),
        coordinates: Location? = Location(lat = -41.2925, long = 174.7766),
    ): JsonObject = buildJsonObject {
        put("id", id)
        put("name", "Jazz Night")
        put("description", "Live jazz")
        put("venue", "Meow")
        dates?.let { put("dates", JsonArray(it.map(::JsonPrimitive))) }
        put("displayDate", displayDate)
        put("url", "https://example.com/$id")
        put("source", "Eventfinda")
        labels?.let { put("labels", JsonArray(it.map(::JsonPrimitive))) }
        coordinates?.let {
            put("coordinates", buildJsonObject { put("lat", it.lat); put("long", it.long) })
        }
    }

    fun response(vararg events: JsonObject, includeFilters: Boolean = true): String = buildJsonObject {
        put("events", buildJsonArray { events.forEach { add(it) } })
        if (includeFilters) {
            put("filters", buildJsonObject {
                put("eventTypes", JsonArray(listOf(JsonPrimitive("Music"))))
                put("sources", JsonArray(listOf(JsonPrimitive("Eventfinda"))))
            })
        }
    }.toString()

    fun responseDto(vararg events: JsonObject): EventsResponseDto =
        AppJson.decodeFromString(EventsResponseDto.serializer(), response(*events))
}
