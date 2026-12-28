package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.concurrent.Volatile

/** Ein Song in einer Playlist bei Spotify/Tidal. [handle] wird zum Entfernen gebraucht. */
data class RemoteTrack(val song: SongInfo, val serviceId: String, val handle: String)

/** Gemeinsame Schnittstelle für Spotify und Tidal. Alle Aufrufe im Hintergrund-Thread. */
interface MusicService {
    val id: String
    /** null = Fehler; dann steht der HTTP-Code in [lastError], die Begründung in [lastDetail]. */
    fun search(query: String): List<SongInfo>?
    val lastError: Int
    val lastDetail: String?
    /** ID des Songs bei diesem Dienst (über ISRC gesucht), sonst null. */
    fun findByIsrc(isrc: String): String?
    fun createPlaylist(name: String): String?
    /** null = Fehler (z. B. Playlist gelöscht). */
    fun items(playlistId: String): List<RemoteTrack>?
    fun add(playlistId: String, ids: List<String>): Boolean
    fun remove(playlistId: String, tracks: List<RemoteTrack>): Boolean
    /** Reihenfolge setzen; false, wenn der Dienst das nicht kann. */
    fun reorder(playlistId: String, ids: List<String>): Boolean
    fun rename(playlistId: String, name: String): Boolean
    fun delete(playlistId: String)
    /** Versionskennung der Playlist (nur Spotify), um unnötige Abfragen zu sparen. */
    fun snapshot(playlistId: String): String? = null
    /**
     * Änderungsstand für den Abgleich im Hintergrund: eine kleine Abfrage, egal wie lang die Playlist ist.
     * Darf ein paar Sekunden nachhängen (anders als [snapshot]). null = Fehler.
     */
    fun stamp(playlistId: String): String? = snapshot(playlistId)
    /** Kennung des angemeldeten Kontos (erkennt, ob zwei Personen dasselbe Konto verbinden). null = Fehler. */
    fun userId(): String?
    /** Gibt es die Playlist noch in meinem Konto? null = unbekannt (z. B. kein Netz). */
    fun exists(playlistId: String): Boolean?
    /** Eigene Playlists (ID, Name) zum Übernehmen in BandPlan. null = Fehler. */
    fun myPlaylists(): List<Pair<String, String>>?
}

private const val jsonType = "application/json"
private const val apiJsonType = "application/vnd.api+json"
private val json = Json { ignoreUnknownKeys = true }

private fun enc(s: String) = UrlCodec.encode(s).replace("+", "%20")
private fun JsonElement?.obj() = this as? JsonObject
private fun JsonElement?.arr() = this as? JsonArray
private fun JsonElement?.str() = (this as? JsonPrimitive)?.contentOrNull
private fun JsonObject.path(vararg keys: String): JsonElement? {
    var cur: JsonElement? = this
    for (k in keys) cur = cur.obj()?.get(k)
    return cur
}

/**
 * Sperren nach „zu viele Anfragen“ (429): Dienst-Adresse → bis wann (ms).
 * Wird von der App gespeichert, damit die Pause auch nach einem Neustart gilt
 * (jede Anfrage während einer Sperre kann sie verlängern).
 */
object MusicLimits {
    private val lock = SynchronizedObject()
    private val until = HashMap<String, Long>()

    /** Drossel: mindestens so viele ms zwischen zwei Anfragen an denselben Dienst (≈ 2,5 pro Sekunde). */
    const val MIN_GAP_MS = 400L
    private val lastRequest = HashMap<String, Long>()

    /** Wartet, bis die nächste Anfrage an [host] erlaubt ist (nie im Haupt-Thread aufrufen). */
    fun throttle(host: String) {
        val wait = synchronized(lock) {
            val now = nowMs()
            val next = maxOf(now, (lastRequest[host] ?: 0L) + MIN_GAP_MS)
            lastRequest[host] = next
            next - now
        }
        if (wait > 0) sleepMs(wait)
    }

    /** Wird bei jeder neuen Sperre aufgerufen (zum Speichern). */
    @Volatile var onChange: (() -> Unit)? = null

    /** Sperre setzen (Dienst-Adresse → bis wann, ms). */
    fun set(host: String, untilMs: Long) = synchronized(lock) { until[host] = untilMs }

