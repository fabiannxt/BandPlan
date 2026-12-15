package io.github.fabiannxt.bandplan.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Abgleich über die bandeigene Supabase-Datenbank.
 * Verschickt nur verschlüsselt: Name, Bild, belegte Zeiten.
 * Alle Aufrufe laufen im Hintergrund-Thread. Bewusst ohne jedes Logging.
 */
class Sync(
    private val store: Store,
    private val url: String,
    private val key: String,
) {
    @Serializable
    private data class Row(val member: String, val data: String)

    private val json = Json { ignoreUnknownKeys = true }
    /** Wird nach jedem erfolgreichen Schreiben aufgerufen (für das Sofort-Signal). */
    var onWritten: (bandId: String) -> Unit = {}

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()

    companion object {
        /** Platz auf dem Server für die gemeinsamen Band-Einstellungen. */
        const val INFO_SLOT = "_band"
    }

    private val reachableState = MutableStateFlow<Set<String>>(emptySet())
    /** Bands, bei denen der letzte Abgleich geklappt hat. */
    val reachable: StateFlow<Set<String>> = reachableState

    val configured get() = url.isNotBlank() && key.isNotBlank()

    /** Letzter bekannter Änderungsstempel pro Band. */
    private val stamps = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Schaut kurz nach, ob sich in einer Band etwas geändert hat (sehr kleine Anfrage),
     * und holt nur dann alles neu. Wird alle paar Sekunden aufgerufen, solange die App offen ist.
     */
    fun poll() = store.data.value.bands.forEach { band ->
        val stamp = call("bp_stamp", buildJsonObject { put("p_room", band.id) }.toString())
        if (stamp == null) {
            reachableState.update { it - band.id }
        } else if (stamps[band.id] != stamp) {
            refresh(band)
            stamps[band.id] = stamp
        }
    }

    /** Stände aller anderen holen. */
    fun refreshAll() = store.data.value.bands.forEach(::refresh)

    /** Eigenen Stand an alle Bands schicken. */
    fun publishAll() = store.data.value.bands.forEach(::publish)

    fun refresh(band: Band) {
        val body = buildJsonObject { put("p_room", band.id) }.toString()
        val text = call("bp_get", body)
        if (text == null) {
            reachableState.update { it - band.id }
            return
        }
        reachableState.update { it + band.id }
        val rows = runCatching { json.decodeFromString(ListSerializer(Row.serializer()), text) }
            .getOrNull() ?: return
        val me = store.data.value.profile ?: return

        // Gemeinsame Band-Einstellungen (nur mit gültiger Unterschrift)
        val current = store.data.value.bands.firstOrNull { it.id == band.id } ?: return
        var info = current.info
        rows.firstOrNull { it.member == INFO_SLOT }?.let { row ->
            val signed = Crypto.decrypt(band.key, row.data)
                ?.let { runCatching { json.decodeFromString(SignedInfo.serializer(), it) }.getOrNull() }
            if (signed != null) {
                Roles.accept(band.id, current.founderKey, info, signed) {
                    runCatching { json.decodeFromString(BandInfo.serializer(), it) }.getOrNull()
                }?.let { info = it }
            }
        }
        val accepted = info
        if (accepted != null && (accepted.deleted || me.pub in accepted.removed)) {
            // Band aufgelöst oder ich wurde entfernt: Band vom Handy nehmen
            leave(band)
            val text = if (accepted.deleted) "„${accepted.name}“ wurde vom Gründer aufgelöst."
            else "Du wurdest aus „${accepted.name}“ entfernt."
            store.update { d -> d.copy(bands = d.bands.filterNot { it.id == band.id }, notice = text) }
            return
        }

        val removed = accepted?.removed.orEmpty().toSet()
        val states = rows.mapNotNull { row ->
            if (row.member == me.id || row.member == INFO_SLOT) return@mapNotNull null
            val plain = Crypto.decrypt(band.key, row.data) ?: return@mapNotNull null
            runCatching { json.decodeFromString(MemberState.serializer(), plain) }.getOrNull()
                ?.takeIf { it.id == row.member && it.pub !in removed }
        }.associateBy { it.id }
        store.update { d ->
            d.copy(bands = d.bands.map { b ->
                if (b.id == band.id) b.copy(members = states, info = accepted) else b
            })
        }
    }

    /** Neue Band-Einstellungen unterschreiben, speichern und hochladen. */
    fun publishInfo(band: Band, info: BandInfo): Boolean {
        val me = store.data.value.profile ?: return false
        val text = json.encodeToString(BandInfo.serializer(), info)
        val signed = SignedInfo(text, me.pub, Sign.sign(me.priv, Roles.infoText(band.id, text)))
        store.update { d -> d.copy(bands = d.bands.map { if (it.id == band.id) it.copy(info = info) else it }) }
        val secret = Crypto.encrypt(band.key, json.encodeToString(SignedInfo.serializer(), signed))
        val body = buildJsonObject {
            put("p_room", band.id)
            put("p_member", INFO_SLOT)
            put("p_data", secret)
        }.toString()
        return (call("bp_put", body) != null).also { if (it) onWritten(band.id) }
    }

    fun publish(stale: Band) {
        val data = store.data.value
        val me = data.profile ?: return
        val band = data.bands.firstOrNull { it.id == stale.id } ?: return
        val state = MemberState(
            id = me.id,
            name = me.name,
            photo = me.photo,
            updated = System.currentTimeMillis(),
            synced = band.mySynced,
            busy = band.myBusy,
            pub = me.pub,
            proposals = band.myProposals,
            answers = band.myAnswers,
            setlists = band.mySetlists,
            demos = band.myDemos,
            rooms = band.myRooms,
        )
        val secret = Crypto.encrypt(band.key, json.encodeToString(MemberState.serializer(), state))
        val body = buildJsonObject {
            put("p_room", band.id)
            put("p_member", me.id)
            put("p_data", secret)
        }.toString()
        val ok = call("bp_put", body) != null
        reachableState.update { if (ok) it + band.id else it - band.id }
        if (ok) onWritten(band.id)
        lastPublishOk = ok
    }

    /** Hat das letzte Hochladen geklappt? */
    @Volatile var lastPublishOk = true
        private set

    /** Eigenen Stand beim Verlassen einer Band löschen. */
    fun leave(band: Band) {
        val me = store.data.value.profile ?: return
        val body = buildJsonObject {
            put("p_room", band.id)
            put("p_member", me.id)
        }.toString()
        if (call("bp_leave", body) != null) onWritten(band.id)
        reachableState.update { it - band.id }
    }

    /** Grund des letzten Fehlers (verständlich), null = letzte Anfrage hat geklappt. */
    @Volatile var lastProblem: String? = null
        private set

    /** Antworttext oder null bei Fehler. */
    private fun call(function: String, body: String): String? {
        if (!configured) {
            lastProblem = "In dieser Version ist kein Server eingerichtet."
            return null
        }
        val request = Request.Builder()
            .url("$url/rest/v1/rpc/$function")
            .header("apikey", key)
            .apply { if (key.startsWith("eyJ")) header("Authorization", "Bearer $key") }
            .post(body.toRequestBody(jsonType))
            .build()
        return try {
            client.newCall(request).execute().use { r ->
                lastProblem = when {
                    r.isSuccessful -> null
                    r.code >= 500 -> "Der Server hat gerade ein Problem (Fehler ${r.code}). Bitte später nochmal versuchen."
                    else -> "Der Server hat die Anfrage abgelehnt (Fehler ${r.code})."
                }
                if (r.isSuccessful) r.body?.string().orEmpty() else null
            }
        } catch (e: java.net.UnknownHostException) {
            lastProblem = "Keine Internetverbindung."
            null
        } catch (e: java.net.SocketTimeoutException) {
            lastProblem = "Der Server antwortet nicht (Zeitüberschreitung). Bitte später nochmal versuchen."
            null
        } catch (e: Exception) {
            lastProblem = "Keine Verbindung zum Server."
            null
        }
    }
}
