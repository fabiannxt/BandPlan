package io.github.fabiannxt.bandplan.together

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * „Zusammen aufnehmen“ (abgesprochen 28.12.2026): Spuren mehrerer Handys genau übereinanderlegen.
 *
 * Jedes Mikrofon hört auch die anderen Instrumente. An vielen Stellen im Song wird deshalb verglichen,
 * um wie viel derselbe Klang in zwei Aufnahmen versetzt ist. Weil Handy-Uhren leicht verschieden schnell
 * laufen, wird zusätzlich bestimmt, wie stark die Aufnahmen auseinanderdriften.
 */

/** Einkanal-Ton zum Vergleichen, bereits auf [Align.RATE] verkleinert. */
interface Mono {
    /** Anzahl Werte */
    val size: Long
    /** Werte ab [from] nach [buf]; außerhalb der Aufnahme Stille. */
    fun read(from: Long, buf: FloatArray)
}

class MonoArray(private val data: FloatArray) : Mono {
    override val size: Long get() = data.size.toLong()
    override fun read(from: Long, buf: FloatArray) {
        for (i in buf.indices) {
            val k = from + i
            buf[i] = if (k in 0 until size) data[k.toInt()] else 0f
        }
    }
}

/** Woher die Lage einer Spur bekannt ist. */
enum class Trust {
    /** Am Klang erkannt, eindeutig */
    SOUND,
    /** Klang nicht eindeutig, aber die Uhren der Handys waren gut abgeglichen */
    CLOCK,
    /** Nur ungefähr – bitte anhören */
    UNSURE,
}

/**
 * Lage einer Spur auf der gemeinsamen Zeitachse: Ihr Wert bei Sekunde t der Spur liegt bei
 * [startSec] + t · (1 + [drift]).
 */
data class Placement(val startSec: Double, val drift: Double, val trust: Trust, val score: Double = 0.0) {
    fun toShared(trackSec: Double) = startSec + trackSec * (1 + drift)
    fun toTrack(sharedSec: Double) = (sharedSec - startSec) / (1 + drift)
}

/** Was vor dem Vergleich schon bekannt ist (Uhrenvergleich); [toleranceSec] = so weit kann es danebenliegen. */
data class Prior(val startSec: Double, val drift: Double, val toleranceSec: Double)

object Align {
    /** Abtastrate zum Vergleichen (44 100 / 4) */
    const val RATE = 11_025

    /** Ungenauigkeit, ab der die Uhren allein nicht mehr reichen */
    private const val CLOCK_OK_SEC = 0.02
    /** Größte Drift zwischen zwei Geräten (Werte je Wert); übliche Handys: unter 0,00005 */
    private const val MAX_DRIFT = 0.00015
    /** Ab dieser Eindeutigkeit gilt der Klangvergleich */
    const val GOOD = 6.8
    private const val WINDOW = 1 shl 16

    /**
     * Alle Spuren gegen eine gemeinsame Zeitachse legen (Spur 0 beginnt bei 0). Ist eine Spur gegenüber der
     * ersten nicht eindeutig, wird sie mit den schon sicher liegenden verglichen.
     */
    fun all(tracks: List<Mono>, priors: List<Prior>, onStep: (Float) -> Unit = {}): List<Placement> {
        if (tracks.isEmpty()) return emptyList()
        val out = arrayOfNulls<Placement>(tracks.size)
        out[0] = Placement(0.0, 0.0, Trust.SOUND, Double.MAX_VALUE)
        fun rel(i: Int, ref: Int): Prior {
            // Vorwissen der Spur i, ausgedrückt in der Zeit der Spur ref
            val a = priors[ref]
            val b = priors[i]
            return Prior((b.startSec - a.startSec) / (1 + a.drift), (1 + b.drift) / (1 + a.drift) - 1, a.toleranceSec + b.toleranceSec)
        }
        val done = mutableListOf(0)
        val open = (1 until tracks.size).toMutableList()
        val tried = HashMap<Int, Placement>()
        var steps = 0
        val total = max(1, tracks.size * (tracks.size - 1) / 2)
        var next = 0
        while (next < done.size && open.isNotEmpty()) {
            val ref = done[next++]
            val refAt = out[ref]!!
            for (i in open.toList()) {
                val p = pair(tracks[ref], tracks[i], rel(i, ref))
                onStep(min(1f, ++steps / total.toFloat()))
                val shared = Placement(refAt.toShared(p.startSec), (1 + refAt.drift) * (1 + p.drift) - 1, p.trust, p.score)
                if (p.trust == Trust.SOUND) {
                    out[i] = shared
                    done += i
                    open -= i
                } else if (tried[i].let { it == null || it.score < p.score }) tried[i] = shared
            }
        }
        for (i in open) {
            // Kein Klangvergleich eindeutig: Uhren nehmen, wenn sie gut waren
            val prior = rel(i, 0)
            out[i] = if (prior.toleranceSec <= CLOCK_OK_SEC) Placement(prior.startSec, prior.drift, Trust.CLOCK)
            else tried[i]?.copy(trust = Trust.UNSURE) ?: Placement(prior.startSec, prior.drift, Trust.UNSURE)
        }
        onStep(1f)
        return out.map { it!! }
    }

