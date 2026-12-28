package io.github.fabiannxt.bandplan.ui

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import io.github.fabiannxt.bandplan.data.TrackFx
import io.github.fabiannxt.bandplan.together.BleedCurve
import io.github.fabiannxt.bandplan.together.FxChain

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
    /** Stelle [startMs]–[endMs] im Kreis spielen; −1 = aus */
    fun setLoop(startMs: Long, endMs: Long)
    /** Lautstärke der Spur [index]: 0..1, mit Verstärkung bis [MAX_GAIN] */
    fun setVolume(index: Int, volume: Float)
    /** Panning der Spur [index]: −1 = links, 0 = Mitte, 1 = rechts */
    fun setPan(index: Int, pan: Float)
    /** Klang-Werkzeuge der Spur [index]; [bleed] = berechnetes Übersprechen (null = noch keins) */
    fun setFx(index: Int, fx: TrackFx, bleed: BleedCurve?)
    /** Lautester Wert der Spur gerade jetzt, 0..1: im Mix ([input] = vor „Hintergrund absenken“ und allem danach) */
    fun level(index: Int, input: Boolean): Float
    fun play()
    fun pause()
    fun seekTo(ms: Long)
    /** Stelle in ms – das, was gerade zu hören ist */
    fun position(): Long
    fun release()
}

/** Abtastrate des Mischpults (Android/Windows): Stereo, 16 Bit. */
const val MIX_RATE = 44_100

/** Stärkste Verstärkung einer Spur (+18 dB) */
const val MAX_GAIN = 7.95f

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

/**
 * Metronom als Spur (gewünscht 22.12.2026): kurzer Klick je Schlag, der erste im 4/4-Takt höher.
 * Statt einer Datei bekommt das Mischpult die Adresse [path].
 */
class ClickSource(private val bpm: Double, private val beats: Int) : PcmSource {
    private val beatFrames = 60.0 * MIX_RATE / bpm
    private val total = (beats * beatFrames).toLong()
    private var pos = 0L

    override val lengthMs: Long get() = total * 1000 / MIX_RATE

    override fun read(buf: ShortArray, frames: Int): Int {
        val n = minOf(frames.toLong(), total - pos).toInt()
        if (n <= 0) return 0
        for (i in 0 until n) {
            val f = pos + i
            val beat = (f / beatFrames).toLong()
            val t = f - beat * beatFrames
            val v = if (t >= CLICK) 0 else {
                val hz = if (beat % 4 == 0L) 1_600.0 else 1_000.0
                (kotlin.math.sin(2 * kotlin.math.PI * hz * t / MIX_RATE) * (1 - t / CLICK) * 14_000).toInt()
            }
            buf[i * 2] = v.toShort()
            buf[i * 2 + 1] = v.toShort()
        }
        pos += n
        return n
    }

    override fun seek(ms: Long) { pos = ms * MIX_RATE / 1000 }
    override fun close() = Unit

    companion object {
        private const val PREFIX = "klick:"
        /** 30 ms */
        private const val CLICK = MIX_RATE * 3 / 100

        fun path(bpm: Double, beats: Int) = "$PREFIX$bpm:$beats"
        fun isClick(path: String) = path.startsWith(PREFIX)
        fun of(path: String): ClickSource? {
            if (!isClick(path)) return null
            val (bpm, beats) = path.removePrefix(PREFIX).split(':')
            return ClickSource(bpm.toDouble(), beats.toInt())
        }
    }
}

/**
 * Merkt sich die erste Sekunde ab dem Loop-Start. Beim Zurückspringen kommt der Ton sofort von hier,
 * während die Datei im Hintergrund an die richtige Stelle springt – so entsteht keine Lücke.
 */
