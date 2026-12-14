package io.github.fabiannxt.bandplan.ui

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.CalendarInfo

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
    fun propose(band: Band, title: String, place: String, start: Long, end: Long)
    fun answer(band: Band, proposalId: String, yes: Boolean)
    fun withdraw(band: Band, proposalId: String)

    // Nur für Gründer und Co-Gründer (die Server-Daten prüfen die Unterschrift):
    fun updateBand(band: Band, name: String, photo: String?, dayStart: Int, dayEnd: Int)
    fun setCoFounder(band: Band, memberPub: String, on: Boolean): Boolean
    fun removeMember(band: Band, memberPub: String)
    // Nur für den Gründer:
    fun deleteBand(band: Band)
}
