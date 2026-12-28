package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.DemoFile
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.together.Align
import io.github.fabiannxt.bandplan.together.FileMono
import io.github.fabiannxt.bandplan.together.KeepRequest
import io.github.fabiannxt.bandplan.together.Mic
import io.github.fabiannxt.bandplan.together.PcmFile
import io.github.fabiannxt.bandplan.together.Prior
import io.github.fabiannxt.bandplan.together.Render
import io.github.fabiannxt.bandplan.together.Together
import io.github.fabiannxt.bandplan.together.TogetherEnv
import io.github.fabiannxt.bandplan.together.Trust
import java.io.File
import java.nio.file.Files
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * „Zusammen aufnehmen“ von Anfang bis Ende mit zwei Geräten auf diesem Rechner: echte Verbindung (127.0.0.1),
 * künstliche Mikrofone, deren Uhren verschieden schnell laufen. Dauert etwa eine halbe Minute.
 */
class TogetherTest {
    private val base = Files.createTempDirectory("bandplan-zusammen").toFile()
    private val key = Crypto.newKey()
    private val begin = System.nanoTime()
    private val fs = 44_100

    /** Zwei Instrumente, 60 s, als Funktion der echten Zeit */
    private val sounds = listOf(90.0 to 1.5, 350.0 to 0.1).mapIndexed { n, (base, noise) ->
        val r = Random(n + 1L)
        FloatArray(60 * fs).also { out ->
            var t = 0.1
            while (t < 59) {
                val f = base * (1 + r.nextInt(6) * 0.12)
                val at = (t * fs).toInt()
                for (k in 0 until fs / 3) {
                    out[at + k] += ((sin(2 * PI * f * k / fs) + sin(6 * PI * f * k / fs) * 0.4 + r.nextGaussian() * noise * 0.3) * exp(-k / (fs * 0.06)) * 0.4).toFloat()
                }
                t += 0.2 + r.nextDouble() * 0.3
            }
        }
    }

    private inner class TestMic(val who: Int, val ppm: Double) : Mic {
        override val clockError = 0.003
        @Volatile private var on = false
        override fun open(onData: (ShortArray, Int) -> Unit, onTime: (Long, Long) -> Unit): Boolean {
            on = true
            val start = System.nanoTime()
            Thread {
                val buf = ShortArray(1024)
                val per = 1e9 / fs * (1 + ppm / 1e6)
                var f = 0L
                while (on) {
                    val wait = (start + ((f + 1024) * per).toLong() - System.nanoTime()) / 1_000_000
                    if (wait > 0) Thread.sleep(wait)
                    for (i in buf.indices) {
                        val x = (start - begin + (f + i) * per) / 1e9 * fs
                        val k = x.toInt()
                        var v = 0.0
                        sounds.forEachIndexed { s, d -> if (k in 0 until d.size - 1) v += (d[k] + (d[k + 1] - d[k]) * (x - k)) * if (s == who) 1.0 else 0.2 }
                        buf[i] = (v * 12_000).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    f += 1024
                    if (f / 1024 % 20 == 5L) onTime(f, start + (f * per).toLong())
                    onData(buf, 1024)
                }
            }.apply { isDaemon = true }.start()
            return true
        }
        override fun close() { on = false }
    }

    private val kept = ArrayList<KeepRequest>()

    private inner class Env(val n: Int, val ppm: Double) : TogetherEnv {
        override val dir = File(base, "geraet$n").apply { mkdirs() }.path
        private val band = Band(id = "raum", name = "Testband", key = key, members = mapOf("m${1 - n}" to MemberState("m${1 - n}", "Person ${1 - n}")))
        override fun me() = Profile("m$n", "Person $n")
        override fun band(id: String) = band.takeIf { it.id == id }
        override fun bands() = listOf(band)
        override fun mic(): Mic = TestMic(n, ppm)
        override fun signal(band: Band, text: String) = Unit
        override fun upload(band: Band, path: String, ms: Long) = DemoFile(Crypto.randomHex(), File(path).length(), "m4a", ms)
        override fun uploadProblem(): String? = null
        override fun download(band: Band, file: DemoFile): String? = null
        override fun remove(band: Band, file: DemoFile) = Unit
        override fun keep(band: Band, request: KeepRequest) { synchronized(kept) { kept += request } }
        override fun keepAlive(on: Boolean, text: String) = Unit
    }

    private fun waitFor(what: String, seconds: Int = 40, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!ok()) {
            check(System.currentTimeMillis() < end) { "Zeit abgelaufen: $what" }
            Thread.sleep(50)
        }
    }

    @Test
    fun zweiGeraeteNehmenZusammenAuf() {
        val host = Together(Env(0, 0.0))
        val guest = Together(Env(1, 60.0))
        try {
            host.host("raum", "drums", "Schlagzeug")
            waitFor("Sitzung") { host.ui.value.session != null }
            guest.joinAddress("raum", "127.0.0.1", "guitar", "Gitarre")
            waitFor("Verbindung") { guest.ui.value.session?.connected == true && host.ui.value.session?.peers?.size == 1 }
            Thread.sleep(2_500)
            // Der Mitspieler startet und stoppt beide
            guest.start()
            waitFor("Aufnahme") { listOf(host, guest).all { it.ui.value.session?.recording?.isNotEmpty() == true } }
            Thread.sleep(10_000)
            guest.mark()
            Thread.sleep(1_000)
            guest.stop()
            waitFor("Ausrichten") { host.ui.value.takes.firstOrNull()?.done == true }
            val t = host.ui.value.takes.single()
            assertEquals(2, t.parts.count { it.ready.isNotEmpty() }, "$t")
            assertEquals(1, t.marks.size)
            assertTrue(t.parts.none { it.trust == Trust.UNSURE }, "${t.parts.map { it.trust }}")
            assertTrue(t.lengthSec in 10.0..14.0, "Länge ${t.lengthSec}")

            // Liegen die fertigen Dateien wirklich übereinander?
            val render = Render(base.path)
            val pcm = t.parts.mapIndexed { i, p ->
                val out = File(base, "fertig$i.pcm").path
                assertTrue(render.decode(host.path(t, p), out))
                PcmFile(out)
            }
            val r = Align.pair(FileMono(pcm[0]), FileMono(pcm[1]), Prior(0.0, 0.0, 0.1))
            pcm.forEach { it.close() }
            assertEquals(Trust.SOUND, r.trust)
            assertTrue(abs(r.startSec) < 0.008, "um ${r.startSec * 1000} ms versetzt")

            waitFor("Bestätigung") { guest.ui.value.takes.single().delivered > 0 }
            host.keep(t.id, "Testsong", null, 1.0, 9.0)
            waitFor("Behalten") { synchronized(kept) { kept.size == 1 } }
            assertEquals(2, kept[0].tracks.size)

            var mix: String? = ""
            host.mixdown(t.parts.map { Render.Voice(host.path(t, it), 0, 1f, 0.3f) }) { mix = it }
            waitFor("Mix") { mix != "" }
            assertTrue(File(mix!!).length() > 50_000)
        } finally {
            guest.leave()
            host.leave()
            Thread.sleep(500)
            base.deleteRecursively()
        }
    }
}
