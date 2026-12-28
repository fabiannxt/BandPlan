package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.MixSetting
import io.github.fabiannxt.bandplan.data.Mixes
import io.github.fabiannxt.bandplan.together.Align
import io.github.fabiannxt.bandplan.together.AutoMix
import io.github.fabiannxt.bandplan.together.ClockSync
import io.github.fabiannxt.bandplan.together.MonoArray
import io.github.fabiannxt.bandplan.together.Placement
import io.github.fabiannxt.bandplan.together.Prior
import io.github.fabiannxt.bandplan.together.Probe
import io.github.fabiannxt.bandplan.together.SongFinder
import io.github.fabiannxt.bandplan.together.Trust
import io.github.fabiannxt.bandplan.ui.PcmMixLoop
import io.github.fabiannxt.bandplan.ui.PcmSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** „Zusammen aufnehmen“: Ausrichten mit künstlich erzeugter Musik (zwei Instrumente, zwei Handys). */
class AlignTest {
    private val rate = Align.RATE
    private val seconds = 40

    /** Unregelmäßige Töne wie von Hand gespielt */
    private fun instrument(seed: Int, base: Double, noise: Double): FloatArray {
        val r = Random(seed)
        val out = FloatArray(seconds * rate)
        var t = 0.2
        while (t < seconds - 1) {
            val f = base * (1 + r.nextInt(6) * 0.12)
            val at = (t * rate).toInt()
            for (k in 0 until rate / 3) {
                val env = exp(-k / (rate * 0.06))
                out[at + k] += ((sin(2 * PI * f * k / rate) + 0.5 * sin(4 * PI * f * k / rate) + (r.nextDouble() - 0.5) * noise) * env * 0.4).toFloat()
            }
            t += 0.25 + r.nextDouble() * 0.3
        }
        return out
    }

    private val drums = instrument(1, 80.0, 2.0)
    private val guitar = instrument(2, 330.0, 0.1)

    /** Handy, das bei [start] s beginnt, um [ppm] zu langsam läuft und beide Instrumente hört */
    private fun phone(start: Double, ppm: Double, length: Int, drumsVol: Double, guitarVol: Double, seed: Int): MonoArray {
        val r = Random(seed)
        return MonoArray(
            FloatArray(length * rate) { i ->
                val x = (start + i / rate.toDouble() * (1 + ppm / 1e6)) * rate
                val k = floor(x).toInt()
                val f = x - k
                fun at(s: FloatArray) = if (k in 0 until s.size - 1) s[k] * (1 - f) + s[k + 1] * f else 0.0
                (at(drums) * drumsVol + at(guitar) * guitarVol + (r.nextDouble() - 0.5) * 0.004).toFloat()
            },
        )
    }

    private val a = phone(1.0, 0.0, 30, 1.0, 0.1, 3)
    private val b = phone(1.42, 70.0, 30, 0.15, 1.0, 4)

    private fun checkPlace(prior: Prior) {
        val p = Align.all(listOf(a, b), listOf(Prior(0.0, 0.0, 0.0), prior))[1]
        assertEquals(Trust.SOUND, p.trust, "Eindeutigkeit ${p.score}")
        for (t in listOf(0.0, 15.0, 29.0)) {
            val wrong = p.toShared(t) - (0.42 + t * (1 + 70e-6))
            assertTrue(abs(wrong) < 0.001, "bei $t s um ${wrong * 1000} ms daneben")
        }
    }

    @Test
    fun findsOffsetAndDriftWithClock() = checkPlace(Prior(0.421, 0.0, 0.01))

    @Test
    fun findsOffsetOverInternet() = checkPlace(Prior(0.30, 0.0, 0.3))

    @Test
    fun findsOffsetWithoutAnyClock() = checkPlace(Prior(0.0, 0.0, 10.0))

