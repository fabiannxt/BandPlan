package io.github.fabiannxt.bandplan

import android.app.Application
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.CalendarReader
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.OwnEvent
import io.github.fabiannxt.bandplan.data.Store
import io.github.fabiannxt.bandplan.data.Sync
import java.io.File
import java.util.concurrent.Executors

class BandPlanApp : Application() {
    lateinit var store: Store
    lateinit var sync: Sync
    lateinit var calendar: CalendarReader

    /** Hintergrund-Arbeit nacheinander (Kalender lesen, Verbinden). */
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        store = Store(File(filesDir, "daten.json"))
        calendar = CalendarReader(this)
        sync = Sync(store)
    }

    /** Beim Öffnen der App: Stand der anderen holen. Liest NICHT den Kalender. */
    fun connectAll() = worker.execute { sync.start() }

    fun connect(band: Band) = worker.execute { sync.connect(band) }

    fun disconnect(bandId: String) = worker.execute { sync.disconnect(bandId) }

    /** Nach Profil-Änderungen: neuen Namen/Bild schicken. */
    fun publish() = worker.execute { sync.publish() }

    /**
     * Nur auf Knopfdruck: Kalender lesen, Termine mit Titel auf dem Handy
     * speichern und belegte Zeiten (ohne Titel) an alle Bands schicken.
     */
    fun loadCalendarAndShare(done: () -> Unit) = worker.execute {
        if (calendar.hasPermission()) {
            val now = System.currentTimeMillis()
            val day = 24 * 60 * 60 * 1000L
            val events = calendar.events(now - 7 * day, now + SHARE_DAYS * day, store.data.value.calendars)
            val busy = FreeTime.merge(events.filter { it.busy }.map { Busy(it.start, it.end) })
            store.update {
                it.copy(
                    ownBusy = busy,
                    ownEvents = events.map { e -> OwnEvent(e.start, e.end, e.title, e.allDay, e.busy) },
                    ownSynced = now,
                )
            }
            sync.publish()
        }
        done()
    }

    companion object {
        /** So viele Tage im Voraus werden belegte Zeiten geteilt. */
        const val SHARE_DAYS = 56
    }
}
