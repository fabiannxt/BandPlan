package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.together.Cut
import io.github.fabiannxt.bandplan.together.Take
import io.github.fabiannxt.bandplan.together.TakePart
import io.github.fabiannxt.bandplan.together.Together
import io.github.fabiannxt.bandplan.together.Trust

/** Eine gemeinsame Aufnahme: anhören, mischen, zuschneiden, behalten oder verwerfen. */
@Composable
fun TakeScreen(app: UiActions, band: Band, me: Profile, takeId: String, onBack: () -> Unit) {
    val together = app.together ?: return
    val state by together.ui.collectAsState()
    val t = state.takes.firstOrNull { it.id == takeId }
    if (t == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val c = MaterialTheme.colorScheme
    val working = state.working[takeId]
    val saving = state.saving[takeId]
    var renaming by remember { mutableStateOf(false) }
    /** Ausschnitt, der behalten werden soll */
    var keeping by remember { mutableStateOf<Cut?>(null) }
    val playId = Together.PLAY_PREFIX + t.id
    val ready = t.parts.filter { it.ready.isNotEmpty() }
    val mixer = AudioHub.mixer
    val mine = mixer.active && mixer.demoId == playId

    fun play(sec: Double) {
        val ms = (sec * 1000).toLong()
        if (mine) {
            if (mixer.ready) {
                mixer.seek(ms)
                if (mixer.paused) mixer.toggle()
            }
            return
        }
        AudioHub.playMix(
            NowPlaying(band.id, playId, t.title, "Aufnahme · " + if (ready.size == 1) "1 Spur" else "${ready.size} Spuren"),
            playId, ready.map { MixPlayer.Source(it.memberId, it.title, together.path(t, it)) }, ms,
        )
    }

    Page(
        title = "Aufnahme",
        onBack = onBack,
        actions = {
            IconButton(onClick = { together.star(t.id, !t.star) }) {
                Icon(Icons.Default.Star, contentDescription = if (t.star) "Markierung entfernen" else "Markieren", tint = if (t.star) c.primary else c.outlineVariant)
            }
            IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, contentDescription = "Umbenennen") }
            IconButton(onClick = {
                if (mine) AudioHub.stop()
                together.trash(t.id, true)
                onBack()
            }) { Icon(Icons.Default.Delete, contentDescription = "In den Papierkorb", tint = c.error) }
        },
    ) {
        state.message?.let { MessageCard(it) { together.clearMessage() } }
        Text(t.title, style = MaterialTheme.typography.titleLarge)
        Text(
            listOfNotNull(
                date(t.created), t.lengthSec.takeIf { it > 0 }?.let { duration((it * 1000).toLong()) },
                t.bpm.takeIf { it > 0 }?.let { "${bpmText(it)} BPM" }, t.keptAs.takeIf { it.isNotEmpty() }?.let { "behalten" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
        )
        if (t.problem.isNotEmpty()) Text(t.problem, color = c.error)

        if (!t.mine) {
            OwnPart(together, t, inSession = state.session?.connected == true)
            return@Page
        }
        if (working != null) {
            Text("Spuren werden ausgerichtet …", style = MaterialTheme.typography.titleSmall)
            LinearProgressIndicator(progress = { working }, modifier = Modifier.fillMaxWidth())
        }
        if (t.missing.isNotEmpty()) {
            Text("Es fehlt noch: " + t.missing.joinToString { it.title }, style = MaterialTheme.typography.titleSmall)
            Text(
                "Die Spur kommt, sobald das Gerät wieder in deiner Sitzung ist. Du kannst auch ohne sie weitermachen; sie wird später ergänzt.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
            )
            if (!t.done && working == null && t.parts.any { it.raw.isNotEmpty() }) {
                OutlinedButton(onClick = { together.finishNow(t.id) }, modifier = Modifier.fillMaxWidth()) { Text("Ohne fehlende Spuren weiter") }
            }
        } else if (!t.done && working == null && t.stopNs > 0 && t.parts.any { it.raw.isNotEmpty() }) {
            OutlinedButton(onClick = { together.again(t.id) }, modifier = Modifier.fillMaxWidth()) { Text("Nochmal ausrichten") }
        }
        if (ready.isEmpty()) return@Page

        // Anhören und mischen
        Surface(color = c.surfaceContainerLow, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Anhören", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (mine && mixer.ready) "${duration(mixer.position)} / ${duration(mixer.length)}" else if (ready.size == 1) "1 Spur" else if (ready.size == 2) "Beide Spuren zusammen" else "Alle ${ready.size} Spuren zusammen",
                            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                        )
                    }
                    if (mine && !mixer.ready) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    else FilledIconButton(onClick = { if (mine) mixer.toggle() else play(t.lead) }) {
                        Icon(
                            if (mine && !mixer.paused) Instruments.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (mine && !mixer.paused) "Pause" else "Abspielen",
                        )
                    }
                }
                if (mine && mixer.ready) {
                    val len = mixer.length.coerceAtLeast(1)
                    Slider(
                        value = (mixer.position.toFloat() / len).coerceIn(0f, 1f),
                        onValueChange = { mixer.seek((it * len).toLong()) },
                        modifier = with(SwipeGuard) { Modifier.fillMaxWidth().blocksPageSwipe() },
                    )
                    MixChannels(mixer)
                    MixTools(app, mixer, t.title)
                }
            }
        }
        Parts(ready)

        if (t.marks.isNotEmpty()) {
            SectionTitle("Gute Stellen")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                t.marks.sortedBy { it.sec }.forEach { m ->
                    TextButton(onClick = { play(m.sec) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" ${duration((m.sec * 1000).toLong())} · ${m.name}")
                    }
                }
            }
        }

        if (saving != null) {
            Text("Wird hochgeladen … ${saving.first} von ${saving.second} Spuren", style = MaterialTheme.typography.titleSmall)
            LinearProgressIndicator(progress = { saving.first / saving.second.coerceAtLeast(1).toFloat() }, modifier = Modifier.fillMaxWidth())
        }
        if (t.rehearsal && t.cuts.isNotEmpty()) Songs(together, t, enabled = saving == null, onPlay = ::play) { keeping = it }
        else Button(
            onClick = { keeping = Cut(t.lead, t.lengthSec, t.title) }, enabled = saving == null, modifier = Modifier.fillMaxWidth(),
        ) { Text("Behalten") }
        if (t.keptAs.isNotEmpty()) Text(
            "Schon übernommen: " + t.keptAs.joinToString { "„$it“" } + ". Du kannst die Aufnahme hier jetzt in den Papierkorb legen.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
        Text(
            "Belegt auf diesem Gerät ${together.size(t) / 1024 / 1024} MB. Erst „Behalten“ lädt die Spuren verschlüsselt in eure Band.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
    }

    if (renaming) {
        var name by remember { mutableStateOf(t.title) }
        fun save() {
            together.rename(t.id, name)
            renaming = false
        }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Umbenennen") },
            text = { OutlinedTextField(name, { name = it.take(80) }, singleLine = true, modifier = Modifier.fillMaxWidth().submitOnEnter { save() }) },
            confirmButton = { TextButton(onClick = ::save, enabled = name.isNotBlank()) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Abbrechen") } },
        )
    }
    keeping?.let { cut -> KeepDialog(together, band, me, t, cut) { keeping = null } }
}

