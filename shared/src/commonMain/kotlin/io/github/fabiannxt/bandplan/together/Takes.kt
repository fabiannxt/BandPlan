package io.github.fabiannxt.bandplan.together

import io.github.fabiannxt.bandplan.data.LocalFiles
import io.github.fabiannxt.bandplan.data.nowMs
import io.github.fabiannxt.bandplan.data.readText
import io.github.fabiannxt.bandplan.data.writeText
import io.github.fabiannxt.bandplan.ui.MIX_RATE
import io.github.fabiannxt.bandplan.ui.PcmMixLoop
import io.github.fabiannxt.bandplan.ui.PcmSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Lage einer Aufnahme in der Zeit des Geräts, das die Sitzung leitet. */
@Serializable
data class TrackMeta(
    val frames: Long,
    /** Zeit des ersten Frames in ns (Uhr des leitenden Geräts) */
    val startNs: Long,
    /** Wie viel langsamer (+) oder schneller (−) die Aufnahme lief als 44,1 kHz */
    val drift: Double = 0.0,
    /** So weit kann [startNs] danebenliegen (Sekunden) */
    val tolerance: Double = 30.0,
)

/** Spur eines Mitglieds in einer gemeinsamen Aufnahme. */
@Serializable
data class TakePart(
    val memberId: String,
    val name: String,
    val icon: String,
    val label: String,
    /** Angekommene Aufnahme (Dateiname im Ordner), "" = fehlt noch */
    val raw: String = "",
    val meta: TrackMeta? = null,
    /** Fertig ausgerichtete Spur (Dateiname im Ordner), "" = noch nicht */
    val ready: String = "",
    val trust: Trust? = null,
    /** Kurzer Ausschnitt der Originalaufnahme (nur bis zum Ausrichten), siehe [Probe] */
    val probe: Probe? = null,
    /** Messwerte vom Ausrichten, für die Fehlersuche */
    val detail: String = "",
) {
    val title: String get() = if (name.isBlank() || label.contains(name)) label else "$label ($name)"
}

/**
 * Beim Umwandeln in M4A rutscht der Ton je nach Handy um einige Hundertstelsekunden. Jede Spur bringt deshalb zwei
 * Sekunden der Originalaufnahme mit: Wo sie in der umgewandelten Datei wieder auftauchen, zeigt die Verschiebung genau.
 */
@Serializable
data class Probe(
    /** Stelle in der Originalaufnahme (Werte mit [Align.RATE]) */
    val at: Long,
    /** 16 Bit, Base64 */
    val data: String,
) {
    fun samples(): FloatArray {
        val b = io.github.fabiannxt.bandplan.data.Crypto.unb64(data)
        return FloatArray(b.size / 2) { ((b[it * 2 + 1].toInt() shl 8) or (b[it * 2].toInt() and 0xff)) / 32768f }
    }

    companion object {
        private const val SIZE = Align.RATE * 2

        /** Die lauteste Stelle nehmen */
        fun of(m: Mono): Probe? {
            if (m.size < SIZE) return null
            val buf = FloatArray(SIZE)
            var best = 0L
            var loud = -1.0
            val step = max(SIZE.toLong(), m.size / 200)
            var at = 0L
            while (at + SIZE <= m.size) {
                m.read(at, buf)
                val e = buf.sumOf { (it * it).toDouble() }
                if (e > loud) { loud = e; best = at }
                at += step
            }
            m.read(best, buf)
            val b = ByteArray(SIZE * 2)
            for (i in buf.indices) {
                val v = (buf[i] * 32767).toInt()
                b[i * 2] = v.toByte()
                b[i * 2 + 1] = (v shr 8).toByte()
            }
            return Probe(best, io.github.fabiannxt.bandplan.data.Crypto.b64(b))
        }
    }
}

/** „Gute Stelle!“ während der Aufnahme */
@Serializable
data class TakeMark(val sec: Double, val by: String, val name: String)

/** Vorgeschlagener oder geänderter Ausschnitt (Sekunden) */
@Serializable
data class Cut(val from: Double, val to: Double, val title: String = "")

