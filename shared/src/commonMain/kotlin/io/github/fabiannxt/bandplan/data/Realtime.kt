package io.github.fabiannxt.bandplan.data

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.concurrent.Volatile

/**
 * Sofort-Signal „in Band X hat sich etwas geändert“ über Supabase Realtime (Broadcast).
 * Dabei werden KEINE Inhalte verschickt, nur dieses Signal (einzige Ausnahme: [sendText]). Die Daten selbst holt die App
 * danach wie gewohnt verschlüsselt über [Sync]. Ohne Supabase-Bibliothek.
 * Kanalname = Raum-Kennung (verrät nichts, was der Server nicht ohnehin kennt).
 */
class Realtime(
    private val url: String,
    private val key: String,
    private val onChanged: (bandId: String) -> Unit,
    /** „Zusammen aufnehmen“ (abgesprochen 28.12.2026): mit dem Bandschlüssel verschlüsselte Nachricht */
    private val onText: (bandId: String, text: String) -> Unit = { _, _ -> },
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = SynchronizedObject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var ref = 0
    private var heartbeat: Job? = null

    @Volatile private var socket: WebSocketConnection? = null
    @Volatile private var running = false
    @Volatile private var open = false
    private val joined = HashSet<String>()
    @Volatile private var wanted: Set<String> = emptySet()

    val configured get() = url.isNotBlank() && key.isNotBlank()

    /** Verbinden (falls nötig) und den Kanälen [bandIds] beitreten. */
    fun start(bandIds: Collection<String>) = synchronized(lock) {
        if (!configured) return@synchronized
        wanted = bandIds.toSet()
        running = true
        if (socket == null) connect() else joinMissing()
    }

    fun stop() = synchronized(lock) {
        running = false
        heartbeat?.cancel()
        socket?.close()
        socket = null
        open = false
        joined.clear()
    }

    /** Den anderen Bescheid geben, dass sich in [bandId] etwas geändert hat. */
    fun notifyChanged(bandId: String) = broadcast(bandId, "changed", "")

    /** Verschlüsselte Nachricht für „Zusammen aufnehmen“ (Start, Stopp, Anmeldung); nur während einer Sitzung. */
    fun sendText(bandId: String, text: String) = broadcast(bandId, TEXT, text)

    private fun broadcast(bandId: String, event: String, text: String) {
        if (!configured) return
        val body = buildJsonObject {
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("topic", bandId)
                    put("event", event)
                    putJsonObject("payload") { if (text.isNotEmpty()) put("d", text) }
                })
            })
        }.toString()
        runCatching {
            Net.request(
                "POST", "$url/realtime/v1/api/broadcast", supabaseHeaders(key),
                body.encodeToByteArray(), "application/json",
            )
        }
    }

    private fun connect() {
        val wsUrl = url.replaceFirst("https://", "wss://") +
            "/realtime/v1/websocket?apikey=$key&vsn=1.0.0"
        var conn: WebSocketConnection? = null
        conn = Net.webSocket(wsUrl, object : WebSocketListener {
            override fun onOpen() = synchronized(lock) {
                if (socket !== conn) return@synchronized
                open = true
                joinMissing()
                heartbeat?.cancel()
                heartbeat = scope.launch {
                    while (isActive) {
                        delay(25_000)
                        send("phoenix", "heartbeat", JsonObject(emptyMap()))
                    }
                }
            }

            override fun onMessage(text: String) {
                val msg = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                val event = msg["event"]?.jsonPrimitive?.content
                val topic = msg["topic"]?.jsonPrimitive?.content ?: return
                if (event == "broadcast" && topic.startsWith("realtime:")) {
                    val inner = runCatching { msg["payload"]?.jsonObject }.getOrNull()
                    if (inner?.get("event")?.jsonPrimitive?.content == TEXT) {
                        val text = runCatching { inner["payload"]?.jsonObject?.get("d")?.jsonPrimitive?.content }.getOrNull()
                        if (text != null) onText(topic.removePrefix("realtime:"), text)
                        return
                    }
                    onChanged(topic.removePrefix("realtime:"))
                }
            }

            override fun onClosed() {
                synchronized(lock) {
                    if (socket !== conn) return
                    heartbeat?.cancel()
                    socket = null
                    open = false
                    joined.clear()
                }
                // Funkloch o. Ä.: nach kurzer Pause neu verbinden
                if (running) {
                    scope.launch {
                        delay(5_000)
                        synchronized(lock) { if (running && socket == null) connect() }
                    }
                }
            }
        })
        socket = conn
    }

    private fun send(topic: String, event: String, payload: JsonObject) {
        val msg = synchronized(lock) {
            buildJsonObject {
                put("topic", topic)
                put("event", event)
                put("payload", payload)
                put("ref", (++ref).toString())
            }
        }
        socket?.send(msg.toString())
    }

    private fun joinMissing() {
        if (!open) return
        (wanted - joined).forEach { id ->
            send("realtime:$id", "phx_join", buildJsonObject {
                putJsonObject("config") {
                    putJsonObject("broadcast") {
                        put("ack", false)
                        put("self", false)
                    }
                    putJsonObject("presence") { put("enabled", false) }
                    put("private", false)
                }
            })
            joined += id
        }
    }

    private companion object {
        const val TEXT = "zusammen"
    }
}
