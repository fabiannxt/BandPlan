package io.github.fabiannxt.bandplan.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile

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


    companion object {
        /** Platz auf dem Server für die gemeinsamen Band-Einstellungen. */
        const val INFO_SLOT = "_band"
        /** Größter Stand, den der Server annimmt (Zeichen, siehe Datenbank-Regel). */
        const val MAX_STATE = 300_000
    }

    private val reachableState = MutableStateFlow<Set<String>>(emptySet())
    /** Bands, bei denen der letzte Abgleich geklappt hat. */
    val reachable: StateFlow<Set<String>> = reachableState

    val configured get() = url.isNotBlank() && key.isNotBlank()

    /** Letzter bekannter Änderungsstempel pro Band. */
    private val stamps = HashMap<String, String>()
    /** Zeitpunkt meines letzten Hochladens je Band (nur im Arbeitsspeicher). */
    private val sent = HashMap<String, Long>()
    /** Schon gewarnt, dass mein Profil woanders benutzt wird (je Band einmal). */
    private val warnedTwin = HashSet<String>()
    private val stampLock = SynchronizedObject()

    /**
     * Schaut kurz nach, ob sich in einer Band etwas geändert hat (sehr kleine Anfrage),
     * und holt nur dann alles neu. Wird alle paar Sekunden aufgerufen, solange die App offen ist.
     */
    fun poll() = store.data.value.bands.forEach { band ->
        val stamp = call("bp_stamp", buildJsonObject { put("p_room", band.id) }.toString())
        if (stamp == null) {
            reachableState.update { it - band.id }
        } else if (synchronized(stampLock) { stamps[band.id] } != stamp) {
            refresh(band)
            synchronized(stampLock) { stamps[band.id] = stamp }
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

        // Läuft mein Profil auf einem zweiten Handy (z. B. Sicherung dort geladen)?
        // Dann überschreiben sich beide gegenseitig – einmal deutlich warnen.
        rows.firstOrNull { it.member == me.id }?.let { row ->
            val mine = Crypto.decrypt(band.key, row.data)
                ?.let { runCatching { json.decodeFromString(MemberState.serializer(), it) }.getOrNull() }
            val last = synchronized(stampLock) { sent[band.id] }
            if (mine != null && last != null && mine.updated > last + 2_000 &&
                synchronized(stampLock) { warnedTwin.add(band.id) }
            ) {
                store.update {
                    it.copy(
                        notice = "Achtung: Dein Profil wird gerade auch auf einem anderen Handy benutzt " +
                            "(z. B. weil dort eine Sicherung von dir geladen wurde). Beide Handys überschreiben " +
                            "sich dann gegenseitig, und Daten können verschwinden. Bitte BandPlan auf dem " +
                            "anderen Handy löschen oder dort ein eigenes Profil anlegen.",
                    )
                }
            }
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
            updated = nowMs(),
            synced = band.mySynced,
            busy = band.myBusy,
            pub = me.pub,
            proposals = band.myProposals,
            answers = band.myAnswers,
            setlists = band.mySetlists,
            blends = band.myBlends,
            linkedTo = band.myLinkedTo,
            // Nur für das eigene andere Gerät nötig: ohne Verknüpfung nichts senden
            playlists = if (band.myLinkedTo != null) band.myLinks.mapValues { it.value.playlistId } else emptyMap(),
            demos = band.myDemos,
            ideas = band.myIdeas,
            rooms = band.myRooms,
            demosOnly = me.demosOnly,
        )
        val secret = Crypto.encrypt(band.key, json.encodeToString(MemberState.serializer(), state))
        if (secret.length > MAX_STATE) {
            // Server nimmt höchstens 300 000 Zeichen – lieber deutlich melden als still scheitern
            lastProblem = "Deine Daten für „${band.title}“ sind zu groß für den Server " +
                "(${secret.length / 1000} von ${MAX_STATE / 1000} Tausend Zeichen). Änderungen kommen bei den " +
                "anderen nicht an. Bitte Bescheid geben."
            lastPublishOk = false
            reachableState.update { it - band.id }
            return
        }
        val body = buildJsonObject {
            put("p_room", band.id)
            put("p_member", me.id)
            put("p_data", secret)
        }.toString()
        val ok = call("bp_put", body) != null
        if (ok) synchronized(stampLock) { sent[band.id] = state.updated }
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
        val r = try {
            Net.request(
                "POST", "$url/rest/v1/rpc/$function", supabaseHeaders(key),
                body.encodeToByteArray(), "application/json",
            )
        } catch (e: NetException) {
            lastProblem = when {
                e.noInternet -> "Keine Internetverbindung."
                e.timeout -> "Der Server antwortet nicht (Zeitüberschreitung). Bitte später nochmal versuchen."
                else -> "Keine Verbindung zum Server."
            }
            return null
        }
        lastProblem = when {
            r.ok -> null
            r.code >= 500 -> "Der Server hat gerade ein Problem (Fehler ${r.code}). Bitte später nochmal versuchen."
            else -> "Der Server hat die Anfrage abgelehnt (Fehler ${r.code})."
        }
        return if (r.ok) r.text() else null
    }
}
