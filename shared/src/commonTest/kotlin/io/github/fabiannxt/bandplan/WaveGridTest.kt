package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.BlendCheck
import io.github.fabiannxt.bandplan.data.Blends
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.LoopRaster
import io.github.fabiannxt.bandplan.data.SongInfo
import io.github.fabiannxt.bandplan.data.WaveGrid
import io.github.fabiannxt.bandplan.ui.bpmText
import kotlin.test.Test
import kotlin.test.assertEquals

class WaveGridTest {
    /** Schläge bei 130 ms, 630 ms, 1130 ms …, die ausklingen */
    private val wave = FloatArray(600) { i ->
        val since = (i - 26).mod(100)
        if (i < 26) 0.02f else maxOf(0.05f, 0.9f - since * 0.03f)
    }

    @Test
    fun anschlaegeFinden() {
        assertEquals(listOf(26, 126, 226, 326, 426, 526), WaveGrid.onsets(wave))
        assertEquals(emptyList(), WaveGrid.onsets(FloatArray(100) { 0.01f }))
        assertEquals(630L, WaveGrid.nearestOnset(WaveGrid.onsets(wave), 700))
        assertEquals(null, WaveGrid.nearestOnset(emptyList(), 700))
    }

    @Test
    fun einrasten() {
        // 120 BPM, Eins bei 100 ms: Linien bei 100, 600, 1100 …
        val r = LoopRaster(120.0, LoopRaster.BEAT, 100)
        assertEquals(600L, r.nearest(640))
        // Schlag bei 630 ms liegt danach genau auf der 600
        assertEquals(-30L, WaveGrid.snap(630, 0, r))
        assertEquals(470L, WaveGrid.snap(630, 400, r))
        // Krummes Tempo läuft über viele Takte nicht weg
        val odd = LoopRaster(92.5, LoopRaster.BEAT)
        assertEquals(kotlin.math.round(400 * 60_000 / 92.5).toLong(), odd.nearest(259_460))
    }

    @Test
    fun grenzen() {
        assertEquals(Demos.MAX_MOVE_MS, WaveGrid.limit(90_000, 60_000))
        // Von einer 3-s-Aufnahme bleibt mindestens eine halbe Sekunde
        assertEquals(-2_500L, WaveGrid.limit(-10_000, 3_000))
        assertEquals(0L, WaveGrid.limit(-10, 300))
    }

    @Test
    fun tempoMitKomma() {
        assertEquals("120", bpmText(120.0))
        assertEquals("92,5", bpmText(92.5))
        assertEquals("92,05", bpmText(92.05))
        val part = Demos.setBpm(Demos.create(emptyList(), "d", "Song", 1), "d", 92.5, 2).single()
        // Ältere Versionen lesen die ganze Zahl
        assertEquals(93 to 9_250, part.bpm to part.bpmFine)
        assertEquals(0, Demos.fineBpm(0.0))
        assertEquals(40_000, Demos.fineBpm(999.0))
    }

    @Test
    fun schnittmengeEinmalAmTag() {
        val day = Blends.CHECK_MS
        assertEquals(true, Blends.checkDue(null, 5))
        assertEquals(false, Blends.checkDue(BlendCheck(1_000), 1_000 + day - 1))
        assertEquals(true, Blends.checkDue(BlendCheck(1_000), 1_000 + day))
        fun s(t: String) = SongInfo("k:$t", t, "X")
        val old = Blends.packAll(listOf(s("Eins"), s("Zwei")))
        assertEquals(false, Blends.songsChanged(old, Blends.packAll(listOf(s("Zwei - Remastered"), s("Eins")))))
        assertEquals(true, Blends.songsChanged(old, Blends.packAll(listOf(s("Eins")))))
    }
}