/** Eine gemeinsame Aufnahme. Liegt nur auf diesem Gerät, bis sie behalten wird. */
@Serializable
data class Take(
    val id: String,
    val bandId: String,
    val title: String,
    val created: Long,
    /** Name der Person, die die Sitzung leitet; ich selbst: [mine] = true */
    val hostName: String = "",
    val mine: Boolean = true,
    val parts: List<TakePart> = emptyList(),
    val marks: List<TakeMark> = emptyList(),
    /** Zeit des Startknopfs (ns, Uhr des leitenden Geräts) */
    val pressNs: Long = 0,
    val stopNs: Long = 0,
    /** Sekunden Vorlauf vor dem Startknopf, die in den fertigen Spuren stecken */
    val lead: Double = 0.0,
    val lengthSec: Double = 0.0,
    val bpm: Double = 0.0,
    /** Ganze Probe: Ausschnitte statt eines Songs */
    val rehearsal: Boolean = false,
    val cuts: List<Cut> = emptyList(),
    val star: Boolean = false,
    /** Im Papierkorb seit; 0 = nein */
    val trashed: Long = 0,
    /** Behalten als (Songidee oder Demo) */
    val keptAs: List<String> = emptyList(),
    /** Fertig ausgerichtet */
    val done: Boolean = false,
    val problem: String = "",
    /** Nur beim Mitspielen: beim leitenden Gerät angekommen (Zeitpunkt) */
    val delivered: Long = 0,
) {
    val missing: List<TakePart> get() = parts.filter { it.raw.isEmpty() && it.ready.isEmpty() }
}

/** Ordner mit den Aufnahmen auf diesem Gerät. */
class TakeStore(private val base: String) {
    private val json = Json { ignoreUnknownKeys = true }

    fun dir(id: String) = "$base/$id"
    fun file(id: String, name: String) = "${dir(id)}/$name"

    fun load(): List<Take> = TogetherDevice.folders(base).mapNotNull { id ->
        LocalFiles.readText(file(id, FILE))?.let { runCatching { json.decodeFromString<Take>(it) }.getOrNull() }
    }.sortedByDescending { it.created }

    fun save(t: Take) {
        LocalFiles.mkdirs(dir(t.id))
        LocalFiles.writeText(file(t.id, FILE), json.encodeToString(Take.serializer(), t))
    }

    fun delete(id: String) = TogetherDevice.deleteTree(dir(id))

    fun bytes(id: String): Long = LocalFiles.list(dir(id)).keys.sumOf { LocalFiles.length(file(id, it)) }

    /** Papierkorb nach 30 Tagen leeren, abgegebene eigene Spuren nach 7 Tagen löschen. */
    fun expired(t: Take, now: Long = nowMs()): Boolean =
        (t.trashed > 0 && now - t.trashed > TRASH_DAYS * DAY) || (!t.mine && t.delivered > 0 && now - t.delivered > 7 * DAY)

    companion object {
        private const val FILE = "aufnahme.json"
        private const val DAY = 24 * 60 * 60 * 1000L
        const val TRASH_DAYS = 30
    }
}

/** Rohdaten-Datei (Mono) zum Vergleichen: vier Werte werden zu einem. */
class FileMono(private val file: PcmFile) : Mono {
    private var tmp = ShortArray(0)
    override val size: Long get() = file.size / STEP
    override fun read(from: Long, buf: FloatArray) {
        buf.fill(0f)
        val first = max(0, from)
        val skip = (first - from).toInt()
        if (skip >= buf.size) return
        val want = (buf.size - skip) * STEP
        if (tmp.size < want) tmp = ShortArray(want)
        val got = file.read(first * STEP, tmp, want)
        for (i in 0 until got / STEP) {
            val k = i * STEP
            buf[skip + i] = (tmp[k] + tmp[k + 1] + tmp[k + 2] + tmp[k + 3]) / (STEP * 32768f)
        }
    }

    private companion object { const val STEP = MIX_RATE / Align.RATE }
}

/** Rechnen mit Tondateien: entschlüsseln, geradeziehen, schneiden, mischen. */
class Render(private val dir: String) {
    /**
     * Beim Umwandeln in M4A rutscht der Ton je nach Gerät etwas nach hinten (Einschwingen). Einmal mit einem
     * Testgeräusch messen und bei jeder Spur ausgleichen, sonst lägen Spuren verschiedener Wege versetzt.
     */
    private val lag: Int by lazy { measureLag() }

