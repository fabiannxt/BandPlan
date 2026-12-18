package io.github.fabiannxt.bandplan.desktop

import io.github.fabiannxt.bandplan.data.CalendarAccess
import io.github.fabiannxt.bandplan.data.CalendarEvent
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.CalendarMarked
import io.github.fabiannxt.bandplan.data.EventColor
import io.github.fabiannxt.bandplan.data.Net
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/**
 * Eigener Kalender am PC über einen Outlook-Abo-Link (ICS), nur lesen (abgesprochen 18.12.2026).
 * Der Link wird nur auf diesem PC gespeichert. Abgerufen wird nur von Outlook-Adressen
 * (Microsoft hat diese Termine ohnehin); an Microsoft geht dabei nichts außer dem Abruf selbst.
 */
object DesktopIcs : CalendarAccess {
    /** Erlaubte Server (Outlook.com / Microsoft 365) */
    private val HOSTS = listOf("outlook.office365.com", "outlook.live.com", "outlook.office.com")

    private val file get() = File(DesktopPaths.data, "kalender-abo.txt")

    var url: String?
        get() = runCatching { file.readText().trim() }.getOrNull()?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) file.delete() else file.writeText(value.trim())
            cache = null
        }

    /** Ist das ein Outlook-Abo-Link? (webcal:// wird zu https://) */
    fun normalize(raw: String): String? {
        val u = raw.trim().replaceFirst(Regex("^webcals?://", RegexOption.IGNORE_CASE), "https://")
        if (!u.startsWith("https://", ignoreCase = true)) return null
        val host = u.removePrefix("https://").removePrefix("HTTPS://").substringBefore('/').substringBefore(':').lowercase()
        return u.takeIf { host in HOSTS }
    }

    private var cache: Pair<Long, List<IcsEvent>>? = null
    private var lastError: String? = null

    private fun load(): List<IcsEvent>? {
        val u = url ?: return null
        cache?.let { (at, list) -> if (System.currentTimeMillis() - at < 5 * 60_000) return list }
        val r = Net.request("GET", u)
        if (!r.ok) {
            lastError = "Abo-Link antwortet mit ${r.code}"
            return null
        }
        val list = Ics.parse(r.text())
        cache = System.currentTimeMillis() to list
        lastError = null
        return list
    }

    override fun hasPermission() = url != null
    override fun canWrite() = false
    override fun calendars(): List<CalendarInfo> =
        if (url == null) emptyList() else listOf(CalendarInfo(1, "Outlook (Abo-Link)", "Outlook"))

    override fun events(from: Long, to: Long, calendarIds: Set<Long>?): List<CalendarEvent> {
        val list = load() ?: return emptyList()
        return Ics.expand(list, from, to)
    }

    override fun eventColors(calendarId: Long): List<EventColor> = emptyList()
    override fun insert(calendarId: Long, start: Long, end: Long, title: String, place: String, note: String, color: EventColor?): Long? = null
    override fun update(eventId: Long, start: Long, end: Long, title: String, place: String, note: String, color: EventColor?) = false
    override fun delete(eventId: Long) = Unit
    override fun markedEvents(marker: String, after: Long): List<CalendarMarked> = emptyList()
    override fun diagnosis() = when {
        url == null -> "Kein Outlook-Abo-Link eingetragen."
        lastError != null -> lastError!!
        else -> "Outlook-Abo-Link · ${cache?.second?.size ?: 0} Einträge"
    }
}

/** Ein Termin aus der ICS-Datei (Zeiten schon in Millisekunden). */
data class IcsEvent(
    val start: Long,
    val end: Long,
    val title: String,
    val allDay: Boolean,
    val busy: Boolean,
    val rrule: String? = null,
    val exdates: Set<Long> = emptySet(),
    val zone: ZoneId = ZoneId.systemDefault(),
    val uid: String = "",
    /** Geänderte Einzeltermine einer Serie (RECURRENCE-ID) */
    val recurrenceId: Long? = null,
)