    /**
     * Gegenprobe: um wie viele ms liegt [x] am Anfang, in der Mitte und am Ende neben [ref], wenn man [place] glaubt?
     * null = dort nicht eindeutig (z. B. Stille).
     */
    fun verify(ref: Mono, x: Mono, place: Placement): List<Double?> {
        val length = min(ref.size / RATE.toDouble(), place.toShared(x.size / RATE.toDouble()))
        val part = min(12.0, length / 3)
        if (part < 4) return emptyList()
        return listOf(0.0, (length - part) / 2, length - part).map { t ->
            val from = max(0.0, t)
            val at = place.toTrack(from)
            val p = fine(Slip(ref, (from * RATE).toLong(), (part * RATE).toLong()), Slip(x, (at * RATE).toLong(), (part * RATE).toLong()), Prior(0.0, 0.0, 0.08), judge = true)
            p?.takeIf { it.score >= GOOD }?.let { it.toShared(part / 2) * 1000 - part * 500 }
        }
    }

    /** Ausschnitt einer Aufnahme */
    private class Slip(private val of: Mono, private val from: Long, override val size: Long) : Mono {
        override fun read(from: Long, buf: FloatArray) = of.read(this.from + from, buf)
    }

    /** Wo steckt [probe] (kurzer Ausschnitt) in [m], höchstens [reach] Werte neben [expected]? Rückgabe = Abweichung */
    fun locate(m: Mono, probe: FloatArray, expected: Long, reach: Int): Double? {
        val a = FloatArray(probe.size + 2 * reach)
        m.read(expected - reach, a)
        val c = correlate(a, probe, pow2(a.size + probe.size), whiten = 0.5)
        var best = 0
        for (i in 0..2 * reach) if (c[i] > c[best]) best = i
        var other = 0f
        for (i in 0..2 * reach) if (abs(i - best) > RATE / 200) other = max(other, c[i])
        if (c[best] <= 0f || c[best] < other * 1.3f) return null
        return best - reach.toDouble()
    }

    /** Lage von [x] auf der Zeitachse von [ref]. */
    fun pair(ref: Mono, x: Mono, prior: Prior): Placement {
        val fallback = Placement(prior.startSec, prior.drift, if (prior.toleranceSec <= CLOCK_OK_SEC) Trust.CLOCK else Trust.UNSURE)
        var p = prior
        if (p.toleranceSec > 0.35) p = coarse(ref, x, p) ?: return fallback
        val r = fine(ref, x, p) ?: return fallback
        return if (r.score >= GOOD) r else fallback.copy(score = r.score)
    }

    // ───────── Grob: wo ungefähr? (bis ±30 s) ─────────

    private fun coarse(ref: Mono, x: Mono, prior: Prior): Prior? {
        // Lautstärke-Anschläge (100 Werte je Sekunde) über die ganze gemeinsame Länge vergleichen,
        // die besten Kandidaten dann am echten Klang prüfen
        val hop = RATE / 100
        val a = onsets(ref, hop)
        val b = onsets(x, hop)
        if (a.size < 200 || b.size < 200) return null
        val n = pow2(a.size + b.size)
        val c = correlate(a, b, n, whiten = 0.5)
        val center = (prior.startSec * 100).roundToInt()
        val reach = (prior.toleranceSec * 100).roundToInt() + 5
        val cand = ArrayList<Pair<Int, Float>>()
        for (lag in center - reach..center + reach) {
            // Mindestens 5 s Überlappung
            if (min(a.size, b.size + lag) - max(0, lag) < 500) continue
            cand += lag to at(c, lag)
        }
        val top = ArrayList<Int>()
        for ((lag, _) in cand.sortedByDescending { it.second }) {
            if (top.none { abs(it - lag) < 6 }) top += lag
            if (top.size >= 12) break
        }
        val best = top.mapNotNull { lag ->
            fine(ref, x, Prior(lag / 100.0, prior.drift, 0.04), maxWindows = 8)?.let { lag to it }
        }.maxByOrNull { it.second.score } ?: return null
        return Prior(best.first / 100.0, prior.drift, 0.06)
    }

