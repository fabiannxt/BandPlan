package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.Ideas
import io.github.fabiannxt.bandplan.data.NotifySettings
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.Proposals
import io.github.fabiannxt.bandplan.data.Setlists
import io.github.fabiannxt.bandplan.ui.localDateTime
import io.github.fabiannxt.bandplan.ui.shortDateTimeText

/**
 * Benachrichtigungen (abgesprochen 17.12.2026): Was ist in einer Band neu?
 * Jede Neuigkeit hat einen festen Schlüssel. Bereits bekannte Schlüssel merkt sich die App
 * je Band ([io.github.fabiannxt.bandplan.data.AppData.notifySeen]); gemeldet wird nur, was
 * noch nicht bekannt ist. Eigene Änderungen zählen nie. Alles wird nur auf dem Gerät berechnet.
 */
object Notifier {
    enum class Kind { REHEARSAL, SONG, STATUS, IDEA, UPLOAD, COMMENT, NOTE, MENTION, REPLY, SETLIST, MEMBER }

    /**
     * [at] = wann es passiert ist (0 = steht nicht in den Banddaten, dann gilt [News] „zuerst gesehen“);
     * [about] = ungefährer Zeitpunkt, nur zum Einsortieren in den Verlauf.
     */
    data class Item(
        val key: String, val kind: Kind, val text: String, val demoId: String? = null,
        val at: Long = 0, val about: Long = at,
    )

