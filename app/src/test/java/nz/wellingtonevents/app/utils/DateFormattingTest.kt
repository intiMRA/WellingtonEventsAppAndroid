package nz.wellingtonevents.app.utils

import nz.wellingtonevents.app.testing.FixedClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

class DateFormattingTest {
    @Test
    fun feedDateRoundTrips() {
        assertEquals("2099-03-14-19:30", "2099-03-14-19:30".toFeedDate()?.toFeedString())
    }

    @Test
    fun unreadableFeedDateIsNull() {
        assertNull("14/03/2099".toFeedDate())
    }

    @Test
    fun oneMinutePastOneIsAllDay() {
        assertTrue(LocalDateTime.of(2099, 3, 14, 1, 1).displayAsAllDay)
    }

    @Test
    fun otherTimesAreNotAllDay() {
        listOf(1 to 0, 1 to 2, 13 to 1, 0 to 1).forEach { (hour, minute) ->
            assertFalse(LocalDateTime.of(2099, 3, 14, hour, minute).displayAsAllDay)
        }
    }

    @Test
    fun firstValidDateSkipsPastDates() {
        val now = LocalDateTime.now(FixedClock)
        assertEquals(now.plusHours(1), listOf(now.minusHours(1), now.plusHours(1)).firstValidDate(FixedClock))
        assertNull(listOf(now.minusHours(1)).firstValidDate(FixedClock))
    }

    @Test
    fun firstValidDateKeepsTodaysAllDayDate() {
        val today = LocalDateTime.now(FixedClock).toLocalDate()
        val allDayToday = today.atTime(1, 1)
        assertEquals(allDayToday, listOf(today.minusDays(1).atTime(1, 1), allDayToday).firstValidDate(FixedClock))
    }

    @Test
    fun firstValidDateIncludesNow() {
        val now = LocalDateTime.now(FixedClock)
        assertEquals(now, listOf(now).firstValidDate(FixedClock))
    }

    @Test
    fun addingHourStartsFromTheTopOfTheHour() {
        assertEquals(LocalDateTime.of(2099, 3, 14, 20, 0), LocalDateTime.of(2099, 3, 14, 19, 30).addingHour())
    }

    @Test
    fun addingDayStartsFromTheTopOfTheHour() {
        assertEquals(LocalDateTime.of(2099, 3, 15, 19, 0), LocalDateTime.of(2099, 3, 14, 19, 30).addingDay())
    }

    @Test
    fun startWithinTenMinutesIsNow() {
        val now = LocalDateTime.now(FixedClock)
        assertEquals(StartProximity.Now, now.startProximity(FixedClock))
        assertEquals(StartProximity.Now, now.plusMinutes(10).startProximity(FixedClock))
    }

    @Test
    fun startWithinThirtyMinutesIsSoon() {
        val now = LocalDateTime.now(FixedClock)
        assertEquals(StartProximity.Soon, now.plusMinutes(11).startProximity(FixedClock))
        assertEquals(StartProximity.Soon, now.plusMinutes(30).startProximity(FixedClock))
    }

    @Test
    fun startAnHourAwayIsLater() {
        val now = LocalDateTime.now(FixedClock)
        assertEquals(StartProximity.Later, now.plusMinutes(31).startProximity(FixedClock))
        assertEquals(StartProximity.Later, now.plusMinutes(45).startProximity(FixedClock))
        assertEquals(StartProximity.Later, now.plusMinutes(65).startProximity(FixedClock))
    }

    @Test
    fun cacheDayIsTodayInTheClockZone() {
        assertEquals("03-12-2026", cacheDayString(FixedClock))
        assertTrue(isCacheDayToday("03-12-2026", FixedClock))
        assertFalse(isCacheDayToday("02-12-2026", FixedClock))
        assertFalse(isCacheDayToday("garbage", FixedClock))
        assertFalse(isCacheDayToday(null, FixedClock))
    }
}

/** Port of the quick-date tests in iOS `DateFormattingTests`, at fixed dates. */
class QuickDateRangesTest {
    private val today = LocalDate.of(2026, 12, 3)

    @Test
    fun tomorrowIsTheNextDay() {
        assertEquals(today.plusDays(1), QuickDateRanges.tomorrow(FixedClock))
    }

    @Test
    fun weekendRangeIsTheComingOrCurrentSaturdayAndSunday() {
        val monday = LocalDate.of(2099, 3, 16)
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)
        val saturdayOfThatWeek = monday.plusDays(5)
        for (dayOffset in 0L until 7L) {
            val range = QuickDateRanges.weekend(monday.plusDays(dayOffset))

            assertEquals(DayOfWeek.SATURDAY, range.start.dayOfWeek)
            assertEquals(saturdayOfThatWeek, range.start)
            assertEquals(range.start.plusDays(1), range.end)
        }
    }

    @Test
    fun weekendRangeOnSundayCoversToday() {
        val sunday = LocalDate.of(2099, 3, 22)
        assertEquals(DayOfWeek.SUNDAY, sunday.dayOfWeek)

        assertEquals(sunday, QuickDateRanges.weekend(sunday).end)
    }

    @Test
    fun weekRangeStartsTodayAndEndsOnTheSundayAfterTheWeekStarted() {
        // Thursday 03/12/2026: the week began on Sunday 29/11, so it ends 7 days later.
        assertEquals(DayRange(today, LocalDate.of(2026, 12, 6)), QuickDateRanges.week(FixedClock))
    }

    @Test
    fun nextWeekRangeIsTheFollowingMondayToSunday() {
        assertEquals(DayRange(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13)), QuickDateRanges.nextWeek(FixedClock))
    }

    @Test
    fun nextMonthRangeCoversTheWholeNextMonthAcrossTheYearEnd() {
        assertEquals(DayRange(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31)), QuickDateRanges.nextMonth(FixedClock))
    }

    @Test
    fun monthRangeRunsFromTodayToTheLastDayOfThisMonth() {
        assertEquals(DayRange(today, LocalDate.of(2026, 12, 31)), QuickDateRanges.month(FixedClock))
    }
}
