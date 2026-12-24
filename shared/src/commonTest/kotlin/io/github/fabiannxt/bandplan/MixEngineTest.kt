package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.ui.ClickSource
import io.github.fabiannxt.bandplan.ui.MIX_RATE
import io.github.fabiannxt.bandplan.ui.OffsetSource
import io.github.fabiannxt.bandplan.ui.PcmMixLoop
import io.github.fabiannxt.bandplan.ui.PcmQueue
import io.github.fabiannxt.bandplan.ui.PcmResampler
import io.github.fabiannxt.bandplan.ui.PcmSink
import io.github.fabiannxt.bandplan.ui.PcmSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Mischpult: Spuren bleiben Frame für Frame deckungsgleich (künstliche Testdaten). */
class MixEngineTest {
    /** Spur, deren Frame i den Wert (i + offset) hat; liefert absichtlich ungleich große Stücke. */
    private class Ramp(val frames: Int, val offset: Int = 0, val piece: Int = 700) : PcmSource {
        var pos = 0
        override val lengthMs = frames * 1000L / MIX_RATE
        override fun read(buf: ShortArray, frames: Int): Int {
            val n = minOf(frames, piece, this.frames - pos)
            for (i in 0 until n) {
                val v = ((pos + i + offset) % 30000).toShort()
                buf[i * 2] = v
                buf[i * 2 + 1] = v
            }
            pos += n
            return maxOf(0, n)
        }
        override fun seek(ms: Long) { pos = (ms * MIX_RATE / 1000).toInt().coerceAtMost(frames) }
        override fun close() {}
    }

    /** Ausgabe, die alles sofort „abspielt“ und mitschreibt. */
    private class Recorder : PcmSink {
        val left = ArrayList<Short>()
        var played = 0L
        var playing = false
        override fun write(buf: ShortArray, offsetFrames: Int, frames: Int): Int {
            if (!playing) return 0
            for (i in 0 until frames) left += buf[(offsetFrames + i) * 2]
            played += frames
            return frames
        }
        override fun play() { playing = true }
        override fun pause() { playing = false }
        override fun flush() {}
        override fun playedFrames() = played
        override fun close() {}
    }

    @Test
    fun spurenBleibenDeckungsgleich() {
        // Zwei Spuren mit gegenläufigem Muster: gemischt muss überall dieselbe Summe herauskommen
        val a = Ramp(10_000, piece = 333)
        val b = object : PcmSource {
            var pos = 0
            override val lengthMs = 10_000L * 1000 / MIX_RATE
            override fun read(buf: ShortArray, frames: Int): Int {
                val n = minOf(frames, 517, 10_000 - pos)
                for (i in 0 until n) {
                    val v = (10_000 - (pos + i)).toShort()
                    buf[i * 2] = v
                    buf[i * 2 + 1] = v
                }
                pos += n
                return maxOf(0, n)
            }
            override fun seek(ms: Long) { pos = (ms * MIX_RATE / 1000).toInt() }
            override fun close() {}
        }
        val sink = Recorder().apply { playing = true }
        val vols = floatArrayOf(1f, 1f)
        val tmp = ShortArray(PcmMixLoop.CHUNK * 2)
        val acc = FloatArray(PcmMixLoop.CHUNK * 2)
        val out = ShortArray(PcmMixLoop.CHUNK * 2)
        while (true) {
            val n = PcmMixLoop.mixChunk(listOf(a, b), vols, tmp, acc, out, PcmMixLoop.CHUNK)
            if (n == 0) break
            sink.write(out, 0, n)
        }
        assertEquals(10_000, sink.left.size)
        assertTrue(sink.left.all { it.toInt() == 10_000 })
    }

    @Test
    fun ablaufMitSpringenUndPause() {
        val sink = Recorder()
        var idle = 0
        lateinit var loop: PcmMixLoop
        // Der Ablauf läuft hier ohne eigenen Faden: Ende über release(), sobald er nur noch wartet
        loop = PcmMixLoop(listOf(Ramp(MIX_RATE * 2), null, Ramp(MIX_RATE)), sink) { if (++idle > 20) loop.release() }
        loop.setVolume(2, 0f)
        loop.play()
        loop.seek(500)
        loop.run()
        // Ab 0,5 s gespielt: erster Wert = Frame 22050 der ersten Spur (dritte ist stumm)
        assertEquals((MIX_RATE / 2).toShort(), sink.left.first())
        // Ganz bis zum Ende der längsten Spur
        assertEquals(MIX_RATE * 2 - MIX_RATE / 2, sink.left.size)
        assertEquals(2000L, loop.position())
    }

