package io.github.fabiannxt.bandplan.data

import io.github.fabiannxt.bandplan.ui.PickedFile
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Ein Termin aus dem Kalender des Handys. */
data class CalendarEvent(
    val start: Long,
    val end: Long,
    val title: String,
    val allDay: Boolean,
    val busy: Boolean,
    val eventId: Long = 0,
)

/** Ein von BandPlan eingetragener Termin (erkennbar an der Markierungszeile). */
data class CalendarMarked(val id: Long, val calendarId: Long, val s: Long, val e: Long, val title: String)

/** Kalender des Handys lesen und (feste Proben) schreiben. Android: CalendarContract, iPhone: EventKit. */
interface CalendarAccess {
    fun hasPermission(): Boolean
    fun canWrite(): Boolean
    fun calendars(): List<CalendarInfo>
    fun events(from: Long, to: Long, calendarIds: Set<Long>?): List<CalendarEvent>
    fun eventColors(calendarId: Long): List<EventColor>
    fun insert(calendarId: Long, start: Long, end: Long, title: String, place: String, note: String, color: EventColor? = null): Long?
    fun update(eventId: Long, start: Long, end: Long, title: String, place: String, note: String, color: EventColor? = null): Boolean
    fun delete(eventId: Long)
    fun markedEvents(marker: String, after: Long): List<CalendarMarked>
    /** Verständliche Beschreibung, warum keine Termine gefunden werden. */
    fun diagnosis(): String
}

/** Ergebnis beim Vorbereiten einer Tonspur zum Hochladen. */
sealed interface AudioResult {
    class Ok(val bytes: ByteArray, val ext: String, val durationMs: Long) : AudioResult
    /** Format kann das Handy nicht abspielen. */
    data object Unsupported : AudioResult
    /** Auch umgewandelt noch zu groß. */
    data object TooLarge : AudioResult
    data object Failed : AudioResult
}

/** Was die Steuerung ([io.github.fabiannxt.bandplan.AppCore]) vom jeweiligen System braucht. */
interface AppPlatform {
    /** Privater App-Ordner. */
    val dataDir: String
    val calendar: CalendarAccess
    /** Tonspur lesen, falls nötig in M4A umwandeln. */
    fun prepareAudio(file: PickedFile): AudioResult
    fun readText(file: PickedFile): String?
    fun writeText(file: PickedFile, text: String): Boolean
    /** Datei [path] als [name] in den gewählten Ordner kopieren. */
    fun exportFile(path: String, folder: PickedFile, name: String, mime: String): Boolean
    fun shareText(text: String, title: String)
    /** Adresse in passender App oder im Browser öffnen; false = ging nicht. */
    fun openUrl(url: String): Boolean

    /**
     * Benachrichtigung zeigen (eine je Band, [key] ersetzt die vorige). [target] sagt, was
     * Antippen öffnet ("news" oder "demo:Band/Song"). [hideOnLock]: auf dem Sperrbildschirm
     * nur [lockText] zeigen. [accent] = Signalfarbe der App (ARGB), [delayMs] = später zeigen
     * (Test-Benachrichtigung). Ohne Benachrichtigungen (Windows): nichts tun.
     */
    fun notify(
        key: String, title: String, text: String, target: String, hideOnLock: Boolean, lockText: String,
        accent: Int = 0xFFFF5F00.toInt(), delayMs: Long = 0,
    ) {}

    /**
     * Regelmäßige Abfrage im Hintergrund ein-/ausschalten (Android: WorkManager), etwa alle
     * [minutes] Minuten. Aus = es wird gar nicht mehr im Hintergrund nachgeschaut.
     */
    fun scheduleBackground(on: Boolean, minutes: Int) {}

    /** Playlists von Paaren im Hintergrund abgleichen (abgesprochen 28.12.2026, nur Android), etwa alle [minutes] Minuten. */
    fun schedulePairs(on: Boolean, minutes: Int) {}

    /**
     * „Zusammen aufnehmen“ (abgesprochen 28.12.2026): Android-Dienst mit sichtbarer Benachrichtigung, damit das
     * Mikrofon auch bei gesperrtem Bildschirm weiterläuft – nur solange man in einer Sitzung ist.
     */
    fun recordingSession(on: Boolean, text: String) {}

    /** Datei über das Teilen-Menü des Handys weitergeben; false = gibt es hier nicht (PC) */
    fun shareFile(path: String, name: String, mime: String): Boolean = false
}

/** Feste Einstellungen der App (aus dem Build). */
class CoreConfig(
    val supabaseUrl: String,
    val supabaseKey: String,
    val spotifyClientId: String,
    val tidalClientId: String,
    val scheme: String,
    val version: String,
    val isTestApp: Boolean,
    /** Windows-App: kein Geräte-Kalender, keine Benachrichtigungen (abgesprochen 18.12.2026) */
    val isComputer: Boolean = false,
)

/** Fäden für Hintergrund-Arbeit (Gerät: Dispatchers.IO). */
expect fun ioDispatcher(): CoroutineDispatcher

/** Arbeitet Aufgaben im Hintergrund ab, höchstens [parallel] gleichzeitig. Fehler beenden nichts. */
class Worker(parallel: Int) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher().limitedParallelism(parallel))
    fun execute(block: () -> Unit) {
        scope.launch { runCatching(block) }
    }
}

/** Kleine Tabelle, sicher für mehrere Fäden. */
class SyncMap<K, V> {
    private val lock = SynchronizedObject()
    private val map = HashMap<K, V>()
    operator fun get(key: K): V? = synchronized(lock) { map[key] }
    operator fun set(key: K, value: V) = synchronized(lock) { map[key] = value }
    fun put(key: K, value: V): V? = synchronized(lock) { map.put(key, value) }
    val size get() = synchronized(lock) { map.size }
    val entries get() = synchronized(lock) { map.entries.map { it.key to it.value } }
}
