package io.github.fabiannxt.bandplan.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Gibt es eine neuere BandPlan-Version? (gewünscht 21.12.2026) Beim Öffnen der App, höchstens
 * einmal pro Stunde, eine Anfrage an `api.github.com` (neuestes Release dieses Repos).
 * Es werden keine Band-Daten gesendet.
 */
object AppUpdate {
    private const val API = "https://api.github.com/repos/fabiannxt/BandPlan/releases/latest"
    const val PAGE = "https://github.com/fabiannxt/BandPlan/releases/latest"
    private const val HOUR = 60 * 60 * 1000L
    private const val RETRY = 60 * 1000L

    /** Neuere Version (Nummer, Download-Adresse der APK) – null = aktuell oder unbekannt */
    val available = MutableStateFlow<Pair<String, String>?>(null)
    private var lastFail = 0L

    /** Ist die letzte erfolgreiche Prüfung ([last]) mindestens eine Stunde her? (Uhr zurückgestellt = ja) */
    fun due(last: Long, now: Long) = now - last !in 0 until HOUR

    /** Früher gefundene Version, falls sie immer noch neuer ist – dann steht der Hinweis ohne neue Anfrage da. */
    fun known(version: String, url: String, current: String): Pair<String, String>? =
        if (version.isNotEmpty() && AppNews.newer(version, current)) version to safeUrl(url) else null

    /** Nur Downloads aus dem eigenen Repo, sonst die Release-Seite */
    private fun safeUrl(url: String?) = url?.takeIf { it.startsWith("https://github.com/fabiannxt/BandPlan/") } ?: PAGE

    /**
     * Beim Öffnen und Zurückkehren (Android), im Hintergrund aufrufen. Höchstens eine erfolgreiche
     * Prüfung pro Stunde, auch über Neustarts hinweg; ohne Verbindung versucht es das nächste Öffnen wieder.
     */
    fun checkOnOpen(store: Store, current: String) {
        val d = store.data.value
        if (available.value == null) available.value = known(d.updateVersion, d.updateUrl, current)
        val now = nowMs()
        if (!due(d.updateCheckedAt, now) || now - lastFail in 0 until RETRY) return
        if (!check(current)) {
            lastFail = now
            return
        }
        val found = available.value
        store.update { it.copy(updateCheckedAt = now, updateVersion = found?.first ?: "", updateUrl = found?.second ?: "") }
    }

    /** Antwort auf „Nach Updates suchen“ (Einstellungen) */
    val message = MutableStateFlow<String?>(null)

    /** Am PC übernimmt der eigene Updater (setzt DesktopApp). */
    var computerCheck: (() -> Unit)? = null

    /** „Nach Updates suchen“: sofort, ohne Stunden-Grenze. Im Hintergrund aufrufen. */
    fun checkNow(current: String) {
        computerCheck?.let { it(); return }
        val ok = check(current)
        message.value = when {
            !ok -> "Nachschauen hat nicht geklappt (keine Verbindung zu GitHub?)."
            available.value != null ->
                "BandPlan ${available.value!!.first} ist da. Auf der Startseite oben auf „Herunterladen“ tippen."
            else -> "Du hast die neueste Version ($current)."
        }
    }

    /** Im Hintergrund aufrufen. false = Nachschauen fehlgeschlagen. */
    private fun check(current: String): Boolean {
        val r = runCatching {
            Net.request("GET", API, mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "BandPlan"))
        }.getOrNull() ?: return false
        if (!r.ok) return false
        val json = runCatching { Json.parseToJsonElement(r.text()).jsonObject }.getOrNull() ?: return false
        val version = json["tag_name"]?.jsonPrimitive?.content?.removePrefix("v") ?: return false
        if (!AppNews.newer(version, current)) {
            available.value = null
            return true
        }
        val apk = json["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull {
            it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true
        }?.get("browser_download_url")?.jsonPrimitive?.content
        available.value = version to safeUrl(apk)
        return true
    }
}
