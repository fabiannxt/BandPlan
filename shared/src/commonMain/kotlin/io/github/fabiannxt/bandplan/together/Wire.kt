package io.github.fabiannxt.bandplan.together

import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.DemoFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/** Was die anderen über ein Gerät in der Sitzung sehen. */
@Serializable
data class Peer(
    val id: String,
    val name: String = "",
    /** Symbol-Kennung (siehe ui/Instruments.kt) und Spurname */
    val icon: String = "note",
    val label: String = "",
    /** Lautester Wert der letzten Zeit, 0..1; −1 = Mikrofon zu */
    val level: Float = -1f,
    /** Höchster Wert seit Beginn des Soundchecks */
    val peak: Float = 0f,
    val clipped: Boolean = false,
    /** Nur Stille, obwohl das Mikrofon offen ist (z. B. Anruf) */
    val blocked: Boolean = false,
    val battery: Int = -1,
    /** Wie viele Minuten noch auf das Gerät passen */
    val minutes: Int = -1,
    /** Nimmt gerade diese Aufnahme auf */
    val recording: String = "",
    /** Aufnahme wird übertragen, 0..100; −1 = nein */
    val sending: Int = -1,
    val micProblem: Boolean = false,
    /** Vom leitenden Gerät gesetzt */
    val lan: Boolean = true,
    val online: Boolean = true,
)

/** Nachricht zwischen den Geräten einer Sitzung. Unbekannte Arten und Felder werden übergangen. */
@Serializable
internal data class Msg(
    val t: String,
    val from: String = "",
    /** Empfänger; "" = alle */
    val to: String = "",
    /** Sitzung */
    val sid: String = "",
    /** Aufnahme */
    val id: String = "",
    val text: String = "",
    val n: String = "",
    val a: Long = 0,
    val b: Long = 0,
    val on: Boolean = false,
    val pre: Boolean = false,
    val long: Boolean = false,
    val bpm: Double = 0.0,
    val peer: Peer? = null,
    val peers: List<Peer> = emptyList(),
    val list: List<String> = emptyList(),
    val meta: TrackMeta? = null,
    val probe: Probe? = null,
    val file: DemoFile? = null,
    val addrs: List<String> = emptyList(),
    val port: Int = 0,
)

internal val WireJson = Json { ignoreUnknownKeys = true }
internal fun Msg.pack(): String = WireJson.encodeToString(Msg.serializer(), this)
internal fun unpack(s: String): Msg? = runCatching { WireJson.decodeFromString(Msg.serializer(), s) }.getOrNull()

/**
 * Verschlüsselter Kanal über eine WLAN-Verbindung. Nur wer den Bandschlüssel hat, kann mitreden. Jedes Paket
 * trägt Richtung, laufende Nummer und eine Kennung aus zwei frischen Zufallswerten: Mitgeschnittenes lässt
 * sich dadurch nicht später noch einmal abspielen.
 */
internal class Channel(private val conn: LanConn, private val key: String, private val server: Boolean) {
    private val lock = kotlinx.atomicfu.locks.SynchronizedObject()
    private val mine = Crypto.randomHex()
    @kotlin.concurrent.Volatile private var other = ""
    @kotlin.concurrent.Volatile private var room = START
    private var sent = 0L
    private var seen = 0L
    /** Erst wenn beide Zufallswerte bekannt sind */
    @kotlin.concurrent.Volatile var ready = false
        private set
    /** Vom Besitzer gesetzt: zu wem gehört die Verbindung? */
    @kotlin.concurrent.Volatile var peer = ""

    fun greet() = write(HELLO, mine.encodeToByteArray())

    fun send(m: Msg) = ready && write(TEXT, m.pack().encodeToByteArray())
    fun chunk(data: ByteArray, count: Int) = ready && write(DATA, if (count == data.size) data else data.copyOf(count))
    fun close() = conn.close()

    private fun write(kind: Byte, body: ByteArray): Boolean = kotlinx.atomicfu.locks.synchronized(lock) {
        val head = "${if (server) "S" else "C"}|${++sent}|${if (kind == HELLO) START else room}|".encodeToByteArray()
        val plain = ByteArray(2 + head.size + body.size)
        plain[0] = kind
        plain[1] = head.size.toByte()
        head.copyInto(plain, 2)
        body.copyInto(plain, 2 + head.size)
        conn.send(Crypto.encryptBytes(key, plain))
    }

