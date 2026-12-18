package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Blends
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.SongInfo
import kotlin.test.Test
import kotlin.test.assertEquals

/** Musik-Schnittmenge mit künstlichen Songs. */
class BlendsTest {
    private fun s(t: String, a: String, sp: String? = null, ti: String? = null) =
        SongInfo(key = "x:$t", title = t, artist = a, spotifyId = sp, tidalId = ti)

    @Test
    fun genauSoVieleLeute() {
        val me = Profile("a", "A")
        var mine = Blends.start(emptyList(), "b1", "Cover", 2, 1)
        mine = Blends.contribute(mine, "b1", listOf(s("Song 1", "X", sp = "s1"), s("Song 2", "Y"), s("Nur A", "Z")), listOf("P"), 2)
        // B: Song 1 als Remaster (Spotify), Song 2
        val b = Blends.contribute(emptyList(), "b1", listOf(s("Song 1 - Remastered 2011", "X"), s("Song 2 (feat. Q)", "Y")), listOf("Q"), 3)
        // C (TIDAL): nur Song 1, Künstler mit Zusatz
        val c = Blends.contribute(emptyList(), "b1", listOf(s("Song 1", "X & Friends", ti = "t1")), listOf("R"), 4)
        val band = Band(
            id = "r", name = "Band", key = "k", founderKey = "",
            myBlends = mine,
            members = mapOf(
                "b" to MemberState(id = "b", name = "B", blends = b),
                "c" to MemberState(id = "c", name = "C", blends = c),
            ),
        )
        val v = Blends.merge(band, me).single()
        assertEquals(3, v.joined.size)
        val levels = v.levels.associate { (n, songs) -> n to songs.map { it.title } }
        assertEquals(listOf("Song 1"), levels[3])
        assertEquals(listOf("Song 2"), levels[2])
        assertEquals(null, levels[1])
        val song1 = v.songs.first { it.count == 3 }
        assertEquals("s1", song1.spotifyId)
        assertEquals("t1", song1.tidalId)
    }
}
