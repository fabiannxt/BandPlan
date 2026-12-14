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
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json".toMediaType()

    private val reachableState = MutableStateFlow<Set<String>>(emptySet())
    /** Bands, bei denen der letzte Abgleich geklappt hat. */
    val reachable: StateFlow<Set<String>> = reachableState

    val configured get() = url.isNotBlank() && key.isNotBlank()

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
        val myId = store.data.value.profile?.id
        val states = rows.mapNotNull { row ->
            if (row.member == myId) return@mapNotNull null
            val plain = Crypto.decrypt(band.key, row.data) ?: return@mapNotNull null
            runCatching { json.decodeFromString(MemberState.serializer(), plain) }.getOrNull()
                ?.takeIf { it.id == row.member }
        }.associateBy { it.id }
        store.update { d ->
            d.copy(bands = d.bands.map { b -> if (b.id == band.id) b.copy(members = states) else b })
        }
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
        )
        val secret = Crypto.encrypt(band.key, json.encodeToString(MemberState.serializer(), state))
        val body = buildJsonObject {
            put("p_room", band.id)
            put("p_member", me.id)
            put("p_data", secret)
        }.toString()
        val ok = call("bp_put", body) != null
        reachableState.update { if (ok) it + band.id else it - band.id }
    }

    /** Eigenen Stand beim Verlassen einer Band löschen. */
    fun leave(band: Band) {
        val me = store.data.value.profile ?: return
        val body = buildJsonObject {
            put("p_room", band.id)
            put("p_member", me.id)
        }.toString()
        call("bp_leave", body)
        reachableState.update { it - band.id }
    }

    /** Antworttext oder null bei Fehler. */
    private fun call(function: String, body: String): String? {
        if (!configured) return null
        val request = Request.Builder()
            .url("$url/rest/v1/rpc/$function")
            .header("apikey", key)
            .apply { if (key.startsWith("eyJ")) header("Authorization", "Bearer $key") }
            .post(body.toRequestBody(jsonType))
            .build()
        return try {
            client.newCall(request).execute().use { r ->
                if (r.isSuccessful) r.body?.string().orEmpty() else null
            }
        } catch (e: Exception) {
            null
        }
    }
}
