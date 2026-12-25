package nz.wellingtonevents.app.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

/** [CalendarProvider] on `CalendarContract`. Needs `READ_CALENDAR` and `WRITE_CALENDAR`. */
class ContentResolverCalendarProvider(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : CalendarProvider {
    private val resolver get() = context.contentResolver

    override suspend fun defaultCalendarId(): Long? = access {
        resolver.query(
            Calendars.CONTENT_URI,
            arrayOf(Calendars._ID, Calendars.IS_PRIMARY),
            "${Calendars.VISIBLE} = 1 AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
            arrayOf(Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
            "${Calendars.IS_PRIMARY} DESC, ${Calendars._ID} ASC",
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
    }

    override suspend fun insert(event: NewCalendarEvent): Long = access {
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, event.calendarId)
            put(Events.TITLE, event.title)
            put(Events.DESCRIPTION, event.notes)
            put(Events.EVENT_LOCATION, event.location)
            put(Events.DTSTART, event.start.toEpochMilli())
            put(Events.DTEND, event.end.toEpochMilli())
            put(Events.ALL_DAY, if (event.isAllDay) 1 else 0)
            put(Events.EVENT_TIMEZONE, event.timeZone)
        }
        val uri = checkNotNull(resolver.insert(Events.CONTENT_URI, values)) { "Calendar insert returned no row" }
        ContentUris.parseId(uri)
    }

    override suspend fun events(calendarId: Long, from: Instant, to: Instant): List<CalendarEntry> =
        overlapping("${Events.CALENDAR_ID} = ?", listOf(calendarId.toString()), from, to)

    override suspend fun eventsInVisibleCalendars(from: Instant, to: Instant): List<CalendarEntry> =
        overlapping("${Events.VISIBLE} = 1", emptyList(), from, to)

    /** Undeleted events matching [calendars] that overlap [from]..[to], soonest first. */
    private suspend fun overlapping(
        calendars: String,
        calendarArguments: List<String>,
        from: Instant,
        to: Instant,
    ): List<CalendarEntry> = access {
        resolver.query(
            Events.CONTENT_URI,
            ENTRY_COLUMNS,
            "$calendars AND ${Events.DELETED} = 0 AND ${Events.DTSTART} < ? " +
                "AND (${Events.DTEND} IS NULL OR ${Events.DTEND} > ?)",
            (calendarArguments + to.toEpochMilli().toString() + from.toEpochMilli().toString()).toTypedArray(),
            "${Events.DTSTART} ASC",
        )?.use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toEntry()) } }.orEmpty()
    }

    override suspend fun event(id: Long): CalendarEntry? = access {
        resolver.query(
            ContentUris.withAppendedId(Events.CONTENT_URI, id),
            ENTRY_COLUMNS,
            "${Events.DELETED} = 0",
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.toEntry() else null }
    }

    override suspend fun delete(id: Long): Unit = access {
        resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, id), null, null)
    }

    /** Runs [block] off the main thread, turning provider failures into [CalendarError]. */
    private suspend fun <T> access(block: () -> T): T = withContext(dispatcher) {
        if (!context.hasCalendarPermissions()) throw CalendarError.AccessDenied()
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            throw CalendarError.AccessDenied(e)
        } catch (e: Exception) {
            throw CalendarError.Failed(e)
        }
    }

    private fun Cursor.toEntry() = CalendarEntry(
        id = getLong(0),
        title = getStringOrNull(1),
        notes = getStringOrNull(2),
        location = getStringOrNull(3),
        start = Instant.ofEpochMilli(getLong(4)),
        end = if (isNull(5)) null else Instant.ofEpochMilli(getLong(5)),
        isAllDay = getInt(6) == 1,
    )

    private fun Cursor.getStringOrNull(column: Int): String? = if (isNull(column)) null else getString(column)

    private companion object {
        /** Read in this order by [toEntry]. */
        val ENTRY_COLUMNS = arrayOf(
            Events._ID,
            Events.TITLE,
            Events.DESCRIPTION,
            Events.EVENT_LOCATION,
            Events.DTSTART,
            Events.DTEND,
            Events.ALL_DAY,
        )
    }
}

/** The runtime permissions the calendar actions need. */
val CALENDAR_PERMISSIONS = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

fun Context.hasCalendarPermissions(): Boolean =
    CALENDAR_PERMISSIONS.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
