package nz.wellingtonevents.app.calendar

import java.time.Instant

/** A new event for the device calendar, ready for the provider to store. */
data class NewCalendarEvent(
    val calendarId: Long,
    val title: String,
    val notes: String,
    val location: String,
    val start: Instant,
    val end: Instant,
    val isAllDay: Boolean,
    val timeZone: String,
)

/** An event stored in the device calendar, as much of it as the app compares. */
data class CalendarEntry(
    val id: Long,
    val title: String?,
    val notes: String?,
    val location: String?,
    val start: Instant,
    val end: Instant?,
    val isAllDay: Boolean,
)

sealed class CalendarError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The calendar permissions aren't granted. */
    class AccessDenied(cause: Throwable? = null) : CalendarError("Calendar access denied", cause)

    /** There is no calendar the app can add events to. */
    class NoCalendar : CalendarError("No writable calendar")

    /** The calendar provider failed. */
    class Failed(cause: Throwable) : CalendarError("Calendar provider failed", cause)
}

/** The device calendar store (`CalendarContract`). Every call throws [CalendarError] on failure. */
interface CalendarProvider {
    /** The calendar new events go in (the primary one when there is one), or null if there's none writable. */
    suspend fun defaultCalendarId(): Long?

    /** Stores [event] and returns its id. */
    suspend fun insert(event: NewCalendarEvent): Long

    /** Undeleted events in [calendarId] that overlap [from]..[to]. */
    suspend fun events(calendarId: Long, from: Instant, to: Instant): List<CalendarEntry>

    /** Undeleted events in any visible calendar that overlap [from]..[to]. */
    suspend fun eventsInVisibleCalendars(from: Instant, to: Instant): List<CalendarEntry>

    /** The undeleted event [id], or null. */
    suspend fun event(id: Long): CalendarEntry?

    suspend fun delete(id: Long)
}
