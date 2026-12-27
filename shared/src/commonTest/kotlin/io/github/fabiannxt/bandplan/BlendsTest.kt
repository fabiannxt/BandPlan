package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Blends
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Setlists
import io.github.fabiannxt.bandplan.data.SongInfo
import kotlin.test.Test
import kotlin.test.assertEquals

/** Musik-Schnittmenge mit künstlichen Songs. */
class BlendsTest {
    private fun s(t: String, a: String, sp: String? = null, ti: String? = null) =
        SongInfo(key = "x:$t", title = t, artist = a, spotifyId = sp, tidalId = ti)

    @Test
    fun automatischeListenMeldenKeineAenderungen() {
        val me = Profile("a", "A")
        fun band(songs: List<SongInfo>, deleted: Boolean = false): Band {
            var blends = Blends.start(emptyList(), "b1", "Cover", 1, 1)
            blends = Blends.contribute(blends, "b1", songs, listOf("P"), 2).map { it.copy(lists = mapOf(1 to "auto")) }
            if (deleted) blends = Blends.delete(blends, "b1", 9)
            var lists = Setlists.create(emptyList(), "auto", "Cover · genau 1", 1)
            lists = Setlists.create(lists, "hand", "Konzert", 1)
            songs.forEachIndexed { i, x ->
                lists = Setlists.addSong(lists, "auto", x, i + 1.0, i + 2L)
                lists = Setlists.addSong(lists, "hand", x, i + 1.0, i + 2L)
            }
            return Band(id = "r", name = "Band", key = "k", members = mapOf("b" to MemberState(id = "b", name = "B", blends = blends, setlists = lists)))
        }
        val before = Notifier.items(band(listOf(s("Eins", "X"))), me).map { it.key }.toSet()
        fun news(b: Band) = Notifier.items(b, me).filter { it.key !in before }.map { it.text }
        // Neuer Song: nur die von Hand gepflegte Liste meldet sich
        assertEquals(listOf("B ändert die Setlist „Konzert“"), news(band(listOf(s("Eins", "X"), s("Zwei", "Y")))))
        // Liste vorübergehend leer (oder Songs noch nicht geladen): Die Meldung „ist da“ kommt danach nicht noch mal
        assertEquals(true, "blv:b1:1" in before && Notifier.items(band(emptyList()), me).any { it.key == "blv:b1:1" })
        // Schnittmenge gelöscht: ihre Liste meldet sich auch dann nicht
        assertEquals(emptyList(), news(band(listOf(s("Eins", "X")), deleted = true)))
    }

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
        assertEquals(listOf("a", "b", "c"), song1.who)
        // Statistik: alle Paare, die meisten gemeinsamen Songs zuerst
        val pairs = Blends.pairs(v)
        assertEquals(listOf("ab" to 2, "ac" to 1, "bc" to 1), pairs.map { (it.a + it.b) to it.shared })
        assertEquals("67 %" to "100 %", pairs[0].percentA to pairs[0].percentB)
        assertEquals(listOf("a") to 1, Blends.mostUnique(v))
        assertEquals(listOf(3 to 1, 2 to 1), Blends.perLevel(v))
        // Niemand teilt etwas zu dritt: die Stufe steht trotzdem da, mit 0
        assertEquals(listOf(3 to 0, 2 to 1), Blends.perLevel(v.copy(songs = v.songs.filter { it.count < 3 })))
        assertEquals("unter 1 %", Blends.percent(1, 500))
        assertEquals("0 %", Blends.percent(0, 0))
        // Automatische Setlist: Namen je Song, auch bei anderer Schreibweise des Titels
        val linked = band.copy(myBlends = band.myBlends.map { it.copy(lists = mapOf(2 to "l2")) })
        val owners = Blends.ownersOf(linked, me, "l2")!!
        assertEquals(listOf("A", "B"), owners[Blends.matchKey("Song 2", "Y")])
        assertEquals(null, Blends.ownersOf(linked, me, "andere"))
    }
}

class AutoListTest {
    private val songs = (1..600).map {
        SongInfo("spotify:$it", "Ein Songtitel $it", "Interpret", 200_000, "USRC1234", "$it", coverUrl = "https://i.scdn.co/image/" + "f".repeat(40))
    }
    private val cost = Blends.chars(songs.last())

    @Test
    fun soVieleWiePlatzIst() {
        assertEquals(400, Blends.autoSongs(songs, emptySet(), 1_000_000, false).first.size)
        // Kein Platz: die sicheren 150 gibt es trotzdem
        assertEquals(150, Blends.autoSongs(songs, emptySet(), -5_000, false).first.size)
        val (some, left) = Blends.autoSongs(songs, emptySet(), cost * 20, false)
        assertEquals(true, some.size in 169..171)
        assertEquals(true, left in 0 until cost)
    }

