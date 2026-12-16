@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.fabiannxt.bandplan.ios

import io.github.fabiannxt.bandplan.data.CalendarAccess
import io.github.fabiannxt.bandplan.data.CalendarEvent
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.CalendarMarked
import io.github.fabiannxt.bandplan.data.EventColor
import io.github.fabiannxt.bandplan.data.LocalFiles
import platform.EventKit.EKAuthorizationStatusAuthorized
import platform.EventKit.EKCalendar
import platform.EventKit.EKEntityType
import platform.EventKit.EKEvent
import platform.EventKit.EKEventAvailabilityFree
import platform.EventKit.EKEventStatusCanceled
import platform.EventKit.EKEventStore
import platform.EventKit.EKSpan
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSDate
import platform.Foundation.NSOperatingSystemVersion
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970
import kotlinx.cinterop.cValue

/**
 * Kalender des iPhones über EventKit: alle Konten, die in den iPhone-Einstellungen
 * eingerichtet sind (iCloud, Outlook/Exchange, Google …). Nur „belegt von–bis“ wird geteilt.
 */
object IosCalendar : CalendarAccess {
    val store = EKEventStore()

    /** iOS hat Text-Kennungen, BandPlan Zahlen → feste Zuordnung, gespeichert im App-Ordner. */
    private val ids = HashMap<Long, String>()
    private var idFile: String? = null

    fun init(dataDir: String) {
        idFile = "$dataDir/kalender-kennungen.txt"
        LocalFiles.readBytes(idFile!!)?.decodeToString()?.lineSequence()?.forEach { line ->
            val tab = line.indexOf('\t')
            if (tab > 0) line.substring(0, tab).toLongOrNull()?.let { ids[it] = line.substring(tab + 1) }
        }
    }

    private fun idFor(identifier: String?): Long {
        if (identifier == null) return 0
        // Stabile Zahl aus der Kennung (gleiches Ergebnis bei jedem Start)
        var h = 1125899906842597L
        identifier.forEach { h = 31 * h + it.code }
        val id = (h and 0x1FFFFFFFFFFFFFL).coerceAtLeast(1)
        if (ids[id] != identifier) {
            ids[id] = identifier
            idFile?.let { LocalFiles.append(it, "$id\t$identifier\n") }
        }
        return id
    }

    private fun status() = EKEventStore.authorizationStatusForEntityType(EKEntityType.EKEntityTypeEvent)

    /** Volle Erlaubnis (lesen und schreiben). Auf iOS 17+ heißt das „Vollzugriff“, gleicher Wert. */
    override fun hasPermission(): Boolean = status() == EKAuthorizationStatusAuthorized

    override fun canWrite(): Boolean = hasPermission()

    private fun isIos17() = NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(
        cValue<NSOperatingSystemVersion> { majorVersion = 17; minorVersion = 0; patchVersion = 0 },
    )

    fun requestAccess(done: (Boolean) -> Unit) {
        if (hasPermission()) return done(true)
        if (isIos17()) {
            store.requestFullAccessToEventsWithCompletion { granted, _ -> done(granted) }
        } else {
            store.requestAccessToEntityType(EKEntityType.EKEntityTypeEvent) { granted, _ -> done(granted) }
        }
    }

    private fun allCalendars(): List<EKCalendar> =
        store.calendarsForEntityType(EKEntityType.EKEntityTypeEvent).mapNotNull { it as? EKCalendar }

    override fun calendars(): List<CalendarInfo> {
        if (!hasPermission()) return emptyList()
        return allCalendars().map {
            CalendarInfo(
                id = idFor(it.calendarIdentifier),
                name = it.title,
                account = it.source?.title.orEmpty(),
                writable = it.allowsContentModifications,
                visible = true,
            )
        }.sortedBy { it.name.lowercase() }
    }

    private fun date(ms: Long) = NSDate.dateWithTimeIntervalSince1970(ms / 1000.0)
    private fun ms(d: NSDate?) = ((d?.timeIntervalSince1970 ?: 0.0) * 1000).toLong()

