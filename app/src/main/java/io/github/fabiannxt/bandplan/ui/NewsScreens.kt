package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.layout.Arrangement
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
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.ProposalView
import io.github.fabiannxt.bandplan.data.Proposals

private const val QUARTER = 15 * 60 * 1000L
private const val DAY = 24 * 60 * 60 * 1000L

// ───────────────────────── Neuigkeiten ─────────────────────────

/** Probenvorschläge aller Bands: zustimmen, ablehnen, zurückziehen, Stand sehen. */
@Composable
fun NewsScreen(app: UiActions, data: AppData, onBack: () -> Unit) {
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
                ProposalCard(app, band, v, now)
            }
        }
    }
}

@Composable
private fun ProposalCard(app: UiActions, band: Band, v: ProposalView, now: Long) {
    val p = v.proposal
    val needsMe = Proposals.needsMyAnswer(v, now)
    val container = when {
        needsMe -> MaterialTheme.colorScheme.primaryContainer
        v.status == ProposalStatus.ACCEPTED -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    Card(colors = CardDefaults.cardColors(container), modifier = Modifier.fillMaxWidth()) {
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
                    v.mine -> TextButton(onClick = { app.withdraw(band, p.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Text(if (v.status == ProposalStatus.ACCEPTED) "  Absagen" else "  Zurückziehen")
                    }
                    needsMe -> {
                        FilledTonalIconButton(onClick = { app.answer(band, p.id, false) }) {
                            Icon(Icons.Default.Close, contentDescription = "Ablehnen")
                        }
                        FilledIconButton(onClick = { app.answer(band, p.id, true) }) {
                            Icon(Icons.Default.Check, contentDescription = "Zustimmen")
                        }
                    }
                    v.status == ProposalStatus.OPEN && p.e > now -> TextButton(
                        onClick = { app.answer(band, p.id, v.myAnswer != true) },
                    ) {
                        Text(if (v.myAnswer == true) "Doch absagen" else "Doch zusagen")
                    }
                }
            }
        }
    }
}

// ───────────────────────── Probe vorschlagen ─────────────────────────

@Composable
fun ProposeScreen(
    band: Band,
    start: Long,
    end: Long,
    onBack: () -> Unit,
    onSend: (title: String, place: String, start: Long, end: Long) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("Bandprobe") }
    var place by rememberSaveable { mutableStateOf("") }
    var s by rememberSaveable { mutableLongStateOf(start - start % QUARTER) }
    var e by rememberSaveable { mutableLongStateOf(maxOf(end - end % QUARTER, start - start % QUARTER + QUARTER)) }

    Page(
        title = "Probe vorschlagen",
        onBack = onBack,
        actions = {
            InfoButton(
                "Probe vorschlagen",
                "Alle Mitglieder von „${band.title}“ bekommen den Vorschlag unter Neuigkeiten. " +
                    "Sobald alle zugestimmt haben, steht die Probe im Bandkalender.",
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
        OutlinedTextField(
            value = place,
            onValueChange = { place = it.take(80) },
            label = { Text("Ort") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(8.dp)) {
                Stepper("Tag", localDate(s).format(DAY_TITLE)) { dir ->
                    s += dir * DAY
                    e += dir * DAY
                }
                Stepper("Beginn", timeText(s)) { dir ->
                    val ns = s + dir * QUARTER
                    if (ns < e) s = ns
                }
                Stepper("Ende", timeText(e, isEnd = true)) { dir ->
                    val ne = e + dir * QUARTER
                    if (ne > s) e = ne
                }
            }
        }
        Button(
            onClick = { onSend(title.trim(), place.trim(), s, e) },
            enabled = title.isNotBlank() && e > System.currentTimeMillis(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text("  Vorschlagen")
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, onStep: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp).padding(start = 8.dp),
        )
        IconButton(onClick = { onStep(-1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "$label früher")
        }
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onStep(1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "$label später")
        }
    }
}
