package io.github.fabiannxt.bandplan.data

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/** Sofort-Signal über mehrere Datenbanken: je Datenbank eine eigene Verbindung ([Realtime]). */
class RealtimeHub(private val main: DbServer, private val onChanged: (bandId: String) -> Unit) {
    private val lock = SynchronizedObject()
    private val links = HashMap<DbServer, Realtime>()

    private fun link(server: DbServer) = synchronized(lock) {
        links.getOrPut(server) { Realtime(server.url, server.key, onChanged) }
    }

    fun start(bands: List<Band>) {
        val wanted = bands.groupBy({ it.server ?: main }, { it.id })
        val unused = synchronized(lock) { links.filterKeys { it !in wanted }.values.toList() }
        unused.forEach { it.stop() }
        wanted.forEach { (server, ids) -> link(server).start(ids) }
    }

    fun stop() = synchronized(lock) { links.values.toList() }.forEach { it.stop() }

    fun notifyChanged(band: Band) = link(band.server ?: main).notifyChanged(band.id)
}