internal class LoopHead(private val inner: PcmSource, private val index: Int) : PcmSource {
    private var buf = ShortArray(0)
    private var have = 0
    private var start = -1L
    /** Nächstes Frame, das [read] liefert */
    private var pos = 0L
    /** Stelle im Gemerkten; −1 = aus der Datei lesen */
    private var serve = -1
    private var seekAfterMs = -1L

    override val lengthMs: Long get() = inner.lengthMs
    val offsetMs: Long get() = (inner as? OffsetSource)?.offsetMs ?: 0L

    fun arm(startFrame: Long) {
        if (start == startFrame) return
        start = startFrame
        have = 0
        if (buf.isEmpty()) buf = ShortArray(HEAD * 2)
    }

    /** Gemerktes verwerfen (z. B. anderer Versatz) */
    fun forget() {
        start = -1
        have = 0
    }

    override fun read(buf: ShortArray, frames: Int): Int {
        if (serve >= 0) {
            // Dateien nacheinander neu ansetzen, damit der Mischfaden nie lange steht
            if (seekAfterMs >= 0 && serve >= minOf(index * 2048, HEAD / 2)) {
                inner.seek(seekAfterMs)
                seekAfterMs = -1
            }
            val n = minOf(frames, have - serve)
            this.buf.copyInto(buf, 0, serve * 2, (serve + n) * 2)
            serve += n
            pos += n
            if (serve >= have) serve = -1
            return n
        }
        val got = inner.read(buf, frames)
        if (got > 0 && start >= 0 && have < HEAD) {
            val skip = start + have - pos
            if (skip in 0 until got.toLong()) {
                val n = minOf(got - skip.toInt(), HEAD - have)
                buf.copyInto(this.buf, have * 2, skip.toInt() * 2, (skip.toInt() + n) * 2)
                have += n
            }
        }
        if (got > 0) pos += got
        return got
    }

    override fun seek(ms: Long) {
        inner.seek(ms)
        pos = ms * MIX_RATE / 1000
        serve = -1
        seekAfterMs = -1
    }

    /** Zurück zum Loop-Start [ms] */
    fun jump(ms: Long) {
        if (have < HEAD) return seek(ms)
        serve = 0
        pos = start
        seekAfterMs = ms + 1000
    }

    override fun close() = inner.close()

    private companion object {
        /** Eine Sekunde */
        const val HEAD = MIX_RATE
    }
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
    private val pans = FloatArray(sources.size)
    private val fx = arrayOfNulls<Pair<TrackFx, BleedCurve?>>(sources.size)
    private var fxChanged = false
    private val chains = List(sources.size) { FxChain() }

    /** Pegel der letzten Mischstücke: ab welchem ausgegebenen Frame, je Spur Eingang und Mix */
    private val logFrom = LongArray(LOG) { -1 }
    private val logLevel = FloatArray(LOG * sources.size * 2)
    private var logAt = 0
    private val logLock = SynchronizedObject()
    private var wantPlay = false
    private var pendingSeek: Long? = 0L
    private var released = false

    /** Angezeigte Stelle, solange ein Sprung noch nicht umgesetzt ist */
    @kotlin.concurrent.Volatile private var shown: Long? = 0L
    @kotlin.concurrent.Volatile private var basePosMs = 0L
    @kotlin.concurrent.Volatile private var baseFrames = 0L

    val lengthMs: Long get() = sources.maxOfOrNull { it?.lengthMs ?: 0L } ?: 0L

    private val heads = sources.mapIndexed { i, s -> s?.let { LoopHead(it, i) } }
    /** Gewünschter Loop (Start, Ende in ms); null = aus */
    private var loop: Pair<Long, Long>? = null
    private var forgetHeads = false

    /** Rücksprünge im Loop: ab diesem ausgegebenen Frame gilt die neue Stelle (ms) */
    private class Jump(val atFrame: Long, val ms: Long)
    @kotlin.concurrent.Volatile private var jumps: List<Jump> = emptyList()

