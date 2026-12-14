package io.github.fabiannxt.bandplan.server

import java.util.concurrent.ConcurrentHashMap

/**
 * Merkt sich pro Band und Mitglied den letzten verschlüsselten Stand,
 * nur im Arbeitsspeicher. Lesen kann der Server die Daten nicht.
 */
class Relay(
    private val maxAgeMs: Long = 14L * 24 * 60 * 60 * 1000,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Entry(val data: String, val time: Long)

    private val rooms = ConcurrentHashMap<String, ConcurrentHashMap<String, Entry>>()

    /** false, wenn Grenzen überschritten sind (Schutz vor Missbrauch). */
    fun put(room: String, member: String, data: String): Boolean {
        if (data.length > MAX_DATA) return false
        cleanup()
        if (!rooms.containsKey(room) && rooms.size >= MAX_ROOMS) return false
        val members = rooms.getOrPut(room) { ConcurrentHashMap() }
        if (!members.containsKey(member) && members.size >= MAX_MEMBERS) return false
        members[member] = Entry(data, now())
        return true
    }

    fun states(room: String): Map<String, String> {
        cleanup()
        return rooms[room]?.mapValues { it.value.data } ?: emptyMap()
    }

    private fun cleanup() {
        val limit = now() - maxAgeMs
        rooms.values.forEach { members -> members.entries.removeIf { it.value.time < limit } }
        rooms.entries.removeIf { it.value.isEmpty() }
    }

    companion object {
        const val MAX_DATA = 300_000
        const val MAX_ROOMS = 1_000
        const val MAX_MEMBERS = 50
    }
}
