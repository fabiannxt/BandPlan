package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.CommentReply
import io.github.fabiannxt.bandplan.data.DemoFile
import io.github.fabiannxt.bandplan.data.DemoNote
import io.github.fabiannxt.bandplan.data.DemoPart
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.Ideas
import io.github.fabiannxt.bandplan.data.LoopRaster
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.NotifySettings
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.TrackComment
import io.github.fabiannxt.bandplan.data.TrackUpload
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Antworten, Zeiten im Text und Loop-Raster (0.17.7). Alle Daten sind künstlich. */
class RepliesAndRasterTest {
    private val me = Profile("a", "Anna")

    private fun up(id: String, track: String) = TrackUpload(id, track, DemoFile("f$id", 1, "m4a"), 1, "a")
    private fun reply(id: String, parent: String, by: String, at: Long, text: String = "ja") =
        CommentReply(id, parent, text, by, created = at, at = at)

    private val song = Demos.saveNote(
        Demos.saveComment(
            Demos.addUpload(Demos.create(emptyList(), "d1", "Song", 1), "d1", up("u1", Demos.MIX)),
            "d1", TrackComment("c1", "u1", 5_000, "Bass zu laut", "a", 2, 2),
        ),
        "d1", DemoNote("n1", "Bridge kürzer", by = "b", created = 3, at = 3),
    )

    private fun band(mine: List<DemoPart>, other: List<DemoPart>) =
        Band(id = "x", name = "T", key = "", myDemos = mine, members = mapOf("b" to MemberState("b", "Ben", demos = other)))

    @Test
    fun unterhaltungAusMehrerenBeitraegen() {
        val other = Demos.saveReply(emptyList(), "d1", reply("r1", "c1", "b", 10))
        val mine = Demos.saveReply(song, "d1", reply("r2", "c1", "a", 20))
        val d = Demos.merge(band(mine, other), me).single()
        assertEquals(listOf("r1", "r2"), d.repliesTo("c1").map { it.id })
        assertEquals(1, d.newCountBy({ it != "a" }, 5))
        // Kommentar gelöscht → Antworten weg
        val gone = Demos.saveComment(mine, "d1", TrackComment("c1", "u1", 0, "", "a", 2, 30, deleted = true))
        assertTrue(Demos.merge(band(gone, other), me).single().replies.isEmpty())
    }

    @Test
    fun antwortenAnMichWerdenGemeldet() {
        var other = Demos.saveReply(emptyList(), "d1", reply("r1", "c1", "b", 10)) // auf meinen Kommentar
        other = Demos.saveReply(other, "d1", reply("r2", "n1", "b", 11)) // fremde Notiz, ich noch nicht dabei
        other = Demos.saveReply(other, "d1", reply("r4", "n1", "b", 13)) // nach meiner Antwort
        other = Demos.saveReply(other, "d1", reply("r5", "c1", "b", 14, "@Anna schau"))
        val mine = Demos.saveReply(song, "d1", reply("r3", "n1", "a", 12))
        val items = Notifier.items(band(mine, other), me)
        val keys = items.map { it.key }.filter { ':' in it && it.substringAfter(':').startsWith("r") }
        assertEquals(setOf("ra:r1", "r:r2", "ra:r4", "mr:r5"), keys.toSet())
        val fresh = Notifier.fresh(items, emptySet(), NotifySettings(on = true)).map { it.key }
        assertTrue("ra:r1" in fresh && "r:r2" !in fresh)
    }

    @Test
    fun entferntesMitgliedBehaeltAntworten() {
        val theirs = Demos.setDownbeats(Demos.saveReply(emptyList(), "d1", reply("r1", "c1", "b", 10)), "d1", mapOf("u1" to 700L), 10)
        val d = Demos.merge(band(Demos.adopt(song, theirs, "b"), emptyList()), me).single()
        assertEquals("b", d.replies.single().by)
        assertEquals(700, d.downbeats["u1"]?.ms)
    }

