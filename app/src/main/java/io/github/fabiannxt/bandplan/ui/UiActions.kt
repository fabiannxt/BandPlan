package io.github.fabiannxt.bandplan.ui

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.Draft
import io.github.fabiannxt.bandplan.data.EventColor
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.Scope

/**
 * Alles, was die Bildschirme von der App brauchen.
 * Als Schnittstelle, damit die Vorschauen in Android Studio
 * mit erfundenen Daten funktionieren (siehe Previews.kt).
 */
interface UiActions {
    val configured: Boolean
    fun hasCalendarPermission(): Boolean
    fun calendars(): List<CalendarInfo>
    fun setCalendars(ids: Set<Long>)
    fun refresh(band: Band)
    fun loadCalendar(done: () -> Unit)
    fun shareCalendar(band: Band, done: () -> Unit)
    fun exportBackup(): String
    fun importBackup(text: String): Boolean
    fun setRespectFree(on: Boolean)
    fun setTheme(mode: String)
    fun setAccent(name: String)
    fun setSlotColors(id: String)

    // Probenvorschläge (alle Mitglieder):
    fun propose(band: Band, draft: Draft)
    fun answer(band: Band, proposal: Proposal, yes: Boolean)
    /** Eigenen Vorschlag/Termin Nr. [index] ändern. */
    fun editProposal(band: Band, proposalId: String, index: Int, draft: Draft, scope: Scope)
    /** Eigenen Vorschlag/Termin Nr. [index] löschen. */
    fun deleteProposal(band: Band, proposalId: String, index: Int, scope: Scope)
    /** Probe eines anderen löschen (nur Gründer/Co-Gründer). */
    fun cancelProposal(band: Band, proposalId: String)

    // Feste Proben in den eigenen Kalender schreiben:
    fun canWriteCalendar(): Boolean
    fun setWriteCalendar(on: Boolean, calendarId: Long?)
    /** Farben, die im gewählten eigenen Kalender möglich sind. */
    fun eventColors(): List<EventColor>
    /** Eigene Farbe für die Proben dieser Band (null = Standardfarbe des Kalenders). */
    fun setBandColor(band: Band, color: EventColor?)

    // Nur für Gründer und Co-Gründer (die Server-Daten prüfen die Unterschrift):
    fun updateBand(band: Band, name: String, photo: String?, dayStart: Int, dayEnd: Int)
    fun setCoFounder(band: Band, memberPub: String, on: Boolean): Boolean
    fun removeMember(band: Band, memberPub: String)
    // Nur für den Gründer:
    fun deleteBand(band: Band)
}
