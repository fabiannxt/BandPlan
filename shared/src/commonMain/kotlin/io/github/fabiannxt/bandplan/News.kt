package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.IcsExport
import io.github.fabiannxt.bandplan.data.NotifySettings
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Proposals
import io.github.fabiannxt.bandplan.data.nowMs
import io.github.fabiannxt.bandplan.ui.newSetlists
import io.github.fabiannxt.bandplan.ui.seenSince

/**
 * Neuigkeiten-Seite (gewünscht 26.12.2026): Der Verlauf zeigt immer alles, auch Vergangenes. Die Zahl
 * in der Leiste und die Benachrichtigungen betreffen nur, was man noch nicht gesehen hat.
 * Der Verlauf entsteht aus den Banddaten ([Notifier.items]); gemerkt wird nur, was gesehen ist
 * ([AppData.newsSeen]). Alles bleibt auf dem Gerät.
 */
object News {
    /** [at] = 0: Zeitpunkt unbekannt */
    data class Entry(val band: Band, val item: Notifier.Item, val at: Long) {
        val id get() = id(band.id, item.key)
    }

    private val EVERYTHING = NotifySettings(
        on = true, rehearsals = true, songs = true, ideas = true, uploads = true, comments = true,
        notes = true, mentions = true, setlists = true, members = true,
    )

    private fun id(bandId: String, key: String) = "$bandId|$key"

    /** Steckt es in einem Song oder einer Idee, die ich seitdem geöffnet habe? */
    fun opened(data: AppData, item: Notifier.Item) =
        item.demoId != null && item.at > 0 && item.at <= seenSince(data, item.demoId)

    /** Hinweise, die nur auf diesem Gerät entstehen: Kalenderdatei veraltet, Musikdienst abgemeldet */
    private fun icsKeys(data: AppData, band: Band, me: Profile) =
        IcsExport.stale(band, me, data.icsExported).map { (p, gone) -> "ics:${p.id}:${IcsExport.signature(p, gone)}" }

    private fun musicKeys(data: AppData) = data.musicExpired.map { "music:$it" }.toSet()

    /**
     * Band noch nie geprüft (Update oder gerade beigetreten): Altes gilt als gesehen, außer es
     * wartet noch auf mich (Antwort, Bestätigung, ungelesene Erwähnung oder Idee).
     */
    private fun baseline(data: AppData, band: Band, me: Profile, items: List<Notifier.Item>): Set<String> {
        val now = nowMs()
        val waiting = Proposals.views(band, me).filter { Proposals.needsMyAnswer(it, now) }.map { "p:${it.proposal.answerKey}" } +
            newSetlists(band, me).map { "s:${it.id}" }
        val personal = setOf(Notifier.Kind.MENTION, Notifier.Kind.REPLY, Notifier.Kind.IDEA)
        return items.filterNot {
            it.key in waiting || it.key.startsWith("lk:") || it.key.startsWith("bl:") || it.kind in personal
        }.map { it.key }.toSet()
    }

    /** Alles, was ich noch nicht gesehen habe („Band|Schlüssel“). */
    fun unseen(data: AppData): Set<String> {
        val me = data.profile ?: return emptySet()
        return buildSet {
            data.bands.forEach { band ->
                val items = Notifier.items(band, me)
                val seen = data.newsSeen[band.id] ?: baseline(data, band, me, items)
                val known = seen + items.filter { opened(data, it) }.map { it.key }
                Notifier.fresh(items, known, EVERYTHING).forEach { add(id(band.id, it.key)) }
                icsKeys(data, band, me).filter { it !in seen }.forEach { add(id(band.id, it)) }
            }
            (musicKeys(data) - data.newsSeen[""].orEmpty()).forEach { add(id("", it)) }
        }
    }

    /** Zahl an „Neues“ bzw. an der Glocke. */
    fun count(data: AppData): Int = unseen(data).size

    /** Alles bis jetzt gilt als gesehen. */
    fun markSeen(data: AppData): AppData {
        val me = data.profile ?: return data
        val seen = data.bands.associate { b ->
            b.id to (Notifier.items(b, me).map { it.key } + icsKeys(data, b, me)).toSet()
        }
        return data.copy(newsSeen = seen + ("" to musicKeys(data)))
    }

    /** Alle Neuigkeiten, neueste zuerst; ohne bekannten Zeitpunkt ungefähr einsortiert. */
    fun history(data: AppData): List<Entry> {
        val me = data.profile ?: return emptyList()
        return data.bands.flatMap { band ->
            val items = Notifier.items(band, me)
            // Anlegen einer Liste zählt nicht zusätzlich als Änderung
            val created = items.filter { it.key.startsWith("s:") }.associate { it.key.removePrefix("s:") to it.at }
            items.filterNot { it.key.startsWith("sc:") && created[it.key.split(':')[1]]?.let { c -> it.at <= c } == true }
                .map { Entry(band, it, if (it.at > 0) it.at else data.newsAt[band.id]?.get(it.key) ?: 0) }
        }.sortedByDescending { if (it.at > 0) it.at else it.item.about }
    }

    /**
     * Nach jedem Abgleich: neue Bands aufnehmen, Zeitpunkte merken und Überholtes vergessen.
     * null = nichts zu tun. Ändert nur einzelne Einträge, damit gleichzeitig Gesehenes nicht verloren geht.
     */
    fun maintain(data: AppData, now: Long): ((AppData) -> AppData)? {
        val me = data.profile ?: return null
        val first = HashMap<String, Set<String>>()
        val gone = HashMap<String, Set<String>>()
        val times = HashMap<String, Map<String, Long>>()
        data.bands.forEach { band ->
            val items = Notifier.items(band, me)
            val seen = data.newsSeen[band.id]
            if (seen == null) {
                first[band.id] = baseline(data, band, me, items)
            } else {
                val current = items.map { it.key }.toSet() + icsKeys(data, band, me)
                (seen - current).takeIf { it.isNotEmpty() }?.let { gone[band.id] = it }
            }
            val old = data.newsAt[band.id]
            // Beim ersten Mal ist der Zeitpunkt unbekannt (0), danach „jetzt aufgetaucht“
            times[band.id] = items.filter { it.at <= 0 }.associate { it.key to (if (old == null) 0L else old[it.key] ?: now) }
        }
        (data.newsSeen[""].orEmpty() - musicKeys(data)).takeIf { it.isNotEmpty() }?.let { gone[""] = it }
        val left = data.newsSeen.keys - data.bands.map { it.id }.toSet() - ""
        if (first.isEmpty() && gone.isEmpty() && left.isEmpty() && times == data.newsAt) return null
        return { d ->
            val kept = (d.newsSeen - left).mapValues { (band, keys) -> keys - gone[band].orEmpty() }
            d.copy(newsSeen = first + kept, newsAt = times)
        }
    }
}