    fun get(host: String): Long? = synchronized(lock) { until[host] }

    /** Alle Sperren (zum Speichern). */
    fun snapshot(): Map<String, Long> = synchronized(lock) { until.toMap() }

    /** Sperre für Spotify bzw. Tidal (ms) oder null. */
    fun pausedUntil(service: String): Long? {
        val host = if (service == MusicAuth.SPOTIFY) "api.spotify.com" else "openapi.tidal.com"
        return get(host)?.takeIf { it > nowMs() }
    }

    /** „bis 15.12.2026, 16:55 Uhr“ */
    fun untilText(ms: Long): String {
        val t = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault())
        fun two(n: Int) = n.toString().padStart(2, '0')
        return "bis ${t.dayOfMonth}.${t.monthNumber}.${t.year}, ${two(t.hour)}:${two(t.minute)} Uhr"
    }
}

/** Kleiner HTTP-Helfer; bewusst ohne Logging. */
private class Http(private val token: String, private val accept: String) {
    private fun paused(url: String): Boolean {
        val until = MusicLimits.get(hostOf(url)) ?: return false
        if (nowMs() >= until) return false
        lastCode = 429
        lastDetail = "Zu viele Anfragen – der Dienst hat BandPlan ${MusicLimits.untilText(until)} gesperrt."
        return true
    }

    private fun hostOf(url: String) = url.substringAfter("://").substringBefore('/')

    /** Bei 429 die von Spotify/Tidal genannte Wartezeit einhalten (mindestens 30 s, höchstens 2 Tage). */
    private fun noteLimit(url: String, r: HttpResponse) {
        if (r.code != 429) return
        val wait = r.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(30, 2 * 86_400) ?: 60
        MusicLimits.set(hostOf(url), nowMs() + wait * 1000)
        MusicLimits.onChange?.invoke()
    }

    var lastCode = 0
    /** Fehlerbeschreibung des Dienstes (z. B. JSON:API „detail“), nur zur Anzeige. */
    var lastDetail: String? = null

    private fun headers() = mapOf("Authorization" to "Bearer $token", "Accept" to accept)

    /** Antwort als Text (für Antworten, die kein JSON-Objekt sind). */
    fun text(url: String): String? {
        if (paused(url)) return null
        MusicLimits.throttle(hostOf(url))
        return try {
            val r = Net.request("GET", url, headers())
            lastCode = r.code
            noteLimit(url, r)
            if (r.ok) r.text() else null
        } catch (e: NetException) {
            lastCode = 0
            null
        }
    }

    fun call(method: String, url: String, body: String? = null, type: String = jsonType): JsonObject? {
        if (paused(url)) return null
        MusicLimits.throttle(hostOf(url))
        val (m, b) = when (method) {
            "GET" -> "GET" to null
            "DELETE" -> "DELETE" to null
            "DELETE_BODY" -> "DELETE" to (body ?: "").encodeToByteArray()
            else -> method to (body ?: "").encodeToByteArray()
        }
        return try {
            val r = Net.request(m, url, headers(), b, if (b != null) type else null)
            lastCode = r.code
            noteLimit(url, r)
            val text = r.text()
            if (!r.ok) {
                lastDetail = runCatching {
                    val o = json.parseToJsonElement(text).jsonObject
                    o["errors"].arr()?.firstOrNull()?.obj()?.let { e -> e["detail"].str() ?: e["code"].str() }
                        ?: o.path("error", "message").str()
                }.getOrNull() ?: text.take(200).ifBlank { null }
                return null
            }
            if (text.isBlank()) JsonObject(emptyMap())
            else runCatching { json.parseToJsonElement(text).jsonObject }.getOrDefault(JsonObject(emptyMap()))
        } catch (e: NetException) {
            lastCode = 0
            null
        }
    }
}

// ───────────────────────── Spotify ─────────────────────────

class SpotifyService(token: String) : MusicService {
    override val id = "spotify"
    private val http = Http(token, "application/json")
    override val lastError: Int get() = http.lastCode
    override val lastDetail: String? get() = http.lastDetail
    private val base = "https://api.spotify.com/v1"

