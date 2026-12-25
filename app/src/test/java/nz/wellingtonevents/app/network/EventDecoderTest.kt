package nz.wellingtonevents.app.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nz.wellingtonevents.app.network.EventsJsonFixture.FUTURE_DATE
import nz.wellingtonevents.app.network.EventsJsonFixture.LATER_FUTURE_DATE
import nz.wellingtonevents.app.network.EventsJsonFixture.PAST_DATE
import nz.wellingtonevents.app.network.EventsJsonFixture.event
import nz.wellingtonevents.app.network.EventsJsonFixture.response
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.utils.DateFormats
import nz.wellingtonevents.app.utils.toFeedDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/** Port of iOS `EventInfoDecodingTests`. */
class EventDecoderTest {
    private val locale = Locale.forLanguageTag("en-NZ")
    private val decoder = EventDecoder(FixedClock, locale)

    private fun decode(json: String): EventsResponse =
        decoder.decode(AppJson.decodeFromString(EventsResponseDto.serializer(), json))

    private fun decodeEvent(json: String): EventInfo = decode(json).events.single()

    @Test
    fun decodesDatesInTheDashedFormat() {
        val decoded = decodeEvent(response(event(dates = listOf(FUTURE_DATE))))
        assertEquals(listOf(FUTURE_DATE.toFeedDate()), decoded.dates)
    }

    @Test
    fun dropsPastDates() {
        val decoded = decodeEvent(response(event(dates = listOf(PAST_DATE, FUTURE_DATE))))
        assertEquals(listOf(FUTURE_DATE.toFeedDate()), decoded.dates)
    }

    @Test
    fun keepsAnAllDayDateThroughItsDay() {
        val decoded = decodeEvent(response(event(dates = listOf("2026-12-02-01:01", "2026-12-03-01:01"))))
        assertEquals(listOf("2026-12-03-01:01".toFeedDate()), decoded.dates)
    }

    @Test
    fun dropsUnparseableDates() {
        val decoded = decodeEvent(response(event(dates = listOf("14/03/2099", FUTURE_DATE))))
        assertEquals(listOf(FUTURE_DATE.toFeedDate()), decoded.dates)
    }

    @Test
    fun removesDuplicateDatesKeepingOrder() {
        val decoded = decodeEvent(response(event(dates = listOf(LATER_FUTURE_DATE, FUTURE_DATE, LATER_FUTURE_DATE))))
        assertEquals(listOf(LATER_FUTURE_DATE.toFeedDate(), FUTURE_DATE.toFeedDate()), decoded.dates)
    }

    @Test
    fun missingDatesGiveNoDates() {
        val decoded = decodeEvent(response(event(dates = null)))
        assertEquals(emptyList<Any>(), decoded.dates)
    }

    @Test
    fun rebuildsPlusMoreDisplayDateWhenOnlyOneDateRemains() {
        val decoded = decodeEvent(
            response(event(dates = listOf(PAST_DATE, FUTURE_DATE), displayDate = "Sat 01 Jan + more")),
        )
        val expected = FUTURE_DATE.toFeedDate()?.format(DateFormats.shortDisplay(locale))
        assertEquals(expected, decoded.displayDate)
    }

    @Test
    fun keepsPlusMoreDisplayDateWhenSeveralDatesRemain() {
        val decoded = decodeEvent(
            response(event(dates = listOf(FUTURE_DATE, LATER_FUTURE_DATE), displayDate = "Sat 14 Mar + more")),
        )
        assertEquals("Sat 14 Mar + more", decoded.displayDate)
    }

    @Test
    fun decodesCoordinatesKeyIntoLocation() {
        val decoded = decodeEvent(response(event(coordinates = Location(lat = -41.29, long = 174.78))))
        assertEquals(Location(lat = -41.29, long = 174.78), decoded.location)
    }

    @Test
    fun missingCoordinatesGiveNoLocation() {
        assertNull(decodeEvent(response(event(coordinates = null))).location)
    }

    @Test
    fun missingLabelsGiveEmptyLabels() {
        assertEquals(emptyList<String>(), decodeEvent(response(event(labels = null))).labels)
    }

    @Test
    fun nullLabelsGiveEmptyLabels() {
        val event = JsonObject(event(labels = null) + ("labels" to JsonNull))

        assertEquals(emptyList<String>(), decodeEvent(response(event)).labels)
    }

    @Test
    fun wronglyTypedLabelsGiveEmptyLabels() {
        val text = JsonObject(event(labels = null) + ("labels" to JsonPrimitive("Music")))
        val numbers = JsonObject(event(labels = null) + ("labels" to JsonArray(listOf(JsonPrimitive(1)))))

        assertEquals(emptyList<String>(), decodeEvent(response(text)).labels)
        assertEquals(emptyList<String>(), decodeEvent(response(numbers)).labels)
    }

    @Test
    fun encodingRoundTripsDatesLabelsAndLocation() {
        val original = decodeEvent(
            response(event(dates = listOf(FUTURE_DATE, LATER_FUTURE_DATE), labels = listOf("Music", "Outdoors"))),
        )
        val json = AppJson.encodeToString(EventInfoDto.serializer(), decoder.encode(original))
        val roundTripped = decoder.decode(AppJson.decodeFromString(EventInfoDto.serializer(), json))
        assertEquals(original, roundTripped)
    }

    @Test
    fun responseDecodesFilters() {
        val decoded = decode(response(event()))
        assertEquals(Filters(eventTypes = listOf("Music"), sources = listOf("Eventfinda")), decoded.filters)
        assertEquals(listOf("event-1"), decoded.events.map { it.id })
    }

    @Test
    fun responseWithoutFiltersDecodesNilFilters() {
        assertNull(decode(response(event(), includeFilters = false)).filters)
    }

    @Test
    fun upcomingSortedDropsEventsWithoutDatesAndSortsByFirstDate() {
        val decoded = decode(
            response(
                event(id = "later", dates = listOf(LATER_FUTURE_DATE)),
                event(id = "past", dates = listOf(PAST_DATE)),
                event(id = "sooner", dates = listOf(FUTURE_DATE)),
            ),
        )
        assertEquals(listOf("sooner", "later"), decoded.events.upcomingSorted().map { it.id })
    }
}