    /** Anstieg der Lautstärke je [hop] Werte: macht Anschläge sichtbar, egal wie laut die Aufnahme ist. */
    private fun onsets(m: Mono, hop: Int): FloatArray {
        val n = (m.size / hop).toInt()
        val out = FloatArray(n)
        val buf = FloatArray(hop)
        var prev = 0f
        for (i in 0 until n) {
            m.read(i.toLong() * hop, buf)
            var e = 0f
            var last = 0f
            for (v in buf) {
                val d = v - last
                last = v
                e += d * d
            }
            val db = kotlin.math.ln(1e-7f + e / hop)
            out[i] = if (i == 0) 0f else max(0f, db - prev)
            prev = db
        }
        val mean = out.average().toFloat()
        for (i in out.indices) out[i] -= mean
        return out
    }

    // ───────── Fein: auf Bruchteile einer Millisekunde, mit Drift ─────────

    private class Slice(val atSec: Double, val lags: FloatArray)

    /**
     * Vergleicht viele Fenster. Jedes liefert eine Kurve „wie gut passt welcher Versatz“; gesucht wird die
     * Gerade (Versatz + Drift), auf der die Kurven zusammen am besten passen. So stören einzelne Stellen nicht,
     * an denen z. B. nur ein Instrument spielt.
     */
    private fun fine(ref: Mono, x: Mono, prior: Prior, maxWindows: Int = 0, judge: Boolean = false): Placement? {
        val refSec = ref.size / RATE.toDouble()
        val xSec = x.size / RATE.toDouble()
        val from = max(0.0, prior.startSec)
        val to = min(refSec, prior.startSec + xSec * (1 + prior.drift))
        val span = to - from
        if (span < 3) return null
        // Gegenprobe kurzer Stücke: ohne Drift
        val win = min(WINDOW, pow2((span * RATE).toInt()) / 2)
        val winSec = win / RATE.toDouble()
        val count = ((span / winSec) * 1.5).toInt().coerceIn(3, if (maxWindows > 0) maxWindows else if (span > 900) 60 else 32)
        val half = (span / 2)
        val mid = from + half
        // Mit gutem Uhrenabgleich ist auch die Drift schon ungefähr bekannt
        val maxDrift = if (prior.toleranceSec <= CLOCK_OK_SEC) min(MAX_DRIFT, 0.00002 + prior.toleranceSec * 2 / span) else if (judge) 0.00002 else MAX_DRIFT
        // Gesucht wird nur in der Nähe des Vorwissens, die Eindeutigkeit aber an einem breiteren Ausschnitt gemessen:
        // Bei genauem Uhrenabgleich wäre sonst kaum Vergleich da
        val near = ((prior.toleranceSec + 0.012) * RATE).toInt() + 2
        val reach = max(near, (0.08 * RATE).toInt()) + (maxDrift * half * RATE).toInt() + 2
        if (reach * 2 >= win) return null
        val a = FloatArray(win)
        val b = FloatArray(win)
        val slices = ArrayList<Slice>()
        for (k in 0 until count) {
            val t = from + (span - winSec) * (if (count == 1) 0.5 else k / (count - 1.0))
            val refAt = (t * RATE).toLong()
            val xAt = ((t - prior.startSec) / (1 + prior.drift) * RATE).toLong()
            ref.read(refAt, a)
            x.read(xAt, b)
            if (quiet(a) || quiet(b)) continue
            // Rest durch das Abrunden der Startwerte
            val rest = (t - prior.startSec) / (1 + prior.drift) * RATE - xAt - (t * RATE - refAt)
            val c = correlate(a, b, win * 2, whiten = 0.85)
            val lags = FloatArray(reach * 2 + 1) { at(c, it - reach) }
            normalize(lags)
            slices += Slice(t + winSec / 2 - mid, shift(lags, rest))
        }
        if (slices.size < 2) return null
        // Drift durchprobieren; Schritt = ein Wert am Rand der Aufnahme
        val driftStep = 1.0 / RATE / max(half, 1.0)
        val steps = (maxDrift / driftStep).toInt().coerceIn(1, 4_000)
        var bestScore = -1f
        var bestLag = 0
        var bestDrift = 0.0
        val sum = FloatArray(reach * 2 + 1)
        val margin = (0.004 * RATE).toInt()
        var second: FloatArray? = null
        for (d in -steps..steps) {
            val drift = d * driftStep
            sum.fill(0f)
            for (s in slices) add(sum, s.lags, (drift * s.atSec * RATE).roundToInt())
            // Leicht glätten, dann den höchsten Punkt suchen
            for (i in reach - near..reach + near) {
                val v = sum[i - 1] * 0.5f + sum[i] + sum[i + 1] * 0.5f
                if (v > bestScore) {
                    bestScore = v
                    bestLag = i
                    bestDrift = drift
                    second = null
                }
            }
            if (second == null) second = sum.copyOf()
        }
        val s = second ?: return null
        val peak = refine(s, bestLag)
        // Eindeutigkeit: Höhe gegenüber dem Rauschen der übrigen Kurve
        val noise = noise(s, bestLag, margin)
        val score = if (noise <= 0f) 0.0 else (s[bestLag] / noise).toDouble()
        // Die Mitte zweier Spitzen nur glauben, wenn auch die Uhren eher dafür sprechen: Bei einer einzigen Schallquelle
        // (z. B. einer Stimme) ist die zweite Spitze sonst nur der Hall des Raums
        val center = twin(s, bestLag, noise)?.let { (peak + refine(s, it)) / 2 }
            ?.takeIf { prior.toleranceSec <= CLOCK_OK_SEC && abs(it - reach) + 0.002 * RATE < abs(peak - reach) } ?: peak
        val lagSec = (center - reach) / RATE
        // Versatz in der Mitte + Drift um die Mitte → Anfang der Spur auf der Achse von ref
        val drift = prior.drift + bestDrift
        val midX = (mid - prior.startSec) / (1 + prior.drift)
        val start = (mid + lagSec) - midX * (1 + drift)
        return Placement(start, drift, Trust.SOUND, score)
    }

