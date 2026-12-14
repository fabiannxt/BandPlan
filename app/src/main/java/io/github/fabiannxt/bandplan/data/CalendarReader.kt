package io.github.fabiannxt.bandplan.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

data class CalendarInfo(val id: Long, val name: String, val account: String, val writable: Boolean = false)

data class CalendarEvent(
    val start: Long,
    val end: Long,
    val title: String,
    val allDay: Boolean,
    val busy: Boolean,
    val eventId: Long = 0,
)

/**
 * Liest Termine aus dem Kalenderspeicher von Android
 * (Google, Samsung, DAVx⁵ …). Nur lesen, keine Google-Bibliothek.
 */
class CalendarReader(private val context: Context) {

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    fun canWrite(): Boolean = hasPermission() &&
        context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED

    /** Termin anlegen. Gibt die Termin-ID zurück oder null. */
    fun insert(calendarId: Long, start: Long, end: Long, title: String, place: String, note: String): Long? {
        if (!canWrite()) return null
        return runCatching {
            context.contentResolver.insert(Events.CONTENT_URI, eventValues(start, end, title, place, note).apply {
                put(Events.CALENDAR_ID, calendarId)
            })?.lastPathSegment?.toLongOrNull()
        }.getOrNull()
    }

    /** Termin ändern. false, wenn es ihn nicht mehr gibt. */
    fun update(eventId: Long, start: Long, end: Long, title: String, place: String, note: String): Boolean {
        if (!canWrite()) return false
        return runCatching {
            context.contentResolver.update(
                ContentUris.withAppendedId(Events.CONTENT_URI, eventId),
                eventValues(start, end, title, place, note), null, null,
            ) > 0
        }.getOrDefault(false)
    }

    fun delete(eventId: Long) {
        if (!canWrite()) return
        runCatching {
            context.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), null, null)
        }
    }

    private fun eventValues(start: Long, end: Long, title: String, place: String, note: String) =
        android.content.ContentValues().apply {
            put(Events.DTSTART, start)
            put(Events.DTEND, end)
            put(Events.TITLE, title)
            put(Events.EVENT_LOCATION, place)
            put(Events.DESCRIPTION, note)
            put(Events.EVENT_TIMEZONE, java.util.TimeZone.getDefault().id)
            put(Events.AVAILABILITY, Events.AVAILABILITY_BUSY)
        }

    fun calendars(): List<CalendarInfo> {
        if (!hasPermission()) return emptyList()
        val result = mutableListOf<CalendarInfo>()
        runCatching {
            context.contentResolver.query(
                Calendars.CONTENT_URI,
                arrayOf(
                    Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME,
                    Calendars.CALENDAR_ACCESS_LEVEL,
                ),
                "${Calendars.VISIBLE} = 1",
                null,
                Calendars.CALENDAR_DISPLAY_NAME,
            )?.use { c ->
                while (c.moveToNext()) {
                    result += CalendarInfo(
                        c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(),
                        writable = c.getInt(3) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                    )
                }
            }
        }
        return result
    }

    /** Termine zwischen [from] und [to]. [calendarIds] null = alle. */
    fun events(from: Long, to: Long, calendarIds: Set<Long>?): List<CalendarEvent> {
        if (!hasPermission()) return emptyList()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val projection = arrayOf(
            Instances.BEGIN, Instances.END, Instances.TITLE, Instances.ALL_DAY,
            Instances.AVAILABILITY, Instances.CALENDAR_ID, Instances.STATUS, Instances.EVENT_ID,
        )
        val zone = ZoneId.systemDefault()
        val result = mutableListOf<CalendarEvent>()
        runCatching {
            context.contentResolver.query(uri, projection, null, null, Instances.BEGIN)?.use { c ->
                while (c.moveToNext()) {
                    if (calendarIds != null && c.getLong(5) !in calendarIds) continue
                    if (!c.isNull(6) && c.getInt(6) == Events.STATUS_CANCELED) continue
                    val allDay = c.getInt(3) == 1
                    var start = c.getLong(0)
                    var end = c.getLong(1)
                    if (allDay) {
                        // Ganztägige Termine sind in UTC gespeichert → auf lokale Tage umrechnen
                        start = utcDayToLocal(start, zone)
                        end = utcDayToLocal(end, zone)
                    }
                    result += CalendarEvent(
                        start = start,
                        end = end,
                        title = c.getString(2).orEmpty(),
                        allDay = allDay,
                        busy = c.getInt(4) != Events.AVAILABILITY_FREE,
                        eventId = c.getLong(7),
                    )
                }
            }
        }
        return result
    }

    private fun utcDayToLocal(ms: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(ms).atOffset(ZoneOffset.UTC).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()
}
