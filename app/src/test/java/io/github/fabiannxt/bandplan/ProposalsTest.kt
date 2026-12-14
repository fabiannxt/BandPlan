package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.Proposals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
