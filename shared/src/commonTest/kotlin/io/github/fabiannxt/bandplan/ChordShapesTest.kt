package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.ChordShapes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChordShapesTest {
    private fun first(chord: String) = ChordShapes.shapes(chord).first().frets

    @Test
    fun openChordsComeFirst() {
        assertEquals(listOf(-1, 3, 2, 0, 1, 0), first("C"))
        assertEquals(listOf(3, 2, 0, 0, 0, 3), first("G"))
        assertEquals(listOf(-1, 0, 2, 2, 1, 0), first("Am"))
        assertEquals(listOf(-1, -1, 0, 2, 3, 2), first("D"))
        assertEquals(listOf(0, 2, 2, 1, 0, 0), first("E"))
    }

    @Test
    fun severalOptionsIncludingBarre() {
        val f = ChordShapes.shapes("F")
        assertTrue(f.size >= 4)
        assertTrue(f.any { it.frets == listOf(1, 3, 3, 2, 1, 1) && it.barre == 1 })
    }

    @Test
    fun slashChordHasBassNote() {
        assertEquals(listOf(2, 0, 0, 2, 3, 2), first("D/F#"))
    }

    @Test
    fun unknownChordGivesNothing() {
        assertTrue(ChordShapes.shapes("Xyz").isEmpty())
        assertTrue(ChordShapes.shapes("C13#11").isEmpty())
    }
}