    private fun song(t: JsonObject): SongInfo? {
        val id = t["id"].str() ?: return null
        val isrc = t.path("external_ids", "isrc").str()
        return SongInfo(
            key = songKey(isrc, "spotify", id),
            title = t["name"].str() ?: "?",
            artist = t["artists"].arr()?.mapNotNull { it.obj()?.get("name").str() }?.joinToString(", ").orEmpty(),
            durationMs = (t["duration_ms"] as? JsonPrimitive)?.longOrNull ?: 0,
            isrc = isrc,
            spotifyId = id,
            // kleinstes Bild (meist 64 px) reicht für die Liste
            coverUrl = t.path("album", "images").arr()?.lastOrNull()?.obj()?.get("url").str(),
        )
    }

    override fun myPlaylists(): List<Pair<String, String>>? {
        // Eigene Kennung (zum Aussortieren gefolgter Playlists); klappt das nicht, alle zeigen
        val me = http.call("GET", "$base/me")?.get("id").str()
        val out = mutableListOf<Pair<String, String>>()
        // Erst mit großer Seite versuchen, sonst mit Spotifys Standardgröße
        var url: String? = "$base/me/playlists?limit=50"
        var first = true
        while (url != null) {
            val page = http.call("GET", url)
                ?: (if (first) http.call("GET", "$base/me/playlists") else null)
                ?: return null
            first = false
            page["items"].arr().orEmpty().mapNotNull { it.obj() }.forEach { p ->
                // Nur eigene Playlists: fremde (nur gefolgte) lassen sich nicht bearbeiten
                if (me != null && p.path("owner", "id").str() != me) return@forEach
                val id = p["id"].str() ?: return@forEach
                out += id to (p["name"].str() ?: "?")
            }
            url = page["next"].str()
        }
        return out
    }

    /** Spotify löscht Playlists nicht wirklich, sondern nimmt sie aus der Bibliothek. */
    override fun exists(playlistId: String): Boolean? {
        val t = http.text("$base/me/library/contains?uris=${enc("spotify:playlist:$playlistId")}") ?: return null
        return when {
            "false" in t -> false
            "true" in t -> true
            else -> null
        }
    }

    // Kein snapshot(): Spotify aktualisiert die snapshot_id oft erst 10–60 s nach einer Änderung,
    // die Songliste selbst aber sofort. Darum wird bei jedem Abgleich direkt die Songliste gelesen
    // (bei normalen Setlists bis 50 Songs ist das genau eine Abfrage).

    // Für den Hintergrund-Abgleich (alle 15 Minuten oder seltener) stört die Verzögerung nicht
    override fun stamp(playlistId: String): String? =
        http.call("GET", "$base/playlists/$playlistId?fields=snapshot_id")?.get("snapshot_id").str()

    override fun userId(): String? = http.call("GET", "$base/me")?.get("id").str()

    override fun search(query: String): List<SongInfo>? =
        http.call("GET", "$base/search?q=${enc(query)}&type=track&limit=10")
            ?.let { r -> r.path("tracks", "items").arr()?.mapNotNull { it.obj()?.let(::song) }.orEmpty() }

    override fun findByIsrc(isrc: String): String? =
        http.call("GET", "$base/search?q=${enc("isrc:$isrc")}&type=track&limit=1")
            ?.path("tracks", "items").arr()?.firstOrNull()?.obj()?.get("id").str()

    override fun createPlaylist(name: String): String? {
        val body = buildJsonObject {
            put("name", name)
            put("public", false)
            put("description", "Setlist aus BandPlan")
        }.toString()
        return http.call("POST", "$base/me/playlists", body)?.get("id").str()
    }

    override fun items(playlistId: String): List<RemoteTrack>? {
        val out = mutableListOf<RemoteTrack>()
        // „liked“ = meine Lieblingssongs (für die Musik-Schnittmenge)
        var url: String? = if (playlistId == "liked") "$base/me/tracks?limit=50" else "$base/playlists/$playlistId/items?limit=50"
        while (url != null) {
            val page = http.call("GET", url) ?: return null
            page["items"].arr()?.forEach { entry ->
                // Seit 2026 heißt das Feld „item“, früher „track“
                val t = (entry.obj()?.get("item") ?: entry.obj()?.get("track")).obj() ?: return@forEach
                if (t["type"].str().let { it != null && it != "track" }) return@forEach
                val s = song(t) ?: return@forEach
                out += RemoteTrack(s, s.spotifyId!!, t["uri"].str() ?: "spotify:track:${s.spotifyId}")
            }
            url = page["next"].str()
        }
        return out
    }

