package nz.wellingtonevents.app.filters

import androidx.annotation.StringRes
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.utils.DayRange
import nz.wellingtonevents.app.utils.QuickDateRanges
import java.time.Clock
import java.time.LocalDate

/** Port of iOS `QuickDateType`, in its order. */
enum class QuickDateType(@param:StringRes val title: Int) {
    Today(R.string.today),
    Tomorrow(R.string.tomorrow),
    ThisWeek(R.string.this_week),
    ThisWeekend(R.string.this_weekend),
    NextWeek(R.string.next_week),
    ThisMonth(R.string.this_month),
    NextMonth(R.string.next_month),
    ;

    /** iOS `QuickDateFilter.getDateRange`. */
    fun range(clock: Clock): DayRange = when (this) {
        Today -> LocalDate.now(clock).let { DayRange(it, it) }
        Tomorrow -> QuickDateRanges.tomorrow(clock).let { DayRange(it, it) }
        ThisWeek -> QuickDateRanges.week(clock)
        ThisWeekend -> QuickDateRanges.weekend(LocalDate.now(clock))
        NextWeek -> QuickDateRanges.nextWeek(clock)
        ThisMonth -> QuickDateRanges.month(clock)
        NextMonth -> QuickDateRanges.nextMonth(clock)
    }
}

/** Events with any date from [startDate] to [endDate], by day, both included. */
data class DateFilter(val startDate: LocalDate, val endDate: LocalDate) : EventFilter {
    override val id = FilterId.Date
    override fun matches(event: EventInfo) = event.hasDateIn(DayRange(startDate, endDate))
}

/** Events with any date in [type]'s range, worked out again on every match as iOS does. */
data class QuickDateFilter(val type: QuickDateType, private val clock: Clock) : EventFilter {
    override val id = FilterId.QuickDate
    override fun matches(event: EventInfo) = event.hasDateIn(type.range(clock))
}

private fun EventInfo.hasDateIn(range: DayRange): Boolean = dates.any { it.toLocalDate() in range }
