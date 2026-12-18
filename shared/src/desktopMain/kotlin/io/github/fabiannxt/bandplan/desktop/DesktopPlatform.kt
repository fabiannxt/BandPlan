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
    /** Programmteile, die der Installer in %LOCALAPPDATA%\BandPlan ablegt (keine Daten). */
    private val PROGRAM = setOf("app", "runtime", "BandPlan.exe", "BandPlan.ico")

    /**
     * Daten nur auf diesem PC: %LOCALAPPDATA%\BandPlan-Daten (wird nicht mit anderen PCs abgeglichen).
     * Für Tests: Systemeigenschaft „bandplan.data“.
     *
     * Bis 0.16.0 lagen die Daten in %LOCALAPPDATA%\BandPlan – im selben Ordner wie das Programm.
     * Ein Update/Neuinstallieren räumte diesen Ordner mit auf, und man war aus der Band raus.
     * Darum jetzt ein eigener Ordner; alte Daten werden beim ersten Start hinübergeschoben.
     */
    val data: String by lazy {
        System.getProperty("bandplan.data")?.let { return@lazy File(it).apply { mkdirs() }.path }
        val base = System.getenv("LOCALAPPDATA")
            ?: return@lazy File(System.getProperty("user.home"), ".bandplan").apply { mkdirs() }.path
        val dir = File(base, "BandPlan-Daten")
        dir.mkdirs()
        runCatching { moveOldData(File(base, "BandPlan"), dir) }
        // Hat jemand den ganzen alten Ordner herüberkopiert: Programmteile hier wegräumen
        PROGRAM.forEach { name -> runCatching { File(dir, name).deleteRecursively() } }
        dir.path
    }

    private fun hasData(dir: File) = dir.listFiles()?.any { it.name != "tmp" && it.name !in PROGRAM } == true

    /** Einmalig: Daten aus dem alten Ordner (neben dem Programm) in den neuen schieben. */
    internal fun moveOldData(old: File, new: File) {
        if (!old.isDirectory || hasData(new) || !hasData(old)) return
        old.listFiles()?.filter { it.name != "tmp" && it.name !in PROGRAM }?.forEach { f ->
            val target = File(new, f.name)
            runCatching {
                java.nio.file.Files.move(f.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }.onFailure {
                // z. B. gesperrt: kopieren statt verschieben
                f.copyRecursively(target, overwrite = true)
            }
        }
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

/** Noch kein eigener Kalender in der Windows-App (Outlook folgt); der Band-Kalender geht trotzdem. */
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
    override fun diagnosis() = "Die Windows-App liest noch keinen eigenen Kalender (Outlook folgt)."
}

/** Gerätefunktionen der Windows-App für die Steuerung. Gewählte Dateien = normale Pfade. */
object DesktopPlatform : AppPlatform {
    override val dataDir: String get() = DesktopPaths.data
    override val calendar: CalendarAccess get() = DesktopIcs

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