    /** Stelle im Kreis spielen (mindestens [MIN_LOOP_MS]); negativer Start = aus. */
    fun setLoop(startMs: Long, endMs: Long) {
        synchronized(lock) {
            loop = if (startMs < 0 || endMs - startMs < MIN_LOOP_MS) null else startMs / 10 * 10 to endMs
        }
    }

    /** Versatz einer Spur ändern; alle Spuren werden an derselben Stelle neu angesetzt. */
    fun setOffset(index: Int, ms: Long) {
        val s = sources.getOrNull(index) as? OffsetSource ?: return
        if (s.offsetMs == ms) return
        val at = position()
        s.offsetMs = ms
        synchronized(lock) { forgetHeads = true }
        seek(at)
    }

    fun setVolume(index: Int, volume: Float) {
        synchronized(lock) { if (index in volumes.indices) volumes[index] = volume.coerceIn(0f, MAX_GAIN) }
    }

    fun setPan(index: Int, pan: Float) {
        synchronized(lock) { if (index in pans.indices) pans[index] = pan.coerceIn(-1f, 1f) }
    }

    fun setFx(index: Int, next: TrackFx, bleed: BleedCurve?) {
        synchronized(lock) {
            if (index in fx.indices) {
                fx[index] = next to bleed
                fxChanged = true
            }
        }
    }

    /** Der Ton kommt mit etwas Verzögerung aus dem Lautsprecher: das Stück suchen, das gerade zu hören ist */
    fun level(index: Int, input: Boolean): Float {
        if (index !in sources.indices) return 0f
        val played = sink.playedFrames()
        val now = if (played >= baseFrames) played - baseFrames else played
        return synchronized(logLock) {
            var hit = -1
            for (i in 0 until LOG) if (logFrom[i] in 0..now && (hit < 0 || logFrom[i] > logFrom[hit])) hit = i
            if (hit < 0) 0f else logLevel[(hit * sources.size + index) * 2 + if (input) 0 else 1]
        }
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
        val jump = jumps.lastOrNull { it.atFrame <= frames }
        val at = if (jump == null) basePosMs + frames * 1000 / MIX_RATE else jump.ms + (frames - jump.atFrame) * 1000 / MIX_RATE
        return at.coerceIn(0, maxOf(0, lengthMs))
    }