    /** Alle Neuigkeiten-Kandidaten einer Band, die von anderen stammen. */
    fun items(band: Band, me: Profile): List<Item> = buildList {
        val names = band.members.mapValues { it.value.name }
        fun nameOf(id: String) = names[id] ?: "Jemand"

        /** Kommentare und Notizen anderer an einem Song oder einer Songidee */
        fun talk(d: DemoView) {
            d.comments.filter { it.by != me.id && !it.deleted }.forEach { c ->
                if (io.github.fabiannxt.bandplan.data.Persons.mentionsMe(band, me, c.text)) {
                    add(Item("mc:${c.id}", Kind.MENTION, "${nameOf(c.by)} erwähnt dich in ${d.title}: ${c.text}", d.id, c.created))
                } else {
                    add(Item("c:${c.id}", Kind.COMMENT, "${nameOf(c.by)} kommentiert ${d.title}: ${c.text}", d.id, c.created))
                }
            }
            d.notes.filter { it.by != me.id && !it.deleted }.forEach { n ->
                if (io.github.fabiannxt.bandplan.data.Persons.mentionsMe(band, me, n.text)) {
                    add(Item("mn:${n.id}", Kind.MENTION, "${nameOf(n.by)} erwähnt dich in ${d.title}: ${n.text}", d.id, n.created))
                } else {
                    add(Item("n:${n.id}", Kind.NOTE, "${nameOf(n.by)}: ${if (n.audio != null) "Audio-Notiz" else "Notiz"} in ${d.title}: ${n.text}", d.id, n.created))
                }
            }
        }

        val mine = setOfNotNull(me.id, io.github.fabiannxt.bandplan.data.Persons.partner(band, me, me.id))
        /** Antworten anderer: Erwähnung vor „an mich“ vor allen übrigen */
        fun answers(d: DemoView) = d.replies.filter { it.by != me.id }.forEach { r ->
            val who = nameOf(r.by)
            when {
                io.github.fabiannxt.bandplan.data.Persons.mentionsMe(band, me, r.text) ->
                    add(Item("mr:${r.id}", Kind.MENTION, "$who erwähnt dich in ${d.title}: ${r.text}", d.id, r.created))
                d.answersMe(r) { it in mine } -> add(Item("ra:${r.id}", Kind.REPLY, "$who antwortet dir in ${d.title}: ${r.text}", d.id, r.created))
                else -> add(
                    Item("r:${r.id}", if (d.notes.any { it.id == r.parentId }) Kind.NOTE else Kind.COMMENT, "$who antwortet in ${d.title}: ${r.text}", d.id, r.created),
                )
            }
        }

        // Mitglieder (auch Computer für Demos)
        band.members.values.filter { !it.local }.forEach { m -> add(Item("mb:${m.id}", Kind.MEMBER, "${m.name} ist der Band beigetreten")) }

        // Proben
        val views = Proposals.views(band, me)
        views.forEach { v ->
            val p = v.proposal
            val whenText = shortDateTimeText(p.s)
            if (!v.mine) {
                add(Item("p:${p.answerKey}", Kind.REHEARSAL, "${v.byName} schlägt eine Probe vor: ${p.title}, $whenText", at = if (p.rev == 0) p.created else 0, about = p.created))
                if (p.edits.isNotEmpty()) {
                    add(Item("pe:${p.id}:${p.edits.size}", Kind.REHEARSAL, "Probe geändert: ${p.title}", about = p.created))
                }
            }
            if (v.status == ProposalStatus.ACCEPTED) {
                add(Item("pa:${p.answerKey}", Kind.REHEARSAL, "Probe steht fest: ${p.title}, $whenText", about = p.created))
            }
            v.no.filter { it != me.name }.forEach { who ->
                add(Item("pn:${p.answerKey}:$who", Kind.REHEARSAL, "$who kann nicht: ${p.title}, $whenText", about = p.created))
            }
        }
        val allProposals = band.myProposals + band.members.values.flatMap { it.proposals }
        band.info?.cancelled.orEmpty().forEach { id ->
            val p = allProposals.firstOrNull { it.id == id }
            add(Item("px:$id", Kind.REHEARSAL, "Abgesagt: ${p?.title ?: "Probe"}", about = p?.created ?: 0))
        }

        // Demos
        Demos.merge(band, me).forEach { d ->
            if (d.creatorId != null && d.creatorId != me.id) {
                add(Item("d:${d.id}", Kind.SONG, "Neuer Song: ${d.title}", d.id, d.created))
            }
            d.uploads.filter { it.by != me.id }.forEach { u ->
                val track = d.tracks.firstOrNull { it.id == u.trackId }?.name ?: "Spur"
                add(Item("u:${u.id}", Kind.UPLOAD, "${nameOf(u.by)}: neue Aufnahme „$track“ in ${d.title}", d.id, u.at))
            }
            if (d.finished && d.finishedBy != null && d.finishedBy != me.id) {
                add(Item("df:${d.id}:${d.finishedAt}", Kind.STATUS, "${nameOf(d.finishedBy)} hat „${d.title}“ als fertig markiert", d.id, d.finishedAt))
            }
            talk(d)
            answers(d)
        }

        // Songideen: neue Ideen und Spuren anderer, dazu Kommentare und Notizen wie bei Demos
        Ideas.merge(band, me).forEach { d ->
            if (d.creatorId != null && d.creatorId != me.id) {
                add(Item("i:${d.id}", Kind.IDEA, "Neue Songidee von ${nameOf(d.creatorId)}: ${d.title}", d.id, d.created))
            }
            d.uploads.filter { it.by != me.id }.forEach { u ->
                val whose = if (d.creatorId == me.id) "deiner Idee" else "der Idee"
                add(Item("u:${u.id}", Kind.IDEA, "${nameOf(u.by)} hat eine Spur zu $whose „${d.title}“ hinzugefügt", d.id, u.at))
            }
            talk(d)
            answers(d)
        }

        // Konto-Verknüpfung bestätigt (beide Seiten haben gewählt)
        io.github.fabiannxt.bandplan.data.Persons.partner(band, me, me.id)?.let { p ->
            add(Item("lkd:$p", Kind.MEMBER, "Deine Konten sind jetzt verknüpft (${band.members[p]?.name ?: "anderes Gerät"})"))
        }
        // Rolle: passives Mitglied (stimmt nicht ab)
        if (me.id in band.info?.passive.orEmpty()) {
            add(Item("ps:${me.id}", Kind.MEMBER, "Du bist jetzt passives Mitglied – du musst bei Proben nicht mehr zustimmen"))
        }
        // Musik-Schnittmenge: neue Ergebnisliste („genau c“) entstanden
        io.github.fabiannxt.bandplan.data.Blends.merge(band, me).forEach { b ->
            // Einmal entstandene Listen zählen weiter, auch wenn sie gerade leer oder noch nicht geladen sind –
            // sonst käme die Meldung bei jedem Wiederauftauchen erneut
            (b.levels.map { it.first } + b.lists.keys).distinct().forEach { count ->
                add(Item("blv:${b.id}:$count", Kind.SETLIST, if (band.pair) "Schnittmenge „${b.title}“: eure gemeinsamen Songs sind da" else "Schnittmenge „${b.title}“: Liste „genau $count“ ist da", about = b.created))
            }
        }
        // Konto-Verknüpfung: jemand hat „Das bin auch ich“ bei mir gewählt
        io.github.fabiannxt.bandplan.data.Persons.linkRequests(band, me).forEach { m ->
            add(Item("lk:${m.id}", Kind.MEMBER, "${m.name} möchte sein Konto mit deinem verknüpfen – bitte in den Neuigkeiten bestätigen"))
        }
        // Musik-Schnittmenge: meine Playlists werden gebraucht
        io.github.fabiannxt.bandplan.data.Blends.waitingForMe(band, me).forEach { b ->
            add(Item("bl:${b.id}", Kind.SETLIST, "Musik-Schnittmenge „${b.title}“: wähl deine Playlists (${if (band.pair) "Playlists" else "Setlists"})", at = b.created))
        }

        // Setlists: neue Listen anderer und Änderungen anderer an einer Liste
        val lists = Setlists.merge(band, me)
        lists.filter { it.creatorId != null && it.creatorId != me.id }.forEach { l ->
            add(Item("s:${l.id}", Kind.SETLIST, "Neue Setlist: ${l.title}", at = l.created))
        }
        // Schnittmengen-Listen pflegt BandPlan selbst: Songs, die dort kommen und gehen, sind keine
        // Neuigkeit (gewünscht 27.12.2026)
        val auto = io.github.fabiannxt.bandplan.data.Blends.autoLists(band)
        band.members.values.forEach { m ->
            m.setlists.filter { it.id !in auto }.forEach { part ->
                val title = lists.firstOrNull { it.id == part.id }?.title ?: return@forEach
                add(Item("sc:${part.id}:${m.id}:${part.hashCode()}", Kind.SETLIST, "${m.name} ändert die ${if (band.pair) "Playlist" else "Setlist"} „$title“", at = lastChange(part)))
            }
        }
    }

