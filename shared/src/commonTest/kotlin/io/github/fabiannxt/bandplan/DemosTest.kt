package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoFile
import io.github.fabiannxt.bandplan.data.DemoPart
import io.github.fabiannxt.bandplan.data.DemoSnapshot
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.TrackUpload
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlinx.datetime.toInstant

/** Künstliche Testdaten. */
class DemosTest {
    private val me = Profile("a", "Testperson A")

    private fun band(mine: List<DemoPart>, other: List<DemoPart> = emptyList()) =
        Band(id = "x", name = "Testband", key = "", myDemos = mine,
            members = mapOf("b" to MemberState("b", "Testperson B", demos = other)))

    private fun up(id: String, track: String, file: String, at: Long, by: String = "a") =
        TrackUpload(id, track, DemoFile(file, 100, "m4a"), at, by)

    @Test
    fun newDemoHasDefaultTracks() {
        val view = Demos.merge(band(Demos.create(emptyList(), "d1", "Testsong", 1)), me).single()
        assertEquals(listOf("Gesamt", "Bass", "Gitarre", "Schlagzeug", "Gesang"), view.tracks.map { it.name })
    }

    @Test
    fun newestUploadIsCurrentAndHistoryKept() {
        var mine = Demos.create(emptyList(), "d1", "Testsong", 1)
        mine = Demos.addUpload(mine, "d1", up("u1", "bass", "f1", 10))
        val other = Demos.addUpload(emptyList(), "d1", up("u2", "bass", "f2", 20, "b"))
        val view = Demos.merge(band(mine, other), me).single()
        assertEquals("u2", view.current["bass"]?.id)
        assertEquals(2, view.historyOf("bass").size)
        assertEquals(200L, view.bytes)
    }

    @Test
    fun alteVersionWirdHochgeschobenNichtKopiert() {
        var mine = Demos.create(emptyList(), "d1", "Testsong", 1)
        mine = Demos.addUpload(mine, "d1", up("u1", "bass", "f1", 10))
        mine = Demos.addUpload(mine, "d1", up("u2", "bass", "f2", 20))
        mine = Demos.promote(mine, "d1", "u1", 30)
        val view = Demos.merge(band(mine), me).single()
        assertEquals("u1", view.current["bass"]?.id)
        assertEquals(listOf("u1", "u2"), view.historyOf("bass").map { it.id })
        assertEquals(2, view.uploads.size)
    }

    @Test
    fun restoreAndSnapshot() {
        var mine = Demos.create(emptyList(), "d1", "Testsong", 1)
        mine = Demos.addUpload(mine, "d1", up("u1", "bass", "f1", 10))
        mine = Demos.addSnapshot(mine, "d1", DemoSnapshot("s1", "Probe", 11, "a", mapOf("bass" to "u1")))
        mine = Demos.addUpload(mine, "d1", up("u2", "bass", "f2", 20))
        var view = Demos.merge(band(mine), me).single()
        val ups = Demos.restoreSnapshot(view, view.snapshots.single(), "a", 30) { "u3" }
        assertEquals(listOf("f1"), ups.map { it.file.id })
        mine = Demos.addUpload(mine, "d1", ups.single())
        view = Demos.merge(band(mine), me).single()
        assertEquals("f1", view.current["bass"]?.file?.id)
        assertEquals(3, view.historyOf("bass").size)
        // Schon wiederhergestellt → nichts mehr zu tun
        assertTrue(Demos.restoreSnapshot(view, view.snapshots.single(), "a", 40) { "u4" }.isEmpty())
    }

    @Test
    fun sheetSaveNumberingAndDelete() {
        fun sec(id: String, kind: String, text: String = "") =
            io.github.fabiannxt.bandplan.data.SheetSection(id, "lyrics", kind, order = 0.0, text = text)
        var mine = Demos.create(emptyList(), "d1", "Testsong", 1)
        val draft = listOf(sec("a", "verse", "x"), sec("b", "chorus"), sec("c", "verse"), sec("d", "intro"))
        mine = Demos.saveSheet(mine, "d1", emptyList(), draft, 10)
        var view = Demos.merge(band(mine), me).single()
        val lyrics = view.sheet("lyrics")
        assertEquals(listOf("Verse 1", "Chorus 1", "Verse 2", "Intro"), lyrics.map { Demos.title(lyrics, it) })
        // Anderes Mitglied ändert einen Teil, ich lösche einen anderen
        val other = Demos.saveSheet(emptyList(), "d1", lyrics, lyrics.map { if (it.id == "a") it.copy(text = "neu") else it }, 20)
        mine = Demos.saveSheet(mine, "d1", lyrics, lyrics.filter { it.id != "b" }, 30)
        view = Demos.merge(band(mine, other), me).single()
        assertEquals(listOf("a", "c", "d"), view.sheet("lyrics").map { it.id })
        assertEquals("neu", view.sheet("lyrics").first().text)
    }