    override fun add(playlistId: String, ids: List<String>): Boolean = ids.chunked(100).all { chunk ->
        val body = buildJsonObject { putJsonArray("uris") { chunk.forEach { add("spotify:track:$it") } } }.toString()
        http.call("POST", "$base/playlists/$playlistId/items", body) != null
    }

    override fun remove(playlistId: String, tracks: List<RemoteTrack>): Boolean = tracks.chunked(100).all { chunk ->
        fun body(field: String) = buildJsonObject {
            putJsonArray(field) { chunk.forEach { addJsonObject { put("uri", it.handle) } } }
        }.toString()
        http.call("DELETE_BODY", "$base/playlists/$playlistId/items", body("items")) != null ||
            http.call("DELETE_BODY", "$base/playlists/$playlistId/items", body("tracks")) != null
    }

    override fun reorder(playlistId: String, ids: List<String>): Boolean {
        if (ids.size > 100) return false
        val body = buildJsonObject { putJsonArray("uris") { ids.forEach { add("spotify:track:$it") } } }.toString()
        return http.call("PUT", "$base/playlists/$playlistId/items", body) != null
    }

    override fun rename(playlistId: String, name: String): Boolean =
        http.call("PUT", "$base/playlists/$playlistId", buildJsonObject { put("name", name) }.toString()) != null

    enum class Play { OK, NO_DEVICE, PREMIUM, PERMISSION, FAILED }

    /** Song abspielen – in der Playlist (dann laufen danach die nächsten Songs) oder einzeln. */
    fun play(playlistId: String?, trackId: String, deviceId: String?): Play {
        val url = "$base/me/player/play" + (deviceId?.let { "?device_id=${enc(it)}" } ?: "")
        val body = buildJsonObject {
            if (playlistId != null) {
                put("context_uri", "spotify:playlist:$playlistId")
                putJsonObject("offset") { put("uri", "spotify:track:$trackId") }
            } else {
                putJsonArray("uris") { add("spotify:track:$trackId") }
            }
        }.toString()
        if (http.call("PUT", url, body) != null) return Play.OK
        val d = http.lastDetail.orEmpty().lowercase()
        return when {
            http.lastCode == 401 || "scope" in d || "permission" in d -> Play.PERMISSION
            "premium" in d -> Play.PREMIUM
            "device" in d -> Play.NO_DEVICE
            // Song (noch) nicht in der Playlist? Dann einzeln abspielen
            playlistId != null -> play(null, trackId, deviceId)
            else -> Play.FAILED
        }
    }

    /** Spotify-Gerät auf diesem Handy (bevorzugt), sonst irgendeins. */
    fun device(): String? {
        val list = http.call("GET", "$base/me/player/devices")?.get("devices").arr().orEmpty().mapNotNull { it.obj() }
        return (list.firstOrNull { it["type"].str().equals("Smartphone", true) } ?: list.firstOrNull())?.get("id").str()
    }

    override fun delete(playlistId: String) {
        http.call("DELETE", "$base/me/library?uris=${enc("spotify:playlist:$playlistId")}")
    }
}

// ───────────────────────── Tidal ─────────────────────────

class TidalService(token: String) : MusicService {
    override val id = "tidal"
    private val http = Http(token, "application/vnd.api+json")
    override val lastError: Int get() = http.lastCode
    override val lastDetail: String? get() = http.lastDetail
    private val base = "https://openapi.tidal.com/v2"
    private val cc = countryCode().ifBlank { "DE" }

