package io.github.fabiannxt.bandplan.data

enum class ProposalStatus { OPEN, ACCEPTED, DECLINED }

/** Ein Vorschlag mit dem aktuellen Stand aller Antworten. */
data class ProposalView(
    val proposal: Proposal,
    val byId: String,
    val byName: String,
    val yes: List<String>,
    val no: List<String>,
    val waiting: List<String>,
    val status: ProposalStatus,
    /** Vorschlag von mir? */
    val mine: Boolean,
    /** Meine Antwort (null = noch offen). */
    val myAnswer: Boolean?,
)

object Proposals {
    /** Alle Vorschläge einer Band mit ihrem Stand, nach Beginn sortiert. */
    fun views(band: Band, me: Profile): List<ProposalView> {
        val names = mapOf(me.id to me.name) + band.members.mapValues { it.value.name }
        val answers = mapOf(me.id to band.myAnswers) + band.members.mapValues { it.value.answers }
        val all = band.myProposals.map { me.id to it } +
            band.members.values.flatMap { m -> m.proposals.map { m.id to it } }
        val cancelled = band.info?.cancelled.orEmpty().toSet()
        return all.filter { it.second.id !in cancelled }.map { (by, p) ->
            // Nur wer noch in der Band ist, muss zustimmen
            val needed = p.invitees.filter { it in names }
            val state = needed.associateWith { id -> if (id == by) true else answers[id]?.get(p.answerKey) }
            fun named(v: Boolean?) = state.filterValues { it == v }.keys.map { names.getValue(it) }.sorted()
            val no = named(false)
            val waiting = named(null)
            ProposalView(
                proposal = p,
                byId = by,
                byName = names[by] ?: "?",
                yes = named(true),
                no = no,
                waiting = waiting,
                status = when {
                    no.isNotEmpty() -> ProposalStatus.DECLINED
                    waiting.isEmpty() -> ProposalStatus.ACCEPTED
                    else -> ProposalStatus.OPEN
                },
                mine = by == me.id,
                myAnswer = if (by == me.id) true else band.myAnswers[p.answerKey],
            )
        }.sortedBy { it.proposal.s }
    }

    /** Muss ich auf diesen Vorschlag noch antworten? */
    fun needsMyAnswer(v: ProposalView, now: Long) =
        v.status == ProposalStatus.OPEN && !v.mine && v.myAnswer == null && v.proposal.e > now
}
