package nz.wellingtonevents.app.filters

import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.LatitudeKmCalculator
import nz.wellingtonevents.app.testing.Tomorrow
import nz.wellingtonevents.app.testing.testEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Port of the event filters in iOS `FilterTests`. */
class EventFiltersTest {
    @Test
    fun eventTypesFilterMatchesCorrectTypeAndRejectsWrongType() {
        assertTrue(EventTypesFilter(listOf("Concert")).matches(testEvent("1", labels = listOf("Concert"))))
        assertFalse(EventTypesFilter(listOf("Concert")).matches(testEvent("1", labels = listOf("Comedy"))))
    }

    @Test
    fun sourcesFilterMatchesCorrectSourceAndRejectsWrongSource() {
        assertTrue(SourcesFilter(listOf("Eventfinda")).matches(testEvent("1", source = "Eventfinda")))
        assertFalse(SourcesFilter(listOf("Eventfinda")).matches(testEvent("1", source = "Humanitix")))
    }

    @Test
    fun oneOfFilterMatchesSingleDateAndRejectsMultipleDates() {
        assertTrue(OneOfFilter.matches(testEvent("1")))
        assertFalse(OneOfFilter.matches(testEvent("1", dates = listOf(Tomorrow, Tomorrow.plusDays(1)))))
    }

    @Test
    fun multipleDatesFilterMatchesMultipleDatesAndRejectsSingleDate() {
        assertTrue(MultipleDatesFilter.matches(testEvent("1", dates = listOf(Tomorrow, Tomorrow.plusDays(1)))))
        assertFalse(MultipleDatesFilter.matches(testEvent("1")))
    }

    @Test
    fun favouritesFilterMatchesById() {
        assertTrue(FavouritesFilter(setOf("1")).matches(testEvent("1")))
        assertFalse(FavouritesFilter(setOf("1")).matches(testEvent("2")))
    }

    @Test
    fun searchFilterMatchesAlwaysReturnsTrue() {
        assertTrue(SearchFilter("anything").matches(testEvent("1")))
    }

    @Test
    fun searchFilterExecuteReordersEventsByNamePrefix() {
        val events = listOf(
            testEvent("1", name = "Another Event", venue = "Other"),
            testEvent("2", name = "Test Event", venue = "Other"),
            testEvent("3", name = "Contains test word", venue = "Other"),
        )

        val result = SearchFilter("test").execute(events)

        assertEquals(listOf("2", "3"), result.map { it.id })
    }

    @Test
    fun searchFilterExecuteIncludesVenueMatches() {
        val events = listOf(testEvent("1", venue = "Cuba St Bar"), testEvent("2", venue = "Courtney Place"))

        assertEquals(listOf("1"), SearchFilter("cuba").execute(events).map { it.id })
    }

    @Test
    fun dateFilterMatchesEventWithinRange() {
        val today = LocalDate.now(FixedClock)
        val filter = DateFilter(today.minusDays(1), today.plusDays(1))

        assertTrue(filter.matches(testEvent("1", dates = listOf(LocalDateTime.now(FixedClock)))))
    }

    @Test
    fun dateFilterRejectsEventOutsideRange() {
        val today = LocalDate.now(FixedClock)
        val filter = DateFilter(today.plusDays(5), today.plusDays(10))

        assertFalse(filter.matches(testEvent("1", dates = listOf(LocalDateTime.now(FixedClock)))))
    }

    @Test
    fun dateFilterIncludesBothEndDaysWhateverTheTime() {
        val start = LocalDate.of(2026, 12, 5)
        val filter = DateFilter(start, start.plusDays(2))

        assertTrue(filter.matches(testEvent("1", dates = listOf(start.atTime(23, 59)))))
        assertTrue(filter.matches(testEvent("2", dates = listOf(start.plusDays(2).atStartOfDay()))))
        assertFalse(filter.matches(testEvent("3", dates = listOf(start.plusDays(3).atStartOfDay()))))
    }

    @Test
    fun dateFilterMatchesWhenAnyDateIsInRange() {
        val start = LocalDate.of(2026, 12, 5)
        val event = testEvent("1", dates = listOf(start.minusDays(1).atTime(12, 0), start.atTime(12, 0)))

        assertTrue(DateFilter(start, start).matches(event))
    }

    @Test
    fun quickDateFilterUsesTheRangeOfItsType() {
        val tomorrowFilter = QuickDateFilter(QuickDateType.Tomorrow, FixedClock)

        assertTrue(tomorrowFilter.matches(testEvent("1", dates = listOf(Tomorrow))))
        assertFalse(QuickDateFilter(QuickDateType.Today, FixedClock).matches(testEvent("1", dates = listOf(Tomorrow))))
    }

    @Test
    fun movingFromPastToMovesToWithIt() {
        val today = LocalDate.now(FixedClock)
        val selection = DatesSelection(startDate = today, endDate = today.plusDays(2), quickDate = null)

        assertEquals(selection.copy(startDate = today.plusDays(1)), selection.movingStart(today.plusDays(1)))
        assertEquals(
            DatesSelection(startDate = today.plusDays(5), endDate = today.plusDays(5), quickDate = null),
            selection.movingStart(today.plusDays(5)),
        )
    }

    @Test
    fun distanceFilterRejectsEventWithNoLocation() {
        val filter = DistanceFilter(10.0, userLocation = Location(-41.29, 174.78), LatitudeKmCalculator)

        assertFalse(filter.matches(testEvent("1", location = null)))
    }

    @Test
    fun distanceFilterRejectsEverythingWithNoUserLocation() {
        val filter = DistanceFilter(10.0, userLocation = null, LatitudeKmCalculator)

        assertFalse(filter.matches(testEvent("1")))
    }

    @Test
    fun distanceFilterIncludesTheBound() {
        val user = Location(lat = 0.0, long = 0.0)
        val filter = DistanceFilter(10.0, user, LatitudeKmCalculator)

        assertTrue(filter.matches(testEvent("1", location = Location(lat = 10.0, long = 0.0))))
        assertFalse(filter.matches(testEvent("2", location = Location(lat = 10.5, long = 0.0))))
    }
}
