package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.mutableIntStateOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.ProposalView
import io.github.fabiannxt.bandplan.data.Proposals

private const val QUARTER = 15 * 60 * 1000L
private const val DAY = 24 * 60 * 60 * 1000L

// ───────────────────────── Neuigkeiten ─────────────────────────

/** Probenvorschläge aller Bands: zustimmen, ablehnen, bearbeiten, Stand sehen. */
@Composable
fun NewsScreen(
    app: UiActions,
    data: AppData,
    onBack: () -> Unit,
    onOpen: (Band, ProposalView) -> Unit,
) {
    val me = data.profile ?: return
    val now = System.currentTimeMillis()

    Page(
        title = "Neuigkeiten",
        onBack = onBack,
        actions = {
            InfoButton(
                "Probenvorschläge",
                "Jedes Mitglied kann im gemeinsamen Kalender eine Zeit als Probe vorschlagen. " +
                    "Erst wenn alle zugestimmt haben, steht die Probe fest und erscheint " +
                    "im Bandkalender. Lehnt jemand ab, ist der Vorschlag vom Tisch.",
            )
        },
    ) {
        val perBand = data.bands.map { band ->
            band to Proposals.views(band, me).filter { it.proposal.e > now - DAY }
        }.filter { it.second.isNotEmpty() }

        if (perBand.isEmpty()) {
            Text(
                "Noch keine Neuigkeiten. Schlag im gemeinsamen Kalender eine Probe vor!",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
            )
        }

        perBand.forEach { (band, views) ->
            if (data.bands.size > 1) SectionTitle(band.title)
            // Zuerst, was meine Antwort braucht
            views.sortedBy { if (Proposals.needsMyAnswer(it, now)) 0 else 1 }.forEach { v ->
                ProposalCard(app, band, v, now, isAdmin = me.pub in band.admins) { onOpen(band, v) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProposalCard(
    app: UiActions,
    band: Band,
    v: ProposalView,
    now: Long,
    isAdmin: Boolean,
    onOpen: () -> Unit,
) {
    var confirmCancel by remember { mutableStateOf(false) }
    val p = v.proposal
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
            Text(p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "${localDate(p.s).format(DAY_TITLE)} · ${timeText(p.s)}–${timeText(p.e, isEnd = true)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (p.place.isNotBlank()) Text(p.place, style = MaterialTheme.typography.bodyMedium)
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
                    v.status == ProposalStatus.OPEN && p.e > now -> TextButton(
                        onClick = { app.answer(band, p, v.myAnswer != true) },
                    ) {
                        Text(if (v.myAnswer == true) "Doch absagen" else "Doch zusagen")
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
            text = { Text("Die Probe verschwindet für alle Mitglieder.") },
            confirmButton = {
                TextButton(onClick = { app.cancelProposal(band, p.id); confirmCancel = false }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Abbrechen") } },
        )
    }
}

// ───────────────────────── Probe vorschlagen ─────────────────────────

/** Zuletzt benutzte Titel und Orte (neueste zuerst) für Vorschläge beim Tippen. */
fun recentTitlesAndPlaces(data: AppData): Pair<List<String>, List<String>> {
    val all = data.bands
        .flatMap { b -> b.myProposals + b.members.values.flatMap { it.proposals } }
        .sortedByDescending { it.created }
    fun pick(values: List<String>) = values.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
    return pick(all.map { it.title }) to pick(all.map { it.place })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProposeScreen(
    band: Band,
    start: Long,
    end: Long,
    titles: List<String>,
    places: List<String>,
    onBack: () -> Unit,
    initial: Proposal? = null,
    onDelete: (() -> Unit)? = null,
    onSend: (title: String, place: String, start: Long, end: Long) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    var title by rememberSaveable { mutableStateOf(initial?.title ?: titles.firstOrNull() ?: "Bandprobe") }
    var place by rememberSaveable { mutableStateOf(initial?.place ?: places.firstOrNull() ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    var day by rememberSaveable { mutableStateOf(localDate(start).toString()) }
    var from by rememberSaveable { mutableIntStateOf(minuteOfDay(start)) }
    var to by rememberSaveable { mutableIntStateOf(minuteOfDay(end).let { if (it == 0) 24 * 60 else it }) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }

    val date = LocalDate.parse(day)
    val s = date.atStartOfDay(zone).toInstant().toEpochMilli() + from * 60_000L
    val e = date.atStartOfDay(zone).toInstant().toEpochMilli() + to * 60_000L

    Page(
        title = if (initial == null) "Probe vorschlagen" else "Probe bearbeiten",
        onBack = onBack,
        actions = {
            if (onDelete != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
                }
            }
            InfoButton(
                if (initial == null) "Probe vorschlagen" else "Probe bearbeiten",
                if (initial == null) {
                    "Alle Mitglieder von „${band.title}“ bekommen den Vorschlag unter Neuigkeiten. " +
                        "Sobald alle zugestimmt haben, steht die Probe im Bandkalender."
                } else {
                    "Titel und Ort kannst du einfach ändern. Änderst du Tag oder Uhrzeit, " +
                        "müssen alle Mitglieder neu zustimmen."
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
        Button(
            onClick = { onSend(title.trim(), place.trim(), s, e) },
            enabled = title.isNotBlank() && e > s && e > System.currentTimeMillis(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(if (initial == null) Icons.Default.Add else Icons.Default.Check, contentDescription = null)
            Text(if (initial == null) "  Vorschlagen" else "  Speichern")
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Probe löschen?") },
            text = { Text("Die Probe verschwindet für alle Mitglieder.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }

    when (picking) {
        "day" -> {
            val today = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val state = rememberDatePickerState(
                initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                selectableDates = object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today
                },
            )
            DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let {
                            day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()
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

private fun minuteOfDay(ms: Long): Int {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime()
    return t.hour * 60 + t.minute
}

private fun hm(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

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
