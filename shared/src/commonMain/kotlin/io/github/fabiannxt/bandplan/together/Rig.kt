package io.github.fabiannxt.bandplan.together

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Ergebnis der eigenen Aufnahme: Länge und Zeitpunkte (Frame der Datei → Gerätezeit). */
class Raw(val frames: Long, val points: List<Pair<Long, Long>>, val clockError: Double)

/**
 * Rekorder dieses Geräts: Pegel, Vorlauf im Arbeitsspeicher, laufend auf die Platte. Bricht die App ab, ist alles
 * bis auf die letzten Augenblicke in der Datei.
 */
class Rig(private val newMic: () -> Mic) {
    private val lock = SynchronizedObject()
    private var mic: Mic? = null
    /** Zähler gegen verspätete Daten eines schon geschlossenen Mikrofons */
    private var generation = 0

    private var ring = ShortArray(0)
    private var ringAt = 0
    private var ringHave = 0
    /** Frames seit dem Öffnen des Mikrofons */
    private var total = 0L
    private var points = ArrayList<Pair<Long, Long>>()

    private var file: PcmFile? = null
    /** Frame des Mikrofons, mit dem die Datei beginnt */
    private var fileFrom = 0L
    private var pending = ShortArray(WRITE)
    private var pendingHave = 0

    @Volatile private var loudest = 0f
    @Volatile var peak = 0f
        private set
    @Volatile var clipped = false
        private set
    private var full = 0
    private var zeros = 0L

    val open: Boolean get() = mic != null
    val recording: Boolean get() = file != null
    /** Seit über 2 s kommt nur Stille an: Ein anderes Programm (z. B. Anruf) hat das Mikrofon */
    val blocked: Boolean get() = open && zeros > RATE * 2

    /** Lautester Wert seit dem letzten Aufruf, 0..1; −1 = Mikrofon zu */
    fun level(): Float {
        if (!open) return -1f
        val v = loudest
        loudest = 0f
        return v
    }

    fun resetPeak() {
        peak = 0f
        clipped = false
        full = 0
    }

    /** Mikrofon öffnen, falls noch nicht offen. [preRoll] = Vorlauf im Arbeitsspeicher halten */
    fun open(preRoll: Boolean): Boolean {
        val (m, gen) = synchronized(lock) {
            if (preRoll && ring.isEmpty()) ring = ShortArray(RATE * PRE_ROLL_SEC)
            if (!preRoll && ring.isNotEmpty()) {
                ring = ShortArray(0)
                ringAt = 0
                ringHave = 0
            }
            if (mic != null) return@synchronized null
            total = 0
            zeros = 0
            points = ArrayList()
            newMic().also { mic = it } to ++generation
        } ?: return true
        val ok = m.open({ buf, n -> data(gen, buf, n) }, { f, t -> time(gen, f, t) })
        if (!ok) synchronized(lock) { if (generation == gen) mic = null }
        return ok
    }

    fun close() {
        val m = synchronized(lock) {
            if (file != null) return@synchronized null
            generation++
            ringAt = 0
            ringHave = 0
            mic.also { mic = null }
        } ?: return
        m.close()
        loudest = 0f
        zeros = 0
    }

    private fun time(gen: Int, frame: Long, ns: Long) = synchronized(lock) {
        if (gen != generation) return@synchronized
        points.add(frame to ns)
        // Ohne laufende Aufnahme reicht die letzte Minute
        if (file == null && points.size > 400) points = ArrayList(points.takeLast(150))
    }

    private fun data(gen: Int, buf: ShortArray, n: Int) = synchronized(lock) {
        if (gen != generation) return@synchronized
        var top = 0
        for (i in 0 until n) {
            val v = abs(buf[i].toInt())
            if (v > top) top = v
            // Mehrere volle Werte hintereinander = übersteuert
            if (v >= 32_600) { if (++full >= 4) clipped = true } else full = 0
        }
        zeros = if (top == 0) zeros + n else 0
        loudest = max(loudest, top / 32768f)
        peak = max(peak, top / 32768f)
        if (ring.isNotEmpty()) {
            for (i in 0 until n) {
                ring[ringAt] = buf[i]
                if (++ringAt == ring.size) ringAt = 0
            }
            ringHave = min(ring.size, ringHave + n)
        }
        total += n
        file?.let { f ->
            var i = 0
            while (i < n) {
                val c = min(n - i, pending.size - pendingHave)
                buf.copyInto(pending, pendingHave, i, i + c)
                pendingHave += c
                i += c
                if (pendingHave == pending.size) flush(f)
            }
        }
        Unit
    }

    private fun flush(f: PcmFile) {
        // Volle Platte: nicht abstürzen, bis dahin Aufgenommenes bleibt
        runCatching { f.append(pending, pendingHave) }.onFailure { writeFailed = true }
        pendingHave = 0
    }

    /** Schreiben ging nicht (Speicher voll) */
    @Volatile var writeFailed = false
        private set

    /** Aufnahme in [path] beginnen; vorhandener Vorlauf kommt an den Anfang. */
    fun begin(path: String): Boolean {
        if (!open(ring.isNotEmpty())) return false
        return synchronized(lock) {
            if (file != null) return@synchronized false
            val f = runCatching { PcmFile(path) }.getOrNull() ?: return@synchronized false
            writeFailed = false
            pendingHave = 0
            fileFrom = total - ringHave
            if (ringHave > 0) {
                val from = (ringAt - ringHave + ring.size) % ring.size
                val a = min(ringHave, ring.size - from)
                runCatching {
                    f.append(ring.copyOfRange(from, from + a), a)
                    if (ringHave > a) f.append(ring.copyOfRange(0, ringHave - a), ringHave - a)
                }
            }
            file = f
            true
        }
    }

    /** Bisher bekannte Zeitpunkte (für die laufende Sicherung) */
    fun snapshot(): Raw? = synchronized(lock) {
        if (file == null) null else Raw(total - fileFrom, relative(), mic?.clockError ?: 1.0)
    }

    private fun relative() = points.map { (f, t) -> f - fileFrom to t }

    fun end(): Raw? = synchronized(lock) {
        val f = file ?: return@synchronized null
        flush(f)
        val raw = Raw(f.size, relative(), mic?.clockError ?: 1.0)
        f.close()
        file = null
        raw
    }

    companion object {
        const val RATE = 44_100
        const val PRE_ROLL_SEC = 30
        /** Alle halbe Sekunde auf die Platte */
        private const val WRITE = RATE / 2
    }
}
