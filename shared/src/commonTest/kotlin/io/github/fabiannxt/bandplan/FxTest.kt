package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.BleedFx
import io.github.fabiannxt.bandplan.data.CompFx
import io.github.fabiannxt.bandplan.data.EqFx
import io.github.fabiannxt.bandplan.data.GateFx
import io.github.fabiannxt.bandplan.data.LowCutFx
import io.github.fabiannxt.bandplan.data.TrackFx
import io.github.fabiannxt.bandplan.together.Bleed
import io.github.fabiannxt.bandplan.together.BleedCurve
import io.github.fabiannxt.bandplan.together.FxAdvice
import io.github.fabiannxt.bandplan.together.FxChain
import io.github.fabiannxt.bandplan.ui.PcmSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Klang-Werkzeuge des Mischpults mit künstlichen Tönen. */
class FxTest {
    private val fs = 44_100

    /** [sound] durch die Werkzeuge schicken, in Stücken wie beim Abspielen */
    private fun run(fx: TrackFx, sound: FloatArray, bleed: BleedCurve? = null): FloatArray {
        val chain = FxChain().apply { set(fx, bleed) }
        val out = FloatArray(sound.size)
        var at = 0
        while (at < sound.size) {
            val n = minOf(1024, sound.size - at)
            val buf = FloatArray(2048) { i -> sound.getOrElse(at + i / 2) { 0f } }
            chain.process(buf, n, at * 1000.0 / fs)
            for (i in 0 until n) out[at + i] = buf[i * 2]
            at += n
        }
        return out
    }

    private fun tone(hz: Double, vol: Double, sec: Double = 1.0) = FloatArray((sec * fs).toInt()) { (sin(2 * PI * hz * it / fs) * vol).toFloat() }

    /** Effektivwert in dB, ohne das Einschwingen am Anfang */
    private fun level(a: FloatArray, from: Double = 0.3, to: Double = a.size / fs.toDouble()): Double {
        val part = a.copyOfRange((from * fs).toInt(), (to * fs).toInt())
        return 10 * log10(part.sumOf { (it * it).toDouble() } / part.size + 1e-12)
    }

    private fun change(fx: TrackFx, sound: FloatArray) = level(run(fx, sound)) - level(sound)

    @Test
    fun nothingOnChangesNothing() {
        val t = tone(440.0, 0.5)
        assertTrue(run(TrackFx(), t).contentEquals(t))
    }

    @Test
    fun lowCutRemovesHum() {
        val fx = TrackFx(lowCut = LowCutFx(true, 100f))
        assertTrue(change(fx, tone(50.0, 0.3)) < -20, "Brummen ${change(fx, tone(50.0, 0.3))}")
        assertTrue(abs(change(fx, tone(400.0, 0.3))) < 0.5)
    }

    @Test
    fun equalizerMovesItsRange() {
        val fx = TrackFx(eq = EqFx(true, low = 6f, mid = 0f, high = -9f))
        assertEquals(6.0, change(fx, tone(50.0, 0.1)), 1.0)
        assertEquals(0.0, change(fx, tone(1_000.0, 0.1)), 1.0)
        assertEquals(-9.0, change(fx, tone(14_000.0, 0.1)), 1.0)
    }

    @Test
    fun gateLowersOnlyQuietParts() {
        // 1 s laut, 1 s leiser Hintergrund, 1 s laut
        val s = tone(300.0, 0.3) + tone(300.0, 0.002) + tone(300.0, 0.3)
        val out = run(TrackFx(gate = GateFx(true, limit = -40f, cut = 18f)), s)
        assertEquals(level(s, 0.2, 0.9), level(out, 0.2, 0.9), 0.3)
        assertEquals(-18.0, level(out, 1.6, 1.95) - level(s, 1.6, 1.95), 1.5)
        // Der Einsatz kommt sofort
        assertEquals(0.0, level(out, 2.02, 2.1) - level(s, 2.02, 2.1), 0.5)
    }