    /**
     * Zwei Musiker, zwei Handys: A kommt bei B verspätet an und umgekehrt – das ergibt zwei Spitzen gleich weit
     * links und rechts der Wahrheit. Gibt es eine zweite, ähnlich hohe Spitze in Raumgröße (bis 30 ms), liegt die
     * echte Lage in der Mitte.
     */
    private fun twin(s: FloatArray, best: Int, noise: Float): Int? {
        val near = (0.0015 * RATE).toInt()
        val far = (0.030 * RATE).toInt()
        var hit = -1
        for (i in max(1, best - far)..min(s.size - 2, best + far)) {
            if (abs(i - best) < near || s[i] < s[i - 1] || s[i] < s[i + 1]) continue
            if (hit < 0 || s[i] > s[hit]) hit = i
        }
        return hit.takeIf { it >= 0 && s[it] > s[best] * 0.55f && s[it] > noise * GOOD }
    }

    private fun quiet(a: FloatArray): Boolean {
        var e = 0.0
        for (v in a) e += v * v
        return sqrt(e / a.size) < 0.0001
    }

    /** Auf den Rauschpegel des Fensters bezogen und nur Übereinstimmung (positiv): kein Fenster zählt übermäßig. */
    private fun normalize(c: FloatArray) {
        val rms = sqrt(c.sumOf { (it * it).toDouble() } / c.size).toFloat()
        if (rms <= 0f) return
        for (i in c.indices) c[i] = min(12f, max(0f, c[i] / rms))
    }

    /** Kurve um einen Bruchteil verschieben */
    private fun shift(c: FloatArray, by: Double): FloatArray {
        if (abs(by) < 1e-6) return c
        return FloatArray(c.size) { i ->
            val p = i - by
            val k = kotlin.math.floor(p).toInt()
            val f = (p - k).toFloat()
            val u = c.getOrElse(k) { 0f }
            val v = c.getOrElse(k + 1) { 0f }
            u + (v - u) * f
        }
    }

    private fun add(sum: FloatArray, c: FloatArray, by: Int) {
        val from = max(0, -by)
        val to = min(sum.size, c.size - by)
        for (i in from until to) sum[i] += c[i + by]
    }

