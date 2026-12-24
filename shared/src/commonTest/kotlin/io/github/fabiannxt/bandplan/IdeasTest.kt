package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoFile
import io.github.fabiannxt.bandplan.data.DemoNote
import io.github.fabiannxt.bandplan.data.DemoPart
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.Ideas
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.NotifySettings
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.TrackComment
import io.github.fabiannxt.bandplan.data.TrackDef
import io.github.fabiannxt.bandplan.data.TrackUpload
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Songideen und Stand „Fertig“ mit künstlichen Daten. */
class IdeasTest {
    private val me = Profile("a", "Anna")

    private fun up(id: String, track: String, at: Long, by: String = "a") = TrackUpload(id, track, DemoFile("f$id", 100, "m4a"), at, by)

    private fun band(mine: List<DemoPart>, other: List<DemoPart> = emptyList(), demos: List<DemoPart> = emptyList()) =
        Band(id = "x", name = "Testband", key = "", myDemos = demos, myIdeas = mine,
            members = mapOf("b" to MemberState("b", "Ben", ideas = other)))

    private val riff = Ideas.create(emptyList(), "idea-1", "Riff", "t1", up("u1", "t1", 10), 10, listOf(DemoNote("n1", "in E", by = "a", created = 10, at = 10)))
    private val bass = Ideas.create(emptyList(), "idea-2", "Bass", "t2", up("u2", "t2", 20, "b"), 20)

    @Test
    fun spurVonAnderenLandetInMeinerIdee() {
        val other = Demos.addUpload(Demos.setTrack(emptyList(), "idea-1", TrackDef("t3", "Solo", "guitar", 1.0, 30)), "idea-1", up("u3", "t3", 30, "b"))
        val v = Ideas.merge(band(riff, other), me).single()
        assertEquals("Riff", v.title)
        assertEquals("a", v.creatorId)
        assertEquals(listOf("Riff", "Solo"), v.tracks.map { it.name })
        assertEquals("in E", v.notes.single().text)
        // Ideen sind keine Demos
        assertTrue(Demos.merge(band(riff, other), me).isEmpty())
    }

    @Test
    fun zusammenlegenBehaeltAlles() {
        val mine = Ideas.mergeInto(riff, "idea-1", listOf("idea-1", "idea-2"), 50)
        // B hängt ohne Netz noch eine Spur an die alte Idee: sie landet trotzdem beim Ziel
        val late = Demos.addUpload(Demos.setTrack(bass, "idea-2", TrackDef("t4", "Zweiter Bass", "bass", 1.0, 60)), "idea-2", up("u4", "t4", 60, "b"))
        val v = Ideas.merge(band(mine, late), me).single()
        assertEquals("idea-1", v.id)
        assertEquals("Riff", v.title)
        assertEquals("a", v.creatorId)
        assertEquals(setOf("u1", "u2", "u4"), v.uploads.map { it.id }.toSet())
        assertEquals(3, v.tracks.size)
    }

    @Test
    fun gegenseitigZusammengelegtBleibtEineIdee() {
        val mine = Ideas.mergeInto(riff, "idea-1", listOf("idea-2"), 50)
        val other = Ideas.mergeInto(bass, "idea-2", listOf("idea-1"), 51)
        val v = Ideas.merge(band(mine, other), me).single()
        assertEquals("idea-1", v.id)
        assertEquals(setOf("u1", "u2"), v.uploads.map { it.id }.toSet())
    }

    @Test
    fun eineSpurWirdGesamtspur() {
        val mine = Demos.saveComment(Demos.setKey(Demos.setBpm(riff, "idea-1", 120.0, 12), "idea-1", "Em", 12), "idea-1", TrackComment("c1", "u1", 500, "gut", by = "a", created = 11, at = 11))
        val idea = Ideas.merge(band(mine), me).single()
        val after = band(Ideas.markConverted(mine, "idea-1", "d1", 100), demos = listOf(Ideas.toDemo(idea, "d1", 100)))
        assertTrue(Ideas.merge(after, me).isEmpty())
        val d = Demos.merge(after, me).single()
        assertEquals("Riff", d.title)
        assertEquals("fu1", d.current[Demos.MIX]?.file?.id)
        assertEquals("gut", d.commentsOf("u1").single().text)
        assertEquals("in E", d.notes.single().text)
        assertEquals(5, d.tracks.size)
        assertEquals(120.0, d.bpm)
        assertEquals("Em", d.songKey)
    }