    @Test
    fun compressorEvensOut() {
        val fx = TrackFx(comp = CompFx(true, limit = -30f, ratio = 4f))
        val loud = level(run(fx, tone(300.0, 0.7)))
        val quiet = level(run(fx, tone(300.0, 0.05)))
        val before = level(tone(300.0, 0.7)) - level(tone(300.0, 0.05))
        assertTrue(loud - quiet < before * 0.45, "vorher $before dB, nachher ${loud - quiet} dB")
        assertTrue(run(fx, tone(300.0, 1.0)).all { it.isFinite() && abs(it) < 4 })
    }

    private class Track(private val data: FloatArray) : PcmSource {
        private var at = 0
        override val lengthMs get() = data.size * 1000L / 44_100
        override fun read(buf: ShortArray, frames: Int): Int {
            val n = minOf(frames, data.size - at)
            for (i in 0 until n) {
                val v = (data[at + i] * 32_767).toInt().coerceIn(-32_768, 32_767).toShort()
                buf[i * 2] = v
                buf[i * 2 + 1] = v
            }
            at += n
            return n
        }
        override fun seek(ms: Long) { at = (ms * 44_100 / 1000).toInt() }
        override fun close() = Unit
    }

    @Test
    fun bleedGetsQuieterButOwnSoundStays() {
        val r = Random(3)
        // Abwechselnd: Schlagzeug (Rauschen) 1 s, Gitarre 1 s, beide 1 s
        val sec = 24
        val drums = FloatArray(sec * fs) { i -> if ((i / fs) % 3 != 1) (r.nextFloat() - 0.5f) * 0.8f * (1 - (i % (fs / 4)) / (fs / 4f)) else 0f }
        val guitar = FloatArray(sec * fs) { i -> if ((i / fs) % 3 != 0) (sin(2 * PI * 440 * i / fs) * 0.4 + sin(2 * PI * 880 * i / fs) * 0.2).toFloat() else 0f }
        val a = FloatArray(sec * fs) { drums[it] + guitar[it] * 0.12f }
        val b = FloatArray(sec * fs) { guitar[it] + drums[it] * 0.12f }
        val curves = Bleed.curves(listOf(Bleed.measure(Track(a)), Bleed.measure(Track(b))), listOf(0L, 0L))
        val out = run(TrackFx(bleed = BleedFx(true, 1f)), b, curves[1])
        fun diff(second: Int) = level(out, second + 0.3, second + 0.8) - level(b, second + 0.3, second + 0.8)
        assertTrue(diff(9) < -9, "nur Schlagzeug: ${diff(9)} dB")
        assertTrue(abs(diff(10)) < 1.0, "nur Gitarre: ${diff(10)} dB")
        assertTrue(abs(diff(11)) < 2.0, "beide: ${diff(11)} dB")
    }

    @Test
    fun oneVoiceOnTwoPhonesIsNoBleed() {
        val r = Random(5)
        val voice = FloatArray(12 * fs) { i -> (sin(2 * PI * 200 * i / fs) * 0.4 * sqrt(((i / 9_000) % 5) / 5.0)).toFloat() + (r.nextFloat() - 0.5f) * 0.002f }
        val far = FloatArray(voice.size) { voice[it] * 0.2f }
        val curves = Bleed.curves(listOf(Bleed.measure(Track(voice)), Bleed.measure(Track(far))), listOf(0L, 0L))
        val out = run(TrackFx(bleed = BleedFx(true, 1f)), far, curves[1])
        assertTrue(abs(level(out) - level(far)) < 1.0, "${level(out) - level(far)} dB")
    }

    @Test
    fun adviceFitsTheTrack() {
        // Laute Stellen und deutlich leisere Pausen (Wurzel-Skala)
        val env = FloatArray(300) { if (it % 30 < 20) 0.7f else 0.08f }
        val limit = FxAdvice.gateLimit(env)!!
        assertTrue(limit in -45f..-20f, "$limit")
        assertEquals(null, FxAdvice.gateLimit(FloatArray(300) { 0.6f }), "ohne Pausen keine Grenze")
        assertTrue(!FxAdvice.forTrack("Schlagzeug", env).lowCut.on)
        assertTrue(FxAdvice.forTrack("Gesang (Ben)", env).let { it.lowCut.on && it.gate.on && it.comp.on && !it.bleed.on })
    }
}