    private fun noise(s: FloatArray, best: Int, margin: Int): Float {
        // Mittelwert und Streuung ohne die Umgebung der Spitze
        var n = 0
        var m = 0.0
        var q = 0.0
        for (i in s.indices) if (abs(i - best) > margin && s[i] > 0f) {
            n++
            m += s[i]
            q += s[i] * s[i]
        }
        if (n < 10) return 0f
        m /= n
        return (m + sqrt(max(0.0, q / n - m * m))).toFloat()
    }

    /** Spitze zwischen den Werten (Parabel) */
    private fun refine(s: FloatArray, i: Int): Double {
        if (i <= 0 || i >= s.size - 1) return i.toDouble()
        val l = s[i - 1]
        val r = s[i + 1]
        val d = l - 2 * s[i] + r
        return if (d >= 0f) i.toDouble() else i + (0.5 * (l - r) / d).coerceIn(-0.5, 0.5)
    }

    // ───────── Rechnen ─────────

    private fun pow2(n: Int): Int {
        var p = 1
        while (p < n) p *= 2
        return p
    }

    /** Wert für Versatz [lag] (negativ = am Ende des Felds) */
    private fun at(c: FloatArray, lag: Int): Float = c[if (lag < 0) lag + c.size else lag]

    /**
     * Kreuzkorrelation über [n] Werte: Ergebnis[lag] groß, wenn b um lag später liegt als a – also b[k] = a[k + lag].
     * [whiten] (0..1) gleicht laute Frequenzen aus, damit kein Brummen und kein Halleffekt die Spitze verbreitert.
     */
    internal fun correlate(a: FloatArray, b: FloatArray, n: Int, whiten: Double): FloatArray {
        // Beide echten Signale in einem Durchgang: a als Real-, b als Imaginärteil
        val re = FloatArray(n)
        val im = FloatArray(n)
        a.copyInto(re, 0, 0, min(a.size, n))
        b.copyInto(im, 0, 0, min(b.size, n))
        val fft = Fft.of(n)
        fft.run(re, im)
        val xr = FloatArray(n)
        val xi = FloatArray(n)
        val low = (n * 60L / RATE).toInt()
        val high = (n * 4_500L / RATE).toInt()
        val power = -whiten / 2
        val isAudio = whiten > 0.6
        for (k in 1 until n / 2) {
            if (isAudio && (k < low || k > high)) continue
            val j = n - k
            val ar = (re[k] + re[j]) / 2
            val ai = (im[k] - im[j]) / 2
            val br = (im[k] + im[j]) / 2
            val bi = (re[j] - re[k]) / 2
            // A · konj(B)
            val cr = ar * br + ai * bi
            val ci = ai * br - ar * bi
            val m = (cr * cr + ci * ci).toDouble()
            if (m <= 1e-24) continue
            val w = m.pow(power).toFloat()
            xr[k] = cr * w
            xi[k] = ci * w
            xr[j] = cr * w
            xi[j] = -ci * w
        }
        // Rücktransformation über die Hintransformation (Vorzeichen des Imaginärteils tauschen)
        for (k in 0 until n) xi[k] = -xi[k]
        fft.run(xr, xi)
        return xr
    }
}

/** Schnelle Fourier-Transformation (Länge = Zweierpotenz). */
internal class Fft private constructor(private val n: Int) {
    private val cosT = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }

    fun run(re: FloatArray, im: FloatArray) {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val r = re[i]; re[i] = re[j]; re[j] = r
                val m = im[i]; im[i] = im[j]; im[j] = m
            }
        }
        var len = 2
        while (len <= n) {
            val h = len / 2
            val step = n / len
            var i = 0
            while (i < n) {
                var t = 0
                for (k in i until i + h) {
                    val c = cosT[t]
                    val s = -sinT[t]
                    val xr = re[k + h] * c - im[k + h] * s
                    val xi = re[k + h] * s + im[k + h] * c
                    re[k + h] = re[k] - xr
                    im[k + h] = im[k] - xi
                    re[k] += xr
                    im[k] += xi
                    t += step
                }
                i += len
            }
            len *= 2
        }
    }

    companion object {
        /** Tabellen der zuletzt benutzten Länge weiterverwenden */
        @kotlin.concurrent.Volatile private var last: Fft? = null
        fun of(n: Int): Fft = last?.takeIf { it.n == n } ?: Fft(n).also { last = it }
    }
}
