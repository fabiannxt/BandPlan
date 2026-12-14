package io.github.fabiannxt.bandplan.server

import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class Msg(
    val t: String,
    val room: String? = null,
    val member: String? = null,
    val data: String? = null,
)

private val json = Json { ignoreUnknownKeys = true }
private val roomPattern = Regex("[0-9a-f]{64}")

/**
 * BandPlan-Weiterleitungs-Server.
 * Schreibt nichts auf die Festplatte und protokolliert keine Inhalte oder IP-Adressen.
 * Port über die Umgebungsvariable PORT (Standard 8080).
 */
fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val relay = Relay()
    val sessions = ConcurrentHashMap<String, MutableSet<DefaultWebSocketServerSession>>()

    embeddedServer(Netty, port = port) {
        install(WebSockets) {
            maxFrameSize = Relay.MAX_DATA + 1_000L
        }
        routing {
            get("/") { call.respondText("BandPlan-Server läuft.") }

            webSocket("/") {
                var room: String? = null
                var member: String? = null
                try {
                    for (frame in incoming) {
                        if (frame !is Frame.Text) continue
                        val msg = runCatching { json.decodeFromString(Msg.serializer(), frame.readText()) }
                            .getOrNull() ?: continue
                        when (msg.t) {
                            "hello" -> {
                                val r = msg.room ?: continue
                                val m = msg.member ?: continue
                                if (!roomPattern.matches(r) || m.isEmpty() || m.length > 64) continue
                                room?.let { sessions[it]?.remove(this) }
                                room = r
                                member = m
                                sessions.getOrPut(r) { ConcurrentHashMap.newKeySet() }.add(this)
                                relay.states(r).forEach { (who, data) ->
                                    send(Frame.Text(encode(Msg("state", member = who, data = data))))
                                }
                            }
                            "put" -> {
                                val r = room ?: continue
                                val m = member ?: continue
                                val data = msg.data ?: continue
                                if (!relay.put(r, m, data)) continue
                                val out = encode(Msg("state", member = m, data = data))
                                sessions[r]?.forEach { other ->
                                    if (other !== this) runCatching { other.send(Frame.Text(out)) }
                                }
                            }
                        }
                    }
                } finally {
                    room?.let { r ->
                        sessions[r]?.let { set ->
                            set.remove(this)
                            if (set.isEmpty()) sessions.remove(r)
                        }
                    }
                }
            }
        }
    }.start(wait = true)
}

private fun encode(msg: Msg) = json.encodeToString(Msg.serializer(), msg)
