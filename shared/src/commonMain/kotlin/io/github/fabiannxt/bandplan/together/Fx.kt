package io.github.fabiannxt.bandplan.together

import io.github.fabiannxt.bandplan.data.CompFx
import io.github.fabiannxt.bandplan.data.EqFx
import io.github.fabiannxt.bandplan.data.GateFx
import io.github.fabiannxt.bandplan.data.LowCutFx
import io.github.fabiannxt.bandplan.data.TrackFx
import io.github.fabiannxt.bandplan.ui.MIX_RATE
import io.github.fabiannxt.bandplan.ui.PcmSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Klang-Werkzeuge des Mischpults: rechnen beim Abspielen und beim „Mix speichern“ genau gleich.
 * Reihenfolge: Tiefen-Filter → Übersprechen → Hintergrund → Klangregler → Gleichmäßiger.
 */

internal fun db(v: Float): Float = 20 * log10(max(v, 1e-6f))
internal fun undb(d: Float): Float = 10f.pow(d / 20)

/** Einfaches Filter zweiter Ordnung für beide Seiten (Formeln: R. Bristow-Johnson) */
internal class Biquad {
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f; private var a1 = 0f; private var a2 = 0f
    private var l1 = 0f; private var l2 = 0f; private var r1 = 0f; private var r2 = 0f

    fun reset() { l1 = 0f; l2 = 0f; r1 = 0f; r2 = 0f }

    private fun set(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
        this.b0 = (b0 / a0).toFloat(); this.b1 = (b1 / a0).toFloat(); this.b2 = (b2 / a0).toFloat()
        this.a1 = (a1 / a0).toFloat(); this.a2 = (a2 / a0).toFloat()
    }

    fun highPass(hz: Double, q: Double) {
        val w = 2 * PI * hz / MIX_RATE; val c = cos(w); val a = sin(w) / (2 * q)
        set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + a, -2 * c, 1 - a)
    }

    fun bandPass(hz: Double, q: Double) {
        val w = 2 * PI * hz / MIX_RATE; val a = sin(w) / (2 * q)
        set(a, 0.0, -a, 1 + a, -2 * cos(w), 1 - a)
    }

    /** Glocke um eine Frequenz; [c] = cos(w), [al] = sin(w)/(2q) vorberechnet, weil sie sich laufend ändert */
    fun peak(c: Double, al: Double, gainDb: Double) {
        val g = 10.0.pow(gainDb / 40)
        set(1 + al * g, -2 * c, 1 - al * g, 1 + al / g, -2 * c, 1 - al / g)
    }

    fun shelf(hz: Double, gainDb: Double, high: Boolean) {
        val g = 10.0.pow(gainDb / 40)
        val w = 2 * PI * hz / MIX_RATE; val c = cos(w) * if (high) -1 else 1
        val s = 2 * sqrt(g) * sin(w) / 2 * sqrt(2.0)
        val sign = if (high) -1 else 1
        set(
            g * ((g + 1) - (g - 1) * c + s), sign * 2 * g * ((g - 1) - (g + 1) * c), g * ((g + 1) - (g - 1) * c - s),
            (g + 1) + (g - 1) * c + s, sign * -2 * ((g - 1) + (g + 1) * c), (g + 1) + (g - 1) * c - s,
        )
    }

    /** [buf] = links, rechts, links …; Frames [from] bis [to] */
    fun run(buf: FloatArray, from: Int, to: Int) {
        for (i in from until to) {
            val x = buf[i * 2]
            val y = b0 * x + l1
            l1 = b1 * x - a1 * y + l2
            l2 = b2 * x - a2 * y
            buf[i * 2] = y
            val u = buf[i * 2 + 1]
            val v = b0 * u + r1
            r1 = b1 * u - a1 * v + r2
            r2 = b2 * u - a2 * v
            buf[i * 2 + 1] = v
        }
    }

    fun one(x: Float): Float {
        val y = b0 * x + l1
        l1 = b1 * x - a1 * y + l2
        l2 = b2 * x - a2 * y
        return y
    }
}

/** Rechnet die Werkzeuge einer Spur. Nur aus dem Mischfaden benutzen. Werte: −1..1 */
class FxChain {
    private var fx = TrackFx()
    private var curve: BleedCurve? = null
    private val cut1 = Biquad(); private val cut2 = Biquad()
    private val low = Biquad(); private val mid = Biquad(); private val high = Biquad()
    private val bands = Array(Bleed.BANDS.size) { Biquad() }
    /** Hintergrund: geglätteter Pegel, Rest der Haltezeit, momentane Verstärkung */
    private var gateLevel = 0f; private var hold = 0; private var gateGain = 1f; private var gateOpen = false
    private var compLevel = -90f; private var compGain = 1f

