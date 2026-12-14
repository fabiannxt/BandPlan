package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.FreeTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testdaten sind künstlich erzeugt. */
class FreeTimeTest {
    private val h = 60 * 60 * 1000L

    @Test
    fun allFree_isOneGreenSegment() {
        val s = FreeTime.segments(8 * h, 12 * h, listOf("Testperson A" to emptyList()))
        assertEquals(1, s.size)
        assertTrue(s[0].free)
        assertEquals(8 * h, s[0].start)
        assertEquals(12 * h, s[0].end)
    }

    @Test
    fun busyMember_isNamedInBlockedSegment() {
        val people = listOf(
            "Testperson A" to listOf(Busy(10 * h, 11 * h)),
            "Testperson B" to emptyList(),
        )
        val s = FreeTime.segments(8 * h, 12 * h, people)
        assertEquals(3, s.size)
        assertEquals(listOf("Testperson A"), s[1].blocked)
        assertEquals(10 * h, s[1].start)
        assertEquals(11 * h, s[1].end)
        assertTrue(s[2].free)
    }

    @Test
    fun partialOverlap_blocksWholeSlot() {
        val people = listOf("Testperson A" to listOf(Busy(9 * h + 10 * 60_000, 9 * h + 20 * 60_000)))
        val s = FreeTime.segments(9 * h, 10 * h, people)
        assertEquals(listOf("Testperson A"), s[0].blocked)
        assertEquals(9 * h + 30 * 60_000, s[0].end)
    }

    @Test
    fun merge_joinsOverlappingAndTouching() {
        val merged = FreeTime.merge(
            listOf(Busy(5 * h, 6 * h), Busy(1 * h, 2 * h), Busy(2 * h, 3 * h), Busy(2 * h + 1, 4 * h)),
        )
        assertEquals(listOf(Busy(1 * h, 4 * h), Busy(5 * h, 6 * h)), merged)
    }
}
