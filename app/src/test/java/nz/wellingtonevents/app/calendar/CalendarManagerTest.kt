package nz.wellingtonevents.app.calendar

import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.testing.FakeCalendarProvider
import nz.wellingtonevents.app.testing.FixedClock
import nz.wellingtonevents.app.testing.calendarEntry
import nz.wellingtonevents.app.testing.runCatchingSuspend
import nz.wellingtonevents.app.testing.testBurger
import nz.wellingtonevents.app.testing.testEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Port of iOS `CalendarManagerTests` (its one case checks the burger event's fields, as
 * [newEventForABurgerSetsItsFields]), plus the iOS insert, search and remove rules for events and burgers.
 */
class CalendarManagerTest {
    private val provider = FakeCalendarProvider()
    private val manager = DefaultCalendarManager(provider, FixedClock)
    private val zone = FixedClock.zone

    private val event = testEvent("1", name = "Wellington Wagyu", venue = "The Burger Joint, Cuba St").copy(
        description = "Premium wagyu burger with truffle mayo",
        url = "https://example.com/burger",
    )
    private val notes = "Premium wagyu burger with truffle mayo\n\nhttps://example.com/burger"

    private fun LocalDateTime.instant(): Instant = atZone(zone).toInstant()

    @Test
    fun saveSetsTheEventFields() = runTest {
        val date = LocalDateTime.of(2026, 12, 5, 19, 30)

        manager.save(event, date)

        val saved = provider.inserted.single()
        assertEquals(7L, saved.calendarId)
        assertEquals("Wellington Wagyu", saved.title)
        assertEquals(notes, saved.notes)
        assertEquals("The Burger Joint, Cuba St", saved.location)
        assertEquals(date.instant(), saved.start)
        assertFalse(saved.isAllDay)
        assertEquals(zone.id, saved.timeZone)
    }

    @Test
    fun timedEventEndsAtTheStartOfTheNextHour() = runTest {
        manager.save(event, LocalDateTime.of(2026, 12, 5, 19, 30))

        assertEquals(LocalDateTime.of(2026, 12, 5, 20, 0).instant(), provider.inserted.single().end)
    }

    @Test
    fun oneMinutePastOneIsSavedAsAWholeUtcDay() = runTest {
        manager.save(event, LocalDateTime.of(2026, 12, 5, 1, 1))

        val saved = provider.inserted.single()
        assertTrue(saved.isAllDay)
        assertEquals(Instant.parse("2026-12-05T00:00:00Z"), saved.start)
        assertEquals(Instant.parse("2026-12-06T00:00:00Z"), saved.end)
        assertEquals(ZoneOffset.UTC.id, saved.timeZone)
    }

    @Test
    fun eventWithoutUrlKeepsJustTheDescription() = runTest {
        manager.save(event.copy(url = ""), LocalDateTime.of(2026, 12, 5, 19, 30))

        assertEquals("Premium wagyu burger with truffle mayo", provider.inserted.single().notes)
    }

    @Test
    fun saveWithoutACalendarFails() = runTest {
        provider.calendarId = null

        val error = runCatchingSuspend { manager.save(event, LocalDateTime.of(2026, 12, 5, 19, 30)) }

        assertTrue(error is CalendarError.NoCalendar)
        assertTrue(provider.inserted.isEmpty())
    }

    @Test
    fun providerFailurePropagates() = runTest {
        provider.failure = CalendarError.AccessDenied()

        val error = runCatchingSuspend { manager.save(event, LocalDateTime.of(2026, 12, 5, 19, 30)) }

        assertTrue(error is CalendarError.AccessDenied)
    }

    @Test
    fun searchRunsFromNowToTheLastDatePlusADay() = runTest {
        val dated = event.copy(dates = listOf(LocalDateTime.of(2026, 12, 5, 19, 30), LocalDateTime.of(2026, 12, 20, 19, 30)))

        manager.find(dated)

        assertEquals(
            FixedClock.instant() to LocalDateTime.of(2026, 12, 21, 19, 0).instant(),
            provider.queriedWindows.single(),
        )
    }

    @Test
    fun findMatchesByTitleFirst() = runTest {
        val byNotes = calendarEntry(id = 1, title = "Other", notes = notes)
        val byTitle = calendarEntry(id = 2, title = "Wellington Wagyu")
        provider.entries += listOf(byNotes, byTitle)

        assertEquals(byTitle, manager.find(event))
    }

