package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Transpose
import org.junit.Assert.assertEquals
import org.junit.Test

class TransposeTest {
    @Test
    fun chords() {
        assertEquals("Bbm7", Transpose.chord("Am7", 1))
        assertEquals("G/B", Transpose.chord("A/C#", -2))
        assertEquals("C", Transpose.chord("B", 1))
        assertEquals("F#sus4", Transpose.chord("Esus4", 2))
        assertEquals("Am", Transpose.chord("Am", 12))
    }

    @Test
    fun tabsKeepColumns() {
        val tab = "e|--9--0--|\nB|--7-----|"
        val up = Transpose.tab(tab, 1)
        assertEquals("e|--10-1--|\nB|--8-----|", up)
        assertEquals(tab.lines().map { it.length }, up.lines().map { it.length })
        // Unter Bund 0 → eine Oktave höher
        assertEquals("e|--8--11-|", Transpose.tab("e|--9--0--|", -1))
    }

    @Test
    fun labels() {
        assertEquals("Original", Transpose.label(0))
        assertEquals("+2", Transpose.label(2))
        assertEquals("−1", Transpose.label(-1))
    }
}
