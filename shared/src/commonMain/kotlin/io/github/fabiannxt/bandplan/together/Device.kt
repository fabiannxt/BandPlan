package io.github.fabiannxt.bandplan.together

import io.github.fabiannxt.bandplan.ui.PcmSource

/*
 * Gerätefunktionen für „Zusammen aufnehmen“ – Android und Windows setzen sie selbst um.
 */

/** Rohdaten auf der Platte (16 Bit), damit auch stundenlange Aufnahmen kaum Arbeitsspeicher brauchen. */
expect class PcmFile(path: String) {
    /** Anzahl Werte (bei Stereo: zwei je Frame) */
    val size: Long
    fun append(buf: ShortArray, count: Int)
    /** Bis zu [count] Werte ab [from]; Rückgabe = gelesene Werte */
    fun read(from: Long, buf: ShortArray, count: Int): Int
    /** Dasselbe für beliebige Dateien (Übertragung zwischen den Geräten) */
    val bytes: Long
    fun appendBytes(data: ByteArray, count: Int)
    fun readBytes(from: Long, data: ByteArray): Int
    fun close()
}

/** Mikrofon als Rohdaten: Mono, 16 Bit, 44,1 kHz. */
interface Mic {
    /**
     * Öffnen und laufend liefern (eigener Faden). [onTime]: „Frame n (ab Öffnen gezählt) kam zur Gerätezeit ns an“.
     * false = kein Zugriff auf das Mikrofon.
     */
    fun open(onData: (ShortArray, Int) -> Unit, onTime: (frame: Long, ns: Long) -> Unit): Boolean
    fun close()
    /** So genau stimmen die Zeiten aus [open] (Sekunden) */
    val clockError: Double
}

expect object TogetherDevice {
    /** Fortlaufende Geräteuhr in ns (läuft auch bei gesperrtem Bildschirm weiter) */
    fun monoNs(): Long
    fun mic(): Mic
    /** Tondatei als Rohdaten öffnen (dieselben Leser wie im Mischpult) */
    fun openPcm(path: String): PcmSource?
    /** Rohdaten-Datei (44,1 kHz) als M4A schreiben */
    fun encode(pcmPath: String, channels: Int, out: String, bitrate: Int): Boolean
    fun freeBytes(dir: String): Long
    /** Akku in Prozent; −1 = unbekannt oder am Netz-PC */
    fun battery(): Int
    fun thread(name: String, block: () -> Unit)
    fun deleteTree(dir: String)
    /** Unterordner von [dir] */
    fun folders(dir: String): List<String>
}

/** Verbindung zu einem anderen Gerät im selben WLAN. */
interface LanConn {
    /** false = Verbindung ist weg */
    fun send(data: ByteArray): Boolean
    fun close()
}

interface LanEvents {
    fun opened(conn: LanConn)
    fun frame(conn: LanConn, data: ByteArray)
    fun closed(conn: LanConn)
}

/**
 * Direkt von Gerät zu Gerät im selben WLAN oder Hotspot (abgesprochen 28.12.2026). Alles, was hier durchgeht,
 * ist vorher mit dem Bandschlüssel verschlüsselt ([Channel]).
 */
expect object Lan {
    /** Eigene Adressen im WLAN/Hotspot (nie Mobilfunk oder VPN) */
    fun addresses(): List<String>
    /** Auf Verbindungen warten; Rückgabe = Anschluss-Nummer, 0 = ging nicht */
    fun serve(events: LanEvents): Int
    fun stopServing()
    fun connect(host: String, port: Int, events: LanEvents): LanConn?
    /** Auf Suchanfragen antworten; [reply] null = nicht für uns */
    fun answer(reply: (ByteArray) -> ByteArray?)
    fun stopAnswering()
    /** Im WLAN fragen, wer aufnimmt (wartet [waitMs]) */
    fun search(query: ByteArray, waitMs: Long, onReply: (ByteArray) -> Unit)
}

/** Feste Anschluss-Nummer für Suche und Verbindung */
const val LAN_PORT = 43_118