    @Test
    fun versatzVerschiebtDieSpur() {
        val buf = ShortArray(MIX_RATE * 2)
        // 100 ms später: vorne Stille, dann der Anfang der Spur
        val late = OffsetSource(Ramp(MIX_RATE, offset = 1, piece = MIX_RATE), 100)
        assertEquals(1100L, late.lengthMs)
        late.seek(0)
        assertEquals(4410, late.read(buf, MIX_RATE))
        assertTrue((0 until 8820).all { buf[it].toInt() == 0 })
        late.read(buf, 10)
        assertEquals(1, buf[0].toInt())
        // Sprung hinter die Stille
        late.seek(200)
        late.read(buf, 10)
        assertEquals(4411, buf[0].toInt())
        // 100 ms früher: der Anfang wird übersprungen
        val early = OffsetSource(Ramp(MIX_RATE, piece = MIX_RATE), -100)
        assertEquals(900L, early.lengthMs)
        early.seek(0)
        early.read(buf, 10)
        assertEquals(4410, buf[0].toInt())
    }

    @Test
    fun versatzImLaufendenMischpult() {
        val sink = Recorder()
        var idle = 0
        lateinit var loop: PcmMixLoop
        loop = PcmMixLoop(listOf(OffsetSource(Ramp(MIX_RATE))), sink) { if (++idle > 20) loop.release() }
        loop.setOffset(0, 500)
        assertEquals(1500L, loop.lengthMs)
        loop.play()
        loop.run()
        assertEquals(MIX_RATE + MIX_RATE / 2, sink.left.size)
        assertEquals(0, sink.left[MIX_RATE / 2 - 1].toInt())
        assertEquals(1, sink.left[MIX_RATE / 2 + 1].toInt())
    }

    /** Loop: 2,0–3,5 s einer 5-s-Spur, Start bei 1,5 s – nahtlos, auch wenn das Gemerkte einspringt. */
    @Test
    fun loopOhneLuecke() {
        val n = MIX_RATE * 5
        fun value(i: Int) = (i % 30000).toShort()
        lateinit var loop: PcmMixLoop
        val left = ArrayList<Short>()
        val sink = object : PcmSink {
            var on = false
            override fun write(buf: ShortArray, offsetFrames: Int, frames: Int): Int {
                for (i in 0 until frames) left += buf[(offsetFrames + i) * 2]
                if (left.size > MIX_RATE * 6) loop.release()
                return frames
            }
            override fun play() { on = true }
            override fun pause() { on = false }
            override fun flush() {}
            override fun playedFrames() = left.size.toLong()
            override fun close() {}
        }
        loop = PcmMixLoop(listOf(Ramp(n), null), sink) { }
        loop.setLoop(2_000, 3_500)
        loop.seek(1_500)
        loop.play()
        loop.run()
        val start = MIX_RATE * 2
        val len = MIX_RATE * 3 / 2
        val lead = MIX_RATE / 2
        left.forEachIndexed { i, v ->
            val frame = if (i < lead) MIX_RATE * 3 / 2 + i else start + (i - lead) % len
            if (v != value(frame)) kotlin.test.fail("Frame $i: $v statt ${value(frame)}")
        }
        // Angezeigte Stelle liegt im Loop
        val want = 2_000 + ((left.size - lead) % len) * 1000L / MIX_RATE
        assertTrue(kotlin.math.abs(loop.position() - want) <= 1, "${loop.position()} statt $want")
    }

    @Test
    fun metronomKlicktImTempo() {
        val s = ClickSource.of(ClickSource.path(120.0, 4))!!
        assertEquals(2_000L, s.lengthMs)
        val buf = ShortArray(MIX_RATE * 4)
        assertEquals(MIX_RATE * 2, s.read(buf, MIX_RATE * 3))
        // Vier Klicks im Abstand von 0,5 s, dazwischen Stille
        for (beat in 0 until 4) {
            val at = beat * MIX_RATE / 2
            assertTrue((at until at + 200).any { kotlin.math.abs(buf[it * 2].toInt()) > 5_000 }, "Schlag $beat")
            assertTrue((at + 1_500 until at + MIX_RATE / 2 - 10).all { buf[it * 2].toInt() == 0 }, "Pause $beat")
        }
        assertEquals(null, ClickSource.of("/ordner/datei.m4a"))
    }

    @Test
    fun umrechnenAufMischRate() {
        // 22,05 kHz Mono → 44,1 kHz Stereo: doppelt so viele Frames, Werte dazwischen gemittelt
        val r = PcmResampler(MIX_RATE / 2, 1)
        val q = PcmQueue()
        r.process(shortArrayOf(0, 100, 200, 300), 4, q)
        r.process(shortArrayOf(400, 500), 2, q)
        val buf = ShortArray(64)
        val n = q.take(buf, 32)
        val left = (0 until n).map { buf[it * 2].toInt() }
        assertEquals(listOf(0, 50, 100, 150, 200, 250, 300, 350, 400, 450), left)
        assertEquals(left, (0 until n).map { buf[it * 2 + 1].toInt() })
    }

    @Test
    fun warteschlange() {
        val q = PcmQueue()
        repeat(100_000) { q.add(it.toShort(), it.toShort()) }
        q.drop(10)
        val buf = ShortArray(4)
        assertEquals(2, q.take(buf, 2))
        assertEquals(10, buf[0].toInt())
        assertEquals(11, buf[2].toInt())
        assertEquals(100_000 - 12, q.frames)
    }
}
