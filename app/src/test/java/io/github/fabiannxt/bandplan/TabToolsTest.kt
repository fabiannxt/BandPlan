package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.SheetPart
import io.github.fabiannxt.bandplan.data.TabTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabToolsTest {
    @Test
    fun fretboardAppendsAndAligns() {
        var t = TabTools.ensureBlock("", "lead")
        assertEquals(6, t.lines().size)
        t = TabTools.write(t, "lead", TabTools.cursor(t, "lead"), mapOf(0 to "5"))
        t = TabTools.write(t, "lead", TabTools.cursor(t, "lead"), mapOf(1 to "12"))
        val lines = t.lines()
        assertTrue(lines[0].startsWith("e|-5"))
        assertTrue(lines[1].startsWith("B|---12"))
        // Alle Saiten gleich lang
        assertEquals(1, lines.map { it.length }.distinct().size)
    }

    @Test
    fun techniqueSticksToNote() {
        var t = TabTools.write(TabTools.ensureBlock("", "lead"), "lead", 1, mapOf(2 to "5"))
        t = TabTools.write(t, "lead", 2, mapOf(2 to "h"))
        t = TabTools.write(t, "lead", TabTools.cursor(t, "lead"), mapOf(2 to "7"))
        assertTrue(t.lines()[2].startsWith("G|-5h7"))
    }

    @Test
    fun voicings() {
        assertEquals(listOf(-1, 0, 2, 2, 1, 0), TabTools.voicing("Am", open = true))
        // F#m als Barré: E-Form im 2. Bund
        assertEquals(listOf(2, 4, 4, 2, 2, 2), TabTools.voicing("F#m", open = false))
        // Bass: E auf leerer E-Saite, C auf A-Saite 3, C/E → E
        assertEquals(3 to 0, TabTools.bassNote("E"))
        assertEquals(2 to 3, TabTools.bassNote("C"))
        assertEquals(3 to 0, TabTools.bassNote("C/E"))
    }

    @Test
    fun draftFromChords() {
        val part = SheetPart("p", bars = listOf(listOf("Am"), listOf("C", "G")), repeat = 2)
        val bass = TabTools.fromChords(listOf(part), "bass", "root")
        val lines = bass.lines()
        assertEquals("×2", lines[0])
        assertEquals(5, lines.size)
        assertEquals(1, lines.drop(1).map { it.length }.distinct().size)
        assertTrue(lines[4].startsWith("E|-5")) // A auf der E-Saite, Bund 5
        val guitar = TabTools.fromChords(listOf(part), "rhythm", "open")
        assertTrue(guitar.lines()[1].startsWith("e|-0")) // Am: hohe e leer
    }

    @Test
    fun strumDraft() {
        val part = SheetPart("p", bars = listOf(listOf("Em")), strum = "D-DU")
        val lines = TabTools.fromChords(listOf(part), "rhythm", "open").lines()
        assertTrue(lines[0].trimStart().startsWith("↓"))
        assertEquals(7, lines.size) // Pfeile + 6 Saiten
        assertEquals("↓ · ↓ ↑", TabTools.strumText("D-DU"))
    }

    @Test
    fun wrapNeverExceedsWidthAndCutsAtBars() {
        val part = SheetPart("p", bars = List(8) { listOf("Am", "F") })
        val tab = TabTools.fromChords(listOf(part), "rhythm", "open")
        val wrapped = TabTools.wrapTab(tab, 30)
        assertTrue(wrapped.lines().all { it.length <= 30 })
        // Jeder Abschnitt hat wieder alle 6 Saiten mit Namen
        val heads = wrapped.lines().filter { it.isNotBlank() }.map { it.substringBefore('|') }
        assertEquals(0, heads.size % 6)
        // Keine Bundzahl wird zerschnitten: Summe der Ziffern bleibt gleich
        assertEquals(tab.count { it.isDigit() }, wrapped.count { it.isDigit() })
        val lines = TabTools.wrapBars(List(10) { "Am  F" }, "   ×2", 24)
        assertTrue(lines.all { it.length <= 24 })
        assertTrue(lines.last().endsWith("×2"))
    }

    @Test
    fun expandRepeats() {
        val t = "×2\ne|-0-|\nB|-1-|\n\n×3\ne|-2-|"
        val out = TabTools.expandRepeats(t)
        assertEquals("e|-0-|\nB|-1-|\n\ne|-0-|\nB|-1-|\n\ne|-2-|\n\ne|-2-|\n\ne|-2-|", out)
        // Ohne „×“: unverändert
        assertEquals("e|-0-|", TabTools.expandRepeats("e|-0-|"))
    }
}