/** Mitgespielt: Die fertige Aufnahme liegt beim leitenden Gerät, hier nur die eigene Spur. */
@Composable
private fun OwnPart(together: Together, t: Take, inSession: Boolean) {
    val c = MaterialTheme.colorScheme
    if (t.delivered > 0) {
        Text("Deine Spur ist bei ${t.hostName} angekommen. Dort werden alle Spuren zusammengelegt.", style = MaterialTheme.typography.bodyLarge)
        Text("Behält ${t.hostName} die Aufnahme, findest du sie bei den Songideen oder Demos. Deine Kopie hier wird nach 7 Tagen gelöscht.", color = c.onSurfaceVariant)
        return
    }
    if (t.stopNs == 0L) return Text("Diese Aufnahme läuft gerade.")
    Text("Deine Spur ist noch nicht bei ${t.hostName}. Sie ist sicher auf diesem Gerät gespeichert.", style = MaterialTheme.typography.bodyLarge)
    Text("Sobald ihr wieder in einer Sitzung seid, die ${t.hostName} leitet, geht sie von selbst raus.", color = c.onSurfaceVariant)
    if (inSession) OutlinedButton(onClick = { together.deliverAgain() }, modifier = Modifier.fillMaxWidth()) { Text("Jetzt übertragen") }
    TextButton(onClick = { together.useMine(t.id) }) { Text("Nur meine Spur weiterverwenden") }
}