    private fun measureLag(): Int = runCatching {
        val n = MIX_RATE
        val rnd = kotlin.random.Random(7)
        val noise = ShortArray(n) { i -> if (i in 8_000 until 30_000) rnd.nextInt(-9_000, 9_000).toShort() else 0 }
        val pcm = "$dir/messen.pcm"
        val m4a = "$dir/messen.m4a"
        LocalFiles.delete(pcm)
        PcmFile(pcm).apply { append(noise, n); close() }
        val ok = TogetherDevice.encode(pcm, 1, m4a, 144_000)
        val back = FloatArray(n)
        if (ok) TogetherDevice.openPcm(m4a)?.let { s ->
            s.seek(0)
            pull(s, n) { buf, at, got -> for (i in 0 until got) back[at + i] = buf[i * 2] / 32768f }
            s.close()
        }
        LocalFiles.delete(pcm)
        LocalFiles.delete(m4a)
        if (!ok) return@runCatching 0
        val c = Align.correlate(back, FloatArray(n) { noise[it] / 32768f }, 1 shl 17, whiten = 0.5)
        val best = (0 until 6_000).maxBy { c[it] }
        best
    }.getOrDefault(0)

    /** Bis zu [frames] Frames (Stereo) lesen; bricht am Ende ab */
    private inline fun pull(s: PcmSource, frames: Int, use: (ShortArray, Int, Int) -> Unit) {
        val buf = ShortArray(CHUNK * 2)
        var at = 0
        while (at < frames) {
            val got = s.read(buf, min(CHUNK, frames - at))
            if (got <= 0) break
            use(buf, at, got)
            at += got
        }
    }

    /** Tondatei → Rohdaten (Mono) */
    fun decode(path: String, out: String): Boolean {
        val s = TogetherDevice.openPcm(path) ?: return false
        LocalFiles.delete(out)
        val f = PcmFile(out)
        try {
            s.seek(0)
            val mono = ShortArray(CHUNK)
            pull(s, Int.MAX_VALUE) { buf, _, got ->
                for (i in 0 until got) mono[i] = ((buf[i * 2] + buf[i * 2 + 1]) / 2).toShort()
                f.append(mono, got)
            }
            return f.size > 0
        } finally {
            f.close()
            s.close()
        }
    }

    /**
     * Rohdaten einer Spur auf die gemeinsame Zeitachse legen ([from]–[to] in Sekunden) und als M4A schreiben.
     * Versatz und Drift stecken danach fest in der Datei: Alle Spuren passen ohne weiteres Zutun zusammen.
     */
    fun straighten(pcm: String, place: Placement, from: Double, to: Double, out: String): Boolean {
        val src = PcmFile(pcm)
        val tmp = "$out.pcm"
        LocalFiles.delete(tmp)
        val dst = PcmFile(tmp)
        try {
            val total = ((to - from) * MIX_RATE).toLong()
            val step = 1 / (1 + place.drift)
            val first = place.toTrack(from) * MIX_RATE + lag * step
            var done = 0L
            val buf = ShortArray(CHUNK)
            val win = ShortArray(CHUNK + 200 + TAPS)
            while (done < total) {
                val n = min(CHUNK.toLong(), total - done).toInt()
                val pos = first + done * step
                val base = kotlin.math.floor(pos).toLong() - TAPS / 2
                val need = win.size
                win.fill(0)
                val skip = max(0L, -base)
                if (skip < need) {
                    val part = ShortArray(need - skip.toInt())
                    val got = src.read(base + skip, part, part.size)
                    part.copyInto(win, skip.toInt(), 0, max(0, got))
                }
                for (i in 0 until n) buf[i] = Sinc.at(win, pos + i * step - base)
                dst.append(buf, n)
                done += n
            }
        } finally {
            src.close()
            dst.close()
        }
        return try { TogetherDevice.encode(tmp, 1, out, KEEP_BITRATE) } finally { LocalFiles.delete(tmp) }
    }

    /** Ausschnitt einer fertigen Spur als neue M4A */
    fun cut(path: String, fromSec: Double, toSec: Double, out: String): Boolean {
        val s = TogetherDevice.openPcm(path) ?: return false
        val tmp = "$out.pcm"
        LocalFiles.delete(tmp)
        val dst = PcmFile(tmp)
        try {
            // Auf ganze Millisekunden, damit alle Spuren an derselben Stelle beginnen
            val fromMs = (fromSec * 1000).toLong()
            val mono = ShortArray(CHUNK)
            var drop = lag
            s.seek(fromMs)
            pull(s, (((toSec * 1000).toLong() - fromMs) * MIX_RATE / 1000).toInt()) { buf, _, got ->
                var k = 0
                for (i in 0 until got) if (drop > 0) drop-- else mono[k++] = ((buf[i * 2] + buf[i * 2 + 1]) / 2).toShort()
                dst.append(mono, k)
            }
        } finally {
            s.close()
            dst.close()
        }
        return try { TogetherDevice.encode(tmp, 1, out, KEEP_BITRATE) } finally { LocalFiles.delete(tmp) }
    }

