package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.Proposals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

/** Testdaten sind künstlich erzeugt. */
class ProposalsTest {
    private val me = Profile("a", "Testperson A")
    private val p = Proposal("p1", "Probe", "Raum 1", s = 1000, e = 2000, invitees = listOf("a", "b", "c"))

    private fun band(bAnswer: Boolean?, cAnswer: Boolean?, cPresent: Boolean = true) = Band(
        id = "x", name = "Testband", key = "",
        myProposals = listOf(p),
        members = buildMap {
            put("b", MemberState("b", "Testperson B", answers = bAnswer?.let { mapOf("p1#0" to it) } ?: emptyMap()))
            if (cPresent) put("c", MemberState("c", "Testperson C", answers = cAnswer?.let { mapOf("p1#0" to it) } ?: emptyMap()))
        },
    )

    @Test
    fun openUntilAllAnswered() {
        val v = Proposals.views(band(true, null), me).single()
        assertEquals(ProposalStatus.OPEN, v.status)
        assertEquals(listOf("Testperson C"), v.waiting)
        assertTrue(v.mine)
    }

    @Test
    fun acceptedWhenAllAgree() {
        assertEquals(ProposalStatus.ACCEPTED, Proposals.views(band(true, true), me).single().status)
    }

    @Test
    fun computerForDemosNeverNeedsToAgree() {
        // C ist ein Computer nur für Demos (Windows-App) und antwortet nie
        val b = band(true, null).let { it.copy(members = it.members + ("c" to it.members.getValue("c").copy(demosOnly = true))) }
        val v = Proposals.views(b, me).single()
        assertEquals(ProposalStatus.ACCEPTED, v.status)
        assertEquals(listOf("b"), b.calendarMembers.map { it.id })
    }

    @Test
    fun declinedWhenAnyoneSaysNo() {
        val v = Proposals.views(band(true, false), me).single()
        assertEquals(ProposalStatus.DECLINED, v.status)
        assertEquals(listOf("Testperson C"), v.no)
    }

    @Test
    fun leftMembersDoNotBlock() {
        assertEquals(ProposalStatus.ACCEPTED, Proposals.views(band(true, null, cPresent = false), me).single().status)
    }

    @Test
    fun newRevisionNeedsNewAnswers() {
        val b = band(true, true).let { it.copy(myProposals = listOf(p.copy(rev = 1))) }
        assertEquals(ProposalStatus.OPEN, Proposals.views(b, me).single().status)
    }

    @Test
    fun cancelledProposalsDisappear() {
        val b = band(true, true).copy(info = io.github.fabiannxt.bandplan.data.BandInfo(name = "x", cancelled = listOf("p1")))
        assertTrue(Proposals.views(b, me).isEmpty())
    }

    private val zone = kotlinx.datetime.TimeZone.UTC
    private val week = 7 * 24 * 60 * 60 * 1000L
    private val series = Proposal(
        "s1", "Probe", s = 0, e = 3_600_000,
        repeat = io.github.fabiannxt.bandplan.data.Repeat(weeks = 1, until = 3 * week + 43_200_000),
    )

    @Test
    fun weeklySeriesUntil() {
        val occ = Proposals.occurrences(series, 0, 10 * week, zone)
        assertEquals(listOf(0L, week, 2 * week, 3 * week), occ.map { it.s })
    }

    @Test
    fun singleEditAndCancel() {
        val p = series.copy(
            edits = listOf(
                io.github.fabiannxt.bandplan.data.OccurrenceEdit(from = 1, to = 1, shift = 1_800_000, title = "Anders"),
                io.github.fabiannxt.bandplan.data.OccurrenceEdit(from = 2, to = 2, cancelled = true),
            ),
        )
        val occ = Proposals.occurrences(p, 0, 10 * week, zone)
        assertEquals(listOf(0, 1, 3), occ.map { it.index })
        assertEquals(week + 1_800_000, occ[1].s)
        assertEquals("Anders", occ[1].title)
        assertEquals("Probe", occ[2].title)
    }

    @Test
    fun editFromHereOn() {
        val p = series.copy(edits = listOf(io.github.fabiannxt.bandplan.data.OccurrenceEdit(from = 2, place = "Neuer Raum")))
        val occ = Proposals.occurrences(p, 0, 10 * week, zone)
        assertEquals(listOf("", "", "Neuer Raum", "Neuer Raum"), occ.map { it.place })
    }

    @Test
    fun editScopes() {
        val d = io.github.fabiannxt.bandplan.data.Draft("Neu", "", "", week + 3_600_000, week + 7_200_000, series.repeat)
        val single = Proposals.applyEdit(series, 1, d, io.github.fabiannxt.bandplan.data.Scope.SINGLE)
        assertEquals(series.rev, single.rev)
        assertEquals(listOf(0L, week + 3_600_000, 2 * week), Proposals.occurrences(single, 0, 2 * week + 1, zone).map { it.s })
        val all = Proposals.applyEdit(series, 1, d, io.github.fabiannxt.bandplan.data.Scope.ALL)
        assertEquals(series.rev + 1, all.rev)
        assertEquals(3_600_000L, all.s)
    }

    @Test
    fun fromHereWithNewTimeSplitsSeries() {
        val d = io.github.fabiannxt.bandplan.data.Draft("Probe", "", "", 2 * week + 7_200_000, 2 * week + 10_800_000, series.repeat)
        val parts = Proposals.edit(series, 2, d, io.github.fabiannxt.bandplan.data.Scope.FROM, "neu", 0)
        assertEquals(2, parts.size)
        // Frühere Termine unverändert, gleiche Fassung (bleiben bestätigt)
        assertEquals(listOf(0L, week), Proposals.occurrences(parts[0], 0, 10 * week, zone).map { it.s })
        assertEquals(series.rev, parts[0].rev)
        // Neue Serie ab Termin 2 mit neuer Uhrzeit
        assertEquals(listOf(2 * week + 7_200_000, 3 * week + 7_200_000), Proposals.occurrences(parts[1], 0, 10 * week, zone).map { it.s })
    }

    @Test
    fun conflictsFindBusyPeople() {
        val occ = Proposals.occurrences(series, 0, 10 * week, zone)
        val c = Proposals.conflicts(occ, listOf("A" to listOf(io.github.fabiannxt.bandplan.data.Busy(week, week + 60_000)), "B" to emptyList()))
        assertEquals(setOf("A"), c.keys)
        assertEquals(listOf(1), c.getValue("A").map { it.index })
    }

    @Test
    fun deleteScopes() {
        val s = io.github.fabiannxt.bandplan.data.Scope.FROM
        val cut = Proposals.applyDelete(series, 2, s)!!
        assertEquals(listOf(0, 1), Proposals.occurrences(cut, 0, 10 * week, zone).map { it.index })
        assertEquals(null, Proposals.applyDelete(series, 0, io.github.fabiannxt.bandplan.data.Scope.ALL))
    }

    @Test
    fun othersProposalNeedsMyAnswer() {
        val other = Band(
            id = "x", name = "Testband", key = "",
            members = mapOf("b" to MemberState("b", "Testperson B", proposals = listOf(p.copy(invitees = listOf("b", "a"))))),
        )
        val v = Proposals.views(other, me).single()
        assertTrue(Proposals.needsMyAnswer(v, now = 0))
    }
}