    /** Wann ein Mitglied zuletzt etwas an seinem Teil einer Setlist geändert hat. */
    private fun lastChange(part: io.github.fabiannxt.bandplan.data.SetlistPart): Long =
        maxOf(part.created, part.titleAt, part.songs.values.maxOfOrNull { maxOf(it.added, it.removed, it.orderAt) } ?: 0)

    fun enabled(s: NotifySettings, kind: Kind) = when (kind) {
        Kind.REHEARSAL -> s.rehearsals
        Kind.SONG, Kind.STATUS -> s.songs
        Kind.IDEA -> s.ideas
        Kind.UPLOAD -> s.uploads
        Kind.COMMENT -> s.comments
        Kind.NOTE -> s.notes
        Kind.MENTION, Kind.REPLY -> s.mentions
        Kind.SETLIST -> s.setlists
        Kind.MEMBER -> s.members
    }

    /**
     * Neue Einträge, die gemeldet werden sollen. Eine neue Liste meldet nicht zusätzlich
     * ihre „Änderung“, ein neuer Song nicht zusätzlich seine erste Aufnahme.
     */
    fun fresh(items: List<Item>, seen: Set<String>, s: NotifySettings): List<Item> {
        val new = items.filter { it.key !in seen }
        val newLists = new.filter { it.key.startsWith("s:") }.map { it.key.removePrefix("s:") }.toSet()
        val newSongs = new.filter { it.kind == Kind.SONG }.mapNotNull { it.demoId }.toSet()
        val newIdeas = new.filter { it.key.startsWith("i:") }.mapNotNull { it.demoId }.toSet()
        return new.filter { item ->
            enabled(s, item.kind) &&
                !(item.key.startsWith("sc:") && item.key.split(':').getOrNull(1) in newLists) &&
                !(item.kind == Kind.UPLOAD && item.demoId in newSongs && s.songs) &&
                !((item.key.startsWith("u:") || item.kind == Kind.NOTE) && item.demoId in newIdeas)
        }
    }

    /** Text der Benachrichtigung: eine Neuigkeit ausgeschrieben, mehrere gezählt. */
    fun summary(items: List<Item>): String {
        if (items.size == 1) return items.single().text
        val counts = items.groupingBy { it.kind }.eachCount()
        // Erwähnungen und Antworten zuerst (am wichtigsten), dann wie in den Einstellungen
        val personal = listOf(Kind.MENTION, Kind.REPLY)
        val order = personal + Kind.entries.filter { it !in personal }
        return order.mapNotNull { k ->
            val n = counts[k] ?: return@mapNotNull null
            when (k) {
                Kind.MENTION -> if (n == 1) "@Dich erwähnt" else "$n× @Dich erwähnt"
                Kind.REPLY -> if (n == 1) "1 Antwort an dich" else "$n Antworten an dich"
                Kind.REHEARSAL -> if (n == 1) "1 Neuigkeit zu Proben" else "$n Neuigkeiten zu Proben"
                Kind.SONG -> if (n == 1) "1 neuer Song" else "$n neue Songs"
                Kind.STATUS -> if (n == 1) "1 Song fertig" else "$n Songs fertig"
                Kind.IDEA -> if (n == 1) "1 Neuigkeit zu Songideen" else "$n Neuigkeiten zu Songideen"
                Kind.UPLOAD -> if (n == 1) "1 neue Aufnahme" else "$n neue Aufnahmen"
                Kind.COMMENT -> if (n == 1) "1 Kommentar" else "$n Kommentare"
                Kind.NOTE -> if (n == 1) "1 Notiz" else "$n Notizen"
                Kind.SETLIST -> if (n == 1) "1 Neuigkeit zu Setlists" else "$n Neuigkeiten zu Setlists"
                Kind.MEMBER -> if (n == 1) "1 neues Mitglied" else "$n neue Mitglieder"
            }
        }.joinToString(" · ")
    }

    /** Was Antippen öffnet: ein einzelner Song oder die Neuigkeiten. */
    fun target(band: Band, items: List<Item>): String {
        val demo = items.map { it.demoId }.distinct().singleOrNull()
        return if (demo != null) "demo:${band.id}/$demo" else "news"
    }

    /** Liegt [ms] in den Ruhezeiten? (z. B. 22–8 Uhr, auch über Mitternacht) */
    fun inQuietHours(s: NotifySettings, ms: Long): Boolean {
        if (!s.quiet || s.quietFrom == s.quietTo) return false
        val h = localDateTime(ms).hour
        return if (s.quietFrom < s.quietTo) h in s.quietFrom until s.quietTo
        else h >= s.quietFrom || h < s.quietTo
    }
}