    /** Eine Spur im Mix: Datei, Versatz, Lautstärke (über 1 = verstärkt), Panning −1 (links) .. 1 (rechts) */
    class Voice(
        val path: String, val offsetMs: Long, val volume: Float, val pan: Float,
        val fx: io.github.fabiannxt.bandplan.data.TrackFx = io.github.fabiannxt.bandplan.data.TrackFx(),
        val bleed: BleedCurve? = null,
    )

    /** Fertiger Mix als eine Datei. Zu laute Stellen werden vorher erkannt und der ganze Mix leiser gemacht. */
    fun mixdown(voices: List<Voice>, out: String): Boolean {
        val sources = voices.map { v -> TogetherDevice.openPcm(v.path)?.let { io.github.fabiannxt.bandplan.ui.OffsetSource(it, v.offsetMs) } }
        if (sources.all { it == null }) return false
        val tmp = "$out.pcm"
        LocalFiles.delete(tmp)
        val dst = PcmFile(tmp)
        val chunk = PcmMixLoop.CHUNK
        val buf = ShortArray(chunk * 2)
        val acc = FloatArray(chunk * 2)
        val mix = ShortArray(chunk * 2)
        try {
            // Halb so laut rechnen: genug Luft nach oben, danach auf volle Lautstärke anheben
            // (bei verstärkten Spuren entsprechend weniger)
            val boost = max(1f, voices.maxOf { it.volume * FxChain.maxBoost(it.fx) })
            val chains = voices.map { v -> FxChain().apply { set(v.fx, v.bleed) } }
            val vols = FloatArray(voices.size) { voices[it].volume * 0.5f / boost }
            val pans = FloatArray(voices.size) { voices[it].pan }
            sources.forEach { it?.seek(0) }
            var peak = 1
            var pos = 0L
            while (true) {
                val got = PcmMixLoop.mixChunk(sources, vols, buf, acc, mix, chunk, pans, chains, pos)
                if (got <= 0) break
                pos += got
                for (i in 0 until got * 2) peak = max(peak, abs(mix[i].toInt()))
                dst.append(mix, got * 2)
            }
            val gain = min(4f * boost, 31_000f / peak)
            val loud = "$out.laut"
            LocalFiles.delete(loud)
            val f = PcmFile(loud)
            var at = 0L
            while (true) {
                val n = dst.read(at, buf, buf.size)
                if (n <= 0) break
                for (i in 0 until n) buf[i] = (buf[i] * gain).toInt().coerceIn(-32768, 32767).toShort()
                f.append(buf, n)
                at += n
            }
            f.close()
            return TogetherDevice.encode(loud, 2, out, 192_000).also { LocalFiles.delete(loud) }
        } finally {
            sources.forEach { runCatching { it?.close() } }
            dst.close()
            LocalFiles.delete(tmp)
        }
    }

    companion object {
        private const val CHUNK = 4096
        private const val TAPS = Sinc.TAPS
        /** Behaltene Spuren: rund 1 MB je Minute */
        const val KEEP_BITRATE = 144_000
        /** Unterwegs zwischen den Geräten: bessere Qualität, weil danach noch einmal umgewandelt wird */
        const val SEND_BITRATE = 256_000
    }
}

/** Werte zwischen zwei Abtastpunkten berechnen (gefensterter Sinc), ohne dass es dumpf klingt. */
internal object Sinc {
    const val TAPS = 16
    private const val PHASES = 512
    private val table = Array(PHASES + 1) { p ->
        val f = p / PHASES.toDouble()
        val w = DoubleArray(TAPS) { k ->
            val x = k - (TAPS / 2 - 1) - f
            val s = if (abs(x) < 1e-9) 1.0 else kotlin.math.sin(kotlin.math.PI * x) / (kotlin.math.PI * x)
            s * (0.5 + 0.5 * kotlin.math.cos(kotlin.math.PI * x / (TAPS / 2)))
        }
        val sum = w.sum()
        FloatArray(TAPS) { (w[it] / sum).toFloat() }
    }

    fun at(a: ShortArray, pos: Double): Short {
        val i = kotlin.math.floor(pos).toInt()
        val t = table[((pos - i) * PHASES).toInt()]
        val from = i - (TAPS / 2 - 1)
        var v = 0f
        for (k in 0 until TAPS) {
            val j = from + k
            if (j in a.indices) v += a[j] * t[k]
        }
        return v.toInt().coerceIn(-32768, 32767).toShort()
    }
}

