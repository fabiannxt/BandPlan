package io.github.fabiannxt.bandplan.desktop

import io.github.fabiannxt.bandplan.data.AppPlatform
import io.github.fabiannxt.bandplan.data.AudioResult
import io.github.fabiannxt.bandplan.data.CalendarAccess
import io.github.fabiannxt.bandplan.data.CalendarEvent
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.CalendarMarked
import io.github.fabiannxt.bandplan.data.EventColor
import io.github.fabiannxt.bandplan.ui.PickedFile
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File

/** Ordner der Windows-App. */
object DesktopPaths {
    /**
     * Daten nur auf diesem PC: %LOCALAPPDATA%\BandPlan (wird nicht mit anderen PCs abgeglichen).
     * Für Tests: Systemeigenschaft „bandplan.data“.
     */
    val data: String by lazy {
        val dir = System.getProperty("bandplan.data")
            ?: System.getenv("LOCALAPPDATA")?.let { "$it${File.separator}BandPlan" }
            ?: "${System.getProperty("user.home")}${File.separator}.bandplan"
        File(dir).mkdirs()
        dir
    }

    /** Zwischendateien (Aufnahmen, Umwandeln); wird beim Start geleert. */
    val temp: String by lazy {
        val dir = File(data, "tmp")
        dir.mkdirs()
        dir.path
    }

    fun clearTemp() {
        File(temp).listFiles()?.forEach { it.delete() }
    }
}

/** Kein Kalender in der Windows-App (abgesprochen: nur Demos). */
private object NoCalendar : CalendarAccess {
    override fun hasPermission() = false
    override fun canWrite() = false
    override fun calendars(): List<CalendarInfo> = emptyList()
    override fun events(from: Long, to: Long, calendarIds: Set<Long>?): List<CalendarEvent> = emptyList()
    override fun eventColors(calendarId: Long): List<EventColor> = emptyList()
    override fun insert(calendarId: Long, start: Long, end: Long, title: String, place: String, note: String, color: EventColor?): Long? = null
    override fun update(eventId: Long, start: Long, end: Long, title: String, place: String, note: String, color: EventColor?) = false
    override fun delete(eventId: Long) = Unit
    override fun markedEvents(marker: String, after: Long): List<CalendarMarked> = emptyList()
    override fun diagnosis() = "Die Windows-App liest keinen Kalender."
}

/** Gerätefunktionen der Windows-App für die Steuerung. Gewählte Dateien = normale Pfade. */
object DesktopPlatform : AppPlatform {
    override val dataDir: String get() = DesktopPaths.data
    override val calendar: CalendarAccess get() = NoCalendar

    private fun path(file: PickedFile) =
        if (file.uri.startsWith("file:")) File(java.net.URI(file.uri)).path else file.uri

    override fun prepareAudio(file: PickedFile): AudioResult = DesktopAudio.prepare(path(file), DesktopPaths.temp)

    override fun readText(file: PickedFile): String? = runCatching { File(path(file)).readText() }.getOrNull()

    override fun writeText(file: PickedFile, text: String): Boolean =
        runCatching { File(path(file)).writeText(text) }.isSuccess

    override fun exportFile(path: String, folder: PickedFile, name: String, mime: String): Boolean = runCatching {
        File(path).copyTo(File(path(folder), name), overwrite = true)
    }.isSuccess

    /** Teilen gibt es am PC nicht: Text in die Zwischenablage. */
    override fun shareText(text: String, title: String) {
        runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }
    }

    override fun openUrl(url: String): Boolean = runCatching {
        java.awt.Desktop.getDesktop().browse(java.net.URI(url))
    }.isSuccess
}