    @Test
    fun mehrereSpurenWerdenEigeneSpuren() {
        var mine = Ideas.mergeInto(riff, "idea-1", listOf("idea-2"), 50)
        mine = Demos.setOffset(mine, "idea-1", "u2", -120, 60)
        val idea = Ideas.merge(band(mine, bass), me).single()
        assertEquals(-120, idea.offsetOf("t2"))
        // Auch eine Kette A → B → Demo verschwindet aus der Sammlung
        val after = band(Ideas.markConverted(mine, "idea-1", "d1", 100), bass, listOf(Ideas.toDemo(idea, "d1", 100)))
        assertTrue(Ideas.merge(after, me).isEmpty())
        val d = Demos.merge(after, me).single()
        assertEquals(listOf("Gesamt", "Riff", "Bass"), d.tracks.map { it.name })
        assertEquals("b", d.current["t2"]?.by)
        assertEquals(-120, d.offsetOf("t2"))
        assertEquals(null, d.current[Demos.MIX])
    }

    @Test
    fun loeschenNurVomErsteller() {
        assertEquals(1, Ideas.merge(band(Demos.delete(emptyList(), "idea-2", 90), bass), me).size)
        assertEquals(0, Ideas.merge(band(Demos.delete(riff, "idea-1", 90)), me).size)
    }

    @Test
    fun versatzNeuesteAngabeGewinnt() {
        val mine = Demos.setOffset(riff, "idea-1", "u1", 99_999, 20)
        assertEquals(Demos.MAX_MOVE_MS, Ideas.merge(band(mine), me).single().offsetOf("t1"))
        val other = Demos.setOffset(emptyList(), "idea-1", "u1", 30, 40)
        assertEquals(30, Ideas.merge(band(mine, other), me).single().offsetOf("t1"))
    }

    @Test
    fun fertigMarkieren() {
        val mine = Demos.setFinished(Demos.create(emptyList(), "d1", "Song", 1), "d1", true, 10)
        fun view(other: List<DemoPart>) =
            Demos.merge(Band(id = "x", name = "T", key = "", myDemos = mine, members = mapOf("b" to MemberState("b", "Ben", demos = other))), me).single()
        assertTrue(view(emptyList()).finished)
        val back = view(Demos.setFinished(emptyList(), "d1", false, 20))
        assertEquals(false, back.finished)
        assertEquals("b", back.finishedBy)
    }

    @Test
    fun gefiltertSortierenLaesstAndereStehen() {
        assertEquals(listOf("c", "x", "a", "y", "b"), Demos.mergeOrder(listOf("a", "x", "b", "y", "c"), listOf("c", "a", "b")))
        assertEquals(listOf("b", "a"), Demos.mergeOrder(listOf("a", "b"), listOf("b", "a")))
    }

    @Test
    fun benachrichtigungen() {
        val s = NotifySettings(on = true, uploads = true, notes = true)
        // Neue Idee von B: eine Meldung, nicht zusätzlich ihre erste Aufnahme
        val new = Notifier.fresh(Notifier.items(band(riff, bass), me), setOf("mb:b"), s)
        assertEquals(listOf("i:idea-2"), new.map { it.key })
        assertEquals("Neue Songidee von Ben: Bass", new.single().text)
        // Spur von B an meiner Idee
        val other = Demos.addUpload(Demos.setTrack(emptyList(), "idea-1", TrackDef("t3", "Solo", "guitar", 1.0, 30)), "idea-1", up("u3", "t3", 30, "b"))
        assertEquals(
            "Ben hat eine Spur zu deiner Idee „Riff“ hinzugefügt",
            Notifier.fresh(Notifier.items(band(riff, other), me), setOf("mb:b"), s).single().text,
        )
    }
}