/** Songs in einer langen Aufnahme finden: laute Abschnitte zwischen Pausen und Gesprächen. */
object SongFinder {
    private const val MIN_SONG = 45
    private const val MIN_GAP = 6

    /** [env] = Lautstärke (0..1, Wurzel-Skala) je 100 ms, höchster Wert aller Spuren */
    fun find(env: FloatArray): List<Cut> {
        val sec = env.size / 10
        if (sec < MIN_SONG) return listOf(Cut(0.0, env.size / 10.0))
        // Mittlere Lautstärke je Sekunde, über 5 s geglättet
        val raw = FloatArray(sec) { s -> var m = 0f; for (i in 0 until 10) m += env[s * 10 + i]; m / 10 }
        val smooth = FloatArray(sec) { s ->
            var m = 0f
            var n = 0
            for (k in max(0, s - 2)..min(sec - 1, s + 2)) { m += raw[k]; n++ }
            m / n
        }
        val sorted = smooth.sorted()
        val low = sorted[sec / 10]
        val high = sorted[sec * 8 / 10]
        // Durchgehend gleich laut: ein einziger Abschnitt
        if (high < low * 1.4f || high < 0.05f) return listOf(Cut(0.0, sec.toDouble()))
        val limit = low + (high - low) * 0.45f
        val out = ArrayList<IntArray>()
        for (s in 0 until sec) {
            if (smooth[s] < limit) continue
            val last = out.lastOrNull()
            if (last != null && s - last[1] <= MIN_GAP) last[1] = s else out += intArrayOf(s, s)
        }
        return out.filter { it[1] - it[0] >= MIN_SONG }
            .mapIndexed { i, r -> Cut(max(0, r[0] - 3).toDouble(), min(sec, r[1] + 5).toDouble(), "Song ${i + 1}") }
            .ifEmpty { listOf(Cut(0.0, sec.toDouble())) }
    }
}

/**
 * Auto-Mix: regelt nur die Verstärkung (gewünscht 28.12.2026), damit alle Spuren ähnlich laut sind, Gesang etwas
 * weiter vorn. Lautstärke-Regler und Panning bleiben, wie sie sind.
 */
object AutoMix {
    /** So weit darf die lauteste Stelle einer Spur ausgesteuert werden */
    private const val HEADROOM = 0.8f

    /** Mittlerer Pegel der lauten Stellen (oberes Viertel, Pausen zählen nicht), 0..1; null = unbekannt oder still */
    fun loudness(e: FloatArray?): Float? {
        val v = e?.filter { it >= 0.1f }?.sorted().orEmpty()
        return if (v.isEmpty()) null else v.drop(v.size * 3 / 4).average().toFloat().let { it * it }
    }

    /**
     * [env] = Lautstärkeverlauf je Spur (Wurzel-Skala, je 100 ms; null = unbekannt), [names] = Spurnamen,
     * Ergebnis = Verstärkung je Spur in ganzen dB (±[maxDb])
     */
    fun of(names: List<String>, env: List<FloatArray?>, maxDb: Float): List<Float> {
        val loud = env.map(::loudness)
        val want = loud.mapIndexed { i, l -> if (l == null || l <= 0f) null else kind(names[i]).weight / l }
        // Gemeinsam so laut wie möglich, ohne dass eine Spur übersteuert
        val scale = want.indices.mapNotNull { i ->
            val w = want[i] ?: return@mapNotNull null
            val top = env[i]!!.max().let { it * it }
            HEADROOM / (top * w)
        }.minOrNull() ?: return names.map { 0f }
        return want.map { w ->
            if (w == null) 0f else kotlin.math.round(20 * kotlin.math.log10(w * scale)).coerceIn(-maxDb, maxDb)
        }
    }

    internal enum class Kind(val weight: Float) { VOICE(1.25f), DRUMS(1.0f), BASS(1.0f), OTHER(0.8f) }

    internal fun kind(name: String): Kind {
        val n = name.lowercase()
        return when {
            listOf("gesang", "voc", "stimme", "sing", "voice").any { it in n } -> Kind.VOICE
            listOf("schlag", "drum", "cajon", "perc").any { it in n } -> Kind.DRUMS
            "bass" in n || "bäss" in n -> Kind.BASS
            else -> Kind.OTHER
        }
    }
}
