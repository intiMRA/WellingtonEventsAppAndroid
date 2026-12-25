package nz.wellingtonevents.app.testing

import kotlinx.coroutines.CompletableDeferred
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.calendar.CalendarEntry
import nz.wellingtonevents.app.calendar.CalendarError
import nz.wellingtonevents.app.calendar.CalendarManager
import nz.wellingtonevents.app.calendar.CalendarProvider
import nz.wellingtonevents.app.calendar.NewCalendarEvent
import nz.wellingtonevents.app.location.VenueGeocoder
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.Location
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime

/** An in-memory device calendar. Events overlap a window as `CalendarContract` queries them. */
class FakeCalendarProvider(var calendarId: Long? = 7) : CalendarProvider {
    val inserted = mutableListOf<NewCalendarEvent>()
    val entries = mutableListOf<CalendarEntry>()
    val deletedIds = mutableListOf<Long>()
    val queriedWindows = mutableListOf<Pair<Instant, Instant>>()
    var failure: CalendarError? = null

    override suspend fun defaultCalendarId(): Long? {
        failure?.let { throw it }
        return calendarId
    }

    override suspend fun insert(event: NewCalendarEvent): Long {
        failure?.let { throw it }
        inserted += event
        return inserted.size.toLong()
    }

    /** The calendar ids searched, in order; null for a search of every visible calendar. */
    val queriedCalendarIds = mutableListOf<Long?>()

    override suspend fun events(calendarId: Long, from: Instant, to: Instant): List<CalendarEntry> =
        overlapping(calendarId, from, to)

    override suspend fun eventsInVisibleCalendars(from: Instant, to: Instant): List<CalendarEntry> =
        overlapping(calendarId = null, from, to)

    private fun overlapping(calendarId: Long?, from: Instant, to: Instant): List<CalendarEntry> {
        queriedCalendarIds += calendarId
        queriedWindows += from to to
        return entries.filter { it.start < to && (it.end == null || it.end > from) }
    }

    override suspend fun event(id: Long): CalendarEntry? = entries.firstOrNull { it.id == id }

    override suspend fun delete(id: Long) {
        deletedIds += id
        entries.removeAll { it.id == id }
    }
}

/** A [CalendarManager] that records what it was asked and fails with [failure] when set. */
class FakeCalendarManager : CalendarManager {
    val saved = mutableListOf<Pair<EventInfo, LocalDateTime>>()
    val removed = mutableListOf<EventInfo>()
    var failure: CalendarError? = null
    var canSearch = true
    var foundEntry: CalendarEntry? = null
    /** What [entry] returns: the event as it is after editing, or null once deleted. */
    var currentEntry: CalendarEntry? = null

    /** When set, [save] waits for it to complete, so a test can see the save in flight. */
    var saveGate: CompletableDeferred<Unit>? = null

    override suspend fun save(event: EventInfo, date: LocalDateTime) {
        saveGate?.await()
        failure?.let { throw it }
        saved += event to date
    }

    override suspend fun remove(event: EventInfo): Boolean {
        failure?.let { throw it }
        if (canSearch) removed += event
        return canSearch
    }

    override suspend fun find(event: EventInfo): CalendarEntry? {
        failure?.let { throw it }
        return foundEntry
    }

    override suspend fun entry(id: Long): CalendarEntry? {
        failure?.let { throw it }
        return currentEntry
    }

    /** What [findBurger] returns per burger id; [burgersInCalendar] reports the ids found here. */
    val burgerEntries = mutableMapOf<String, CalendarEntry>()

    override suspend fun findBurger(burger: BurgerModel): CalendarEntry? {
        failure?.let { throw it }
        return burgerEntries[burger.id]
    }

    override suspend fun burgersInCalendar(burgers: List<BurgerModel>): Set<String> {
        failure?.let { throw it }
        return burgers.map { it.id }.filterTo(HashSet()) { it in burgerEntries }
    }
}

fun calendarEntry(id: Long = 1, title: String? = "Test Event", notes: String? = null, start: Instant = FixedClock.instant()) =
    CalendarEntry(
        id = id,
        title = title,
        notes = notes,
        location = "Test Venue",
        start = start,
        end = start.plusSeconds(3600),
        isAllDay = false,
    )

/** A [VenueGeocoder] that answers [result] once [answer] completes; by default at once. */
class FakeVenueGeocoder(
    var result: Result<Location?> = Result.success(null),
    val answer: CompletableDeferred<Unit> = CompletableDeferred(Unit),
) : VenueGeocoder {
    val queries = mutableListOf<String>()

    override suspend fun location(venue: String): Location? {
        queries += venue
        answer.await()
        return result.getOrThrow()
    }
}

val CalendarFailure = CalendarError.Failed(IOException("provider down"))
