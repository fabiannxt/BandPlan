package io.github.fabiannxt.bandplan.data

/** Ein Abschnitt im gemeinsamen Kalender. [blocked] = Namen, die nicht können. */
data class Segment(val start: Long, val end: Long, val blocked: List<String>) {
    val free get() = blocked.isEmpty()
}

object FreeTime {
    const val SLOT_MS = 30 * 60 * 1000L

    /**
     * Teilt [from]..[to] in Zeitschritte und fasst gleiche Nachbarn zusammen.
     * [people] = Name mit belegten Zeiten.
     */
    fun segments(
        from: Long,
        to: Long,
        people: List<Pair<String, List<Busy>>>,
        slotMs: Long = SLOT_MS,
    ): List<Segment> {
        val result = mutableListOf<Segment>()
        var t = from
        while (t < to) {
            val end = minOf(t + slotMs, to)
            val blocked = people
                .filter { (_, busy) -> busy.any { it.s < end && it.e > t } }
                .map { it.first }
                .sorted()
            val last = result.lastOrNull()
            if (last != null && last.blocked == blocked) {
                result[result.lastIndex] = last.copy(end = end)
            } else {
                result += Segment(t, end, blocked)
            }
            t = end
        }
        return result
    }

    /** Fasst überlappende oder aneinanderstoßende Zeiträume zusammen. */
    fun merge(list: List<Busy>): List<Busy> {
        val sorted = list.filter { it.e > it.s }.sortedBy { it.s }
        val out = mutableListOf<Busy>()
        for (b in sorted) {
            val last = out.lastOrNull()
            if (last != null && b.s <= last.e) {
                out[out.lastIndex] = Busy(last.s, maxOf(last.e, b.e))
            } else {
                out += b
            }
        }
        return out
    }
}