    /** Läuft im eigenen Faden, bis [release] gerufen wird. */
    fun run() {
        val n = sources.size
        val chunk = CHUNK
        val tmp = ShortArray(chunk * 2)
        val acc = FloatArray(chunk * 2)
        val out = ShortArray(chunk * 2)
        val vols = FloatArray(n)
        val sides = FloatArray(n)
        val meters = FloatArray(n * 2)
        var pendingOff = 0
        var pendingFrames = 0
        var sourcesDone = false
        var running = false
        /** Nächstes Frame, das gemischt wird, und wie viele seit dem letzten Sprung gemischt wurden */
        var mixPos = 0L
        var mixed = 0L
        var lastLoop: Pair<Long, Long>? = null
        try {
            while (true) {
                var seek: Long? = null
                var play = false
                var loop: Pair<Long, Long>? = null
                var forget = false
                synchronized(lock) {
                    if (released) return
                    seek = pendingSeek
                    pendingSeek = null
                    play = wantPlay
                    volumes.copyInto(vols)
                    pans.copyInto(sides)
                    if (fxChanged) {
                        fx.forEachIndexed { i, f -> if (f != null) chains[i].set(f.first, f.second) }
                        fxChanged = false
                    }
                    loop = this.loop
                    forget = forgetHeads
                    forgetHeads = false
                }
                if (forget) heads.forEach { it?.forget() }
                // Neuer Loop, nachdem alles zu Ende war: wieder weitermischen
                if (loop != lastLoop) {
                    lastLoop = loop
                    sourcesDone = false
                }
                if (seek != null) {
                    sink.pause()
                    sink.flush()
                    running = false
                    heads.forEach { it?.seek(seek) }
                    chains.forEach { it.reset() }
                    synchronized(logLock) { logFrom.fill(-1) }
                    mixPos = seek * MIX_RATE / 1000
                    mixed = 0
                    jumps = emptyList()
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
                    var limit = chunk
                    val from = loop?.let { it.first * MIX_RATE / 1000 } ?: 0L
                    fun back(ms: Long) {
                        heads.forEach { it?.jump(ms) }
                        mixPos = from
                        jumps = jumps.takeLast(7) + Jump(mixed, ms)
                    }
                    if (loop != null) {
                        heads.forEach { it?.arm(from) }
                        val to = loop.second * MIX_RATE / 1000
                        if (mixPos >= to) back(loop.first)
                        limit = minOf(chunk.toLong(), to - mixPos).toInt()
                    }
                    val got = mixChunk(heads, vols, tmp, acc, out, limit, sides, chains, mixPos, meters)
                    if (got == 0) {
                        // Alle Spuren zu Ende, bevor das Loop-Ende erreicht ist
                        if (loop != null && mixPos > from) back(loop.first) else sourcesDone = true
                        continue
                    }
                    synchronized(logLock) {
                        logFrom[logAt] = mixed
                        meters.copyInto(logLevel, logAt * n * 2)
                        logAt = (logAt + 1) % LOG
                    }
                    mixPos += got
                    mixed += got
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
        /** Kürzester Loop */
        const val MIN_LOOP_MS = 1_000L

        /** Frames je Mischschritt (~23 ms) */
        const val CHUNK = 1024

        /** Gemerkte Pegel-Stücke (~1,5 s) */
        private const val LOG = 64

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
            /** Panning je Spur (−1 links .. 1 rechts); null = alles in der Mitte */
            pans: FloatArray? = null,
            /** Klang-Werkzeuge je Spur und die Stelle [at] (Frame auf der gemeinsamen Zeitachse) */
            chains: List<FxChain>? = null,
            at: Long = 0,
            /** Bekommt je Spur den lautesten Wert vor den Werkzeugen und im Mix (0..1) */
            meters: FloatArray? = null,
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
                val pan = pans?.get(i) ?: 0f
                val chain = chains?.get(i)?.takeIf { it.busy }
                if (chain != null) {
                    if (work.size < frames * 2) work = FloatArray(frames * 2)
                    val w = work
                    for (k in 0 until got * 2) w[k] = tmp[k] / 32_768f
                    val offset = ((s as? LoopHead)?.offsetMs ?: (s as? OffsetSource)?.offsetMs) ?: 0L
                    chain.process(w, got, at * 1000.0 / MIX_RATE - offset)
                    val left = v * minOf(1f, 1 - pan) * 32_768f
                    val right = v * minOf(1f, 1 + pan) * 32_768f
                    var top = 0f
                    for (k in 0 until got) {
                        top = maxOf(top, kotlin.math.abs(w[k * 2]), kotlin.math.abs(w[k * 2 + 1]))
                        acc[k * 2] += w[k * 2] * left
                        acc[k * 2 + 1] += w[k * 2 + 1] * right
                    }
                    meters?.let { it[i * 2] = chain.input; it[i * 2 + 1] = top * v }
                    return@forEachIndexed
                }
                if (meters != null) {
                    var top = 0
                    for (k in 0 until got * 2) top = maxOf(top, kotlin.math.abs(tmp[k].toInt()))
                    meters[i * 2] = top / 32_768f
                    meters[i * 2 + 1] = top / 32_768f * v
                }
                if (v > 0f && pan == 0f) for (k in 0 until got * 2) acc[k] += tmp[k] * v
                else if (v > 0f) {
                    // Nur die andere Seite leiser machen: die Mitte bleibt genauso laut wie bisher
                    val left = v * minOf(1f, 1 - pan)
                    val right = v * minOf(1f, 1 + pan)
                    for (k in 0 until got) {
                        acc[k * 2] += tmp[k * 2] * left
                        acc[k * 2 + 1] += tmp[k * 2 + 1] * right
                    }
                }
            }
            // Verstärkte Spuren: Spitzen weich abrunden statt hart abschneiden. Ohne Verstärkung bleibt alles wie es ist.
            if (vols.any { it > 1f } || chains?.any { it.busy } == true) for (k in 0 until most * 2) acc[k] = soften(acc[k])
            for (k in 0 until most * 2) {
                out[k] = acc[k].toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            return most
        }

        /** Bis 80 % unverändert, darüber immer flacher; erreicht die Grenze nie ganz */
        internal fun soften(v: Float): Float {
            val a = kotlin.math.abs(v)
            if (a <= KNEE) return v
            val over = (a - KNEE) / (32_767f - KNEE)
            val s = KNEE + (32_767f - KNEE) * (over / (1 + over))
            return if (v < 0) -s else s
        }

        private const val KNEE = 26_000f

        private var scratch = ShortArray(0)
        private var work = FloatArray(0)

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
    private val earlyPans = HashMap<Int, Float>()
    private val earlyFx = HashMap<Int, Pair<TrackFx, BleedCurve?>>()

    /** Versatz, der sich ändert, bevor alles geladen ist */
    private val earlyOffsets = HashMap<Int, Long>()
    private var earlyLoop: Pair<Long, Long>? = null

    fun load(paths: List<String>, offsets: List<Long>, onReady: (List<Long>) -> Unit) {
        release()
        val gen = synchronized(lock) { ++generation }
        startThread("Mischpult laden") { open(gen, paths, offsets, onReady) }
    }

    private fun current(gen: Int) = synchronized(lock) { generation } == gen

    /** Im Hintergrund: Spuren und Ausgabe öffnen, Mischfaden starten. */
    private fun open(gen: Int, paths: List<String>, offsets: List<Long>, onReady: (List<Long>) -> Unit) {
        val sources = paths.mapIndexed { i, p ->
            runCatching { ClickSource.of(p) ?: openSource(p) }.getOrNull()?.let { OffsetSource(it, offsets.getOrElse(i) { 0L }) }
        }
        val sink = runCatching { openSink() }.getOrNull()
        val l = if (sink == null) null else PcmMixLoop(sources, sink, sleep)
        val ok = l != null && synchronized(lock) {
            if (gen != generation) {
                false
            } else {
                earlyVolumes.forEach { (i, v) -> l.setVolume(i, v) }
                earlyPans.forEach { (i, v) -> l.setPan(i, v) }
                earlyFx.forEach { (i, f) -> l.setFx(i, f.first, f.second) }
                earlyOffsets.forEach { (i, ms) -> l.setOffset(i, ms) }
                earlyLoop?.let { l.setLoop(it.first, it.second) }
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

    fun setPan(index: Int, pan: Float) {
        synchronized(lock) {
            earlyPans[index] = pan
            loop?.setPan(index, pan)
        }
    }

    fun setFx(index: Int, fx: TrackFx, bleed: BleedCurve?) {
        synchronized(lock) {
            earlyFx[index] = fx to bleed
            loop?.setFx(index, fx, bleed)
        }
    }

    fun level(index: Int, input: Boolean): Float = synchronized(lock) { loop }?.level(index, input) ?: 0f

    fun setOffset(index: Int, ms: Long) {
        synchronized(lock) {
            earlyOffsets[index] = ms
            loop
        }?.setOffset(index, ms)
    }

    fun setLoop(startMs: Long, endMs: Long) {
        synchronized(lock) {
            earlyLoop = startMs to endMs
            loop
        }?.setLoop(startMs, endMs)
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
            earlyPans.clear()
            earlyFx.clear()
            earlyOffsets.clear()
            earlyLoop = null
        }
    }
}