    /** Paket auswerten. false = gehört nicht hierher → Verbindung trennen */
    fun receive(data: ByteArray, onText: (Msg) -> Unit, onData: (ByteArray) -> Unit, onReady: () -> Unit): Boolean {
        val plain = Crypto.decryptBytes(key, data) ?: return false
        if (plain.size < 3) return false
        val end = 2 + plain[1]
        if (end !in 3..plain.size) return false
        val head = plain.decodeToString(2, end).split('|')
        if (head.size < 4 || head[0] != if (server) "C" else "S") return false
        val no = head[1].toLongOrNull() ?: return false
        if (no <= seen) return false
        seen = no
        val body = plain.copyOfRange(end, plain.size)
        if (plain[0] == HELLO) {
            if (ready || head[2] != START) return false
            other = body.decodeToString()
            val (s, c) = if (server) mine to other else other to mine
            room = Crypto.roomId("$s$c").take(24)
            // Erst den eigenen Zufallswert schicken, dann gilt die gemeinsame Kennung
            if (server) greet()
            ready = true
            onReady()
            return true
        }
        if (!ready || head[2] != room) return false
        when (plain[0]) {
            TEXT -> unpack(body.decodeToString())?.let(onText)
            DATA -> onData(body)
        }
        return true
    }

    private companion object {
        const val START = "neu"
        const val HELLO: Byte = 1
        const val TEXT: Byte = 2
        const val DATA: Byte = 3
    }
}

/**
 * Uhrenvergleich mit dem leitenden Gerät: Anfrage und Antwort mit Zeitstempeln. Die schnellsten Antworten sind
 * die genauesten; über längere Zeit zeigt sich auch, wie verschieden schnell die Uhren laufen.
 */
class ClockSync {
    private class Sample(val at: Long, val offset: Long, val trip: Long)
    private val lock = kotlinx.atomicfu.locks.SynchronizedObject()
    private var samples = listOf<Sample>()

    /** [sent]/[back]: eigene Uhr, [other]: Uhr des anderen beim Antworten (ns) */
    fun add(sent: Long, other: Long, back: Long) = kotlinx.atomicfu.locks.synchronized(lock) {
        if (back >= sent) samples = (samples + Sample((sent + back) / 2, other - (sent + back) / 2, back - sent)).takeLast(3_000)
    }

    val count: Int get() = samples.size

    /** Umrechnung für den Zeitraum um [from]–[to] (eigene Uhr): (Abstand in ns bei [from], Gangunterschied, Ungenauigkeit in s) */
    fun line(from: Long, to: Long): Triple<Long, Double, Double>? {
        val near = samples.filter { it.at in from - SLACK..to + SLACK }.ifEmpty { samples }
        if (near.isEmpty()) return null
        val best = near.minOf { it.trip }
        // Je Abschnitt nur die schnellste Antwort: langsame sind einseitig verzögert
        val step = maxOf(10_000_000_000L, (to - from) / 12)
        val good = near.groupBy { it.at / step }.map { (_, l) -> l.minBy { it.trip } }.filter { it.trip <= best * 2 + 3_000_000 }
        val error = (good.map { it.trip }.average() / 2e9 * 0.6 + 0.001)
        val mid = good.map { it.at.toDouble() }.average()
        val off = good.map { it.offset.toDouble() }.average()
        val spread = good.maxOf { it.at } - good.minOf { it.at }
        var slope = 0.0
        if (good.size >= 4 && spread > 60_000_000_000L) {
            val sxx = good.sumOf { (it.at - mid) * (it.at - mid) }
            slope = good.sumOf { (it.at - mid) * (it.offset - off) } / sxx
            // Mehr kann es nicht sein, dann waren die Messungen schlecht
            if (abs(slope) > 0.0002) slope = 0.0
        }
        return Triple((off + slope * (from - mid)).toLong(), slope, error)
    }

    private companion object { const val SLACK = 60_000_000_000L }
}

/** Gerade durch „Frame n kam zur Zeit t an“: Startzeit in ns und Dauer eines Frames. */
internal fun fitFrames(points: List<Pair<Long, Long>>): Pair<Double, Double>? {
    val nominal = 1e9 / 44_100
    if (points.isEmpty()) return null
    if (points.size < 8 || points.last().first - points.first().first < 44_100L * 20) {
        // Zu kurz für eine Gerade: übliche Geschwindigkeit annehmen, mittleren Anfang nehmen
        val starts = points.map { (f, t) -> t - f * nominal }.sorted()
        return starts[starts.size / 2] to nominal
    }
    var used = points
    repeat(2) {
        val t0 = used.first().second
        val mx = used.map { it.first.toDouble() }.average()
        val my = used.map { (it.second - t0).toDouble() }.average()
        val slope = used.sumOf { (it.first - mx) * ((it.second - t0) - my) } / used.sumOf { (it.first - mx) * (it.first - mx) }
        val start = t0 + my - slope * mx
        val off = used.map { (f, t) -> abs(t - (start + slope * f)) }
        val typical = off.sorted()[off.size / 2]
        val kept = used.filterIndexed { i, _ -> off[i] <= typical * 4 + 200_000 }
        if (it == 1 || kept.size == used.size || kept.size < 8) {
            // Unmöglich schnelle oder langsame Uhr: Messung taugt nichts
            return if (abs(slope / nominal - 1) > 0.001) (used.map { (f, t) -> t - f * nominal }.average() to nominal) else start to slope
        }
        used = kept
    }
    return null
}
