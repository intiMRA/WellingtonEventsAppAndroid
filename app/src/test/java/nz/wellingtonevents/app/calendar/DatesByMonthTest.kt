package nz.wellingtonevents.app.calendar

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

class DatesByMonthTest {
    @Test
    fun datesAreSortedAndGroupedByMonth() {
        val dec5 = LocalDateTime.of(2026, 12, 5, 19, 30)
        val dec1 = LocalDateTime.of(2026, 12, 1, 1, 1)
        val jan9 = LocalDateTime.of(2027, 1, 9, 14, 0)

        val months = datesByMonth(listOf(jan9, dec5, dec1), Locale.UK)

        assertEquals(listOf(MonthDates("Dec", listOf(dec1, dec5)), MonthDates("Jan", listOf(jan9))), months)
    }

    @Test
    fun sameMonthOfDifferentYearsSharesAHeadingAsOnIos() {
        val dec2026 = LocalDateTime.of(2026, 12, 5, 19, 30)
        val jan2027 = LocalDateTime.of(2027, 1, 9, 14, 0)
        val dec2027 = LocalDateTime.of(2027, 12, 5, 19, 30)

        val months = datesByMonth(listOf(dec2027, jan2027, dec2026), Locale.UK)

        assertEquals(listOf(MonthDates("Dec", listOf(dec2026, dec2027)), MonthDates("Jan", listOf(jan2027))), months)
    }
}