    @Test
    fun probeMeasuresShiftFromEncoding() {
        // Umwandeln schiebt um 512 Werte (46 ms) und rauscht etwas
        val r = Random(9)
        val buf = FloatArray(a.size.toInt()).also { a.read(0, it) }
        val shifted = MonoArray(FloatArray(buf.size + 512) { i -> (if (i >= 512) buf[i - 512] else 0f) + (r.nextFloat() - 0.5f) * 0.01f })
        val probe = Probe.of(a)!!
        assertEquals(512.0, Align.locate(shifted, probe.samples(), probe.at, 2_700))
        val checks = Align.verify(a, b, Placement(0.42, 70e-6, Trust.SOUND))
        assertTrue(checks.size == 3 && checks.all { it != null && abs(it) < 1.5 }, "$checks")
        // Falsche Lage fällt auf
        assertTrue(Align.verify(a, b, Placement(0.47, 70e-6, Trust.SOUND)).any { it != null && abs(it) > 40 })
    }

    @Test
    fun admitsWhenNothingFits() {
        // Beide hören nur ihr eigenes Instrument: nichts zu vergleichen
        val only = phone(1.0, 0.0, 30, 1.0, 0.0, 5)
        val other = phone(1.42, 0.0, 30, 0.0, 1.0, 6)
        val unsure = Align.all(listOf(only, other), listOf(Prior(0.0, 0.0, 0.0), Prior(0.3, 0.0, 0.3)))[1]
        assertEquals(Trust.UNSURE, unsure.trust)
        val clock = Align.all(listOf(only, other), listOf(Prior(0.0, 0.0, 0.0), Prior(0.421, 0.0, 0.005)))[1]
        assertEquals(Trust.CLOCK, clock.trust)
        assertEquals(0.421, clock.startSec, 1e-9)
    }

    @Test
    fun clockIgnoresSlowAnswers() {
        val c = ClockSync()
        val r = Random(1)
        for (i in 0 until 100) {
            val sent = i * 2_000_000_000L
            val there = 1_500_000L
            val back = if (i % 3 == 0) 80_000_000L else 1_500_000L + r.nextLong(200_000)
            // Andere Uhr: 5 s voraus und 20 Millionstel schneller
            val at = sent + there
            c.add(sent, 5_000_000_000L + at + at / 50_000, at + back)
        }
        val (offset, slope, error) = c.line(0, 200_000_000_000L)!!
        assertTrue(abs(offset - 5_000_000_000L) < 1_000_000, "Versatz $offset")
        assertTrue(abs(slope - 20e-6) < 5e-6, "Gang $slope")
        assertTrue(error < 0.01)
    }

    @Test
    fun findsSongsInRehearsal() {
        // 2 min Song, 30 s Gerede, 3 min Song, 20 s Ruhe, 10 s Rumklimpern
        fun part(sec: Int, v: Float) = List(sec * 10) { v }
        val env = (part(20, 0.1f) + part(120, 0.7f) + part(30, 0.2f) + part(180, 0.6f) + part(20, 0.05f) + part(10, 0.6f) + part(20, 0.1f)).toFloatArray()
        val songs = SongFinder.find(env)
        assertEquals(2, songs.size)
        assertTrue(songs[0].from in 15.0..21.0 && songs[0].to in 139.0..147.0, "${songs[0]}")
        assertTrue(songs[1].from in 165.0..171.0 && songs[1].to in 349.0..357.0, "${songs[1]}")
        assertEquals(1, SongFinder.find(FloatArray(600) { 0.5f }).size)
    }

    @Test
    fun autoMixBalances() {
        val loud = FloatArray(100) { 0.9f }
        val quiet = FloatArray(100) { 0.4f }
        val m = AutoMix.of(listOf("Schlagzeug", "Gesang (Ben)", "Gitarre", "Keys"), listOf(loud, quiet, quiet, null), 18f)
        assertTrue(m[0] < 0f, "lautes Schlagzeug leiser: ${m[0]}")
        assertTrue(m[1] > m[2] && m[2] > m[0], "Gesang vorn: $m")
        assertEquals(0f, m[3])
        // Keine Spur wird dadurch übersteuert
        assertTrue(0.16f * 10f.pow(m[1] / 20) <= 0.9f)
    }

