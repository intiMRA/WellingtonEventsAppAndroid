package nz.wellingtonevents.app.calendar

import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.utils.addingDay
import nz.wellingtonevents.app.utils.addingHour
import nz.wellingtonevents.app.utils.addingMonths
import nz.wellingtonevents.app.utils.displayAsAllDay
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Port of iOS `CalendarManager`: the app's events in the device calendar. Calls throw [CalendarError]. */
interface CalendarManager {
    /** Adds [event] at [date] to the default calendar. */
    suspend fun save(event: EventInfo, date: LocalDateTime)

    /**
     * Removes [event]'s entries, matched by title, from now to its last date. Returns false when it couldn't
     * search (no dates, or no calendar), as iOS returns before updating its records.
     */
    suspend fun remove(event: EventInfo): Boolean

    /** [event]'s entry, matched by title, else by notes; null when there's none. */
    suspend fun find(event: EventInfo): CalendarEntry?

    /** The entry [id] as it is now; null when it was deleted. */
    suspend fun entry(id: Long): CalendarEntry?

    /** [burger]'s entry from now to two months ahead, matched by title, else by notes; null when there's none. */
    suspend fun findBurger(burger: BurgerModel): CalendarEntry?

    /** The ids of the [burgers] that [findBurger] would find, from one search. */
    suspend fun burgersInCalendar(burgers: List<BurgerModel>): Set<String>
}

/**
 * [CalendarManager] on [provider]. Timed events last until the start of the next hour (iOS `addingHours`);
 * 01:01 means all day. Android has no URL field, so the URL goes on its own line after the description.
 */
class DefaultCalendarManager(
    private val provider: CalendarProvider,
    private val clock: Clock,
) : CalendarManager {
    override suspend fun save(event: EventInfo, date: LocalDateTime) {
        val calendarId = provider.defaultCalendarId() ?: throw CalendarError.NoCalendar()
        provider.insert(newCalendarEvent(event, date, calendarId))
    }

    override suspend fun remove(event: EventInfo): Boolean {
        val matches = searchWindowEntries(event) ?: return false
        matches.filter { it.title == event.name }.forEach { provider.delete(it.id) }
        return true
    }

    override suspend fun find(event: EventInfo): CalendarEntry? {
        val entries = searchWindowEntries(event) ?: return null
        return entries.firstOrNull { it.title == event.name } ?: entries.firstOrNull { it.notes == notes(event) }
    }

    override suspend fun entry(id: Long): CalendarEntry? = provider.event(id)

    override suspend fun findBurger(burger: BurgerModel): CalendarEntry? =
        burgerSearchEntries()?.let { burger.matchIn(it) }

    override suspend fun burgersInCalendar(burgers: List<BurgerModel>): Set<String> {
        if (burgers.isEmpty()) return emptySet()
        val entries = burgerSearchEntries() ?: return emptySet()
        return burgers.filter { it.matchIn(entries) != null }.mapTo(HashSet()) { it.id }
    }

    /**
     * iOS `retrieveBurger`'s window, now to two months ahead, in every visible calendar: the calendar app
     * chooses where a new burger event goes. Null with no calendar to add to.
     */
    private suspend fun burgerSearchEntries(): List<CalendarEntry>? {
        provider.defaultCalendarId() ?: return null
        val end = LocalDateTime.now(clock).addingMonths(BURGER_SEARCH_MONTHS).atZone(clock.zone).toInstant()
        return provider.eventsInVisibleCalendars(from = clock.instant(), to = end)
    }

    private fun BurgerModel.matchIn(entries: List<CalendarEntry>): CalendarEntry? =
        entries.firstOrNull { it.title == name } ?: entries.firstOrNull { it.notes == calendarDraft().notes }

    /** Entries in the default calendar from now to [event]'s last date plus a day; null when iOS can't search. */
    private suspend fun searchWindowEntries(event: EventInfo): List<CalendarEntry>? {
        val lastDate = event.dates.lastOrNull() ?: return null
        val calendarId = provider.defaultCalendarId() ?: return null
        return provider.events(calendarId, from = clock.instant(), to = lastDate.addingDay().atZone(clock.zone).toInstant())
    }

    private fun newCalendarEvent(event: EventInfo, date: LocalDateTime, calendarId: Long): NewCalendarEvent {
        val isAllDay = date.displayAsAllDay
        // CalendarContract stores an all-day event as whole UTC days.
        val start: Instant
        val end: Instant
        val timeZone: String
        if (isAllDay) {
            val day = date.toLocalDate()
            start = day.atStartOfDay(ZoneOffset.UTC).toInstant()
            end = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
            timeZone = UTC_ZONE_ID
        } else {
            start = date.atZone(clock.zone).toInstant()
            end = date.addingHour().atZone(clock.zone).toInstant()
            timeZone = clock.zone.id
        }
        return NewCalendarEvent(
            calendarId = calendarId,
            title = event.name,
            notes = notes(event),
            location = event.venue,
            start = start,
            end = end,
            isAllDay = isAllDay,
            timeZone = timeZone,
        )
    }

    private fun notes(event: EventInfo): String = calendarNotes(event.description, event.url)

    private companion object {
        const val BURGER_SEARCH_MONTHS = 2L

        /** `ZoneOffset.UTC.id` is "Z", which isn't a time zone id the calendar provider documents. */
        const val UTC_ZONE_ID = "UTC"
    }
}

/** Calendar notes: [description], then [url] on its own line, since `CalendarContract` has no URL column. */
fun calendarNotes(description: String, url: String): String =
    if (url.isBlank()) description else "$description\n\n$url"