    @Test
    fun olderSectionsBecomeParts() {
        val chords = io.github.fabiannxt.bandplan.data.SheetSection("x", "chords", "verse", order = 0.0, bars = listOf(listOf("Am")), repeat = 2)
        assertEquals(2, chords.allParts.single().repeat)
        val tabs = io.github.fabiannxt.bandplan.data.SheetSection("y", "tabs", "verse", order = 0.0, text = "e|--|")
        assertEquals("lead", tabs.allParts.single().instrument)
        assertEquals(4, Demos.tabTemplate("bass").lines().size)
        assertEquals(6, Demos.tabTemplate("rhythm").lines().size)
    }

    @Test
    fun deletedTrackAndSnapshotDisappear() {
        var mine = Demos.create(emptyList(), "d1", "Testsong", 1)
        mine = Demos.addSnapshot(mine, "d1", DemoSnapshot("s1", "Probe", 11, "a", emptyMap()))
        val bass = Demos.merge(band(mine), me).single().tracks.first { it.id == "bass" }
        mine = Demos.deleteTrack(mine, "d1", bass, 20)
        val other = Demos.removeSnapshot(emptyList(), "d1", "s1", 21)
        val view = Demos.merge(band(mine, other), me).single()
        assertTrue(view.tracks.none { it.id == "bass" })
        assertTrue(view.snapshots.isEmpty())
    }
    @Test
    fun backupKeepsTitleAndTracksWhenCreatorStateIsGone() {
        // B hat den Song angelegt, ich (A) lade eine Spur hoch und führe eine Sicherheitskopie mit
        val creator = Demos.create(emptyList(), "d1", "Testsong", 1)
        val mine = Demos.backup(band(emptyList(), creator), me, Demos.addUpload(emptyList(), "d1", up("u1", "bass", "f1", 5)))
        // Stand von B fehlt jetzt (z. B. Handy verloren) – Titel und Spuren bleiben sichtbar
        val view = Demos.merge(band(mine), me).single()
        assertEquals("Testsong", view.title)
        assertEquals(Demos.merge(band(emptyList(), creator), me).single().tracks.map { it.id }, view.tracks.map { it.id })
    }

    @Test
    fun removedVersionDisappearsAndPreviousBecomesCurrent() {
        var mine = Demos.create(emptyList(), "d1", "Testdemo", 1000)
        mine = Demos.addUpload(mine, "d1", up("u1", "bass", "f1", 2000))
        mine = Demos.addUpload(mine, "d1", up("u2", "bass", "f2", 3000))
        mine = Demos.removeUpload(mine, "d1", "u2", 4000)
        val view = Demos.merge(Band(id = "x", name = "Testband", key = "", myDemos = mine), me).single()
        assertEquals(listOf("u1"), view.uploads.map { it.id })
        assertEquals("u1", view.current["bass"]?.id)
    }

    @Test
    fun memberCannotRemoveSomeoneElsesVersion() {
        val mine = Demos.create(emptyList(), "d1", "Testdemo", 1000).let { Demos.addUpload(it, "d1", up("u1", "bass", "f1", 2000)) }
        // Mitglied B (keine Gründer-Rolle) versucht, A's Aufnahme zu löschen
        val other = listOf(io.github.fabiannxt.bandplan.data.DemoPart("d1", removedUploads = mapOf("u1" to 3000L)))
        val view = Demos.merge(band(mine, other), me).single()
        assertEquals(listOf("u1"), view.uploads.map { it.id })
    }