    @Test
    fun mixSettingsAreKeptAndCopied() {
        val a = mapOf("m1" to MixSetting("Bass (Ben)", gain = 6f), "m2" to MixSetting("Gitarre (Anna)", pan = -0.5f), "m3" to MixSetting("Keys"))
        var all = Mixes.put(emptyMap(), "take-1", "band", "Take 1", a, 1)
        assertEquals(setOf("m1", "m2"), all.getValue("take-1").tracks.keys, "Unverändertes braucht keinen Platz")
        // Nur eine Spur im Mischpult: die andere behält ihre Einstellung
        all = Mixes.put(all, "take-1", "band", "Take 1", mapOf("m1" to MixSetting("Bass (Ben)", gain = 3f)), 2)
        assertEquals(-0.5f, all.getValue("take-1").tracks.getValue("m2").pan)
        // Behalten: neue Spur-Kennungen
        all = Mixes.copy(all, "take-1", "idea-1", "Song", 3, mapOf("m1" to "t1", "m2" to "t2"))
        assertEquals(3f, all.getValue("idea-1").tracks.getValue("t1").gain)
        // Andere Aufnahme: gleicher Name, sonst gleiches Instrument
        val hit = Mixes.match(listOf("x" to "Bass (Clara)", "y" to "Gitarre (Anna) · Take 2", "z" to "Gesang"), all.getValue("take-1"))
        assertEquals(setOf("x", "y"), hit.keys)
        // Zwei Gitarren, eine Einstellung: nicht raten
        assertTrue(Mixes.match(listOf("x" to "Gitarre (Ben)", "y" to "Gitarre (Clara)"), all.getValue("take-1")).isEmpty())
        // Alles zurückgesetzt
        val none = a.mapValues { MixSetting(it.value.name) }
        assertTrue("take-1" !in Mixes.put(all, "take-1", "band", "Take 1", none, 4))
    }

    @Test
    fun gainBoostsWithoutHardClipping() {
        class Level(val v: Short) : PcmSource {
            override val lengthMs = 1_000L
            override fun read(buf: ShortArray, frames: Int): Int { buf.fill(v, 0, frames * 2); return frames }
            override fun seek(ms: Long) = Unit
            override fun close() = Unit
        }
        fun mix(v: Int, vol: Float): Int {
            val out = ShortArray(8)
            PcmMixLoop.mixChunk(listOf(Level(v.toShort())), floatArrayOf(vol), ShortArray(8), FloatArray(8), out, 4)
            return out[0].toInt()
        }
        assertEquals(4_000, mix(1_000, 4f))
        // Ohne Verstärkung bleibt auch Lautes genau gleich
        assertEquals(32_000, mix(32_000, 1f))
        // Zu viel: weich begrenzt, Lauteres bleibt lauter
        val some = mix(10_000, 4f)
        val more = mix(20_000, 4f)
        assertTrue(some in 26_001..32_766 && more in some + 1..32_767, "$some, $more")
    }

    @Test
    fun panMovesSides() {
        class Tone : PcmSource {
            override val lengthMs = 1_000L
            override fun read(buf: ShortArray, frames: Int): Int { buf.fill(1_000, 0, frames * 2); return frames }
            override fun seek(ms: Long) = Unit
            override fun close() = Unit
        }
        val out = ShortArray(8)
        fun mix(pan: Float?) = PcmMixLoop.mixChunk(listOf(Tone()), floatArrayOf(1f), ShortArray(8), FloatArray(8), out, 4, pan?.let { floatArrayOf(it) })
        mix(null)
        assertEquals(listOf<Short>(1000, 1000), out.take(2))
        mix(-1f)
        assertEquals(listOf<Short>(1000, 0), out.take(2))
        mix(0.5f)
        assertEquals(listOf<Short>(500, 1000), out.take(2))
    }
}