/** Kleiner ICS-Leser: Termine, Ganztägiges, Frei/Belegt, Wiederholungen (häufige RRULE-Fälle). */
object Ics {
    fun parse(text: String): List<IcsEvent> {
        // Fortsetzungszeilen zusammenfügen
        val lines = text.replace("\r\n", "\n").replace("\n ", "").replace("\n\t", "").split('\n')
        val out = mutableListOf<IcsEvent>()
        var cur: MutableMap<String, MutableList<Pair<String, String>>>? = null
        for (line in lines) {
            when {
                line == "BEGIN:VEVENT" -> cur = mutableMapOf()
                line == "END:VEVENT" -> {
                    cur?.let { toEvent(it)?.let(out::add) }
                    cur = null
                }
                cur != null && ':' in line -> {
                    val head = line.substringBefore(':')
                    val value = line.substringAfter(':')
                    val name = head.substringBefore(';').uppercase()
                    cur.getOrPut(name) { mutableListOf() } += head to value
                }
            }
        }
        return out
    }

    private fun param(head: String, key: String) =
        head.split(';').drop(1).firstOrNull { it.uppercase().startsWith("$key=") }?.substringAfter('=')?.trim('"')

    private fun zoneOf(head: String): ZoneId {
        val tz = param(head, "TZID") ?: return ZoneId.systemDefault()
        return runCatching { ZoneId.of(tz) }.getOrElse { WINDOWS_ZONES[tz]?.let(ZoneId::of) ?: ZoneId.systemDefault() }
    }

