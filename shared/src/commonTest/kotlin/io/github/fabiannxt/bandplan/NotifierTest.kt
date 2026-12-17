package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoFile
import io.github.fabiannxt.bandplan.data.DemoNote
import io.github.fabiannxt.bandplan.data.DemoPart
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.NotifySettings
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.TrackComment
import io.github.fabiannxt.bandplan.data.TrackUpload
import io.github.fabiannxt.bandplan.ui.hourMs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Benachrichtigungen: Was ist neu? Testdaten sind künstlich erzeugt. */
class NotifierTest {
    private val me = Profile("a", "Testperson A")

    private fun band(withComment: Boolean = true): Band {
        // Song von B mit einer Aufnahme von B, Kommentar von B (erwähnt A), Notiz von A selbst
        val song = Demos.create(emptyList(), "s1", "Testsong", 1000).single().copy(
            uploads = listOf(TrackUpload("u1", Demos.MIX, DemoFile("f1", 10, "m4a"), 2000, "b")),
            comments = if (withComment) listOf(TrackComment("c1", "u1", 0, "@Testperson A hör mal", "b", 3000, 3000)) else emptyList(),
        )
        val myNote = DemoPart("s1", notes = listOf(DemoNote("n1", "eigene Notiz", by = "a", created = 4000, at = 4000)))
        return Band(
            id = "x", name = "Testband", key = "",
            myDemos = listOf(myNote),
            members = mapOf(
                "b" to MemberState(
                    "b", "Testperson B", demos = listOf(song),
                    proposals = listOf(Proposal("p1", "Probe", s = 5000, e = 6000, invitees = listOf("a", "b"))),
                ),
            ),
        )
    }

    @Test
    fun onlyOthersCount() {
        val keys = Notifier.items(band(), me).map { it.key }
        assertTrue("d:s1" in keys)
        assertTrue("u:u1" in keys)
        assertTrue("mc:c1" in keys, "Erwähnung statt normalem Kommentar")
        assertFalse("c:c1" in keys)
        assertFalse("n:n1" in keys, "eigene Notiz wird nie gemeldet")
        assertTrue("mb:b" in keys)
        assertTrue("p:p1#0" in keys)
    }

    @Test
    fun defaultsOnlySongsAndMentions() {
        // Standard (abgesprochen): nur neue Songs und Erwähnungen
        val fresh = Notifier.fresh(Notifier.items(band(), me), emptySet(), NotifySettings(on = true))
        assertEquals(setOf("d:s1", "mc:c1"), fresh.map { it.key }.toSet())
    }

    @Test
    fun neverTwice() {
        val items = Notifier.items(band(), me)
        val all = NotifySettings(on = true, rehearsals = true, uploads = true, setlists = true, members = true, comments = true, notes = true)
        assertTrue(Notifier.fresh(items, items.map { it.key }.toSet(), all).isEmpty())
    }

    @Test
    fun newSongHidesItsFirstUpload() {
        val s = NotifySettings(on = true, uploads = true)
        val fresh = Notifier.fresh(Notifier.items(band(), me), emptySet(), s).map { it.key }
        assertFalse("u:u1" in fresh)
        // Ist der Song schon bekannt, wird die Aufnahme gemeldet
        val later = Notifier.fresh(Notifier.items(band(), me), setOf("d:s1"), s).map { it.key }
        assertTrue("u:u1" in later)
    }

    @Test
    fun summaryAndTarget() {
        val items = Notifier.fresh(Notifier.items(band(), me), emptySet(), NotifySettings(on = true))
        assertEquals("@Dich erwähnt · 1 neuer Song", Notifier.summary(items))
        assertEquals("demo:x/s1", Notifier.target(band(), items))
        val one = Notifier.fresh(Notifier.items(band(withComment = false), me), emptySet(), NotifySettings(on = true))
        assertEquals("Neuer Song: Testsong", Notifier.summary(one))
    }

    @Test
    fun mentionsWithoutRegex() {
        // Muss auch auf dem iPhone laufen (dort kein \p{L} in Regex)
        assertTrue(Demos.mentions("Hey @jürgen, hör mal", "Jürgen"))
        assertFalse(Demos.mentions("@Jürgenson war da", "Jürgen"))
        assertTrue(Demos.mentions("am Ende @Jürgen", "Jürgen"))
        assertEquals(listOf(4..10), Demos.mentionRanges("Hey @Jürgen!", "Jürgen"))
    }

    @Test
    fun quietHoursOverMidnight() {
        val s = NotifySettings(quiet = true, quietFrom = 22, quietTo = 8)
        val day = io.github.fabiannxt.bandplan.ui.today()
        assertTrue(Notifier.inQuietHours(s, day.atMsAt(23)))
        assertTrue(Notifier.inQuietHours(s, day.atMsAt(3)))
        assertFalse(Notifier.inQuietHours(s, day.atMsAt(12)))
        assertFalse(Notifier.inQuietHours(s.copy(quiet = false), day.atMsAt(23)))
    }

    private fun kotlinx.datetime.LocalDate.atMsAt(hour: Int) = hourMs(hour)
}