    @Test
    fun vorhandeneBleiben() {
        val have = songs.drop(100).take(300).map { it.key }.toSet()
        // Kein freier Platz mehr: nichts dazu, nichts weg
        assertEquals(have, Blends.autoSongs(songs, have, -1, false).first.map { it.key }.toSet())
        // Bandstand fast voll: zurück auf 150, davon keiner neu
        val less = Blends.autoSongs(songs, have, -1, true).first
        assertEquals(150, less.size)
        assertEquals(true, less.all { it.key in have })
    }

    @Test
    fun platzbedarfNichtUnterschaetzt() {
        val mark = kotlinx.serialization.json.Json.encodeToString(
            io.github.fabiannxt.bandplan.data.SongMark.serializer(),
            io.github.fabiannxt.bandplan.data.SongMark(songs.last(), 1_766_520_000_000, 0, 123.5, 1_766_520_000_000),
        )
        assertEquals(true, cost >= (mark.length + songs.last().key.length + 4) * 4 / 3)
    }

    @Test
    fun entfernteBrauchenWenigPlatz() {
        val me = Profile("a", "A")
        var mine = Setlists.create(emptyList(), "l", "L", 1)
        mine = Setlists.addSong(Setlists.addSong(mine, "l", songs[0], 1.0, 2), "l", songs[1], 2.0, 2)
        mine = Setlists.slimRemoved(Setlists.removeSong(mine, "l", songs[0], 3), "l")
        assertEquals(null, mine.single().songs[songs[0].key]!!.song.coverUrl)
        fun shown(m: List<io.github.fabiannxt.bandplan.data.SetlistPart>) = Setlists.merge(Band(id = "r", name = "B", key = "k", mySetlists = m), me).single().songs
        assertEquals(listOf(songs[1]), shown(mine))
        // Wieder dabei: mit allen Angaben
        assertEquals(setOf(songs[0], songs[1]), shown(Setlists.addSong(mine, "l", songs[0], 3.0, 4)).toSet())
    }
}

class BlendCoverTest {
    private fun s(t: String, cover: String?) = SongInfo("k:$t", t, "X", durationMs = 1000, isrc = "I$t", spotifyId = "s$t", coverUrl = cover)

    private fun view(lines: List<String>) = Blends.merge(
        Band(id = "r", name = "B", key = "k", myBlends = Blends.start(emptyList(), "b", "C", 2, 1).map { it.copy(joined = true, songs = lines) }),
        Profile("a", "A"),
    ).single().songs.single()

    @Test
    fun coverKommtMit() {
        val song = view(Blends.packAll(listOf(s("Eins", "https://i.scdn.co/1"))))
        assertEquals("https://i.scdn.co/1", song.coverUrl)
        assertEquals(1000, song.durationMs)
        assertEquals("IEins", Blends.songInfo(song).isrc)
    }

    @Test
    fun alteListenWerdenErgaenzt() {
        val old = listOf("Eins\tX\tsEins\t")
        assertEquals(true, Blends.withoutDetails(old))
        assertEquals(null, view(old).coverUrl)
        // Neue Songs der Playlist kommen dabei nicht dazu
        val new = Blends.addDetails(old, listOf(s("Eins", "https://i.scdn.co/1"), s("Zwei", "https://i.scdn.co/2")))
        assertEquals(1, new.size)
        assertEquals(false, Blends.withoutDetails(new))
        assertEquals("https://i.scdn.co/1", view(new).coverUrl)
    }

    @Test
    fun coverInSetlistNurEinmalErgaenzen() {
        val sl = io.github.fabiannxt.bandplan.data.Setlists
        val mine = sl.addSong(sl.create(emptyList(), "l", "L", 1), "l", s("Eins", null), 1.0, 1)
        val once = sl.addCover(mine, "l", s("Eins", "https://i.scdn.co/1"))
        assertEquals("https://i.scdn.co/1", once.single().songs.values.single().song.coverUrl)
        assertEquals(once, sl.addCover(once, "l", s("Eins", "https://i.scdn.co/9")))
        assertEquals(mine, sl.addCover(mine, "anders", s("Eins", "https://i.scdn.co/1")))
    }
}

/** Verknüpfte Konten und passive Mitglieder (künstliche Daten). */
class PersonsTest {
    private val me = io.github.fabiannxt.bandplan.data.Profile("a", "Anna")

