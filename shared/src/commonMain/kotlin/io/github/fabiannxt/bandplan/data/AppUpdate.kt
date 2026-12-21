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

    /** Neuere Version (Nummer, Download-Adresse der APK) – null = aktuell oder unbekannt */
    val available = MutableStateFlow<Pair<String, String>?>(null)
    private var lastCheck = 0L

    /** Im Hintergrund aufrufen. */
    fun check(current: String, force: Boolean = false) {
        val now = nowMs()
        if (!force && now - lastCheck < HOUR) return
        lastCheck = now
        val r = runCatching {
            Net.request("GET", API, mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "BandPlan"))
        }.getOrNull() ?: return
        if (!r.ok) return
        val json = runCatching { Json.parseToJsonElement(r.text()).jsonObject }.getOrNull() ?: return
        val version = json["tag_name"]?.jsonPrimitive?.content?.removePrefix("v") ?: return
        if (!AppNews.newer(version, current)) {
            available.value = null
            return
        }
        val apk = json["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull {
            it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true
        }?.get("browser_download_url")?.jsonPrimitive?.content
        available.value = version to (apk?.takeIf { it.startsWith("https://github.com/fabiannxt/BandPlan/") } ?: PAGE)
    }
}