    @Test
    fun findFallsBackToNotes() = runTest {
        val byNotes = calendarEntry(id = 1, title = "Renamed", notes = notes)
        provider.entries += listOf(calendarEntry(id = 2, title = "Other"), byNotes)

        assertEquals(byNotes, manager.find(event))
    }

    @Test
    fun findIgnoresEntriesThatEndedBeforeNow() = runTest {
        provider.entries += calendarEntry(title = "Wellington Wagyu", start = FixedClock.instant().minusSeconds(7200))

        assertNull(manager.find(event))
    }

    @Test
    fun findWithoutDatesOrCalendarFindsNothing() = runTest {
        provider.entries += calendarEntry(title = "Wellington Wagyu")

        assertNull(manager.find(event.copy(dates = emptyList())))
        provider.calendarId = null
        assertNull(manager.find(event))
        assertTrue(provider.queriedWindows.isEmpty())
    }

    @Test
    fun removeDeletesEveryTitleMatch() = runTest {
        provider.entries += listOf(
            calendarEntry(id = 1, title = "Wellington Wagyu"),
            calendarEntry(id = 2, title = "Other", notes = notes),
            calendarEntry(id = 3, title = "Wellington Wagyu"),
        )

        assertTrue(manager.remove(event))
        assertEquals(listOf(1L, 3L), provider.deletedIds)
    }

    @Test
    fun removeWithoutACalendarDoesNothing() = runTest {
        provider.calendarId = null
        provider.entries += calendarEntry(title = "Wellington Wagyu")

        assertFalse(manager.remove(event))
        assertTrue(provider.deletedIds.isEmpty())
    }

    @Test
    fun entryReadsTheCurrentEvent() = runTest {
        val entry = calendarEntry(id = 4)
        provider.entries += entry

        assertEquals(entry, manager.entry(4))
        assertNull(manager.entry(5))
    }

    /** iOS `CalendarManagerTests.makeBurger`. */
    private val burger = testBurger(
        id = "burger-1",
        name = "Wellington Wagyu",
        venue = "The Burger Joint, Cuba St",
        price = 25.0,
        beerMatchPrice = 32.0,
        sidesIncluded = true,
        coordinates = Location(lat = -41.2865, long = 174.7762),
        description = "Premium wagyu burger with truffle mayo",
        url = "https://example.com/burger",
    )

    @Test
    fun newEventForABurgerSetsItsFields() {
        val draft = burger.calendarDraft()

        assertEquals("Wellington Wagyu", draft.title)
        assertEquals(notes, draft.notes)
        assertEquals("The Burger Joint, Cuba St", draft.location)
    }

    @Test
    fun findBurgerSearchesFromNowToTwoMonthsAheadOfThisHour() = runTest {
        manager.findBurger(burger)

        val end = LocalDateTime.of(2027, 2, 3, 13, 0).instant()
        assertEquals(listOf(FixedClock.instant() to end), provider.queriedWindows)
    }

    @Test
    fun findBurgerSearchesEveryVisibleCalendar() = runTest {
        manager.findBurger(burger)

        assertEquals(listOf<Long?>(null), provider.queriedCalendarIds)
    }

    @Test
    fun findBurgerMatchesTitleBeforeNotes() = runTest {
        val byNotes = calendarEntry(id = 1, title = "Other", notes = notes)
        val byTitle = calendarEntry(id = 2, title = "Wellington Wagyu")
        provider.entries += listOf(byNotes, byTitle)

        assertEquals(byTitle, manager.findBurger(burger))
    }

    @Test
    fun findBurgerFallsBackToNotes() = runTest {
        val byNotes = calendarEntry(id = 1, title = "Renamed", notes = notes)
        provider.entries += listOf(calendarEntry(id = 2, title = "Other"), byNotes)

        assertEquals(byNotes, manager.findBurger(burger))
    }

    @Test
    fun findBurgerWithoutACalendarFindsNothing() = runTest {
        provider.calendarId = null
        provider.entries += calendarEntry(title = "Wellington Wagyu")

        assertNull(manager.findBurger(burger))
        assertTrue(provider.queriedWindows.isEmpty())
    }

    @Test
    fun burgersInCalendarSearchesOnce() = runTest {
        provider.entries += calendarEntry(title = "Wellington Wagyu")

        val found = manager.burgersInCalendar(listOf(burger, testBurger(id = "other", name = "Other Burger")))

        assertEquals(setOf("burger-1"), found)
        assertEquals(1, provider.queriedWindows.size)
    }
}