    /** Lautester Wert vor „Hintergrund absenken“ im letzten Stück */
    var input = 0f
        private set

    val busy: Boolean get() = fx.active > 0

    fun set(next: TrackFx, bleed: BleedCurve?) {
        curve = bleed
        if (next == fx) return
        val old = fx
        fx = next
        if (next.lowCut != old.lowCut) {
            // Zusammen 24 dB je Oktave
            cut1.highPass(next.lowCut.hz.toDouble(), 0.541)
            cut2.highPass(next.lowCut.hz.toDouble(), 1.307)
        }
        if (next.eq != old.eq) {
            low.shelf(LOW_HZ, next.eq.low.toDouble(), high = false)
            val w = 2 * PI * MID_HZ / MIX_RATE
            mid.peak(cos(w), sin(w) / (2 * 0.7), next.eq.mid.toDouble())
            high.shelf(HIGH_HZ, next.eq.high.toDouble(), high = true)
        }
    }

    fun reset() {
        listOf(cut1, cut2, low, mid, high).forEach { it.reset() }
        bands.forEach { it.reset() }
        gateLevel = 0f; hold = 0; gateGain = 1f; gateOpen = false
        compLevel = -90f; compGain = 1f
    }

    /** [atMs] = Stelle in der Aufnahme (ohne Versatz) */
    fun process(buf: FloatArray, frames: Int, atMs: Double) {
        if (fx.lowCut.on) {
            cut1.run(buf, 0, frames)
            cut2.run(buf, 0, frames)
        }
        val c = curve
        if (fx.bleed.on && c != null) c.apply(bands, buf, frames, atMs, fx.bleed.amount)
        var top = 0f
        for (i in 0 until frames * 2) top = max(top, abs(buf[i]))
        input = top
        if (fx.gate.on) gate(buf, frames, fx.gate)
        if (fx.eq.on) {
            low.run(buf, 0, frames)
            mid.run(buf, 0, frames)
            high.run(buf, 0, frames)
        }
        if (fx.comp.on) compress(buf, frames, fx.comp)
    }

    private fun gate(buf: FloatArray, n: Int, g: GateFx) {
        val open = undb(g.limit)
        // Erst 4 dB tiefer wieder zu: kein Flattern an der Grenze
        val close = open * 0.63f
        val closed = undb(-g.cut)
        for (i in 0 until n) {
            val v = max(abs(buf[i * 2]), abs(buf[i * 2 + 1]))
            gateLevel = if (v > gateLevel) v else gateLevel * FALL
            if (gateLevel > open) { gateOpen = true; hold = HOLD } else if (gateLevel < close) { if (hold > 0) hold-- else gateOpen = false }
            val want = if (gateOpen) 1f else closed
            gateGain += (want - gateGain) * if (want > gateGain) GATE_UP else GATE_DOWN
            buf[i * 2] *= gateGain
            buf[i * 2 + 1] *= gateGain
        }
    }

    private fun compress(buf: FloatArray, n: Int, c: CompFx) {
        val back = undb(makeup(c))
        var i = 0
        while (i < n) {
            val to = min(n, i + 16)
            var v = 0f
            for (k in i * 2 until to * 2) v = max(v, abs(buf[k]))
            // Nicht tiefer als nötig absinken: greift beim nächsten Einsatz schneller
            val d = max(db(v), c.limit - 12)
            compLevel += (d - compLevel) * if (d > compLevel) COMP_UP else COMP_DOWN
            // Weicher Übergang 3 dB um die Grenze
            val over = compLevel - c.limit
            val part = if (over <= -3) 0f else if (over >= 3) over else (over + 3) * (over + 3) / 12
            val target = undb(-part * (1 - 1 / c.ratio)) * back
            val step = (target - compGain) / (to - i)
            for (k in i until to) {
                compGain += step
                buf[k * 2] *= compGain
                buf[k * 2 + 1] *= compGain
            }
            i = to
        }
    }

    companion object {
        const val LOW_HZ = 150.0
        const val MID_HZ = 1_000.0
        const val HIGH_HZ = 5_000.0
        private fun coef(ms: Double, perSecond: Double = MIX_RATE.toDouble()) = (1 - exp(-1000 / (ms * perSecond))).toFloat()
        private val FALL = 1 - coef(25.0)
        private const val HOLD = MIX_RATE * 12 / 100
        private val GATE_UP = coef(2.0)
        private val GATE_DOWN = coef(90.0)
        private val COMP_UP = coef(6.0, MIX_RATE / 16.0)
        private val COMP_DOWN = coef(160.0, MIX_RATE / 16.0)

        /** Was der Gleichmäßiger leiser macht, hebt er zur Hälfte insgesamt wieder an */
        fun makeup(c: CompFx): Float = -c.limit * (1 - 1 / c.ratio) * 0.5f

        /** Wie viel lauter die Werkzeuge höchstens machen (für „Mix speichern“) */
        fun maxBoost(fx: TrackFx): Float = undb(
            (if (fx.eq.on) max(0f, max(fx.eq.low, max(fx.eq.mid, fx.eq.high))) + 3 else 0f) + if (fx.comp.on) makeup(fx.comp) else 0f,
        )
    }
}

