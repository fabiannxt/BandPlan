package io.github.fabiannxt.bandplan.data

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Probe als Kalenderdatei (.ics) – zum Öffnen in Outlook o. Ä. (gewünscht 21.12.2026, statt
 * Microsoft-Anbindung). Die Datei entsteht nur auf dem Gerät; was damit passiert, entscheidet man selbst.
 */
object IcsExport {
    private fun stamp(ms: Long): String {
        val t = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.UTC)
        fun p(n: Int) = n.toString().padStart(2, '0')
        return "${t.year}${p(t.monthNumber)}${p(t.dayOfMonth)}T${p(t.hour)}${p(t.minute)}${p(t.second)}Z"
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

    /** Alle Termine der Probe in den nächsten [days] Tagen (Serien mit allen Änderungen und Absagen). */
    fun proposal(p: Proposal, now: Long, days: Int = 400): String {
        val occ = Proposals.occurrences(p, now - 24L * 3600 * 1000, now + days * 24L * 3600 * 1000)
        return buildString {
            append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//BandPlan//DE\r\nCALSCALE:GREGORIAN\r\n")
            occ.forEach { o ->
                append("BEGIN:VEVENT\r\n")
                append("UID:${p.id}-${o.index}@bandplan\r\n")
                append("DTSTAMP:${stamp(now)}\r\n")
                append("DTSTART:${stamp(o.s)}\r\n")
                append("DTEND:${stamp(o.e)}\r\n")
                append("SUMMARY:${esc(o.title.ifBlank { "Probe" })}\r\n")
                if (o.place.isNotBlank()) append("LOCATION:${esc(o.place)}\r\n")
                append("END:VEVENT\r\n")
            }
            append("END:VCALENDAR\r\n")
        }
    }
}