    /** Volle Angaben (inkl. Interpret und ISRC) zu Tidal-Track-IDs. */
    private fun tracks(ids: List<String>): Map<String, SongInfo> = ids.chunked(20).flatMap { chunk ->
        val q = "$base/tracks?countryCode=$cc&filter%5Bid%5D=${chunk.joinToString(",")}&include="
        // Mit Covern versuchen; falls Tidal das nicht annimmt, ohne
        val res = http.call("GET", q + "artists,albums.coverArt") ?: http.call("GET", q + "artists")
            ?: return@flatMap emptyList()
        val included = res["included"].arr().orEmpty().mapNotNull { it.obj() }
        val artists = included.filter { it["type"].str() == "artists" }
            .associate { it["id"].str() to it.path("attributes", "name").str() }
        val artworks = included.filter { it["type"].str() == "artworks" }.associate { a ->
            val files = a.path("attributes", "files").arr().orEmpty().mapNotNull { it.obj() }
            val best = files.minByOrNull {
                val w = (it.path("meta", "width") as? JsonPrimitive)?.longOrNull ?: 9999
                if (w >= 80) w else 9999 + w
            }
            a["id"].str() to best?.get("href").str()
        }
        val albumCover = included.filter { it["type"].str() == "albums" }.associate { al ->
            al["id"].str() to al.path("relationships", "coverArt", "data").arr()?.firstOrNull()?.obj()?.get("id").str()
                ?.let { artworks[it] }
        }
        res["data"].arr().orEmpty().mapNotNull { it.obj() }.mapNotNull { t ->
            val id = t["id"].str() ?: return@mapNotNull null
            val a = t["attributes"].obj()
            val isrc = a?.get("isrc").str()
            val names = t.path("relationships", "artists", "data").arr().orEmpty()
                .mapNotNull { artists[it.obj()?.get("id").str()] }
            id to SongInfo(
                key = songKey(isrc, "tidal", id),
                title = a?.get("title").str() ?: "?",
                artist = names.joinToString(", "),
                durationMs = a?.get("duration").str()?.let { runCatching { kotlin.time.Duration.parseIsoString(it).inWholeMilliseconds }.getOrNull() } ?: 0,
                isrc = isrc,
                tidalId = id,
                coverUrl = t.path("relationships", "albums", "data").arr()?.firstOrNull()?.obj()?.get("id").str()
                    ?.let { albumCover[it] },
            )
        }
    }.toMap()

    override fun search(query: String): List<SongInfo>? {
        val q = enc(query)
        // Mehrere Schreibweisen der Tidal-Suche probieren
        // Seit Aug. 2026: Suchtext als filter[query] statt im Pfad
        val attempts = listOf(
            "$base/searchResults?filter%5Bquery%5D=$q&countryCode=$cc&include=tracks",
            "$base/searchResults?filter%5Bquery%5D=$q&include=tracks",
        )
        var error = 0
        var detail: String? = null
        for (url in attempts) {
            val res = http.call("GET", url)
            if (res == null) {
                if (error == 0 || http.lastCode in 400..499) {
                    error = http.lastCode
                    detail = http.lastDetail
                }
                continue
            }
            // „data“ ist jetzt eine Liste mit dem Suchergebnis darin
            val result = res["data"].arr()?.firstOrNull()?.obj() ?: res["data"].obj()
            val refs = result?.path("relationships", "tracks", "data").arr().orEmpty()
            val ids = refs.mapNotNull { it.obj()?.takeIf { o -> o["type"].str() == "tracks" }?.get("id").str() }.take(10)
            val info = tracks(ids)
            return ids.mapNotNull { info[it] }
        }
        http.lastCode = error
        http.lastDetail = detail
        return null
    }

    override fun userId(): String? = http.call("GET", "$base/users/me")?.path("data", "id").str()

    override fun findByIsrc(isrc: String): String? =
        http.call("GET", "$base/tracks?countryCode=$cc&filter%5Bisrc%5D=${enc(isrc)}")
            ?.get("data").arr()?.firstOrNull()?.obj()?.get("id").str()

    override fun createPlaylist(name: String): String? {
        val body = buildJsonObject {
            putJsonObject("data") {
                put("type", "playlists")
                putJsonObject("attributes") {
                    put("name", name)
                    put("description", "Setlist aus BandPlan")
                    // Tidal kennt kein „privat“; „nicht gelistet“ erscheint nicht im Profil
                    put("accessType", "UNLISTED")
                }
            }
        }.toString()
        return http.call("POST", "$base/playlists?countryCode=$cc", body, apiJsonType)?.path("data", "id").str()
    }

