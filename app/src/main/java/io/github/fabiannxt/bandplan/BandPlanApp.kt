package io.github.fabiannxt.bandplan

import android.app.Application
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.BandInfo
import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.CalendarReader
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.OwnEvent
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.Proposals
import io.github.fabiannxt.bandplan.data.WrittenEvent
import io.github.fabiannxt.bandplan.data.Realtime
import io.github.fabiannxt.bandplan.data.Roles
import io.github.fabiannxt.bandplan.data.Sign
import io.github.fabiannxt.bandplan.data.Store
import io.github.fabiannxt.bandplan.data.Sync
import io.github.fabiannxt.bandplan.ui.UiActions
import java.io.File
import java.util.concurrent.Executors

class BandPlanApp : Application(), UiActions {
    lateinit var store: Store
    lateinit var sync: Sync
    lateinit var calendar: CalendarReader
    private lateinit var realtime: Realtime

    /** Hintergrund-Arbeit nacheinander (Kalender lesen, Abgleich). */
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        store = Store(File(filesDir, "daten.json"))
        calendar = CalendarReader(this)
        sync = Sync(store, BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY)
        realtime = Realtime(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, sync.client) { id ->
            store.data.value.bands.firstOrNull { it.id == id }?.let(::refresh)
        }
        sync.onWritten = realtime::notifyChanged
        // Ältere Profile bekommen nachträglich ihre Unterschrift-Schlüssel
        val profile = store.data.value.profile
        if (profile != null && profile.priv.isEmpty()) {
            val (priv, pub) = Sign.newKeyPair()
            store.update { it.copy(profile = profile.copy(priv = priv, pub = pub)) }
        }
    }

    override fun setRespectFree(on: Boolean) = store.update { it.copy(respectFree = on) }

    private fun currentInfo(band: Band): BandInfo {
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: band
        val old = fresh.info ?: BandInfo(name = fresh.name)
        return old.copy(v = maxOf(System.currentTimeMillis(), old.v + 1))
    }

    override fun updateBand(band: Band, name: String, photo: String?, dayStart: Int, dayEnd: Int) =
        worker.execute {
            val info = currentInfo(band).copy(name = name, photo = photo, dayStart = dayStart, dayEnd = dayEnd)
            sync.publishInfo(band, info)
        }

    override fun setCoFounder(band: Band, memberPub: String, on: Boolean): Boolean {
        val me = store.data.value.profile ?: return false
        val info = currentInfo(band)
        val keys = band.admins - band.founderKey
        val wanted = if (on) keys + memberPub else keys - memberPub
        val grants = Roles.rebuildGrants(band.id, band.founderKey, info.grants, wanted, me.pub, me.priv)
        // Wer sich selbst die Grundlage entzieht, verliert die Rechte → nicht erlaubt
        if (me.pub !in Roles.admins(band.id, band.founderKey, grants)) return false
        worker.execute { sync.publishInfo(band, info.copy(grants = grants)) }
        return true
    }

    override fun removeMember(band: Band, memberPub: String) {
        val me = store.data.value.profile ?: return
        val info = currentInfo(band)
        val keys = band.admins - band.founderKey - memberPub
        val grants = Roles.rebuildGrants(band.id, band.founderKey, info.grants, keys, me.pub, me.priv)
        worker.execute {
            sync.publishInfo(band, info.copy(grants = grants, removed = (info.removed + memberPub).distinct()))
            sync.refresh(band)
        }
    }

    override fun deleteBand(band: Band) {
        worker.execute {
            sync.publishInfo(band, currentInfo(band).copy(deleted = true))
            sync.leave(band)
        }
        store.update { d -> d.copy(bands = d.bands.filterNot { it.id == band.id }, currentBand = null) }
    }

    /** Beim Öffnen der App: Stand der anderen holen. Liest NICHT den Kalender. */
    fun refreshAll() = worker.execute {
        sync.refreshAll()
        syncRehearsals()
    }

    /** Regelmäßig (Sicherheitsnetz), solange die App offen ist: Änderungen der anderen holen. */
    fun poll() = worker.execute {
        sync.poll()
        syncRehearsals()
    }

    /** App sichtbar: Sofort-Signale empfangen. */
    fun liveStart() = worker.execute { realtime.start(store.data.value.bands.map { it.id }) }

    /** App nicht mehr sichtbar: Verbindung schließen. */
    fun liveStop() = worker.execute { realtime.stop() }

    override fun setTheme(mode: String) = store.update { it.copy(theme = mode) }

    override fun setAccent(name: String) = store.update { it.copy(accent = name) }

    override fun setSlotColors(id: String) = store.update { it.copy(slotColors = id) }

    private fun updateBandData(band: Band, change: (Band) -> Band) {
        store.update { d -> d.copy(bands = d.bands.map { if (it.id == band.id) change(it) else it }) }
        worker.execute {
            sync.publish(band)
            syncRehearsals()
        }
    }

    override fun propose(band: Band, title: String, place: String, start: Long, end: Long) {
        val me = store.data.value.profile ?: return
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: return
        val now = System.currentTimeMillis()
        val p = Proposal(
            id = java.util.UUID.randomUUID().toString(),
            title = title, place = place, s = start, e = end, created = now,
            invitees = listOf(me.id) + fresh.members.keys,
        )
        // Alte Vorschläge (seit über 30 Tagen vorbei) aufräumen
        val cutoff = now - 30L * 24 * 60 * 60 * 1000
        updateBandData(band) { it.copy(myProposals = it.myProposals.filter { x -> x.e > cutoff } + p) }
    }

    override fun answer(band: Band, proposal: Proposal, yes: Boolean) =
        updateBandData(band) { it.copy(myAnswers = it.myAnswers + (proposal.answerKey to yes)) }

    override fun updateProposal(band: Band, proposal: Proposal) =
        updateBandData(band) { b -> b.copy(myProposals = b.myProposals.map { if (it.id == proposal.id) proposal else it }) }

    override fun cancelProposal(band: Band, proposalId: String) = worker.execute {
        val info = currentInfo(band)
        sync.publishInfo(band, info.copy(cancelled = (info.cancelled + proposalId).distinct()))
        syncRehearsals()
    }

    override fun canWriteCalendar() = calendar.canWrite()

    override fun setWriteCalendar(on: Boolean, calendarId: Long?) {
        store.update { it.copy(writeCalendar = on, writeCalendarId = calendarId ?: it.writeCalendarId) }
        worker.execute { syncRehearsals() }
    }

    /**
     * Feste Proben im eigenen Kalender aktuell halten: neue eintragen, geänderte anpassen,
     * abgesagte (künftige) löschen. Fasst nur Termine an, die BandPlan selbst angelegt hat.
     */
    private fun syncRehearsals() {
        val d = store.data.value
        val me = d.profile ?: return
        val calendarId = d.writeCalendarId
        if (d.writeCalendar != true || calendarId == null || !calendar.canWrite()) return
        val now = System.currentTimeMillis()
        val wanted = d.bands.flatMap { b ->
            Proposals.views(b, me)
                .filter { it.status == ProposalStatus.ACCEPTED }
                .map { "${b.id}/${it.proposal.id}" to (b to it.proposal) }
        }.toMap()
        val written = d.written.toMutableMap()
        for ((key, w) in d.written) {
            if (key in wanted) continue
            if (w.e > now) calendar.delete(w.eventId) // abgesagt → aus dem Kalender nehmen
            written.remove(key) // vergangene einfach vergessen, der Termin bleibt
        }
        for ((key, pair) in wanted) {
            val (b, p) = pair
            val sig = "${p.s}|${p.e}|${p.title}|${p.place}|${b.title}"
            val note = "Bandprobe von „${b.title}“ – eingetragen von BandPlan"
            val existing = written[key]
            when {
                existing == null -> if (p.e > now) {
                    calendar.insert(calendarId, p.s, p.e, p.title, p.place, note)
                        ?.let { written[key] = WrittenEvent(it, sig, p.e) }
                }
                existing.sig != sig -> {
                    val ok = calendar.update(existing.eventId, p.s, p.e, p.title, p.place, note)
                    val id = if (ok) existing.eventId else calendar.insert(calendarId, p.s, p.e, p.title, p.place, note)
                    if (id != null) written[key] = WrittenEvent(id, sig, p.e) else written.remove(key)
                }
            }
        }
        if (written != d.written) store.update { it.copy(written = written) }
    }

    override fun withdraw(band: Band, proposalId: String) =
        updateBandData(band) { it.copy(myProposals = it.myProposals.filterNot { p -> p.id == proposalId }) }

    override fun refresh(band: Band) = worker.execute {
        sync.refresh(band)
        syncRehearsals()
    }

    override val configured: Boolean get() = sync.configured

    override fun hasCalendarPermission() = calendar.hasPermission()

    override fun calendars() = calendar.calendars()

    override fun setCalendars(ids: Set<Long>) = store.update { it.copy(calendars = ids) }

    override fun exportBackup() = store.export()

    override fun importBackup(text: String): Boolean =
        store.import(text).also { if (it) refreshAll() }

    /** Nach Gründen/Beitreten: eigenen Stand schicken, Stand der anderen holen. */
    fun joined(band: Band) = worker.execute {
        // Als Gründer gleich die gemeinsamen Einstellungen anlegen
        if (band.founderKey == store.data.value.profile?.pub) {
            sync.publishInfo(band, BandInfo(v = System.currentTimeMillis(), name = band.name))
        }
        sync.publish(band)
        sync.refresh(band)
        realtime.start(store.data.value.bands.map { it.id })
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
        val data = store.data.value
        val events = calendar.events(now - 7 * day, now + SHARE_DAYS * day, data.calendars)
            .map { if (data.respectFree) it else it.copy(busy = true) }
        store.update {
            it.copy(
                ownEvents = events.map { e -> OwnEvent(e.start, e.end, e.title, e.allDay, e.busy) },
                ownSynced = now,
            )
        }
        // Von BandPlan eingetragene Proben nicht als „belegt“ teilen – sie stehen ja schon im Bandkalender
        val own = data.written.values.map { it.eventId }.toSet()
        return FreeTime.merge(events.filter { it.busy && it.eventId !in own }.map { Busy(it.start, it.end) })
    }

    companion object {
        /** So viele Tage im Voraus werden belegte Zeiten geteilt. */
        const val SHARE_DAYS = 56
    }
}
