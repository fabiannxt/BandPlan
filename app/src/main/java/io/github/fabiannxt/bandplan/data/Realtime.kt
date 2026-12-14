package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Sofort-Signal „in Band X hat sich etwas geändert“ über Supabase Realtime (Broadcast).
 * Es werden KEINE Inhalte verschickt, nur dieses Signal. Die Daten selbst holt die App
 * danach wie gewohnt verschlüsselt über [Sync]. Ohne Supabase-Bibliothek, nur OkHttp.
 * Kanalname = Raum-Kennung (verrät nichts, was der Server nicht ohnehin kennt).
 */
class Realtime(
    private val url: String,
    private val key: String,
    private val client: OkHttpClient,
    private val onChanged: (bandId: String) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val ref = AtomicInteger(0)
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private var heartbeat: ScheduledFuture<*>? = null

    @Volatile private var socket: WebSocket? = null
    @Volatile private var running = false
    @Volatile private var open = false
    private val joined = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    @Volatile private var wanted: Set<String> = emptySet()

    val configured get() = url.isNotBlank() && key.isNotBlank()

    /** Verbinden (falls nötig) und den Kanälen [bandIds] beitreten. */
    @Synchronized
    fun start(bandIds: Collection<String>) {
        if (!configured) return
        wanted = bandIds.toSet()
        running = true
        if (socket == null) connect() else joinMissing()
    }

    @Synchronized
    fun stop() {
        running = false
        heartbeat?.cancel(false)
        socket?.close(1000, null)
        socket = null
        open = false
        joined.clear()
    }

    /** Den anderen Bescheid geben, dass sich in [bandId] etwas geändert hat. */
    fun notifyChanged(bandId: String) {
        if (!configured) return
        val body = buildJsonObject {
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("topic", bandId)
                    put("event", "changed")
                    putJsonObject("payload") {}
                })
            })
        }.toString()
        val request = Request.Builder()
            .url("$url/realtime/v1/api/broadcast")
            .header("apikey", key)
            .apply { if (key.startsWith("eyJ")) header("Authorization", "Bearer $key") }
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        runCatching { client.newCall(request).execute().close() }
    }

    private fun connect() {
        val wsUrl = url.replaceFirst("https://", "wss://") +
            "/realtime/v1/websocket?apikey=$key&vsn=1.0.0"
        socket = client.newWebSocket(Request.Builder().url(wsUrl).build(), Listener())
    }

    private fun send(topic: String, event: String, payload: JsonObject) {
        val msg = buildJsonObject {
            put("topic", topic)
            put("event", event)
            put("payload", payload)
            put("ref", ref.incrementAndGet().toString())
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

    private inner class Listener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            open = true
            joinMissing()
            heartbeat = timer.scheduleWithFixedDelay(
                { send("phoenix", "heartbeat", JsonObject(emptyMap())) },
                25, 25, TimeUnit.SECONDS,
            )
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val msg = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
            val event = msg["event"]?.jsonPrimitive?.content
            val topic = msg["topic"]?.jsonPrimitive?.content ?: return
            if (event == "broadcast" && topic.startsWith("realtime:")) {
                onChanged(topic.removePrefix("realtime:"))
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = lost(webSocket)

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost(webSocket)

        private fun lost(webSocket: WebSocket) {
            synchronized(this@Realtime) {
                if (socket !== webSocket) return
                heartbeat?.cancel(false)
                socket = null
                open = false
                joined.clear()
            }
            // Funkloch o. Ä.: nach kurzer Pause neu verbinden
            if (running) {
                timer.schedule({ synchronized(this@Realtime) { if (running && socket == null) connect() } },
                    5, TimeUnit.SECONDS)
            }
        }
    }
}
