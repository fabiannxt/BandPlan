package io.github.fabiannxt.bandplan.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Abgleich mit dem bandeigenen Server, solange die App offen ist.
 * Verschickt nur verschlüsselt: Name, Bild, belegte Zeiten.
 * Bewusst ohne jedes Logging.
 */
class Sync(private val store: Store) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).build()
    private val sockets = ConcurrentHashMap<String, WebSocket>()

    private val onlineState = MutableStateFlow<Set<String>>(emptySet())
    /** Bands, die gerade mit dem Server verbunden sind. */
    val online: StateFlow<Set<String>> = onlineState

    fun start() {
        stop()
        store.data.value.bands.forEach(::connect)
    }

    fun stop() {
        sockets.values.forEach { it.close(1000, null) }
        sockets.clear()
        onlineState.value = emptySet()
    }

    fun disconnect(bandId: String) {
        sockets.remove(bandId)?.close(1000, null)
        onlineState.update { it - bandId }
    }

    fun connect(band: Band) {
        disconnect(band.id)
        val request = try {
            Request.Builder().url(band.server).build()
        } catch (e: IllegalArgumentException) {
            return
        }
        sockets[band.id] = client.newWebSocket(request, Listener(band.id))
    }

    /** Eigenen Stand an alle verbundenen Bands schicken. */
    fun publish() {
        store.data.value.bands.forEach { band ->
            val socket = sockets[band.id] ?: return@forEach
            putMessage(band)?.let(socket::send)
        }
    }

    private fun putMessage(band: Band): String? {
        val data = store.data.value
        val me = data.profile ?: return null
        val state = MemberState(
            id = me.id,
            name = me.name,
            photo = me.photo,
            updated = System.currentTimeMillis(),
            synced = data.ownSynced,
            busy = data.ownBusy,
        )
        val secret = Crypto.encrypt(band.key, json.encodeToString(MemberState.serializer(), state))
        return json.encodeToString(Msg.serializer(), Msg("put", data = secret))
    }

    private inner class Listener(private val bandId: String) : WebSocketListener() {
        private fun band() = store.data.value.bands.firstOrNull { it.id == bandId }

        override fun onOpen(webSocket: WebSocket, response: Response) {
            val band = band() ?: return
            val me = store.data.value.profile ?: return
            webSocket.send(json.encodeToString(Msg.serializer(), Msg("hello", room = band.id, member = me.id)))
            putMessage(band)?.let(webSocket::send)
            onlineState.update { it + bandId }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val msg = runCatching { json.decodeFromString(Msg.serializer(), text) }.getOrNull() ?: return
            if (msg.t != "state") return
            val member = msg.member ?: return
            val secret = msg.data ?: return
            val band = band() ?: return
            if (member == store.data.value.profile?.id) return
            val plain = Crypto.decrypt(band.key, secret) ?: return
            val state = runCatching { json.decodeFromString(MemberState.serializer(), plain) }
                .getOrNull() ?: return
            if (state.id != member) return
            store.update { d ->
                d.copy(bands = d.bands.map { b ->
                    val old = b.members[member]
                    if (b.id != bandId || (old != null && old.updated >= state.updated)) b
                    else b.copy(members = b.members + (member to state))
                })
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = gone(webSocket)

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = gone(webSocket)

        private fun gone(webSocket: WebSocket) {
            if (sockets[bandId] === webSocket) {
                sockets.remove(bandId)
                onlineState.update { it - bandId }
            }
        }
    }
}