    override fun items(playlistId: String): List<RemoteTrack>? {
        val refs = mutableListOf<Pair<String, String>>() // Track-ID, itemId
        // „liked“ = Lieblingssongs (Meine Sammlung → Tracks), für die Musik-Schnittmenge
        var url: String? = if (playlistId == "liked") {
            val uid = http.call("GET", "$base/users/me")?.path("data", "id").str() ?: return null
            "$base/userCollections/$uid/relationships/tracks?countryCode=$cc"
        } else {
            "$base/playlists/$playlistId/relationships/items?countryCode=$cc"
        }
        while (url != null) {
            val page = http.call("GET", url) ?: return null
            page["data"].arr().orEmpty().mapNotNull { it.obj() }.forEach { d ->
                if (d["type"].str() != "tracks") return@forEach
                val id = d["id"].str() ?: return@forEach
                refs += id to (d.path("meta", "itemId").str() ?: id)
            }
            url = page.path("links", "next").str()?.let { if (it.startsWith("http")) it else base + it }
        }
        val info = tracks(refs.map { it.first }.distinct())
        return refs.map { (id, item) ->
            RemoteTrack(info[id] ?: SongInfo(songKey(null, "tidal", id), "?", tidalId = id), id, item)
        }
    }

    override fun add(playlistId: String, ids: List<String>): Boolean = ids.chunked(20).all { chunk ->
        val body = buildJsonObject {
            putJsonArray("data") { chunk.forEach { addJsonObject { put("id", it); put("type", "tracks") } } }
        }.toString()
        http.call("POST", "$base/playlists/$playlistId/relationships/items?countryCode=$cc", body, apiJsonType) != null
    }

    override fun remove(playlistId: String, tracks: List<RemoteTrack>): Boolean = tracks.chunked(20).all { chunk ->
        val body = buildJsonObject {
            putJsonArray("data") {
                chunk.forEach {
                    addJsonObject {
                        put("id", it.serviceId)
                        put("type", "tracks")
                        putJsonObject("meta") { put("itemId", it.handle) }
                    }
                }
            }
        }.toString()
        http.call("DELETE_BODY", "$base/playlists/$playlistId/relationships/items", body, apiJsonType) != null
    }

    override fun myPlaylists(): List<Pair<String, String>>? {
        val out = mutableListOf<Pair<String, String>>()
        var url: String? = "$base/playlists?countryCode=$cc&filter%5Bowners.id%5D=me"
        while (url != null) {
            val page = http.call("GET", url) ?: return null
            page["data"].arr().orEmpty().mapNotNull { it.obj() }.forEach { p ->
                val id = p["id"].str() ?: return@forEach
                out += id to (p.path("attributes", "name").str() ?: "?")
            }
            url = page.path("links", "next").str()?.let { if (it.startsWith("http")) it else base + it }
        }
        return out
    }

    /** Änderungsstand der Playlist (Zeitpunkt + Anzahl), damit nur bei Änderungen alles geladen wird. */
    override fun snapshot(playlistId: String): String? =
        http.call("GET", "$base/playlists/$playlistId?countryCode=$cc")?.path("data", "attributes")?.obj()?.let { a ->
            val at = a["lastModifiedAt"].str() ?: return@let null
            "$at/${a["numberOfItems"].str()}"
        }

    override fun exists(playlistId: String): Boolean? {
        http.text("$base/playlists/$playlistId?countryCode=$cc")
        return when (http.lastCode) {
            in 200..299 -> true
            404, 410 -> false
            else -> null
        }
    }

    /** Tidal: Reihenfolge herstellen, indem alle Songs entfernt und geordnet neu eingefügt werden. */
    override fun reorder(playlistId: String, ids: List<String>): Boolean {
        val current = items(playlistId) ?: return false
        if (current.isNotEmpty() && !remove(playlistId, current)) return false
        return add(playlistId, ids)
    }

    override fun rename(playlistId: String, name: String): Boolean {
        val body = buildJsonObject {
            putJsonObject("data") {
                put("id", playlistId)
                put("type", "playlists")
                putJsonObject("attributes") { put("name", name) }
            }
        }.toString()
        return http.call("PATCH", "$base/playlists/$playlistId?countryCode=$cc", body, apiJsonType) != null
    }

