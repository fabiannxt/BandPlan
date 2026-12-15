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

/** Eine Terminfarbe. [key] = Farbschlüssel des Kalenderkontos (z. B. Google), null = freie Farbe. */
data class EventColor(val key: String?, val color: Int)

data class CalendarInfo(
    val id: Long,
    val name: String,
    val account: String,
    val writable: Boolean = false,
    /** In der Kalender-App eingeblendet (ausgeblendete werden trotzdem angeboten). */
    val visible: Boolean = true,
)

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

    /**
     * Terminfarben, die das Konto dieses Kalenders kennt (bei Google die festen
     * Google-Farben). Nur diese übersteht der Abgleich mit Google/Samsung.
     * Leer, wenn das Konto keine eigene Farbliste hat.
     */
    fun eventColors(calendarId: Long): List<EventColor> {
        if (!hasPermission()) return emptyList()
        return runCatching {
            var account: Pair<String, String>? = null
            context.contentResolver.query(
                ContentUris.withAppendedId(Calendars.CONTENT_URI, calendarId),
                arrayOf(Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE), null, null, null,
            )?.use { c -> if (c.moveToFirst()) account = c.getString(0) to c.getString(1) }
            val (name, type) = account ?: return@runCatching emptyList<EventColor>()
            val out = mutableListOf<EventColor>()
            context.contentResolver.query(
                android.provider.CalendarContract.Colors.CONTENT_URI,
                arrayOf(android.provider.CalendarContract.Colors.COLOR_KEY, android.provider.CalendarContract.Colors.COLOR),
                "${android.provider.CalendarContract.Colors.ACCOUNT_NAME} = ? AND " +
                    "${android.provider.CalendarContract.Colors.ACCOUNT_TYPE} = ? AND " +
                    "${android.provider.CalendarContract.Colors.COLOR_TYPE} = ?",
                arrayOf(name, type, android.provider.CalendarContract.Colors.TYPE_EVENT.toString()),
                null,
            )?.use { c -> while (c.moveToNext()) out += EventColor(c.getString(0), c.getInt(1)) }
            out.toList()
        }.getOrDefault(emptyList())
    }

    /** Termin anlegen. Gibt die Termin-ID zurück oder null. */
    fun insert(
        calendarId: Long, start: Long, end: Long, title: String, place: String, note: String,
        color: EventColor? = null,
    ): Long? {
        if (!canWrite()) return null
        fun attempt(withColor: Boolean) = runCatching {
            context.contentResolver.insert(
                Events.CONTENT_URI,
                eventValues(start, end, title, place, note, color.takeIf { withColor }).apply {
                    put(Events.CALENDAR_ID, calendarId)
                },
            )?.lastPathSegment?.toLongOrNull()
        }.getOrNull()
        // Falls der Kalender die Farbe nicht annimmt: ohne Farbe eintragen
        return attempt(true) ?: if (color != null) attempt(false) else null
    }

    /** Termin ändern. false, wenn es ihn nicht mehr gibt. */
    fun update(
        eventId: Long, start: Long, end: Long, title: String, place: String, note: String,
        color: EventColor? = null,
    ): Boolean {
        if (!canWrite()) return false
        fun attempt(withColor: Boolean) = runCatching {
            context.contentResolver.update(
                ContentUris.withAppendedId(Events.CONTENT_URI, eventId),
                eventValues(start, end, title, place, note, color.takeIf { withColor }, resetColor = true),
                null, null,
            ) > 0
        }.getOrDefault(false)
        return attempt(true) || (color != null && attempt(false))
    }

    /** Von BandPlan eingetragener Termin, wie er gerade im Kalender steht. */
    data class Marked(val id: Long, val calendarId: Long, val s: Long, val e: Long, val title: String)

    /**
     * Alle noch nicht vorbeien Termine, deren Beschreibung mit [marker] gekennzeichnet ist
     * (Zeile „… – eingetragen von BandPlan“), in allen Kalendern.
     */
    fun markedEvents(marker: String, after: Long): List<Marked> {
        if (!canWrite()) return emptyList()
        val out = mutableListOf<Marked>()
        runCatching {
            context.contentResolver.query(
                Events.CONTENT_URI,
                arrayOf(Events._ID, Events.CALENDAR_ID, Events.DTSTART, Events.DTEND, Events.TITLE, Events.DESCRIPTION),
                "${Events.DELETED} = 0 AND ${Events.DTEND} > ? AND ${Events.DESCRIPTION} LIKE ?",
                arrayOf(after.toString(), "%$marker%"),
                null,
            )?.use { c ->
                val exact = Regex(Regex.escape(marker) + "(\\n|$)")
                while (c.moveToNext()) {
                    if (!exact.containsMatchIn(c.getString(5).orEmpty())) continue
                    out += Marked(c.getLong(0), c.getLong(1), c.getLong(2), c.getLong(3), c.getString(4).orEmpty())
                }
            }
        }
        return out
    }

    fun delete(eventId: Long) {
        if (!canWrite()) return
        runCatching {
            context.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), null, null)
        }
    }

    private fun eventValues(
        start: Long, end: Long, title: String, place: String, note: String,
        color: EventColor?, resetColor: Boolean = false,
    ) =
        android.content.ContentValues().apply {
            val key = color?.key
            when {
                key != null -> put(Events.EVENT_COLOR_KEY, key)
                color != null -> put(Events.EVENT_COLOR, color.color)
                resetColor -> {
                    putNull(Events.EVENT_COLOR_KEY)
                    putNull(Events.EVENT_COLOR)
                }
            }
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
                    Calendars.CALENDAR_ACCESS_LEVEL, Calendars.VISIBLE,
                ),
                null,
                null,
                Calendars.CALENDAR_DISPLAY_NAME,
            )?.use { c ->
                while (c.moveToNext()) {
                    result += CalendarInfo(
                        c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(),
                        writable = c.getInt(3) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                        visible = c.getInt(4) == 1,
                    )
                }
            }
        }
        // Eingeblendete zuerst
        return result.sortedBy { !it.visible }
    }

    /**
     * Kurze Diagnose ohne persönliche Daten (keine Namen), zum Weitergeben bei Problemen:
     * Berechtigungen und Anzahl der Kalender.
     */
    fun diagnosis(): String {
        val read = hasPermission()
        val write = canWrite()
        val all = calendars()
        val accounts = all.map { it.account }.distinct().size
        fun yn(b: Boolean) = if (b) "ja" else "nein"
        return "Diagnose: Lesen ${yn(read)} · Schreiben ${yn(write)} · Kalender ${all.size} " +
            "(ausgeblendet ${all.count { !it.visible }}, beschreibbar ${all.count { it.writable }}) · Konten $accounts"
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