    @Test
    fun ideeNimmtAntwortenUndEinsMit() {
        var mine = Ideas.create(emptyList(), "idea-1", "Riff", "t1", up("u1", "t1"), 1)
        mine = Demos.saveComment(mine, "idea-1", TrackComment("c1", "u1", 0, "gut", "a", 2, 2))
        mine = Demos.saveReply(mine, "idea-1", reply("r1", "c1", "a", 3))
        mine = Demos.setDownbeats(mine, "idea-1", mapOf("u1" to 400L), 4)
        val b = Band(id = "x", name = "T", key = "", myIdeas = mine)
        val demo = Ideas.toDemo(Ideas.merge(b, me).single(), "d1", 9)
        val d = Demos.merge(b.copy(myDemos = listOf(demo)), me).single()
        assertEquals("r1", d.repliesTo("c1").single().id)
        assertEquals(400, d.downbeats["u1"]?.ms)
    }

    @Test
    fun einsNeuesteAngabeGewinntAuchImMischpult() {
        var mine = Demos.addUpload(Demos.addUpload(song, "d1", up("u2", "bass")), "d1", up("u3", "drums"))
        mine = Demos.setOffset(mine, "d1", "u3", -100, 5)
        mine = Demos.setDownbeats(mine, "d1", mapOf("u2" to 300L), 10)
        val tracks = listOf("bass", "drums")
        assertEquals(300, Demos.merge(band(mine, emptyList()), me).single().mixDownbeat(tracks))
        val other = Demos.setDownbeats(emptyList(), "d1", mapOf("u3" to 900L), 20)
        val d = Demos.merge(band(mine, other), me).single()
        assertEquals(800, d.mixDownbeat(tracks))
        assertEquals(mapOf("u2" to 500L, "u3" to 600L), d.mixDownbeatMarks(tracks, 500))
        assertNull(d.mixDownbeat(listOf("vocals")))
        assertEquals("u1", d.songUpload?.id)
    }

    @Test
    fun zeitenImText() {
        fun times(s: String, max: Long = 0) = Demos.timeMarks(s, max).map { it.second }
        assertEquals(listOf(83_000L, 125_000L), times("bei 1:23 und (2:05)."))
        assertEquals(listOf(3_000L), times("0:03 zu früh"))
        assertEquals(emptyList(), times("Probe 19:30 Uhr, 1:2, 1:75, 1:02:03, 12.12.:10"))
        assertEquals(listOf(60_000L), times("1:00 oder 19:30", 200_000))
        assertEquals("1:23", "bei 1:23!".substring(Demos.timeMarks("bei 1:23!").single().first))
    }

    @Test
    fun rasterRastetEin() {
        // 120 BPM: Takt 2 s, Schlag 0,5 s; Eins bei 0,3 s
        val bars = LoopRaster(120.0, LoopRaster.BAR, 300)
        assertEquals(2_300L to 6_300L, bars.snap(2_000, 6_900, 60_000, 1_000))
        assertEquals(300L to 2_300L, bars.snap(0, 100, 60_000, 1_000), "mindestens ein Takt")
        assertEquals(2_300L to 8_300L, bars.snap(2_300, 9_000, 9_000, 1_000), "Ende bleibt in der Aufnahme")
        assertNull(bars.snap(0, 1_500, 1_500, 1_000), "Takt passt nicht hinein")
        assertEquals(800L to 1_800L, LoopRaster(120.0, LoopRaster.BEAT, 300).snap(790, 900, 60_000, 1_000))
        // Eins vor dem Anfang (Versatz): erste Linie, die in der Aufnahme liegt
        assertEquals(1_900L to 3_900L, LoopRaster(120.0, LoopRaster.BAR, -100).snap(0, 3_000, 60_000, 1_000))
        // Krummes Tempo: Länge bleibt genau, erneutes Einrasten ändert nichts
        val odd = LoopRaster(97.0, LoopRaster.BAR, 123)
        val (s, e) = odd.snap(10_000, 30_000, 200_000, 1_000)!!
        assertEquals(0, s % 10)
        assertEquals(kotlin.math.round((e - s) / odd.stepMs) * odd.stepMs, (e - s).toDouble(), 0.6)
        assertEquals(s to e, odd.snap(s, e, 200_000, 1_000))
    }
}