    override fun delete(playlistId: String) {
        http.call("DELETE", "$base/playlists/$playlistId")
    }
}

// ───────────────────────── Anmeldung (OAuth mit PKCE, ohne Bibliothek) ─────────────────────────

object MusicAuth {
    const val SPOTIFY = "spotify"
    const val TIDAL = "tidal"

    /** Windows: Rücksprung über eine lokale Adresse (http://127.0.0.1:PORT), sonst über bandplan:// */
    var loopbackPort: Int? = null

    fun redirect(service: String) =
        loopbackPort?.let { "http://127.0.0.1:$it/auth/$service" } ?: "${AppConfig.scheme}://auth/$service"

    fun newVerifier(): String = Crypto.b64(Platform.randomBytes(48))
    fun newState(): String = Crypto.b64(Platform.randomBytes(16))
    fun challenge(verifier: String): String = Crypto.b64(Platform.sha256(verifier.encodeToByteArray()))

    /** [askAccount]: Spotify soll zeigen, wer angemeldet ist (mit „Nicht du?“) – für das zweite Konto eines Paars. */
    fun authorizeUrl(service: String, clientId: String, verifier: String, state: String, askAccount: Boolean = false): String {
        val common = "response_type=code&client_id=${enc(clientId)}&redirect_uri=${enc(redirect(service))}" +
            "&code_challenge_method=S256&code_challenge=${challenge(verifier)}&state=${enc(state)}"
        return when (service) {
            SPOTIFY -> "https://accounts.spotify.com/authorize?$common&scope=" +
                enc(
                    "playlist-read-private playlist-modify-private playlist-modify-public " +
                        // Song antippen → in Spotify abspielen (nur Premium)
                        "user-modify-playback-state user-read-playback-state " +
                        // Lieblingssongs lesen (Musik-Schnittmenge)
                        "user-library-read",
                ) + (if (askAccount) "&show_dialog=true" else "")
            else -> "https://login.tidal.com/authorize?$common&scope=" +
                enc("playlists.read playlists.write search.read user.read collection.read")
        }
    }

    private fun tokenUrl(service: String) =
        if (service == SPOTIFY) "https://accounts.spotify.com/api/token" else "https://auth.tidal.com/v1/oauth2/token"

    /** Ergebnis einer Token-Anfrage: Token, oder [invalid] = neu anmelden nötig. */
    class Result(val token: MusicToken?, val invalid: Boolean)

    /** Weiß man sicher, dass die Erlaubnis für Lieblingssongs fehlt (Anmeldung von vor 0.17.0)? */
    fun likesMissing(service: String, token: MusicToken): Boolean =
        token.scope.isNotBlank() && (if (service == SPOTIFY) "user-library-read" else "collection.read") !in token.scope.split(' ')

    private fun request(service: String, form: String, oldRefresh: String?, oldScope: String = ""): Result {
        return try {
            val r = Net.request(
                "POST", tokenUrl(service), body = form.encodeToByteArray(),
                contentType = "application/x-www-form-urlencoded",
            )
            val text = r.text()
            if (!r.ok) return Result(null, invalid = r.code in 400..401)
            val o = json.parseToJsonElement(text).jsonObject
            val access = o["access_token"].str() ?: return Result(null, false)
            val refresh = o["refresh_token"].str() ?: oldRefresh ?: ""
            val expires = (o["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600
            Result(MusicToken(access, refresh, nowMs() + (expires - 60) * 1000, o["scope"].str() ?: oldScope), false)
        } catch (e: Exception) {
            Result(null, false)
        }
    }

    fun exchange(service: String, clientId: String, code: String, verifier: String): Result =
        request(
            service,
            UrlCodec.form(
                "grant_type" to "authorization_code",
                "client_id" to clientId,
                "code" to code,
                "redirect_uri" to redirect(service),
                "code_verifier" to verifier,
            ),
            null,
        )

    fun refresh(service: String, clientId: String, token: MusicToken): Result =
        request(
            service,
            UrlCodec.form(
                "grant_type" to "refresh_token",
                "client_id" to clientId,
                "refresh_token" to token.refresh,
            ),
            token.refresh,
            token.scope,
        )
}
