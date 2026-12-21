package io.github.fabiannxt.bandplan.ui

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * Mischpult-Abspieler: alle Spuren eines Songs in EINEM Tonstrom (gewünscht 17.12.2026).
 *
 * Vorher hatte jede Spur einen eigenen Abspieler. Die starteten nie ganz gleichzeitig und liefen
 * leicht versetzt – bei 8 Ableton-Spuren deutlich hörbar. Jetzt werden die Spuren Stück für Stück
 * zusammengemischt und als ein Ton ausgegeben; sie können gar nicht mehr auseinanderlaufen.
 * Android und Windows: [PcmMixLoop]. iPhone: AVAudioEngine (alle Spuren im selben Takt).
 */
expect class MixEngine() {
    /**
     * Dateien laden. [onReady] kommt im Haupt-Thread mit der Länge je Spur in ms
     * (0 = Datei ließ sich nicht öffnen, die Spur bleibt dann still).
     * [offsets] = Versatz je Spur in ms; die Länge enthält ihn schon.
     */
    fun load(paths: List<String>, offsets: List<Long>, onReady: (List<Long>) -> Unit)
    /** Versatz der Spur [index] in ms: positiv = später, negativ = früher */
    fun setOffset(index: Int, ms: Long)
    /** Lautstärke der Spur [index], 0..1 */
    fun setVolume(index: Int, volume: Float)
    fun play()
    fun pause()
    fun seekTo(ms: Long)
    /** Stelle in ms – das, was gerade zu hören ist */
    fun position(): Long
    fun release()
}

/** Abtastrate des Mischpults (Android/Windows): Stereo, 16 Bit. */
const val MIX_RATE = 44_100

/** Eine Spur als Rohdaten: Stereo, 16 Bit, [MIX_RATE]. */
interface PcmSource {
    val lengthMs: Long
    /** Bis zu [frames] Frames nach [buf] (L, R, L, R …). 0 = Ende. Darf kurz warten. */
    fun read(buf: ShortArray, frames: Int): Int
    fun seek(ms: Long)
    fun close()
}

/**
 * Spur mit Versatz: positiv = kommt später (vorne Stille), negativ = kommt früher (Anfang
 * übersprungen). Gleicht aus, dass Aufnahmen zu laufender Musik verzögert ankommen.
 * Ein neuer [offsetMs] wirkt beim nächsten [seek].
 */
class OffsetSource(private val inner: PcmSource, offset: Long = 0) : PcmSource {
    @kotlin.concurrent.Volatile var offsetMs: Long = offset
    /** Frames Stille, bevor die Spur beginnt */
    private var silence = 0L

    override val lengthMs: Long get() = if (inner.lengthMs <= 0) 0 else maxOf(0, inner.lengthMs + offsetMs)

    override fun read(buf: ShortArray, frames: Int): Int {
        if (silence <= 0) return inner.read(buf, frames)
        val n = minOf(frames.toLong(), silence).toInt()
        buf.fill(0, 0, n * 2)
        silence -= n
        return n
    }

    override fun seek(ms: Long) {
        val t = ms - offsetMs
        silence = if (t < 0) -t * MIX_RATE / 1000 else 0
        inner.seek(maxOf(0, t))
    }

    override fun close() = inner.close()
}

/** Tonausgabe (Lautsprecher). */
interface PcmSink {
    /** Schreibt, ohne zu warten; Rückgabe = geschriebene Frames (0 = Puffer gerade voll). */
    fun write(buf: ShortArray, offsetFrames: Int, frames: Int): Int
    fun play()
    fun pause()
    /** Noch nicht abgespielte Daten verwerfen (beim Springen). */
    fun flush()
    /** Bisher abgespielte Frames (darf nach [flush] wieder bei 0 anfangen). */
    fun playedFrames(): Long
    fun close()
}

/**
 * Mischt alle Spuren in einem eigenen Faden ([run]) und schreibt sie in eine Tonausgabe.
 * Alle Befehle (Abspielen, Pause, Springen) setzen nur Wünsche; der Faden setzt sie um.
 * Dadurch werden alle Spuren immer gemeinsam bewegt – Frame für Frame gleich.
 */