    private fun band(myLink: String?, bLink: String?, passive: List<String> = emptyList()) = Band(
        id = "r", name = "Band", key = "k",
        myLinkedTo = myLink,
        info = io.github.fabiannxt.bandplan.data.BandInfo(name = "Band", passive = passive),
        members = mapOf(
            "b" to MemberState(id = "b", name = "Anna (PC)", linkedTo = bLink),
            "c" to MemberState(id = "c", name = "Chris"),
        ),
    )

    @Test
    fun verknuepfungNurGegenseitig() {
        val p = io.github.fabiannxt.bandplan.data.Persons
        assertEquals(null, p.partner(band("b", null), me, "a"))
        assertEquals("b", p.partner(band("b", "a"), me, "a"))
        assertEquals(2, p.canonical(band("b", "a"), me).values.distinct().size)
        // Kalender: Anna einmal (mit beiden Konten), Chris; passiv fällt raus
        assertEquals(listOf("Du", "Chris"), p.calendarPeople(band("b", "a"), me).map { it.first })
        assertEquals(listOf("Du"), p.calendarPeople(band("b", "a", passive = listOf("c")), me).map { it.first })
    }
}

/** Songliste als Datei: Ergebnis kommt aus dem Zwischenspeicher der geladenen Dateien. */
class BlendFileTest {
    @Test
    fun songsAusDatei() {
        val me = io.github.fabiannxt.bandplan.data.Profile("a", "A")
        val f1 = io.github.fabiannxt.bandplan.data.DemoFile("f1", 10, "txt")
        val f2 = io.github.fabiannxt.bandplan.data.DemoFile("f2", 10, "txt")
        val songs = (1..3000).map { SongInfo("k$it", "Song $it", "X") }
        Blends.cache.value = mapOf(
            "f1" to Blends.packAll(songs),
            "f2" to Blends.packAll(songs.take(10)),
        )
        val mine = Blends.contributeFile(Blends.start(emptyList(), "b1", "Test", 2, 1), "b1", f1, 3000, listOf("♥"), 2)
        val band = Band(
            id = "r", name = "Band", key = "k", myBlends = mine,
            members = mapOf("b" to MemberState(id = "b", name = "B", blends = Blends.contributeFile(emptyList(), "b1", f2, 10, listOf("P"), 3))),
        )
        val v = Blends.merge(band, me).single()
        assertEquals(3000, v.songs.size)
        assertEquals(10, v.levels.single { it.first == 2 }.second.size)
        Blends.cache.value = emptyMap()
    }
}

/** Kalenderdatei: Hinweis, wenn sich die Probe nach dem Speichern ändert oder abgesagt wird. */
class IcsExportTest {
    @Test
    fun veraltetNachAenderung() {
        val me = io.github.fabiannxt.bandplan.data.Profile("a", "A")
        val ics = io.github.fabiannxt.bandplan.data.IcsExport
        val p = io.github.fabiannxt.bandplan.data.Proposal(id = "p1", title = "Probe", s = 1_000_000, e = 2_000_000, created = 1)
        val saved = mapOf("p1" to ics.signature(p, false))
        fun band(prop: io.github.fabiannxt.bandplan.data.Proposal, cancelled: List<String> = emptyList()) = Band(
            id = "r", name = "B", key = "k", myProposals = listOf(prop),
            info = io.github.fabiannxt.bandplan.data.BandInfo(name = "B", cancelled = cancelled),
        )
        assertEquals(0, ics.stale(band(p), me, saved).size)
        assertEquals(1, ics.stale(band(p.copy(place = "Keller")), me, saved).size)
        assertEquals(true, ics.stale(band(p, listOf("p1")), me, saved).single().second)
        val text = ics.proposal(p, 0)
        kotlin.test.assertTrue("DTSTART:19700101T001640Z" in text)
    }
}

/** „Neu in BandPlan“: mehrere übersprungene Versionen, Wichtiges zuerst. */
class AppNewsTest {
    @Test
    fun ueberspringen() {
        val n = io.github.fabiannxt.bandplan.data.AppNews
        assertEquals(true, n.newer("0.17.1", "0.17.0"))
        assertEquals(false, n.newer("0.9.0", "0.17.0"))
        val both = n.since("0.16.7", "0.17.1")
        kotlin.test.assertTrue(both.any { it.version == "0.17.0" } && both.any { it.version == "0.17.1" })
        kotlin.test.assertTrue(both.all { it.importance == 3 } && both.size <= n.MAX_SHOWN)
        assertEquals("0.17.1", both.first().version)
        assertEquals(0, n.since("0.17.1", "0.17.1").size)
        kotlin.test.assertTrue(n.since("", "0.17.1").all { it.version == "0.17.1" })
    }
}