    @Test
    fun entferntesMitgliedBeitraegeBleiben() {
        // B hat einen eigenen Song mit zwei Aufnahmen und eine Aufnahme in A's Song; eine fremde
        // Aufnahme hat B gelöscht – das zählt nach dem Übernehmen nicht (keine Gründer-Rechte für B)
        var mine = Demos.create(emptyList(), "d1", "Song von A", 1)
        mine = Demos.addUpload(mine, "d1", up("u1", "bass", "f1", 10))
        var theirs = Demos.create(emptyList(), "d2", "Song von B", 2)
        theirs = Demos.addUpload(theirs, "d2", up("u2", "bass", "f2", 20, "b"))
        theirs = Demos.addUpload(theirs, "d2", up("u3", "gitarre", "f3", 21, "b"))
        theirs = Demos.addUpload(theirs, "d1", up("u4", "gitarre", "f4", 22, "b"))
        theirs = Demos.removeUpload(theirs, "d1", "u1", 30)

        val adopted = Demos.adopt(mine, theirs, "b")
        // B ist entfernt: sein Stand wird nicht mehr gelesen
        val after = Demos.merge(band(adopted), me)
        assertEquals(setOf("d1", "d2"), after.map { it.id }.toSet())
        assertEquals("Song von B", after.first { it.id == "d2" }.title)
        assertEquals(setOf("u2", "u3"), after.first { it.id == "d2" }.uploads.map { it.id }.toSet())
        assertEquals(setOf("u1", "u4"), after.first { it.id == "d1" }.uploads.map { it.id }.toSet())
        assertEquals("b", after.first { it.id == "d2" }.uploads.first().by)
    }
}

class RoomTest {
    private val me = Profile("a", "Testperson A")

    @Test
    fun latestMarkWins() {
        val band = Band(
            id = "x", name = "Testband", key = "",
            myRooms = mapOf("p:0" to io.github.fabiannxt.bandplan.data.RoomMark(true, 10)),
            members = mapOf(
                "b" to MemberState("b", "Testperson B", rooms = mapOf("p:0" to io.github.fabiannxt.bandplan.data.RoomMark(false, 20))),
            ),
        )
        assertEquals(null, io.github.fabiannxt.bandplan.data.Room.bookedBy(band, me, "p:0"))
        val again = band.copy(myRooms = mapOf("p:0" to io.github.fabiannxt.bandplan.data.RoomMark(true, 30)))
        assertEquals("a", io.github.fabiannxt.bandplan.data.Room.bookedBy(again, me, "p:0"))
    }

    @Test
    fun supersaasLinkOpensWeek() {
        val start = kotlinx.datetime.LocalDateTime(2026, 12, 15, 18, 0)
            .toInstant(kotlinx.datetime.TimeZone.of("Europe/Berlin")).toEpochMilliseconds()
        assertEquals(
            "https://www.supersaas.de/schedule/Test/Raum?view=week&year=2026&month=12&day=15",
            io.github.fabiannxt.bandplan.data.Room.link(
                "https://www.supersaas.de/schedule/Test/Raum", start, kotlinx.datetime.TimeZone.of("Europe/Berlin"),
            ),
        )
    }

    @Test
    fun sheetEditsAppearInHistory() {
        val sec = io.github.fabiannxt.bandplan.data.SheetSection("s1", "chords", "verse", order = 0.0)
        var mine = Demos.create(emptyList(), "d1", "Testdemo", 1000)
        mine = Demos.saveSheet(mine, "d1", emptyList(), listOf(sec), 2000)
        // Gleich danach nochmal: wird zusammengefasst
        mine = Demos.saveSheet(mine, "d1", listOf(sec.copy(at = 2000)), listOf(sec.copy(label = "x", kind = "custom")), 3000)
        val tab = io.github.fabiannxt.bandplan.data.SheetSection(
            "t1", "tabs", "verse", order = 0.0,
            parts = listOf(io.github.fabiannxt.bandplan.data.SheetPart("p", instrument = "bass", text = "G|--")),
        )
        mine = Demos.saveSheet(mine, "d1", emptyList(), listOf(tab), 4000)
        val view = Demos.merge(Band(id = "x", name = "Testband", key = "", myDemos = mine), me).single()
        assertEquals(2, view.sheetEdits.size)
        val (who, latest) = view.sheetEdits.first()
        assertEquals("a", who)
        assertEquals("tabs", latest.sheet)
        assertEquals(listOf("bass"), latest.instruments)
        assertTrue(latest.added)
        assertEquals(3000, view.sheetEdits[1].second.at)
        assertTrue(view.sheetEdits[1].second.added)
    }
}