@Composable
private fun Parts(parts: List<TakePart>) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Instruments.of(p.icon), contentDescription = null, tint = c.primary, modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(p.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (parts.size > 1) Text(
                        when (p.trust) {
                            Trust.SOUND -> "Sicher ausgerichtet"
                            Trust.CLOCK -> "Nach den Uhren der Geräte ausgerichtet"
                            else -> "Bitte prüfen: Die Lage ist nur geschätzt"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (p.trust == Trust.UNSURE || p.trust == null) c.error else c.onSurfaceVariant,
                    )
                }
            }
        }
        if (parts.any { it.detail.isNotEmpty() } && parts.size > 1) {
            var open by remember { mutableStateOf(false) }
            TextButton(onClick = { open = !open }) { Text(if (open) "Messwerte ausblenden" else "Messwerte vom Ausrichten") }
            if (open) parts.forEach { p ->
                Text("${p.title}: ${p.detail}", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            if (open) Text(
                "Unter 10 ms hört man als einen Ton, ab etwa 30 ms als Echo.",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
            )
        }
        if (parts.any { it.trust == Trust.UNSURE }) Text(
            "Klingt eine Spur versetzt? Behalte die Aufnahme als Songidee und schieb sie dort in der „Wellenform“ oder mit „Versatz“ zurecht.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
    }
}

/** Ganze Probe: vorgeschlagene Songs mit änderbarem Anfang und Ende */
@Composable
private fun Songs(together: Together, t: Take, enabled: Boolean, onPlay: (Double) -> Unit, onKeep: (Cut) -> Unit) {
    val c = MaterialTheme.colorScheme
    val mixer = AudioHub.mixer
    val here = if (mixer.active && mixer.demoId == Together.PLAY_PREFIX + t.id && mixer.ready) mixer.position / 1000.0 else null
    fun change(i: Int, cut: Cut?) = together.setCuts(t.id, t.cuts.toMutableList().also { if (cut == null) it.removeAt(i) else it[i] = cut })
    fun time(sec: Double) = duration((sec * 1000).toLong())
    SectionTitle("Gefundene Songs")
    Text(
        "Hör rein und passe Anfang und Ende an: beim Abspielen „Start hier“ oder „Ende hier“ tippen.",
        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
    )
    t.cuts.forEachIndexed { i, cut ->
        Surface(color = c.surfaceContainerLow, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(cut.title.ifBlank { "Song ${i + 1}" }, style = MaterialTheme.typography.titleSmall)
                        Text("${time(cut.from)} – ${time(cut.to)} · ${time(cut.to - cut.from)}", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                    IconButton(onClick = { onPlay(cut.from) }) { Icon(Icons.Default.PlayArrow, contentDescription = "Ab hier abspielen") }
                    Button(onClick = { onKeep(cut) }, enabled = enabled) { Text("Behalten") }
                }
                FlowRow {
                    if (here != null) {
                        TextButton(onClick = { change(i, cut.copy(from = here)) }, enabled = here < cut.to - 1) { Text("Start hier") }
                        TextButton(onClick = { change(i, cut.copy(to = here)) }, enabled = here > cut.from + 1) { Text("Ende hier") }
                    }
                    if (t.cuts.size > 1) TextButton(onClick = { change(i, null) }) { Text("Weglassen") }
                }
            }
        }
    }
    TextButton(onClick = {
        val from = here ?: 0.0
        together.setCuts(t.id, t.cuts + Cut(from, minOf(t.lengthSec, from + 240), "Song ${t.cuts.size + 1}"))
    }) { Text("Eigenen Ausschnitt hinzufügen") }
}

/** Name, Ziel und Spuren wählen */
@Composable
private fun KeepDialog(together: Together, band: Band, me: Profile, t: Take, cut: Cut, onClose: () -> Unit) {
    var name by remember { mutableStateOf(cut.title.ifBlank { t.title }) }
    /** null = neue Songidee */
    var demo by remember { mutableStateOf<String?>(null) }
    var skip by remember { mutableStateOf(setOf<String>()) }
    var lead by remember { mutableStateOf(false) }
    val demos = remember(band) { Demos.merge(band, me) }
    val ready = t.parts.filter { it.ready.isNotEmpty() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Behalten") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                @Composable
                fun choice(text: String, on: Boolean, pick: () -> Unit) = Row(
                    Modifier.fillMaxWidth().clickable(onClick = pick), verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = on, onClick = pick)
                    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                choice("Neue Songidee", demo == null) { demo = null }
                demos.forEach { d -> choice("Spuren zu „${d.title}“", demo == d.id) { demo = d.id } }
                if (ready.size > 1) {
                    Text("Spuren", style = MaterialTheme.typography.labelLarge)
                    ready.forEach { p ->
                        val on = p.memberId !in skip
                        fun toggle() { skip = if (on) skip + p.memberId else skip - p.memberId }
                        Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = on, onCheckedChange = { toggle() })
                            Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (!t.rehearsal && t.lead > 1) Row(Modifier.fillMaxWidth().clickable { lead = !lead }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = lead, onCheckedChange = { lead = it })
                    Text("Vorlauf mitnehmen (${t.lead.toInt()} s vor dem Start)")
                }
                val mb = ((cut.to - cut.from) / 60 * (ready.size - skip.size) * 1.1).toInt().coerceAtLeast(1)
                Text("Braucht etwa $mb MB von eurem Bandspeicher.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && skip.size < ready.size,
                onClick = {
                    together.keep(t.id, name.trim(), demo, if (lead) 0.0 else cut.from, cut.to, skip)
                    onClose()
                },
            ) { Text("Hochladen") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } },
    )
}