/** Übersprechen einer Spur: wie weit jeder Tonbereich zu jeder Zeit leiser werden soll (dB, ≤ 0). */
class BleedCurve(internal val gains: FloatArray) {
    private val frames = gains.size / Bleed.BANDS.size

    internal fun apply(filters: Array<Biquad>, buf: FloatArray, n: Int, atMs: Double, amount: Float) {
        if (frames == 0) return
        val count = Bleed.BANDS.size
        var i = 0
        while (i < n) {
            val to = min(n, i + 441)
            val pos = ((atMs + i * 1000.0 / MIX_RATE) / Bleed.STEP_MS - 0.5).coerceIn(0.0, frames - 1.0)
            val k = pos.toInt()
            val f = (pos - k).toFloat()
            for (b in 0 until count) {
                val u = gains[k * count + b]
                val v = gains[min(frames - 1, k + 1) * count + b]
                val g = ((u + (v - u) * f) * amount).toDouble()
                // Oberster Bereich: alles darüber gleich mit (Becken)
                if (b == count - 1) filters[b].shelf(Bleed.TOP_HZ, g, high = true) else filters[b].peak(Bleed.COS[b], Bleed.ALPHA[b], g)
                filters[b].run(buf, i, to)
            }
            i = to
        }
    }
}

/**
 * Übersprechen erkennen: Alle Spuren werden in Tonbereiche zerlegt. Spielt ein anderes Instrument laut und ist
 * derselbe Bereich hier immer mindestens in einem festen Verhältnis zu hören, ist dieser Anteil Übersprechen.
 */
object Bleed {
    const val STEP_MS = 40
    internal val BANDS = doubleArrayOf(90.0, 200.0, 450.0, 1_000.0, 2_200.0, 4_800.0, 10_000.0)
    private const val Q = 0.9
    internal val COS = DoubleArray(BANDS.size) { cos(2 * PI * BANDS[it] / MIX_RATE) }
    internal val ALPHA = DoubleArray(BANDS.size) { sin(2 * PI * BANDS[it] / MIX_RATE) / (2 * Q) }
    internal const val TOP_HZ = 7_500.0
    private const val FLOOR = -24f

    /** Lautstärke je Zeitschritt und Tonbereich */
    fun measure(s: PcmSource): FloatArray {
        val count = BANDS.size
        val step = MIX_RATE * STEP_MS / 1000
        val filters = Array(count) { b -> Biquad().apply { if (b == count - 1) highPass(TOP_HZ, 0.7) else bandPass(BANDS[b], Q) } }
        val buf = ShortArray(step * 2)
        var out = FloatArray(count * 1024)
        var used = 0
        s.seek(0)
        while (true) {
            var got = 0
            // Volle Schritte lesen, damit die Zeitachse stimmt
            val part = ShortArray(step * 2)
            while (got < step) {
                val r = s.read(buf, step - got)
                if (r <= 0) break
                buf.copyInto(part, got * 2, 0, r * 2)
                got += r
            }
            if (got == 0) break
            if (used + count > out.size) out = out.copyOf(out.size * 2)
            for (b in 0 until count) {
                var e = 0f
                for (i in 0 until got) {
                    val v = filters[b].one((part[i * 2] + part[i * 2 + 1]) / 65_536f)
                    e += v * v
                }
                out[used + b] = e / step
            }
            used += count
        }
        return out.copyOf(used)
    }