    /** Zeitpunkt in ms; Ganztags = Mitternacht (Ortszeit). */
    internal fun time(head: String, value: String): Pair<Long, Boolean>? = runCatching {
        val v = value.trim()
        if (param(head, "VALUE")?.uppercase() == "DATE" || v.length == 8) {
            val d = LocalDate.parse(v, DateTimeFormatter.BASIC_ISO_DATE)
            d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() to true
        } else {
            val utc = v.endsWith("Z")
            val ldt = LocalDateTime.parse(v.removeSuffix("Z"), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
            (if (utc) ldt.toInstant(ZoneOffset.UTC) else ldt.atZone(zoneOf(head)).toInstant()).toEpochMilli() to false
        }
    }.getOrNull()

    private fun toEvent(p: Map<String, List<Pair<String, String>>>): IcsEvent? {
        val (sh, sv) = p["DTSTART"]?.firstOrNull() ?: return null
        val (start, allDay) = time(sh, sv) ?: return null
        val end = p["DTEND"]?.firstOrNull()?.let { (h, v) -> time(h, v)?.first }
            ?: p["DURATION"]?.firstOrNull()?.second?.let { start + duration(it) }
            ?: (if (allDay) start + 86_400_000L else start)
        val free = p["TRANSP"]?.firstOrNull()?.second?.trim()?.uppercase() == "TRANSPARENT" ||
            p["X-MICROSOFT-CDO-BUSYSTATUS"]?.firstOrNull()?.second?.trim()?.uppercase() == "FREE"
        val cancelled = p["STATUS"]?.firstOrNull()?.second?.trim()?.uppercase() == "CANCELLED"
        if (cancelled) return null
        val ex = p["EXDATE"].orEmpty().flatMap { (h, v) -> v.split(',').mapNotNull { time(h, it)?.first } }.toSet()
        return IcsEvent(
            start = start,
            end = maxOf(end, start),
            title = p["SUMMARY"]?.firstOrNull()?.second.orEmpty().replace("\\,", ",").replace("\\n", " "),
            allDay = allDay,
            busy = !free,
            rrule = p["RRULE"]?.firstOrNull()?.second,
            exdates = ex,
            zone = if (allDay) ZoneId.systemDefault() else zoneOf(sh),
            uid = p["UID"]?.firstOrNull()?.second.orEmpty(),
            recurrenceId = p["RECURRENCE-ID"]?.firstOrNull()?.let { (h, v) -> time(h, v)?.first },
        )
    }

    /** ISO-Dauer wie PT1H30M oder P1D */
    private fun duration(s: String): Long {
        var ms = 0L
        Regex("(\\d+)([WDHMS])").findAll(s.substringAfter('P')).forEach { m ->
            val n = m.groupValues[1].toLong()
            ms += n * when (m.groupValues[2]) {
                "W" -> 7 * 86_400_000L
                "D" -> 86_400_000L
                "H" -> 3_600_000L
                "M" -> 60_000L
                else -> 1000L
            }
        }
        return ms
    }

    /** Alle Vorkommen zwischen [from] und [to] (Serien aufgefaltet, geänderte Einzeltermine berücksichtigt). */
    fun expand(events: List<IcsEvent>, from: Long, to: Long): List<CalendarEvent> {
        val overrides = events.filter { it.recurrenceId != null }
        val moved = overrides.map { it.uid to it.recurrenceId!! }.toSet()
        val out = mutableListOf<CalendarEvent>()
        fun add(e: IcsEvent, s: Long) {
            val len = e.end - e.start
            if (s < to && s + len > from) out += CalendarEvent(s, s + len, e.title, e.allDay, e.busy)
        }
        events.forEach { e ->
            if (e.recurrenceId != null) {
                add(e, e.start)
                return@forEach
            }
            val rule = e.rrule
            if (rule == null) {
                add(e, e.start)
                return@forEach
            }
            occurrences(e, rule, to).forEach { s ->
                if (s !in e.exdates && (e.uid to s) !in moved) add(e, s)
            }
        }
        return out.sortedBy { it.start }
    }

    private fun occurrences(e: IcsEvent, rule: String, to: Long): Sequence<Long> = sequence {
        val parts = rule.split(';').associate { it.substringBefore('=').uppercase() to it.substringAfter('=') }
        val freq = parts["FREQ"]?.uppercase() ?: return@sequence
        val interval = parts["INTERVAL"]?.toLongOrNull()?.coerceAtLeast(1) ?: 1
        val count = parts["COUNT"]?.toIntOrNull()
        val until = parts["UNTIL"]?.let { time("", it)?.first }
        val byDay = parts["BYDAY"]?.split(',')?.mapNotNull { dayOf(it.takeLast(2)) }
        val zone = e.zone
        val first = java.time.Instant.ofEpochMilli(e.start).atZone(zone)
        var n = 0
        var period = 0L
        while (period < 5000) {
            val base = when (freq) {
                "DAILY" -> first.plusDays(period * interval)
                "WEEKLY" -> first.plusWeeks(period * interval)
                "MONTHLY" -> first.plusMonths(period * interval)
                "YEARLY" -> first.plusYears(period * interval)
                else -> return@sequence
            }
            val candidates = if (freq == "WEEKLY" && !byDay.isNullOrEmpty()) {
                val monday = base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                byDay.sorted().map { monday.with(TemporalAdjusters.nextOrSame(it)) }.filter { !it.isBefore(first) }
            } else {
                listOf(base)
            }
            for (c in candidates) {
                val ms = c.toInstant().toEpochMilli()
                if (until != null && ms > until) return@sequence
                if (count != null && n >= count) return@sequence
                if (ms > to) return@sequence
                n++
                yield(ms)
            }
            period++
        }
    }

    private fun dayOf(s: String) = when (s.uppercase()) {
        "MO" -> DayOfWeek.MONDAY
        "TU" -> DayOfWeek.TUESDAY
        "WE" -> DayOfWeek.WEDNESDAY
        "TH" -> DayOfWeek.THURSDAY
        "FR" -> DayOfWeek.FRIDAY
        "SA" -> DayOfWeek.SATURDAY
        "SU" -> DayOfWeek.SUNDAY
        else -> null
    }

    /** Häufige Windows-Zeitzonen-Namen aus Outlook → IANA */
    private val WINDOWS_ZONES = mapOf(
        "W. Europe Standard Time" to "Europe/Berlin",
        "Central Europe Standard Time" to "Europe/Budapest",
        "Romance Standard Time" to "Europe/Paris",
        "Central European Standard Time" to "Europe/Warsaw",
        "GMT Standard Time" to "Europe/London",
        "UTC" to "UTC",
        "Greenwich Standard Time" to "Atlantic/Reykjavik",
        "E. Europe Standard Time" to "Europe/Chisinau",
        "FLE Standard Time" to "Europe/Kiev",
        "Eastern Standard Time" to "America/New_York",
        "Pacific Standard Time" to "America/Los_Angeles",
    )
}
