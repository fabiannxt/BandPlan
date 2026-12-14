package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Setlists
import io.github.fabiannxt.bandplan.data.SongInfo
import io.github.fabiannxt.bandplan.data.songKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testdaten sind künstlich erzeugt. */
class SetlistsTest {
    private val me = Profile("a", "Testperson A")
    private val s1 = SongInfo("isrc:AAA", "Testsong 1")
    private val s2 = SongInfo("isrc:BBB", "Testsong 2")

    private fun band(mine: List<io.github.fabiannxt.bandplan.data.SetlistPart>, other: List<io.github.fabiannxt.bandplan.data.SetlistPart> = emptyList()) =
        Band(id = "x", name = "Testband", key = "", mySetlists = mine,
            members = mapOf("b" to MemberState("b", "Testperson B", setlists = other)))

    @Test
    fun createAddAndMergeFromTwoMembers() {
        val mine = Setlists.addSong(Setlists.create(emptyList(), "l1", "Set 1", 1), "l1", s1, 1.0, 2)
        val other = Setlists.addSong(emptyList(), "l1", s2, 2.0, 3)
        val view = Setlists.merge(band(mine, other), me).single()
        assertEquals("Set 1", view.title)
        assertEquals("a", view.creatorId)
        assertEquals(listOf(s1, s2), view.songs)
    }

    @Test
    fun laterRemoveWinsAndReAddWorks() {
        var mine = Setlists.addSong(Setlists.create(emptyList(), "l1", "Set", 1), "l1", s1, 1.0, 2)
        val other = Setlists.removeSong(emptyList(), "l1", s1, 5)
        assertTrue(Setlists.merge(band(mine, other), me).single().songs.isEmpty())
        mine = Setlists.addSong(mine, "l1", s1, 1.0, 9)
        assertEquals(listOf(s1), Setlists.merge(band(mine, other), me).single().songs)
    }

    @Test
    fun onlyCreatorOrAdminMayDelete() {
        val mine = Setlists.create(emptyList(), "l1", "Set", 1)
        val otherDelete = Setlists.delete(emptyList(), "l1", 5)
        // Testperson B ist normales Mitglied und nicht Ersteller → Löschen zählt nicht
        assertEquals(1, Setlists.merge(band(mine, otherDelete), me).size)
        assertTrue(Setlists.merge(band(Setlists.delete(mine, "l1", 6)), me).isEmpty())
    }

    @Test
    fun moveChangesOrder() {
        var mine = Setlists.create(emptyList(), "l1", "Set", 1)
        mine = Setlists.addSong(mine, "l1", s1, 1.0, 2)
        mine = Setlists.addSong(mine, "l1", s2, 2.0, 3)
        mine = Setlists.moveSong(mine, "l1", s2, 0.5, 4)
        assertEquals(listOf(s2, s1), Setlists.merge(band(mine), me).single().songs)
    }

    @Test
    fun keysPreferIsrc() {
        assertEquals("isrc:ABC123", songKey("abc123", "spotify", "x"))
        assertEquals("tidal:42", songKey(null, "tidal", "42"))
    }
}
