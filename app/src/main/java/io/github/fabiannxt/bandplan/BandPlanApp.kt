package io.github.fabiannxt.bandplan

import android.app.Application
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.CalendarReader
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.OwnEvent
import io.github.fabiannxt.bandplan.data.Store
import io.github.fabiannxt.bandplan.data.Sync
import io.github.fabiannxt.bandplan.ui.UiActions
import java.io.File
import java.util.concurrent.Executors

class BandPlanApp : Application(), UiActions {
    lateinit var store: Store
    lateinit var sync: Sync
    lateinit var calendar: CalendarReader

    /** Hintergrund-Arbeit nacheinander (Kalender lesen, Abgleich). */
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        store = Store(File(filesDir, "daten.json"))
        calendar = CalendarReader(this)
        sync = Sync(store, BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY)
    }

    /** Beim Öffnen der App: Stand der anderen holen. Liest NICHT den Kalender. */
    fun refreshAll() = worker.execute { sync.refreshAll() }

    override fun refresh(band: Band) = worker.execute { sync.refresh(band) }

    override val configured: Boolean get() = sync.configured

    override fun hasCalendarPermission() = calendar.hasPermission()

    override fun calendars() = calendar.calendars()

    override fun setCalendars(ids: Set<Long>) = store.update { it.copy(calendars = ids) }

    override fun exportBackup() = store.export()

    override fun importBackup(text: String): Boolean =
        store.import(text).also { if (it) refreshAll() }

    /** Nach Gründen/Beitreten: eigenen Stand schicken, Stand der anderen holen. */
    fun joined(band: Band) = worker.execute {
        sync.publish(band)
        sync.refresh(band)
    }

    fun leave(band: Band) = worker.execute { sync.leave(band) }

    /** Nach Profil-Änderungen: neuen Namen/Bild schicken. */
    fun publish() = worker.execute { sync.publishAll() }

    /** Nur auf Knopfdruck: Kalender lesen und nur auf dem Handy speichern. */
    override fun loadCalendar(done: () -> Unit) = worker.execute {
        readCalendar()
        done()
    }

    /**
     * Nur auf Knopfdruck: Kalender lesen und die belegten Zeiten
     * (ohne Titel) mit genau dieser einen Band teilen.
     */
    override fun shareCalendar(band: Band, done: () -> Unit) = worker.execute {
        val busy = readCalendar()
        if (busy != null) {
            val now = System.currentTimeMillis()
            store.update { d ->
                d.copy(bands = d.bands.map {
                    if (it.id == band.id) it.copy(myBusy = busy, mySynced = now) else it
                })
            }
            sync.publish(band)
            sync.refresh(band)
        }
        done()
    }

    /** Liest den Kalender, speichert die Termine lokal, gibt die belegten Zeiten zurück. */
    private fun readCalendar(): List<Busy>? {
        if (!calendar.hasPermission()) return null
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60 * 1000L
        val events = calendar.events(now - 7 * day, now + SHARE_DAYS * day, store.data.value.calendars)
        store.update {
            it.copy(
                ownEvents = events.map { e -> OwnEvent(e.start, e.end, e.title, e.allDay, e.busy) },
                ownSynced = now,
            )
        }
        return FreeTime.merge(events.filter { it.busy }.map { Busy(it.start, it.end) })
    }

    companion object {
        /** So viele Tage im Voraus werden belegte Zeiten geteilt. */
        const val SHARE_DAYS = 56
    }
}