class PcmMixLoop(
    private val sources: List<PcmSource?>,
    private val sink: PcmSink,
    private val sleep: (Long) -> Unit,
) {
    private val lock = SynchronizedObject()
    private val volumes = FloatArray(sources.size) { 1f }
    private var wantPlay = false
    private var pendingSeek: Long? = 0L
    private var released = false

    /** Angezeigte Stelle, solange ein Sprung noch nicht umgesetzt ist */
    @kotlin.concurrent.Volatile private var shown: Long? = 0L
    @kotlin.concurrent.Volatile private var basePosMs = 0L
    @kotlin.concurrent.Volatile private var baseFrames = 0L

    val lengthMs: Long get() = sources.maxOfOrNull { it?.lengthMs ?: 0L } ?: 0L

    /** Versatz einer Spur ändern; alle Spuren werden an derselben Stelle neu angesetzt. */
    fun setOffset(index: Int, ms: Long) {
        val s = sources.getOrNull(index) as? OffsetSource ?: return
        if (s.offsetMs == ms) return
        val at = position()
        s.offsetMs = ms
        seek(at)
    }

    fun setVolume(index: Int, volume: Float) {
        synchronized(lock) { if (index in volumes.indices) volumes[index] = volume.coerceIn(0f, 1f) }
    }

    fun play() { synchronized(lock) { wantPlay = true } }
    fun pause() { synchronized(lock) { wantPlay = false } }

    fun seek(ms: Long) {
        synchronized(lock) {
            val t = ms.coerceIn(0, maxOf(0, lengthMs))
            pendingSeek = t
            shown = t
        }
    }

    fun release() { synchronized(lock) { released = true } }

    fun position(): Long {
        shown?.let { return it }
        val played = sink.playedFrames()
        val base = baseFrames
        // Manche Ausgaben zählen nach dem Verwerfen wieder ab 0
        val frames = if (played >= base) played - base else played
        return (basePosMs + frames * 1000 / MIX_RATE).coerceIn(0, maxOf(0, lengthMs))
    }

    /** Läuft im eigenen Faden, bis [release] gerufen wird. */
    fun run() {
        val n = sources.size
        val chunk = CHUNK
        val tmp = ShortArray(chunk * 2)
        val acc = FloatArray(chunk * 2)
        val out = ShortArray(chunk * 2)
        val vols = FloatArray(n)
        var pendingOff = 0
        var pendingFrames = 0
        var sourcesDone = false
        var running = false
        try {
            while (true) {
                var seek: Long? = null
                var play = false
                synchronized(lock) {
                    if (released) return
                    seek = pendingSeek
                    pendingSeek = null
                    play = wantPlay
                    volumes.copyInto(vols)
                }
                if (seek != null) {
                    sink.pause()
                    sink.flush()
                    running = false
                    sources.forEach { it?.seek(seek) }
                    pendingOff = 0
                    pendingFrames = 0
                    sourcesDone = false
                    baseFrames = sink.playedFrames()
                    basePosMs = seek
                    synchronized(lock) { if (pendingSeek == null) shown = null }
                }
                if (play != running) {
                    if (play) sink.play() else sink.pause()
                    running = play
                }
                if (!play) {
                    sleep(15)
                    continue
                }
                if (pendingFrames == 0) {
                    if (sourcesDone) {
                        sleep(15)
                        continue
                    }
                    val got = mixChunk(sources, vols, tmp, acc, out, chunk)
                    if (got == 0) {
                        sourcesDone = true
                        continue
                    }
                    pendingOff = 0
                    pendingFrames = got
                }
                val w = sink.write(out, pendingOff, pendingFrames)
                pendingOff += w
                pendingFrames -= w
                if (w == 0) sleep(5)
            }
        } finally {
            runCatching { sink.close() }
            sources.forEach { s -> runCatching { s?.close() } }
        }
    }

    companion object {
        /** Frames je Mischschritt (~23 ms) */
        const val CHUNK = 1024

        /**
         * Liest von jeder Spur gleich viele Frames und mischt sie mit ihrer Lautstärke nach [out].
         * Jede Spur wird gelesen (auch stumme), damit alle an derselben Stelle bleiben.
         * Rückgabe: Frames (die längste Spur zählt; kürzere werden mit Stille aufgefüllt).
         */
        fun mixChunk(
            sources: List<PcmSource?>,
            vols: FloatArray,
            tmp: ShortArray,
            acc: FloatArray,
            out: ShortArray,
            frames: Int,
        ): Int {
            acc.fill(0f, 0, frames * 2)
            var most = 0
            sources.forEachIndexed { i, s ->
                if (s == null) return@forEachIndexed
                var got = 0
                while (got < frames) {
                    val r = readInto(s, tmp, got, frames - got)
                    if (r <= 0) break
                    got += r
                }
                if (got > most) most = got
                val v = vols[i]
                if (v > 0f) for (k in 0 until got * 2) acc[k] += tmp[k] * v
            }
            for (k in 0 until most * 2) {
                out[k] = acc[k].toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            return most
        }

        private var scratch = ShortArray(0)

        /** [PcmSource.read] schreibt ab Anfang – hier ab Frame [at] in [buf]. */
        private fun readInto(s: PcmSource, buf: ShortArray, at: Int, frames: Int): Int {
            if (at == 0) return s.read(buf, frames)
            if (scratch.size < frames * 2) scratch = ShortArray(frames * 2)
            val r = s.read(scratch, frames)
            if (r > 0) scratch.copyInto(buf, at * 2, 0, r * 2)
            return r
        }
    }
}

/** Puffer für Stereo-Frames (wächst bei Bedarf). Nur aus einem Faden benutzen. */
class PcmQueue {
    private var data = ShortArray(MIX_RATE)
    private var start = 0
    private var end = 0

    val frames get() = (end - start) / 2

    fun clear() {
        start = 0
        end = 0
    }

    fun add(l: Short, r: Short) {
        if (end + 2 > data.size) {
            val used = end - start
            if (start > 0 && used + 2 <= data.size / 2) {
                data.copyInto(data, 0, start, end)
            } else {
                data = data.copyOf(maxOf(data.size * 2, used + 2)).also { data.copyInto(it, 0, start, end) }
            }
            start = 0
            end = used
        }
        data[end++] = l
        data[end++] = r
    }

    fun take(buf: ShortArray, max: Int): Int {
        val n = minOf(max, frames)
        data.copyInto(buf, 0, start, start + n * 2)
        start += n * 2
        if (start == end) clear()
        return n
    }

    /** Die ersten [n] Frames verwerfen */
    fun drop(n: Int) {
        start += minOf(n, frames) * 2
        if (start == end) clear()
    }
}

/**
 * Wandelt Rohdaten beliebiger Rate/Kanalzahl in Stereo mit [MIX_RATE] (lineare Interpolation).
 * Bei gleicher Rate und Stereo wird nur kopiert. Nach einem Sprung [reset] aufrufen.
 */
class PcmResampler(private val inRate: Int, private val inChannels: Int) {
    private val step = inRate.toDouble() / MIX_RATE
    private var pos = 0.0
    private var hasPrev = false
    private var prevL = 0
    private var prevR = 0

    fun reset() {
        pos = 0.0
        hasPrev = false
    }

    /** [input] verschachtelt mit [inChannels] Kanälen, [frames] Frames → [out] */
    fun process(input: ShortArray, frames: Int, out: PcmQueue) {
        if (frames <= 0) return
        val ch = inChannels.coerceAtLeast(1)
        fun l(i: Int) = input[i * ch].toInt()
        fun r(i: Int) = if (ch >= 2) input[i * ch + 1].toInt() else input[i * ch].toInt()
        if (inRate == MIX_RATE) {
            for (i in 0 until frames) out.add(l(i).toShort(), r(i).toShort())
            return
        }
        // Virtueller Index −1 = letzter Frame des vorigen Stücks
        if (!hasPrev) {
            pos = pos.coerceAtLeast(0.0)
        }
        while (pos < frames - 1) {
            val i0 = kotlin.math.floor(pos).toInt()
            val f = pos - i0
            val l0 = if (i0 < 0) prevL else l(i0)
            val r0 = if (i0 < 0) prevR else r(i0)
            val l1 = l(i0 + 1)
            val r1 = r(i0 + 1)
            out.add((l0 + (l1 - l0) * f).toInt().toShort(), (r0 + (r1 - r0) * f).toInt().toShort())
            pos += step
        }
        pos -= frames
        prevL = l(frames - 1)
        prevR = r(frames - 1)
        hasPrev = true
    }
}

/**
 * Gemeinsamer Ablauf für Android und Windows: Spuren öffnen (im Hintergrund), Tonausgabe anlegen,
 * Mischfaden starten. Die Geräte liefern nur Spur-Leser, Ausgabe und Fäden.
 */
class PcmMixEngineCore(
    private val openSource: (String) -> PcmSource?,
    private val openSink: () -> PcmSink?,
    private val startThread: (name: String, block: () -> Unit) -> Unit,
    private val sleep: (Long) -> Unit,
) {
    private val lock = SynchronizedObject()
    private var loop: PcmMixLoop? = null
    private var generation = 0
    /** Wünsche, die kommen, bevor alles geladen ist */
    private val earlyVolumes = HashMap<Int, Float>()

    /** Versatz, der sich ändert, bevor alles geladen ist */
    private val earlyOffsets = HashMap<Int, Long>()

    fun load(paths: List<String>, offsets: List<Long>, onReady: (List<Long>) -> Unit) {
        release()
        val gen = synchronized(lock) { ++generation }
        startThread("Mischpult laden") { open(gen, paths, offsets, onReady) }
    }

    private fun current(gen: Int) = synchronized(lock) { generation } == gen

    /** Im Hintergrund: Spuren und Ausgabe öffnen, Mischfaden starten. */
    private fun open(gen: Int, paths: List<String>, offsets: List<Long>, onReady: (List<Long>) -> Unit) {
        val sources = paths.mapIndexed { i, p ->
            runCatching { openSource(p) }.getOrNull()?.let { OffsetSource(it, offsets.getOrElse(i) { 0L }) }
        }
        val sink = runCatching { openSink() }.getOrNull()
        val l = if (sink == null) null else PcmMixLoop(sources, sink, sleep)
        val ok = l != null && synchronized(lock) {
            if (gen != generation) {
                false
            } else {
                earlyVolumes.forEach { (i, v) -> l.setVolume(i, v) }
                earlyOffsets.forEach { (i, ms) -> l.setOffset(i, ms) }
                loop = l
                true
            }
        }
        if (!ok || l == null) {
            runCatching { sink?.close() }
            sources.forEach { s -> runCatching { s?.close() } }
            if (current(gen)) runOnMain { if (current(gen)) onReady(paths.map { 0L }) }
            return
        }
        startThread("Mischpult") { l.run() }
        val lengths = sources.map { it?.lengthMs ?: 0L }
        runOnMain { if (current(gen)) onReady(lengths) }
    }

    fun setVolume(index: Int, volume: Float) {
        synchronized(lock) {
            earlyVolumes[index] = volume
            loop?.setVolume(index, volume)
        }
    }

    fun setOffset(index: Int, ms: Long) {
        synchronized(lock) {
            earlyOffsets[index] = ms
            loop
        }?.setOffset(index, ms)
    }

    fun play() { synchronized(lock) { loop }?.play() }
    fun pause() { synchronized(lock) { loop }?.pause() }
    fun seekTo(ms: Long) { synchronized(lock) { loop }?.seek(ms) }
    fun position(): Long = synchronized(lock) { loop }?.position() ?: 0L

    fun release() {
        synchronized(lock) {
            generation++
            loop?.release()
            loop = null
            earlyVolumes.clear()
            earlyOffsets.clear()
        }
    }
}
