package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoPart
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Verlauf und „gesehen“ der Neuigkeiten. Testdaten sind künstlich erzeugt. */
class NewsTest {
    private fun song(id: String, at: Long): DemoPart = Demos.create(emptyList(), id, "Song $id", at).single()

    private fun data(vararg songs: DemoPart) = AppData(
        profile = Profile("a", "Testperson A"),
        bands = listOf(Band("x", "Testband", "", members = mapOf("b" to MemberState("b", "Testperson B", demos = songs.toList())))),
    )

    private fun AppData.with(vararg songs: DemoPart) = copy(bands = data(*songs).bands)
    private fun AppData.maintained(now: Long) = News.maintain(this, now)?.invoke(this) ?: this

    @Test
    fun oldNewsAreSeenAfterUpdateButStayInHistory() {
        val d = data(song("s1", 1000), song("s2", 2000)).maintained(5000)
        assertEquals(0, News.count(d))
        assertEquals(listOf("d:s2", "d:s1", "mb:b"), News.history(d).map { it.item.key })
        assertNull(News.maintain(d, 6000), "nichts Neues, nichts zu speichern")
    }

    @Test
    fun onlyUnseenCounts() {
        val before = data(song("s1", 1000)).maintained(5000)
        val d = before.with(song("s1", 1000), song("s2", 6000))
        assertEquals(setOf("x|d:s2"), News.unseen(d))
        val seen = News.markSeen(d)
        assertEquals(0, News.count(seen))
        assertTrue(News.history(seen).any { it.item.key == "d:s2" })
        // Song geöffnet zählt auch als gesehen
        assertEquals(0, News.count(d.copy(seenDemos = mapOf("s2" to 7000L))))
    }

    @Test
    fun rememberWhenUndatedNewsAppeared() {
        val before = data().maintained(5000)
        val b = before.bands.single()
        val d = before.copy(bands = listOf(b.copy(members = b.members + ("c" to MemberState("c", "Testperson C"))))).maintained(9000)
        assertEquals(9000, News.history(d).first { it.item.key == "mb:c" }.at)
        assertEquals(0, News.history(d).first { it.item.key == "mb:b" }.at)
        assertEquals(setOf("x|mb:c"), News.unseen(d))
        val left = assertNotNull(News.maintain(d.copy(bands = emptyList()), 9500))(d.copy(bands = emptyList()))
        assertTrue(left.newsSeen.isEmpty())
    }

    @Test
    fun expiredMusicCountsAgainAfterReconnect() {
        val expired = News.markSeen(data().maintained(1).copy(musicExpired = setOf("spotify")))
        assertEquals(0, News.count(expired))
        val again = expired.copy(musicExpired = emptySet()).maintained(2).copy(musicExpired = setOf("spotify"))
        assertEquals(1, News.count(again))
    }
}
