package io.github.fabiannxt.bandplan.data

import kotlinx.datetime.Clock

/**
 * Kleine eigene Schicht für Internet, Dateien und Zeit – damit der gemeinsame Teil auf
 * Android (intern OkHttp/java.io) und iPhone (Apples eigene Bausteine) gleich läuft.
 * Bewusst ohne Logging.
 */
class HttpResponse(val code: Int, val body: ByteArray, private val headers: Map<String, String>) {
    val ok get() = code in 200..299
    fun text() = body.decodeToString()
    fun header(name: String) = headers[name.lowercase()]
}

/** Verbindungsproblem (kein Fehler-Code vom Server). */
class NetException(val noInternet: Boolean = false, val timeout: Boolean = false, cause: Throwable? = null) :
    Exception(cause)

interface WebSocketListener {
    fun onOpen()
    fun onMessage(text: String)
    /** Verbindung zu (geschlossen oder abgebrochen). */
    fun onClosed()
}

interface WebSocketConnection {
    fun send(text: String)
    fun close()
}

expect object Net {
    /**
     * Blockiert bis zur Antwort (nur im Hintergrund aufrufen). [long] = lange Wartezeiten
     * (große Dateien). Wirft [NetException] bei Verbindungsproblemen.
     */
    fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        contentType: String? = null,
        long: Boolean = false,
    ): HttpResponse

    fun webSocket(url: String, listener: WebSocketListener): WebSocketConnection
}

/** Einfache Dateien im App-Ordner (Pfade als Text). */
expect object LocalFiles {
    fun exists(path: String): Boolean
    fun length(path: String): Long
    fun readBytes(path: String): ByteArray?
    /** Erst in eine Zwischendatei schreiben, dann umbenennen (nie halb geschrieben). */
    fun writeAtomic(path: String, data: ByteArray)
    fun append(path: String, text: String)
    fun rename(from: String, to: String): Boolean
    fun delete(path: String)
    fun mkdirs(dir: String)
    /** Dateien im Ordner: Name → zuletzt geändert (ms). */
    fun list(dir: String): Map<String, Long>
}

fun LocalFiles.readText(path: String): String? = readBytes(path)?.decodeToString()
fun LocalFiles.writeText(path: String, text: String) = writeAtomic(path, text.encodeToByteArray())

fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

/** Wartet [ms] Millisekunden (nur im Hintergrund). */
expect fun sleepMs(ms: Long)

/** Ländercode des Geräts (z. B. „DE“), leer wenn unbekannt. */
expect fun countryCode(): String

/** Einstellungen, die die App beim Start setzt. */
object AppConfig {
    /** Adress-Schema: echte App „bandplan“, Test-App „bandplantest“. */
    var scheme = "bandplan"
    /** Versionsnummer der App (z. B. „0.5.0“). */
    var version = ""
    /** true = Test-App (aus Android Studio), zeigt z. B. Test-Schalter. */
    var isTestApp = false
}

/** Kopfzeilen für die bandeigene Supabase. */
fun supabaseHeaders(key: String): Map<String, String> = buildMap {
    put("apikey", key)
    if (key.startsWith("eyJ")) put("Authorization", "Bearer $key")
}

/** URL-Kodierung wie Javas URLEncoder (UTF-8): Leerzeichen → „+“. */
object UrlCodec {
    fun encode(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xff
            val ch = c.toChar()
            when {
                ch.isLetterOrDigit() && c < 128 || ch in ".-*_" -> append(ch)
                ch == ' ' -> append('+')
                else -> append('%').append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
    }

    fun decode(s: String): String = runCatching {
        val out = ArrayList<Byte>()
        var i = 0
        while (i < s.length) {
            when (val ch = s[i]) {
                '+' -> { out += ' '.code.toByte(); i++ }
                '%' -> { out += s.substring(i + 1, i + 3).toInt(16).toByte(); i += 3 }
                else -> { ch.toString().encodeToByteArray().forEach { out += it }; i++ }
            }
        }
        out.toByteArray().decodeToString()
    }.getOrDefault("")

    /** Formular-Inhalt „a=1&b=2“. */
    fun form(vararg pairs: Pair<String, String>) = pairs.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
}
