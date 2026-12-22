package io.github.fabiannxt.bandplan.desktop

import io.github.fabiannxt.bandplan.data.AppUpdate
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.fabiannxt.bandplan.data.Net
import io.github.fabiannxt.bandplan.ui.runOnMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.system.exitProcess

/**
 * Updates der Windows-App (abgesprochen 17.12.2026): beim Start und stündlich fragt
 * die App bei GitHub nach dem neuesten Release. Gibt es eine neuere MSI, fragt sie dich; erst
 * nach „Jetzt aktualisieren“ wird die MSI von GitHub geladen und installiert (Daten bleiben).
 * GitHub sieht dabei nur die Anfrage nach der neuesten Version, keine Band-Daten.
 */
object DesktopUpdater {
    private const val REPO = "fabiannxt/BandPlan"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    /** Nur Dateien aus den eigenen Releases werden geladen */
    private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"

    data class Update(val version: String, val url: String, val sizeMb: Long)

    /** Neuere Version gefunden (zeigt den Hinweis) */
    var available by mutableStateOf<Update?>(null)
    /** Kurze Rückmeldung, z. B. „Du hast die neueste Version.“ */
    var message by mutableStateOf<String?>(null)
    /** Lädt gerade herunter */
    var busy by mutableStateOf(false)

    private val stamp get() = File(DesktopPaths.data, "update-geprueft.txt")

    /** „Später“ gewählt: diese Version erst beim nächsten Start wieder zeigen */
    private var postponed: String? = null

    fun later() {
        postponed = available?.version
        available = null
    }

    /** Gemerkt: Zeitpunkt der letzten erfolgreichen Prüfung, darunter ggf. die gefundene Version */
    private fun remember(u: Update?) = runCatching {
        stamp.writeText(listOfNotNull(System.currentTimeMillis(), u?.version, u?.url, u?.sizeMb).joinToString("\n"))
    }

    private fun remembered(): Pair<Long, Update?> {
        val l = runCatching { stamp.readLines() }.getOrDefault(emptyList())
        val u = if (l.size < 4) null else Update(l[1], l[2], l[3].toLongOrNull() ?: 0)
            .takeIf { newer(it.version, DesktopConfig.VERSION) && it.url.startsWith(DOWNLOADS) }
        return (l.firstOrNull()?.trim()?.toLongOrNull() ?: 0L) to u
    }

    /**
     * Beim Start und solange die App offen ist (gewünscht 23.12.2026): höchstens eine erfolgreiche
     * Prüfung pro Stunde. Eine schon gefundene Version steht beim nächsten Start gleich wieder da.
     */
    suspend fun watch() {
        remembered().second?.let { available = it }
        while (true) {
            if (AppUpdate.due(remembered().first, System.currentTimeMillis())) check(manual = false)
            delay(10 * 60_000L)
        }
    }

    /** Nachschauen; [manual] = Knopf „Nach Updates suchen“ (meldet auch „alles aktuell“). */
    fun check(manual: Boolean) {
        Thread {
            val found = runCatching { latest() }
            // Ohne Verbindung nichts merken, dann klappt es beim nächsten Mal
            if (found.isSuccess) remember(found.getOrNull())
            runOnMain {
                val u = found.getOrNull()
                when {
                    found.isFailure -> if (manual) message = "Nachschauen hat nicht geklappt (keine Verbindung zu GitHub?)."
                    u != null -> if (manual || u.version != postponed) available = u
                    manual -> message = "Du hast die neueste Version (${DesktopConfig.VERSION})."
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun latest(): Update? {
        val r = Net.request("GET", API, mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "BandPlan"))
        if (!r.ok) error("GitHub ${r.code}")
        val json = Json.parseToJsonElement(r.text()).jsonObject
        val version = json["tag_name"]?.jsonPrimitive?.content?.removePrefix("v") ?: return null
        if (!newer(version, DesktopConfig.VERSION)) return null
        val msi = json["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull {
            it["name"]?.jsonPrimitive?.content?.endsWith(".msi") == true
        } ?: return null // Dieses Release hat (noch) keine Windows-Datei
        val url = msi["browser_download_url"]?.jsonPrimitive?.content ?: return null
        if (!url.startsWith(DOWNLOADS)) return null
        val size = msi["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0
        return Update(version, url, size / 1024 / 1024)
    }

    /** Ist [a] neuer als [b]? (z. B. 0.16.0 > 0.15.2) */
    fun newer(a: String, b: String): Boolean {
        fun parts(v: String) = v.split('.', '-').mapNotNull { it.toIntOrNull() }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /**
     * Ohne Installations-Assistent (gewünscht 17.12.2026): Ein kleines unsichtbares Skript wartet,
     * bis BandPlan zu ist, installiert die MSI nur mit Fortschrittsbalken (`/passive`, keine
     * Fragen) und öffnet BandPlan danach wieder. Die Daten liegen in einem eigenen Ordner
     * ([DesktopPaths.data]) und bleiben unberührt – du bleibst in deiner Band angemeldet.
     */
    private fun startSilentInstall(msi: File) {
        val exe = ProcessHandle.current().info().command().orElse(null)
            ?.takeIf { it.endsWith("BandPlan.exe", ignoreCase = true) }
            ?: System.getenv("LOCALAPPDATA")?.let { File(it, "BandPlan\\BandPlan.exe").path }
            ?: error("BandPlan.exe nicht gefunden")
        fun q(s: String) = "'" + s.replace("'", "''") + "'"
        val script = File(DesktopPaths.temp, "aktualisieren.ps1")
        // Mit BOM, damit Windows PowerShell Umlaute im Pfad (Benutzername) richtig liest
        script.writeText(
            "\uFEFF" + """
            Start-Sleep -Seconds 2
            Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', ${q("\"" + msi.path + "\"")}, '/passive', '/norestart') -Wait
            Start-Process -FilePath ${q(exe)}
            """.trimIndent(),
        )
        ProcessBuilder(
            "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden",
            "-File", script.path,
        ).start()
    }

    /** Herunterladen, Installation starten, App schließen und danach wieder öffnen. */
    fun install(update: Update) {
        busy = true
        message = null
        Thread {
            val file = File(DesktopPaths.temp, "BandPlan-${update.version}.msi")
            val ok = runCatching {
                val r = Net.request("GET", update.url, mapOf("User-Agent" to "BandPlan"), long = true)
                if (!r.ok || r.body.size < 1_000_000) error("Download ${r.code}")
                file.writeBytes(r.body)
            }.isSuccess
            runOnMain {
                if (!ok) {
                    busy = false
                    message = "Herunterladen hat nicht geklappt. Später nochmal versuchen."
                    return@runOnMain
                }
                runCatching { startSilentInstall(file) }
                    .onSuccess { exitProcess(0) }
                    .onFailure {
                        busy = false
                        message = "Installation konnte nicht gestartet werden. Die Datei liegt hier: ${file.path}"
                    }
            }
        }.apply { isDaemon = true }.start()
    }
}
