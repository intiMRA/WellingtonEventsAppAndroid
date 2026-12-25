package nz.wellingtonevents.app.utils

import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** The feed's and the cache's date formats, as on iOS (`Date+Formatting.swift`). Dates the app formats for display use [DisplayDateFormats]; a card shows the feed's own display date. */
object DateFormats {
    /** Feed dates: `yyyy-MM-dd-HH:mm`. */
    val feed: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH:mm", Locale.ROOT)

    /** Cache dates: `dd-MM-yyyy`. */
    val cacheDay: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT)

    /** The feed's display-date format: `EEE dd MMM`, e.g. "Sat 14 Mar", in [locale]. */
    fun shortDisplay(locale: Locale = Locale.getDefault()): DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE dd MMM", locale)
}

/** The feed marks an event with no start time as 01:01 (iOS `displayAsAllDay`). */
val LocalDateTime.displayAsAllDay: Boolean
    get() = hour == ALL_DAY_HOUR && minute == ALL_DAY_MINUTE

/** iOS `addingHours(hours: 1)`: the start of this hour plus one hour, so 19:30 gives 20:00. */
fun LocalDateTime.addingHour(): LocalDateTime = truncatedTo(ChronoUnit.HOURS).plusHours(1)

/** iOS `addingDay()`: the start of this hour plus one day. */
fun LocalDateTime.addingDay(): LocalDateTime = truncatedTo(ChronoUnit.HOURS).plusDays(1)

/** iOS `addingMonths`: [months] after the start of this hour. */
fun LocalDateTime.addingMonths(months: Long): LocalDateTime = truncatedTo(ChronoUnit.HOURS).plusMonths(months)

/** An all-day date (01:01) whose day is [now]'s day or later; its marker time says nothing about when it ends. */
fun LocalDateTime.isAllDayFrom(now: LocalDateTime): Boolean = displayAsAllDay && !toLocalDate().isBefore(now.toLocalDate())

/** iOS `firstValidDate`: the first date that is now or later, in list order; an all-day date lasts its whole day. */
fun List<LocalDateTime>.firstValidDate(clock: Clock): LocalDateTime? {
    val now = LocalDateTime.now(clock)
    return firstOrNull { !it.isBefore(now) || it.isAllDayFrom(now) }
}

/** How close an event's start is, for the details screen's "Happening now!"/"Happening soon!". */
enum class StartProximity { Now, Soon, Later }

/**
 * Now within [HAPPENING_NOW_MINUTES] minutes of [this], soon within [HAPPENING_SOON_MINUTES]. iOS compares
 * only the minutes component, so it also says "now" an hour later; this uses the whole time until the start.
 */
fun LocalDateTime.startProximity(clock: Clock): StartProximity {
    val minutesUntilStart = Duration.between(LocalDateTime.now(clock), this).toMinutes()
    return when (minutesUntilStart) {
        in 0..HAPPENING_NOW_MINUTES -> StartProximity.Now
        in 0..HAPPENING_SOON_MINUTES -> StartProximity.Soon
        else -> StartProximity.Later
    }
}

private const val ALL_DAY_HOUR = 1
private const val ALL_DAY_MINUTE = 1
private const val HAPPENING_NOW_MINUTES = 10L
private const val HAPPENING_SOON_MINUTES = 30L

/** Parses a feed date, or returns null when it isn't `yyyy-MM-dd-HH:mm`. */
fun String.toFeedDate(): LocalDateTime? = try {
    LocalDateTime.parse(this, DateFormats.feed)
} catch (_: DateTimeParseException) {
    null
}

fun LocalDateTime.toFeedString(): String = format(DateFormats.feed)

/** Today's date as the iOS cache stores it (`dd-MM-yyyy`). */
fun cacheDayString(clock: Clock): String = LocalDate.now(clock).format(DateFormats.cacheDay)

/** Whether [stored] (a `dd-MM-yyyy` cache date) is today; false when it can't be read. */
fun isCacheDayToday(stored: String?, clock: Clock): Boolean {
    if (stored == null) return false
    return try {
        LocalDate.parse(stored, DateFormats.cacheDay) == LocalDate.now(clock)
    } catch (_: DateTimeParseException) {
        false
    }
}

/** Days from [start] to [end], both included. */
data class DayRange(val start: LocalDate, val end: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date in start..end
}

/**
 * The iOS quick-date ranges (`Date+Formatting`), quirks included. iOS uses a Gregorian calendar whose
 * week starts on Sunday, and ranges that start "now" start today.
 */
object QuickDateRanges {
    fun tomorrow(clock: Clock): LocalDate = LocalDate.now(clock).plusDays(1)

    /** Today to the last day of this month. */
    fun month(clock: Clock): DayRange {
        val today = LocalDate.now(clock)
        return DayRange(today, today.withDayOfMonth(1).plusMonths(1).minusDays(1))
    }

    fun nextMonth(clock: Clock): DayRange {
        val start = LocalDate.now(clock).withDayOfMonth(1).plusMonths(1)
        return DayRange(start, start.plusMonths(1).minusDays(1))
    }

    /** Today to the Sunday after this week's Sunday (start of week + 7 days). */
    fun week(clock: Clock): DayRange {
        val today = LocalDate.now(clock)
        return DayRange(today, startOfWeek(today).plusDays(DAYS_IN_WEEK))
    }

    /** Start of week + 8 days (next Monday) to 6 days later (that Sunday). */
    fun nextWeek(clock: Clock): DayRange {
        val start = startOfWeek(LocalDate.now(clock)).plusDays(DAYS_IN_WEEK + 1)
        return DayRange(start, start.plusDays(DAYS_IN_WEEK - 1))
    }

    /** The coming Saturday and Sunday; on a Sunday, yesterday and today. */
    fun weekend(today: LocalDate): DayRange {
        val weekday = today.iosWeekday()
        val daysUntilSaturday = if (weekday == IOS_SUNDAY) -1 else IOS_SATURDAY - weekday
        val start = today.plusDays(daysUntilSaturday.toLong())
        return DayRange(start, start.plusDays(1))
    }

    private fun startOfWeek(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

    /** iOS `Calendar.component(.weekday)`: Sunday is 1, Saturday is 7. */
    private fun LocalDate.iosWeekday(): Int = dayOfWeek.value % DAYS_IN_WEEK.toInt() + 1

    private const val DAYS_IN_WEEK = 7L
    private const val IOS_SUNDAY = 1
    private const val IOS_SATURDAY = 7
}
