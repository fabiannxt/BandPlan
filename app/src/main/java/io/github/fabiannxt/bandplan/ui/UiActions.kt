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
}
