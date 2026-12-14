package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId

/** Markierung „Proberaum reserviert“ für einen Probentermin. Neueste Markierung gewinnt. */
@Serializable
data class RoomMark(val booked: Boolean, val at: Long)

object Room {
    /** Schlüssel eines Termins: Vorschlags-ID + Nummer des Termins (bei Serien). */
    fun key(p: Proposal, o: Occurrence) = "${p.id}:${o.index}"

    /** Ist der Raum reserviert, und von wem (Mitglieds-ID)? null = nicht reserviert. */
    fun bookedBy(band: Band, me: Profile, key: String): String? {
        val marks = listOfNotNull(band.myRooms[key]?.let { me.id to it }) +
            band.members.values.mapNotNull { m -> m.rooms[key]?.let { m.id to it } }
        val latest = marks.maxByOrNull { it.second.at } ?: return null
        return latest.first.takeIf { latest.second.booked }
    }

    /** Link zum Buchungsplan, möglichst direkt in der Woche des Termins (SuperSaaS & Co.). */
    fun link(base: String, start: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
        if (!base.contains("supersaas.", ignoreCase = true)) return base
        val sep = if ('?' in base) '&' else '?'
        return "$base${sep}view=week&year=${d.year}&month=${d.monthValue}&day=${d.dayOfMonth}"
    }
}
