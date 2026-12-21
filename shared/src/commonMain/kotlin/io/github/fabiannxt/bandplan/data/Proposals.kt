package io.github.fabiannxt.bandplan.data

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

enum class ProposalStatus { OPEN, ACCEPTED, DECLINED }

/** Eingaben aus dem Formular „Probe vorschlagen/bearbeiten“. */
data class Draft(
    val title: String,
    val place: String,
    val notes: String,
    val s: Long,
    val e: Long,
    val repeat: Repeat?,
)

/** Für welche Termine einer Serie eine Änderung gilt. */
enum class Scope { SINGLE, FROM, ALL }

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
        val person = Persons.canonical(band, me)
        val demosOnly = band.members.filterValues { it.demosOnly }.keys
        return all.filter { it.second.id !in cancelled }.map { (by, p) ->
            // Nur wer noch in der Band ist, muss zustimmen (Computer nur für Demos und passive
            // Mitglieder nie). Verknüpfte Konten = eine Person: eine Stimme von irgendeinem Konto.
            val needed = p.invitees.filter { it in names && it !in demosOnly && !Persons.isPassive(band, me, it) }
            val groups = needed.groupBy { person[it] ?: it }
            fun answerOf(id: String) = if (id == by) true else answers[id]?.get(p.answerKey)
            val state = groups.mapValues { (_, ids) ->
                val a = ids.map(::answerOf) + (Persons.partner(band, me, ids.first())?.let { listOf(answerOf(it)) } ?: emptyList())
                when {
                    a.any { it == false } -> false
                    a.any { it == true } -> true
                    else -> null
                }
            }
            fun named(v: Boolean?) = state.filterValues { it == v }.keys.map { Persons.name(band, me, it) }.sorted()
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
                myAnswer = when {
                    by == me.id -> true
                    band.myAnswers[p.answerKey] != null -> band.myAnswers[p.answerKey]
                    // Mein verknüpftes Konto hat schon für mich abgestimmt
                    else -> Persons.partner(band, me, me.id)?.let { other ->
                        if (other == by) true else answers[other]?.get(p.answerKey)
                    }
                },
            )
        }.sortedBy { it.proposal.s }
    }

    /** Muss ich auf diesen Vorschlag noch antworten? */
    fun needsMyAnswer(v: ProposalView, now: Long) =
        v.status == ProposalStatus.OPEN && !v.mine && v.myAnswer == null && isCurrent(v.proposal, now)

    private const val DAY = 24 * 60 * 60 * 1000L

    /** Gibt es noch einen Termin, der höchstens einen Tag vorbei ist? */
    fun isCurrent(p: Proposal, now: Long) = occurrences(p, now - DAY, now + 400 * DAY).isNotEmpty()

    /** Nächster Termin, der noch nicht vorbei ist. */
    fun next(p: Proposal, now: Long) = occurrences(p, now, now + 400 * DAY).firstOrNull()

    /** Ursprünglicher Beginn von Termin Nr. [n] (Ortszeit bleibt über Sommer-/Winterzeit gleich). */
    fun baseStart(p: Proposal, n: Int, zone: TimeZone = TimeZone.currentSystemDefault()): Long {
        val weeks = p.repeat?.weeks ?: return p.s
        if (n == 0) return p.s
        return Instant.fromEpochMilliseconds(p.s).plus(n * weeks, DateTimeUnit.WEEK, zone).toEpochMilliseconds()
    }

    /** Termin Nr. [n] mit allen Änderungen; null, wenn er abgesagt ist. */
    fun occurrence(p: Proposal, n: Int, zone: TimeZone = TimeZone.currentSystemDefault()): Occurrence? {
        val base = baseStart(p, n, zone)
        var start = base
        var duration = p.e - p.s
        var title = p.title
        var place = p.place
        var notes = p.notes
        var cancelled = false
        for (ed in p.edits) {
            if (n < ed.from || (ed.to != null && n > ed.to)) continue
            ed.shift?.let { start = base + it }
            ed.duration?.let { duration = it }
            ed.title?.let { title = it }
            ed.place?.let { place = it }
            ed.notes?.let { notes = it }
            ed.cancelled?.let { cancelled = it }
        }
        return if (cancelled) null else Occurrence(n, start, start + duration, title, place, notes)
    }

    /**
     * Änderung an Termin Nr. [n] übernehmen. Neue Uhrzeit für alle bzw. ab hier
     * oder neuer Rhythmus → neue Fassung (alle stimmen neu zu); ein einzelner Termin nicht.
     */
    fun applyEdit(p: Proposal, n: Int, d: Draft, scope: Scope): Proposal {
        val occ = occurrence(p, n) ?: Occurrence(n, baseStart(p, n), baseStart(p, n) + p.e - p.s, p.title, p.place, p.notes)
        val timeChanged = d.s != occ.s || d.e != occ.e
        if (p.repeat == null || scope == Scope.ALL) {
            val newStart = p.s + (d.s - occ.s)
            val rhythmChanged = p.repeat?.weeks != d.repeat?.weeks
            return p.copy(
                title = d.title, place = d.place, notes = d.notes,
                s = newStart, e = newStart + (d.e - d.s),
                repeat = d.repeat,
                // Einzeländerungen werden ersetzt, nur Absagen einzelner Termine bleiben
                edits = p.edits.filter { it.cancelled == true }
                    .map { OccurrenceEdit(from = it.from, to = it.to, cancelled = true) },
                rev = if (timeChanged || rhythmChanged) p.rev + 1 else p.rev,
            )
        }
        val edit = OccurrenceEdit(
            from = n,
            to = if (scope == Scope.SINGLE) n else null,
            shift = d.s - baseStart(p, n),
            duration = d.e - d.s,
            title = d.title, place = d.place, notes = d.notes,
        )
        return p.copy(edits = p.edits + edit)
    }

    /**
     * Änderung übernehmen; Ergebnis ersetzt [p] (ein oder zwei Vorschläge).
     * „Diese und alle folgenden“ mit neuer Uhrzeit teilt die Serie: Die früheren Termine
     * bleiben unverändert und bestätigt, ab Termin [n] entsteht eine neue Serie zum Abstimmen.
     */
    fun edit(p: Proposal, n: Int, d: Draft, scope: Scope, newId: String, now: Long): List<Proposal> {
        val repeat = p.repeat
        val occ = occurrence(p, n)
        val timeChanged = occ == null || d.s != occ.s || d.e != occ.e
        if (repeat == null || scope != Scope.FROM || !timeChanged || n == 0) {
            return listOf(applyEdit(p, n, d, if (n == 0 && scope == Scope.FROM) Scope.ALL else scope))
        }
        val head = p.copy(repeat = repeat.copy(until = baseStart(p, n) - 1))
        val tail = Proposal(
            id = newId,
            title = d.title, place = d.place, notes = d.notes,
            s = d.s, e = d.e,
            created = now,
            invitees = p.invitees,
            repeat = Repeat(repeat.weeks, repeat.until),
            // Abgesagte spätere Termine bleiben abgesagt (Nummern ab dem neuen Beginn)
            edits = p.edits
                .filter { it.cancelled == true && it.from >= n }
                .map { OccurrenceEdit(from = it.from - n, to = it.to?.minus(n), cancelled = true) },
        )
        return listOf(head, tail)
    }

    /** Wer ist bei welchen Terminen belegt? (Name → betroffene Termine) */
    fun conflicts(occurrences: List<Occurrence>, people: List<Pair<String, List<Busy>>>): Map<String, List<Occurrence>> =
        people.mapNotNull { (name, busy) ->
            val hit = occurrences.filter { o -> busy.any { it.s < o.e && it.e > o.s } }
            if (hit.isEmpty()) null else name to hit
        }.toMap()

    /** Vorschau-Termine eines Entwurfs (für die Prüfung vor dem Absenden). */
    fun draftOccurrences(d: Draft, from: Long, to: Long): List<Occurrence> =
        occurrences(Proposal("entwurf", d.title, d.place, d.s, d.e, repeat = d.repeat, notes = d.notes), from, to)

    /** Termin Nr. [n] löschen. null = ganzen Vorschlag löschen. */
    fun applyDelete(p: Proposal, n: Int, scope: Scope): Proposal? {
        val repeat = p.repeat
        if (repeat == null || scope == Scope.ALL) return null
        if (scope == Scope.SINGLE) return p.copy(edits = p.edits + OccurrenceEdit(from = n, to = n, cancelled = true))
        if (n == 0) return null
        return p.copy(repeat = repeat.copy(until = baseStart(p, n) - 1))
    }

    /** Alle Termine, die mit [from]..[to] überlappen. */
    fun occurrences(p: Proposal, from: Long, to: Long, zone: TimeZone = TimeZone.currentSystemDefault()): List<Occurrence> {
        val repeat = p.repeat
        if (repeat == null) {
            return listOfNotNull(occurrence(p, 0, zone)).filter { it.e > from && it.s < to }
        }
        val out = mutableListOf<Occurrence>()
        var n = 0
        while (n < 2000) {
            val base = baseStart(p, n, zone)
            if (base >= to + 7 * DAY) break
            if (repeat.until != null && base > repeat.until) break
            occurrence(p, n, zone)?.takeIf { it.e > from && it.s < to }?.let { out += it }
            n++
        }
        return out
    }
}
