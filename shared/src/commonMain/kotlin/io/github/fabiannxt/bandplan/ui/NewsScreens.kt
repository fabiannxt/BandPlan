package io.github.fabiannxt.bandplan.ui

import kotlinx.datetime.LocalDate
import io.github.fabiannxt.bandplan.data.nowMs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.News
import io.github.fabiannxt.bandplan.Notifier
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Draft
import io.github.fabiannxt.bandplan.data.Occurrence
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.ProposalView
import io.github.fabiannxt.bandplan.data.Proposals
import io.github.fabiannxt.bandplan.data.Repeat
import io.github.fabiannxt.bandplan.data.Scope


/** „Jede Woche dienstags“, „Alle 2 Wochen freitags · bis 31.3.“ */
fun repeatText(p: Proposal): String? {
    val r = p.repeat ?: return null
    val day = localDate(p.s).format(WEEKDAY).lowercase() + "s"
    val rhythm = if (r.weeks == 1) "Jede Woche" else "Alle ${r.weeks} Wochen"
    val until = r.until?.let { " · bis ${localDate(it).format(SHORT_DATE)}" }.orEmpty()
    return "$rhythm $day$until"
}

// ───────────────────────── Neuigkeiten ─────────────────────────

/** Probenvorschläge aller Bands: zustimmen, ablehnen, bearbeiten, Stand sehen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(
    app: UiActions,
    data: AppData,
    onBack: () -> Unit,
    onSettings: () -> Unit = {},
    /** Song öffnen (z. B. nach einer Erwähnung) */
    onOpenDemo: (Band, String) -> Unit = { _, _ -> },
    /** Setlists der Band öffnen (aus dem Verlauf) */
    onOpenSetlists: (Band) -> Unit = {},
    onOpen: (Band, ProposalView, Int) -> Unit,
) {
    val me = data.profile ?: return
    val now = nowMs()

    // Seite offen = gesehen: Zahl in der Leiste verschwindet, „NEU“ bleibt für dieses Mal stehen
    val unseen = remember(data) { News.unseen(data) }
    androidx.compose.runtime.LaunchedEffect(unseen) {
        if (unseen.isNotEmpty()) {
            lastNew = unseen
            app.markNewsSeen()
        }
    }
    val marked = lastNew + unseen

    Page(
        title = "Neuigkeiten",
        onBack = onBack,
        actions = {
            InfoButton(
                "Neuigkeiten",
                "Jedes Mitglied kann im gemeinsamen Kalender eine Probe vorschlagen, auch " +
                    "regelmäßig wiederkehrend. Erst wenn alle zugestimmt haben, steht sie fest " +
                    "und erscheint im Bandkalender. Lehnt jemand ab, ist der Vorschlag vom Tisch.\n\n" +
                    "Hier stehen außerdem Erwähnungen, Antworten an dich, neue Songideen, neue Setlists und Hinweise, " +
                    "wenn du etwas tun musst.\n\n" +
                    "Unter „Verlauf“ findest du alles Bisherige, das Neueste oben. Die Zahl in der Leiste zählt nur, " +
                    "was du noch nicht gesehen hast; sobald du diese Seite öffnest, ist sie weg.",
            )
        },
    ) {
        val perBand = data.bands.map { band ->
            band to Proposals.views(band, me).filter { Proposals.isCurrent(it.proposal, now) }
        }.filter { it.second.isNotEmpty() }
        val linker = rememberLinker(app)
        MusicExpiredCards(app, data)
        val newLists = data.bands.flatMap { b -> newSetlists(b, me).map { b to it } }

        // Erwähnungen (@Name) und Antworten an mich in Kommentaren und Notizen, bis ich den Song öffne
        val mentions = data.bands.flatMap { b -> 
            newMentions(
                data, b, me,
                io.github.fabiannxt.bandplan.data.Demos.merge(b, me) + io.github.fabiannxt.bandplan.data.Ideas.merge(b, me),
            )
        }
        mentions.forEach { m ->
            Card(
                onClick = { onOpenDemo(m.band, m.demo.id) },
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val who = m.band.members[m.by]?.name ?: "Jemand"
                    Text(
                        (if (m.answer) "ANTWORT · " else "@DICH · ") + "$who in „${m.demo.title}“" + if (data.bands.size > 1) " · ${m.band.title}" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        mentionText(m.text, bandNames(m.band, me), MaterialTheme.colorScheme.primary),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        if (io.github.fabiannxt.bandplan.data.Ideas.isIdea(m.demo.id)) "Antippen öffnet die Songidee" else "Antippen öffnet den Song",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Songideen: neue Ideen und neue Spuren anderer, bis ich sie öffne
        val ideas = data.bands.flatMap { b -> ideaNews(data, b, me) }
        ideas.forEach { n ->
            Card(
                onClick = { onOpenDemo(n.band, n.idea.id) },
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        n.text + if (data.bands.size > 1) " · ${n.band.title}" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(n.idea.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Antippen öffnet die Songidee",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Kalenderdatei veraltet: Probe hat sich geändert oder wurde abgesagt (gewünscht 21.12.2026)
        val staleIcs = data.bands.flatMap { b ->
            io.github.fabiannxt.bandplan.data.IcsExport.stale(b, me, data.icsExported).map { b to it }
        }
        staleIcs.forEach { (band, pair) ->
            val (p, gone) = pair
            androidx.compose.runtime.key(p.id) {
            val saveNew = rememberCreateFile("text/calendar") { file ->
                if (file != null && app.writeTextFile(file, io.github.fabiannxt.bandplan.data.IcsExport.proposal(p, nowMs(), cancelled = gone))) {
                    app.markIcsExported(p.id, io.github.fabiannxt.bandplan.data.IcsExport.signature(p, gone))
                }
            }
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Kalender nicht mehr aktuell" + if (data.bands.size > 1) " · ${band.title}" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        if (gone) "„${p.title}“ wurde abgesagt – in deinem Kalender steht sie noch."
                        else "„${p.title}“ hat sich geändert – dein Kalender zeigt noch den alten Stand.",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Neue Kalenderdatei speichern und per Doppelklick öffnen – Outlook " +
                            (if (gone) "entfernt die Termine." else "ersetzt die alten Termine."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    androidx.compose.material3.Button(onClick = {
                        saveNew("Probe ${p.title}.ics".replace(Regex("[^A-Za-z0-9ÄÖÜäöüß ._-]"), ""))
                    }) { Text(if (gone) "Absage-Datei speichern" else "Neue Kalenderdatei speichern") }
                }
            }
            }
        }

        // Konto-Verknüpfung bestätigen (gewünscht 21.12.2026)
        val linkAsks = data.bands.flatMap { b -> io.github.fabiannxt.bandplan.data.Persons.linkRequests(b, me).map { b to it } }
        linkAsks.forEach { (band, m) ->
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Konten verknüpfen" + if (data.bands.size > 1) " · ${band.title}" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text("„${m.name}“ sagt: Das bin auch ich.", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Wenn ihr dieselbe Person seid (z. B. Handy und PC), zählt ihr dann als eine Person: " +
                            "eine Stimme bei Proben, Termine beider Geräte im Kalender.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Button(onClick = { app.linkAccount(band, m.id) }) { Text("Ja, das bin ich") }
                    }
                    Text(
                        "Nicht du? Dann ignorier das einfach – ohne deine Bestätigung passiert nichts.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // Musik-Schnittmenge: meine Playlists fehlen noch
        val blendAsks = data.bands.flatMap { b -> io.github.fabiannxt.bandplan.data.Blends.waitingForMe(b, me).map { b to it } }
        blendAsks.forEach { (band, b) ->
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Musik-Schnittmenge" + if (data.bands.size > 1) " · ${band.title}" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text("„${b.title}“ wartet auf deine Playlists", style = MaterialTheme.typography.titleMedium)
                    Text("Zu finden unter ${if (band.pair) "Playlists" else "Setlists"}, ganz oben.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        newLists.forEach { (band, list) ->
            Card(
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Neue Liste von ${list.creatorName}" + if (data.bands.size > 1) " · ${band.title}" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(list.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Als eigene Playlist übernehmen?", style = MaterialTheme.typography.bodyMedium)
                    LinkButtons(app, emptySet(), onSettings) { service -> linker(band, list.id, service) }
                    TextButton(
                        onClick = { app.dismissSetlistQuestion(band, list.id) },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text("Nein danke") }
                }
            }
        }

        // Verlauf (gewünscht 26.12.2026): alles Bisherige; was oben schon als Karte steht, nicht doppelt
        val history = remember(data) {
            val cards = mentions.map { m -> m.demo.id to m.at }.toSet()
            val openIdeas = ideas.associate { it.idea.id to seenSince(data, it.idea.id) }
            News.history(data).filterNot { e ->
                val id = e.item.demoId ?: return@filterNot false
                (e.item.kind == Notifier.Kind.MENTION || e.item.kind == Notifier.Kind.REPLY) && (id to e.at) in cards ||
                    e.item.kind == Notifier.Kind.IDEA && id in openIdeas && e.at > openIdeas.getValue(id)
            }
        }
        if (perBand.isEmpty() && newLists.isEmpty() && mentions.isEmpty() && ideas.isEmpty() && data.musicExpired.isEmpty() && linkAsks.isEmpty() && blendAsks.isEmpty() && staleIcs.isEmpty() && history.isEmpty()) {
            Text(
                if (data.bands.isNotEmpty() && data.bands.all { it.pair }) "Noch keine Neuigkeiten."
                else "Noch keine Neuigkeiten. Schlag im gemeinsamen Kalender eine Probe vor!",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
            )
        }

        perBand.forEach { (band, views) ->
            if (data.bands.size > 1) SectionTitle(band.title)
            // Zuerst, was meine Antwort braucht; dann anstehende Proben nach Datum (nächste zuerst);
            // zuletzt vergangene (jüngste zuerst)
            views.sortedWith(
                compareBy(
                    { if (Proposals.needsMyAnswer(it, now)) 0 else 1 },
                    { if (Proposals.next(it.proposal, now) != null) 0 else 1 },
                    { Proposals.next(it.proposal, now)?.s ?: -it.proposal.s },
                ),
            ).forEach { v ->
                val next = Proposals.next(v.proposal, now)
                ProposalCard(app, band, me, v, next, now, isAdmin = me.pub in band.admins) {
                    onOpen(band, v, next?.index ?: 0)
                }
            }
        }

        if (history.isNotEmpty()) {
            SectionTitle("Verlauf")
            var shown by rememberSaveable { mutableIntStateOf(HISTORY_STEP) }
            Card(
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                history.take(shown).forEachIndexed { i, e ->
                    if (i > 0) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HistoryRow(e, isNew = e.id in marked, showBand = data.bands.size > 1, me = me, open = when {
                        e.item.demoId != null -> ({ onOpenDemo(e.band, e.item.demoId) })
                        e.item.kind == Notifier.Kind.SETLIST -> ({ onOpenSetlists(e.band) })
                        else -> null
                    })
                }
            }
            if (history.size > shown) {
                TextButton(onClick = { shown += HISTORY_STEP }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Ältere anzeigen (${history.size - shown})")
                }
            }
        }
    }
}

/** So viele Einträge zeigt der Verlauf zuerst und je Tipp auf „Ältere anzeigen“ mehr. */
private const val HISTORY_STEP = 30

/** Was beim letzten Öffnen neu war: bleibt markiert, auch wenn man kurz einen Song öffnet. */
private var lastNew by mutableStateOf(emptySet<String>())

/** Eine Zeile im Verlauf der Neuigkeiten. */
@Composable
private fun HistoryRow(
    e: News.Entry, isNew: Boolean, showBand: Boolean, me: io.github.fabiannxt.bandplan.data.Profile, open: (() -> Unit)?,
) {
    Column(
        Modifier.fillMaxWidth().then(if (open != null) Modifier.clickable(onClick = open) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val info = listOfNotNull(
            e.at.takeIf { it > 0 }?.let { shortDateTimeText(it) },
            e.band.title.takeIf { showBand },
        ).joinToString(" · ")
        if (isNew || info.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isNew) TeTag("NEU", MaterialTheme.colorScheme.primary, filled = true, onFill = MaterialTheme.colorScheme.onPrimary)
                Text(info, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            mentionText(e.item.text, bandNames(e.band, me), MaterialTheme.colorScheme.primary),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isNew) FontWeight.SemiBold else null,
            maxLines = 4,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProposalCard(
    app: UiActions,
    band: Band,
    me: io.github.fabiannxt.bandplan.data.Profile,
    v: ProposalView,
    next: Occurrence?,
    now: Long,
    isAdmin: Boolean,
    onOpen: () -> Unit,
) {
    var confirmCancel by remember { mutableStateOf(false) }
    val p = v.proposal
    val shown = next ?: Proposals.occurrence(p, 0)
    // Am PC: Probe als Kalenderdatei speichern (Doppelklick öffnet sie in Outlook)
    val saveIcs = rememberCreateFile("text/calendar") { file ->
        if (file != null && app.writeTextFile(file, io.github.fabiannxt.bandplan.data.IcsExport.proposal(p, nowMs()))) {
            app.markIcsExported(p.id, io.github.fabiannxt.bandplan.data.IcsExport.signature(p, false))
        }
    }
    val needsMe = Proposals.needsMyAnswer(v, now)
    val container = when {
        needsMe -> MaterialTheme.colorScheme.primaryContainer
        v.status == ProposalStatus.ACCEPTED -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    Card(
        onClick = onOpen,
        enabled = v.mine,
        colors = CardDefaults.cardColors(
            containerColor = container,
            disabledContainerColor = container,
            disabledContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                when {
                    v.status == ProposalStatus.ACCEPTED -> "Probe steht fest ♪"
                    v.status == ProposalStatus.DECLINED -> "Abgelehnt von ${v.no.joinToString(", ")}"
                    v.mine -> "Dein Vorschlag"
                    else -> "Vorschlag von ${v.byName}"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (v.status == ProposalStatus.DECLINED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
            )
            Text(shown?.title ?: p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            repeatText(p)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (shown != null) {
                Text(
                    (if (p.repeat != null) "Nächste: " else "") +
                        "${localDate(shown.s).format(DAY_TITLE)} · " +
                        "${timeText(shown.s)}–${timeText(shown.e, isEnd = true)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (shown.place.isNotBlank()) Text(shown.place, style = MaterialTheme.typography.bodyMedium)
                if (shown.notes.isNotBlank()) {
                    Text(
                        shown.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (v.status != ProposalStatus.DECLINED) RoomRow(app, band, me, p, shown)
            }
            if (!v.mine && v.status != ProposalStatus.DECLINED) {
                val mine = Proposals.conflicts(
                    Proposals.occurrences(p, now, now + 56L * 24 * 60 * 60 * 1000),
                    listOf("ich" to band.myBusy),
                )["ich"].orEmpty()
                if (mine.isNotEmpty()) {
                    Text(
                        "⚠ " + if (p.repeat == null) "Laut deinem Kalender hast du da schon etwas vor."
                        else "An ${mine.size} Terminen hast du laut Kalender schon etwas vor: " +
                            mine.take(5).joinToString(", ") { localDate(it.s).format(SHORT_DATE) } +
                            if (mine.size > 5) " …" else "",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (v.status == ProposalStatus.OPEN) {
                Text(
                    "${v.yes.size} von ${v.yes.size + v.waiting.size} dabei · " +
                        "wartet auf ${v.waiting.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    v.mine -> TextButton(onClick = onOpen) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Text("  Bearbeiten")
                    }
                    needsMe -> {
                        FilledTonalIconButton(onClick = { app.answer(band, p, false) }) {
                            Icon(Icons.Default.Close, contentDescription = "Ablehnen")
                        }
                        FilledIconButton(onClick = { app.answer(band, p, true) }) {
                            Icon(Icons.Default.Check, contentDescription = "Zustimmen")
                        }
                    }
                    v.status == ProposalStatus.OPEN -> TextButton(
                        onClick = { app.answer(band, p, v.myAnswer != true) },
                    ) {
                        Text(if (v.myAnswer == true) "Doch absagen" else "Doch zusagen")
                    }
                }
                if (app.isComputer && v.status == ProposalStatus.ACCEPTED) {
                    TextButton(onClick = { saveIcs("Probe ${p.title}.ics".replace(Regex("[^A-Za-z0-9ÄÖÜäöüß ._-]"), "")) }) {
                        Text("Als Kalenderdatei")
                    }
                }
                if (!v.mine && isAdmin) {
                    IconButton(onClick = { confirmCancel = true }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Probe löschen",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("„${p.title}“ löschen?") },
            text = {
                Text(
                    if (p.repeat != null) "Die ganze Serie verschwindet für alle Mitglieder."
                    else "Die Probe verschwindet für alle Mitglieder.",
                )
            },
            confirmButton = {
                TextButton(onClick = { app.cancelProposal(band, p.id); confirmCancel = false }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Abbrechen") } },
        )
    }
}

// ───────────────────────── Probe vorschlagen / bearbeiten ─────────────────────────

/** Zuletzt benutzte Titel und Orte (neueste zuerst) für Vorschläge beim Tippen. */
fun recentTitlesAndPlaces(data: AppData): Pair<List<String>, List<String>> {
    val all = data.bands
        .flatMap { b -> b.myProposals + b.members.values.flatMap { it.proposals } }
        .sortedByDescending { it.created }
    fun pick(values: List<String>) = values.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
    return pick(all.map { it.title }) to pick(all.map { it.place })
}

/**
 * Formular für neue Proben ([initial] = null) und zum Bearbeiten eines Termins.
 * Bei Serien ([isSeries]) wird beim Speichern und Löschen gefragt, für welche Termine.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProposeScreen(
    band: Band,
    start: Long,
    end: Long,
    titles: List<String>,
    places: List<String>,
    onBack: () -> Unit,
    initial: Occurrence? = null,
    initialRepeat: Repeat? = null,
    isSeries: Boolean = false,
    onDelete: ((Scope) -> Unit)? = null,
    /** Gibt einen Warntext zurück, wenn jemand zu dieser Zeit nicht kann. */
    checkConflicts: (Draft) -> String? = { null },
    onSend: (Draft, Scope) -> Unit,
) {
    var warning by remember { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf(initial?.title ?: titles.firstOrNull() ?: "Bandprobe") }
    var place by rememberSaveable { mutableStateOf(initial?.place ?: places.firstOrNull() ?: "") }
    var notes by rememberSaveable { mutableStateOf(initial?.notes ?: "") }
    var day by rememberSaveable { mutableStateOf(localDate(start).toString()) }
    var from by rememberSaveable { mutableIntStateOf(minuteOfDay(start)) }
    var to by rememberSaveable { mutableIntStateOf(minuteOfDay(end).let { if (it == 0) 24 * 60 else it }) }
    var repeatOn by rememberSaveable { mutableStateOf(initialRepeat != null) }
    var weeks by rememberSaveable { mutableIntStateOf(initialRepeat?.weeks ?: 1) }
    var until by rememberSaveable { mutableStateOf(initialRepeat?.until?.let { localDate(it).toString() }) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var askScope by remember { mutableStateOf<String?>(null) } // "save" oder "delete"

    val date = LocalDate.parse(day)
    val s = date.startMs() + from * 60_000L
    val e = date.startMs() + to * 60_000L
    fun draft() = Draft(
        title = title.trim(), place = place.trim(), notes = notes.trim(), s = s, e = e,
        repeat = if (repeatOn) {
            Repeat(weeks, until?.let { LocalDate.parse(it).plusDays(1).startMs() - 1 })
        } else {
            null
        },
    )

    Page(
        title = if (initial == null) "Probe vorschlagen" else "Probe bearbeiten",
        onBack = onBack,
        actions = {
            if (onDelete != null) {
                IconButton(onClick = { askScope = "delete" }) {
                    Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
                }
            }
            InfoButton(
                if (initial == null) "Probe vorschlagen" else "Probe bearbeiten",
                if (initial == null) {
                    "Alle Mitglieder von „${band.title}“ bekommen den Vorschlag unter Neuigkeiten. " +
                        "Sobald alle zugestimmt haben, steht die Probe im Bandkalender. " +
                        "Bei wiederkehrenden Proben stimmen alle einmal für die ganze Serie zu."
                } else {
                    "Titel, Ort und Notizen kannst du einfach ändern. Änderst du die Uhrzeit für " +
                        "alle oder ab einem Termin, müssen alle neu zustimmen. Einen einzelnen " +
                        "Termin kannst du ohne neue Abstimmung verschieben."
                },
            )
        },
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(60) },
            label = { Text("Titel") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Suggestions(titles, title) { title = it }
        OutlinedTextField(
            value = place,
            onValueChange = { place = it.take(80) },
            label = { Text("Ort") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Suggestions(places, place) { place = it }

        Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
            PickerRow("Tag", date.format(DAY_TITLE)) { picking = "day" }
            PickerRow("Beginn", hm(from)) { picking = "from" }
            PickerRow("Ende", hm(to)) { picking = "to" }
        }
        if (e <= s) {
            Text("Das Ende muss nach dem Beginn liegen.", color = MaterialTheme.colorScheme.error)
        }

        Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
            ListItem(
                headlineContent = { Text("Wiederholen") },
                trailingContent = { Switch(checked = repeatOn, onCheckedChange = { repeatOn = it }) },
                colors = transparentItem(),
            )
            if (repeatOn) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (1..4).forEach { w ->
                        FilterChip(
                            selected = weeks == w,
                            onClick = { weeks = w },
                            label = { Text(if (w == 1) "Jede Woche" else "Alle $w Wochen") },
                        )
                    }
                }
                ListItem(
                    overlineContent = { Text("Bis") },
                    headlineContent = {
                        Text(
                            until?.let { LocalDate.parse(it).format(DAY_TITLE) } ?: "Ohne Ende",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    trailingContent = {
                        if (until != null) {
                            IconButton(onClick = { until = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Ohne Ende")
                            }
                        }
                    },
                    modifier = Modifier.clickable { picking = "until" },
                    colors = transparentItem(),
                )
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it.take(500) },
            label = { Text("Notizen (freiwillig)") },
            placeholder = { Text("z. B. Setlist, bitte Kabel mitbringen …") },
            minLines = 2,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                val w = checkConflicts(draft())
                when {
                    w != null -> warning = w
                    isSeries -> askScope = "save"
                    else -> onSend(draft(), Scope.ALL)
                }
            },
            enabled = title.isNotBlank() && e > s && (e > nowMs() || repeatOn),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(if (initial == null) Icons.Default.Add else Icons.Default.Check, contentDescription = null)
            Text(if (initial == null) "  Vorschlagen" else "  Speichern")
        }
    }

    // Warnung: Jemand kann zu dieser Zeit nicht
    warning?.let { text ->
        AlertDialog(
            onDismissRequest = { warning = null },
            title = { Text("Nicht alle können") },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = {
                    warning = null
                    if (isSeries) askScope = "save" else onSend(draft(), Scope.ALL)
                }) { Text(if (initial == null) "Trotzdem vorschlagen" else "Trotzdem speichern") }
            },
            dismissButton = { TextButton(onClick = { warning = null }) { Text("Zeit ändern") } },
        )
    }

    // Für welche Termine? (nur bei Serien)
    askScope?.let { what ->
        val deleting = what == "delete"
        val finish = { scope: Scope ->
            askScope = null
            if (deleting) onDelete?.invoke(scope) else onSend(draft(), scope)
        }
        if (!isSeries && deleting) {
            AlertDialog(
                onDismissRequest = { askScope = null },
                title = { Text("Probe löschen?") },
                text = { Text("Die Probe verschwindet für alle Mitglieder.") },
                confirmButton = {
                    TextButton(onClick = { finish(Scope.ALL) }) {
                        Text("Löschen", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = { askScope = null }) { Text("Abbrechen") } },
            )
        } else {
            AlertDialog(
                onDismissRequest = { askScope = null },
                title = { Text(if (deleting) "Was löschen?" else "Änderung gilt für …") },
                text = {
                    Column {
                        listOf(
                            Scope.SINGLE to "Nur diese Probe",
                            Scope.FROM to "Diese und alle folgenden",
                            Scope.ALL to "Alle Proben der Serie",
                        ).forEach { (scope, label) ->
                            TextButton(onClick = { finish(scope) }, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    label,
                                    color = if (deleting) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { askScope = null }) { Text("Abbrechen") } },
            )
        }
    }

    when (picking) {
        "day", "until" -> {
            val today = today().utcMs()
            val initialDate = if (picking == "until") until?.let { LocalDate.parse(it) } ?: date.plusWeeks(8) else date
            val state = rememberDatePickerState(
                initialSelectedDateMillis = initialDate.utcMs(),
                selectableDates = object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today
                },
            )
            DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let {
                            val chosen = utcDate(it).toString()
                            if (picking == "until") until = chosen else day = chosen
                        }
                        picking = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Abbrechen") } },
            ) { DatePicker(state = state) }
        }
        "from", "to" -> {
            val current = if (picking == "from") from else to % (24 * 60)
            val state = rememberTimePickerState(
                initialHour = current / 60,
                initialMinute = current % 60,
                is24Hour = true,
            )
            AlertDialog(
                onDismissRequest = { picking = null },
                title = { Text(if (picking == "from") "Beginn" else "Ende") },
                text = { TimePicker(state = state) },
                confirmButton = {
                    TextButton(onClick = {
                        val minutes = state.hour * 60 + state.minute
                        if (picking == "from") {
                            val length = to - from
                            from = minutes
                            // Dauer beibehalten, wenn möglich
                            if (to <= from) to = minOf(from + maxOf(length, 60), 24 * 60)
                        } else {
                            to = if (minutes == 0) 24 * 60 else minutes
                        }
                        picking = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Abbrechen") } },
            )
        }
    }
}


private fun hm(minutes: Int) = "${pad2(minutes / 60)}:${pad2(minutes % 60)}"

@Composable
private fun PickerRow(label: String, value: String, onClick: () -> Unit) {
    ListItem(
        overlineContent = { Text(label) },
        headlineContent = { Text(value, style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = transparentItem(),
    )
}

/** Bereits benutzte Werte als antippbare Chips (passend zum Getippten). */
@Composable
private fun Suggestions(values: List<String>, current: String, onPick: (String) -> Unit) {
    val shown = values.filter {
        it != current && (current.isBlank() || it.contains(current.trim(), ignoreCase = true))
    }
    if (shown.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shown.forEach { value ->
            SuggestionChip(onClick = { onPick(value) }, label = { Text(value) })
        }
    }
}