    /** [energy] je Spur aus [measure], [offsetMs] = Versatz je Spur */
    fun curves(energy: List<FloatArray>, offsetMs: List<Long>): List<BleedCurve> {
        val count = BANDS.size
        val n = energy.size
        // Zeitschritte je Spur auf der gemeinsamen Achse
        val shift = offsetMs.map { (it / STEP_MS).toInt() }
        fun at(t: Int, k: Int, b: Int): Float {
            val i = (k - shift[t]) * count + b
            return if (i in energy[t].indices) energy[t][i] else 0f
        }
        val total = (0 until n).maxOfOrNull { energy[it].size / count + shift[it] } ?: 0
        /** Wie stark Spur j im Bereich b mindestens in Spur i steckt */
        val couple = Array(n) { Array(n) { FloatArray(count) } }
        for (j in 0 until n) for (b in 0 until count) {
            val sorted = FloatArray(energy[j].size / count) { energy[j][it * count + b] }.also { it.sort() }
            if (sorted.size < 50) continue
            val loud = max(1e-9f, sorted[sorted.size * 6 / 10])
            for (i in 0 until n) if (i != j) {
                val ratio = ArrayList<Float>()
                for (k in 0 until total) {
                    val e = at(j, k, b)
                    if (e >= loud && k - shift[i] in 0 until energy[i].size / count) ratio += at(i, k, b) / e
                }
                if (ratio.size >= 25) couple[i][j][b] = ratio.sorted()[ratio.size / 14]
            }
        }
        /**
         * Hören zwei Geräte in fast allen Tonbereichen immer dasselbe (z. B. eine Stimme), ist es kein Übersprechen: Das
         * Verhältnis ist dann in beide Richtungen fest, das Produkt also nahe 1.
         */
        fun sameSource(i: Int, j: Int) = (0 until count).count { b -> couple[i][j][b] * couple[j][i][b] > 0.3f } >= count - 2
        return (0 until n).map { i ->
            val frames = energy[i].size / count
            val raw = FloatArray(frames * count)
            val others = (0 until n).filter { it != i && !sameSource(i, it) }
            for (b in 0 until count) for (f in 0 until frames) {
                val own = energy[i][f * count + b]
                var foreign = 0f
                for (j in others) {
                    val c = couple[i][j][b]
                    if (c < 0.4f) foreign += c * at(j, f + shift[i], b)
                }
                val rest = if (own <= 1e-10f) 1f else 1 - 2.4f * foreign / own
                raw[f * count + b] = if (rest <= 0.004f) FLOOR else max(FLOOR, 10 * log10(rest))
            }
            // Vor jedem Einsatz rechtzeitig aufmachen, danach langsam zu
            val out = FloatArray(raw.size)
            for (b in 0 until count) {
                var last = 0f
                for (f in 0 until frames) {
                    var v = raw[f * count + b]
                    if (f > 0) v = max(v, raw[(f - 1) * count + b])
                    if (f < frames - 1) v = max(v, raw[(f + 1) * count + b])
                    last = if (v > last) v else last + (v - last) * 0.45f
                    out[f * count + b] = last
                }
            }
            BleedCurve(out)
        }
    }

    /** Aus Dateien (im Hintergrund, dauert einige Sekunden); null = nicht möglich */
    fun of(paths: List<String>, offsetMs: List<Long>): List<BleedCurve>? {
        if (paths.size < 2) return null
        val energy = paths.map { p ->
            val s = TogetherDevice.openPcm(p) ?: return null
            try { measure(s) } finally { s.close() }
        }
        return curves(energy, offsetMs)
    }
}

/** Sinnvolle Startwerte, passend zu Instrument und Lautstärke der Aufnahme. */
object FxAdvice {
    /**
     * Grenze für „Hintergrund absenken“ aus dem Lautstärkeverlauf (Wurzel-Skala, je 100 ms): zwischen Pausen und
     * leisem Spiel. null = zwischen beidem ist kaum Unterschied, dann schadet es eher.
     */
    fun gateLimit(env: FloatArray?): Float? {
        val loud = db(AutoMix.loudness(env) ?: return null)
        val sorted = env!!.sorted()
        val quiet = db(sorted[sorted.size / 8].let { it * it })
        if (loud - quiet < 12) return null
        return kotlin.math.round(min(max(quiet, -62f) + 6, loud - 14)).coerceIn(-70f, -15f)
    }

    fun forTrack(name: String, env: FloatArray?): TrackFx {
        val loud = db(AutoMix.loudness(env) ?: 0.2f)
        val gate = gateLimit(env)?.let { GateFx(on = true, limit = it) } ?: GateFx()
        fun comp(ratio: Float) = CompFx(on = true, limit = kotlin.math.round(loud - 6).coerceIn(-40f, -4f), ratio = ratio)
        return when (AutoMix.kind(name)) {
            AutoMix.Kind.VOICE -> TrackFx(LowCutFx(true, 110f), gate, eq = EqFx(true, -2f, 1f, 3f), comp = comp(3f))
            AutoMix.Kind.DRUMS -> TrackFx(eq = EqFx(true, 2f, -2f, 2f), comp = comp(2f))
            AutoMix.Kind.BASS -> TrackFx(LowCutFx(true, 35f), gate, eq = EqFx(true, 2f, 0f, -2f), comp = comp(4f))
            AutoMix.Kind.OTHER -> TrackFx(LowCutFx(true, 90f), gate, eq = EqFx(true, -1f, 0f, 2f))
        }
    }

    fun nameOf(track: String): String = when (AutoMix.kind(track)) {
        AutoMix.Kind.VOICE -> "Gesang"
        AutoMix.Kind.DRUMS -> "Schlagzeug"
        AutoMix.Kind.BASS -> "Bass"
        AutoMix.Kind.OTHER -> "Instrumente"
    }
}