    private fun find(from: Long, to: Long, calendars: List<EKCalendar>?): List<EKEvent> {
        val out = mutableListOf<EKEvent>()
        // EventKit sucht höchstens 4 Jahre auf einmal → in Jahresstücken
        var a = from
        val year = 365L * 24 * 3600 * 1000
        while (a < to) {
            val b = minOf(to, a + year)
            val p = store.predicateForEventsWithStartDate(date(a), endDate = date(b), calendars = calendars)
            store.eventsMatchingPredicate(p).forEach { (it as? EKEvent)?.let(out::add) }
            a = b
        }
        return out.distinctBy { (it.eventIdentifier ?: "") + ms(it.startDate) }
    }

    override fun events(from: Long, to: Long, calendarIds: Set<Long>?): List<CalendarEvent> {
        if (!hasPermission()) return emptyList()
        val cals = calendarIds?.let { set -> allCalendars().filter { idFor(it.calendarIdentifier) in set } }
        if (cals != null && cals.isEmpty()) return emptyList()
        val cal = NSCalendar.currentCalendar
        return find(from, to, cals).filter { it.status != EKEventStatusCanceled }.map { e ->
            var start = ms(e.startDate)
            var end = ms(e.endDate)
            val sd = e.startDate
            val ed = e.endDate
            if (e.allDay && sd != null && ed != null) {
                // Ganztägig: von Tagesbeginn bis Beginn des Folgetags (wie auf Android)
                start = ms(cal.startOfDayForDate(sd))
                end = ms(cal.dateByAddingUnit(NSCalendarUnitDay, 1, cal.startOfDayForDate(ed), 0u))
            }
            CalendarEvent(
                start = start,
                end = end,
                title = e.title.orEmpty(),
                allDay = e.allDay,
                busy = e.availability != EKEventAvailabilityFree,
                eventId = idFor(e.eventIdentifier),
            )
        }.sortedBy { it.start }
    }

    /** iPhone-Kalender kennen keine Farben pro Termin. */
    override fun eventColors(calendarId: Long): List<EventColor> = emptyList()

    private fun fill(e: EKEvent, start: Long, end: Long, title: String, place: String, note: String) {
        e.startDate = date(start)
        e.endDate = date(end)
        e.title = title
        e.location = place
        e.notes = note
        e.timeZone = NSTimeZone.localTimeZone
    }

    override fun insert(
        calendarId: Long, start: Long, end: Long, title: String, place: String, note: String, color: EventColor?,
    ): Long? {
        if (!canWrite()) return null
        val cal = ids[calendarId]?.let { store.calendarWithIdentifier(it) } ?: return null
        val e = EKEvent.eventWithEventStore(store)
        e.calendar = cal
        fill(e, start, end, title, place, note)
        return if (store.saveEvent(e, EKSpan.EKSpanThisEvent, null)) idFor(e.eventIdentifier) else null
    }

    private fun event(eventId: Long): EKEvent? = ids[eventId]?.let { store.eventWithIdentifier(it) }

    override fun update(
        eventId: Long, start: Long, end: Long, title: String, place: String, note: String, color: EventColor?,
    ): Boolean {
        if (!canWrite()) return false
        val e = event(eventId) ?: return false
        fill(e, start, end, title, place, note)
        return store.saveEvent(e, EKSpan.EKSpanThisEvent, null)
    }

    override fun delete(eventId: Long) {
        if (!canWrite()) return
        event(eventId)?.let { store.removeEvent(it, EKSpan.EKSpanThisEvent, null) }
    }

    override fun markedEvents(marker: String, after: Long): List<CalendarMarked> {
        if (!canWrite()) return emptyList()
        val exact = Regex(Regex.escape(marker) + "(\\n|$)")
        // Von BandPlan eingetragene Proben liegen höchstens gut ein Jahr in der Zukunft
        return find(after, after + 420L * 24 * 3600 * 1000, null)
            .filter { exact.containsMatchIn(it.notes.orEmpty()) }
            .map {
                CalendarMarked(
                    idFor(it.eventIdentifier), idFor(it.calendar?.calendarIdentifier),
                    ms(it.startDate), ms(it.endDate), it.title.orEmpty(),
                )
            }
    }

    override fun diagnosis(): String {
        val read = hasPermission()
        val all = calendars()
        fun yn(b: Boolean) = if (b) "ja" else "nein"
        return "Diagnose (iPhone): Lesen ${yn(read)} · Schreiben ${yn(canWrite())} · Kalender ${all.size} " +
            "(beschreibbar ${all.count { it.writable }}) · Konten ${all.map { it.account }.distinct().size}"
    }
}
