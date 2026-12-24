package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import io.github.fabiannxt.bandplan.data.TrackComment
import io.github.fabiannxt.bandplan.data.nowMs

/*
 * Direkt in der App aufnehmen (Demo-Spuren) und Kommentare mit Zeitmarke an Aufnahmen.
 */

/** Begleitung beim Aufnehmen: lädt die vorhandenen Spuren (null = ging nicht). */
internal class RecordBacking(val load: ((List<MixPlayer.Source>?) -> Unit) -> Unit)

/** Metronom beim Aufnehmen */
private enum class Click(val label: String) { OFF("Aus"), COUNT_IN("Nur vorzählen"), ALWAYS("Durchgehend") }

/** So viele Schläge wird vorgezählt */
private const val COUNT_IN = 4

/** So lange vor dem ersten Schlag geht das Mikrofon an (Handys brauchen einen Moment) */
private const val EARLY_MS = 250L

/**
 * Aufnahme-Dialog: großer Knopf zum Starten/Stoppen, Zeit, Pegel. Danach anhören,
 * Notiz eintragen und hochladen – oder verwerfen. [onUpload] bekommt Datei und Notiz.
 */
@Composable
internal fun RecordDialog(
    trackName: String,
    onUpload: (PickedFile, String) -> Unit,
    /** Vorhandene Spuren, zu denen man spielen kann (abschaltbar) */
    backing: RecordBacking? = null,
    /** Text des letzten Knopfs und ob hier schon eine Notiz abgefragt wird */
    confirm: String = "Hochladen",
    withNote: Boolean = true,
    /** Tempo des Songs fürs Metronom (0 = im Dialog wählen); [onBpm] meldet eine Wahl im Dialog */
    bpm: Double = 0.0,
    onBpm: (Double) -> Unit = {},
    /** Wie viele ms die Aufnahme vor dem ersten Schlag beginnt (zum Ausgleichen mit dem Versatz) */
    onLead: (Long) -> Unit = {},
    onClose: () -> Unit,
) {
    val recorder = rememberRecorder()
    /** 0 = bereit, 1 = nimmt auf, 2 = fertig, 3 = zählt vor */
    var phase by remember { mutableStateOf(0) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var level by remember { mutableStateOf(0f) }
    var file by remember { mutableStateOf<PickedFile?>(null) }
    var note by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    val preview = remember { DemoPlayer() }
    var playAlong by remember { mutableStateOf(backing != null) }
    var preparing by remember { mutableStateOf(false) }
    var click by remember { mutableStateOf(Click.OFF) }
    var tempo by remember { mutableStateOf(bpm) }
    var choosingTempo by remember { mutableStateOf(false) }
    /** Begleitung und Metronom in einem Tonstrom, nur für diesen Dialog */
    val along = remember { MixPlayer() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var countdown by remember { mutableStateOf(COUNT_IN) }
    /** Dialog schon zu? Dann darf eine spät geladene Begleitung nichts mehr starten. */
    val closed = remember { booleanArrayOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            closed[0] = true
            preview.stop()
            along.stop()
        }
    }
    if (phase == 1) KeepScreenOn()

    LaunchedEffect(phase) {
        while (phase == 1) {
            elapsed = nowMs() - startedAt
            level = recorder.level()
            along.tick()
            kotlinx.coroutines.delay(80)
        }
    }
    LaunchedEffect(preview.playing) {
        while (preview.playing != null) {
            preview.tick()
            kotlinx.coroutines.delay(200)
        }
    }

    /** Mikrofon an. [countInMs] > 0: Das Vorzählen läuft schon. */
    fun begin(countInMs: Long) {
        recorder.start { ok ->
            if (closed[0]) {
                recorder.cancel()
                return@start
            }
            val lead = if (countInMs > 0) countInMs - along.livePosition() else 0
            if (ok && lead > -200) {
                startedAt = nowMs()
                elapsed = 0
                phase = 1
                onLead(maxOf(0, lead))
                // Ohne Vorzählen startet die Begleitung mit der Aufnahme
                if (countInMs == 0L && along.ready) along.toggle()
            } else {
                along.stop()
                recorder.cancel()
                phase = 0
                problem = if (ok) "Das Mikrofon war noch nicht bereit. Tippe einfach noch einmal."
                else "Aufnahme nicht möglich. Hast du das Mikrofon erlaubt? " +
                    "(Einstellungen → Apps → BandPlan → Berechtigungen)"
            }
        }
    }
    /** Alles geladen: vorzählen, kurz vor dem ersten Schlag aufnehmen */
    fun countIn(countInMs: Long) {
        phase = 3
        countdown = COUNT_IN
        along.toggle()
        scope.launch {
            while (phase == 3) {
                val at = along.livePosition()
                countdown = (COUNT_IN - (at * COUNT_IN / countInMs).toInt()).coerceIn(1, COUNT_IN)
                if (at >= countInMs - EARLY_MS) break
                kotlinx.coroutines.delay(10)
            }
            if (phase == 3 && !closed[0]) begin(countInMs)
        }
    }
    fun load(tracks: List<MixPlayer.Source>) {
        val on = click != Click.OFF && tempo > 0
        val countInMs = if (on) (COUNT_IN * 60_000 / tempo).toLong() else 0L
        // Eine Stunde Metronom reicht für jede Aufnahme
        val beats = if (click == Click.ALWAYS) (tempo * 60).toInt() else COUNT_IN
        val sources = tracks.map { it.copy(offsetMs = it.offsetMs + countInMs) } +
            if (on) listOf(MixPlayer.Source("klick", "Metronom", ClickSource.path(tempo, beats))) else emptyList()
        AudioHub.stop()
        along.load("aufnahme", sources, autoPlay = false) { ready ->
            if (!closed[0] && preparing) {
                preparing = false
                when {
                    !ready -> problem = "Die Begleitung konnte nicht geladen werden."
                    on -> countIn(countInMs)
                    else -> begin(0)
                }
            }
        }
    }
    fun start() {
        if (preparing) return
        problem = null
        val withTracks = backing != null && playAlong
        if (!withTracks && (click == Click.OFF || tempo <= 0)) return begin(0)
        preparing = true
        if (!withTracks) return load(emptyList())
        backing?.load?.invoke { tracks ->
            if (!closed[0] && preparing) {
                if (tracks != null) load(tracks) else {
                    preparing = false
                    problem = "Die vorhandenen Spuren konnten nicht geladen werden."
                }
            }
        }
    }
    fun stop() {
        val f = recorder.stop()
        along.stop()
        phase = if (f != null) 2 else 0
        file = f
        if (f == null) problem = "Die Aufnahme konnte nicht gespeichert werden."
    }
    fun discard() {
        along.stop()
        preview.stop()
        recorder.cancel()
        file = null
        phase = 0
        elapsed = 0
    }

    if (choosingTempo) BpmDialog(tempo) { picked ->
        choosingTempo = false
        if (picked != null) {
            tempo = picked
            onBpm(picked)
        }
        if (tempo <= 0) click = Click.OFF
    }

    val c = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (phase != 1 && phase != 3) onClose() },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text("Aufnehmen · $trackName") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Zeit wie auf einem Gerät
                Text(
                    if (phase == 3) "$countdown" else duration(elapsed),
                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = DotFont),
                    color = if (phase == 1) c.error else c.onSurface,
                )
                // Pegel
                SegmentMeter(
                    filled = if (phase == 1) (level * 16).toInt().coerceIn(0, 16) else 0,
                    total = 16,
                    height = 10.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                when (phase) {
                    0, 1, 3 -> {
                        // Großer runder Knopf: rot = aufnehmen, Quadrat = stoppen
                        Box(
                            Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(3.dp, c.outline, CircleShape)
                                .clickable { if (phase == 0) start() else if (phase == 1) stop() }
                                .padding(10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(if (phase == 1) 26.dp else 52.dp)
                                    .clip(if (phase == 1) RoundedCornerShape(5.dp) else CircleShape)
                                    .background(c.error),
                            )
                        }
                        Text(
                            if (preparing) "Wird geladen …" else if (phase == 3) "Gleich geht es los …" else if (phase == 0) "Tippen zum Aufnehmen" else "Nimmt auf … tippen zum Stoppen",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.onSurfaceVariant,
                        )
                        if (phase == 0) {
                            Text("Metronom", style = MaterialTheme.typography.labelLarge)
                            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Click.entries.forEach { mode ->
                                    androidx.compose.material3.FilterChip(
                                        selected = click == mode,
                                        enabled = !preparing,
                                        onClick = {
                                            click = mode
                                            if (mode != Click.OFF && tempo <= 0) choosingTempo = true
                                        },
                                        label = { Text(mode.label) },
                                    )
                                }
                                if (click != Click.OFF) {
                                    androidx.compose.material3.AssistChip(
                                        onClick = { choosingTempo = true },
                                        label = { Text(if (tempo > 0) "${bpmText(tempo)} BPM" else "BPM?") },
                                    )
                                }
                            }
                            if (click == Click.ALWAYS) {
                                Text(
                                    "Mit Kopfhörern, sonst ist der Klick mit auf der Aufnahme.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        if (backing != null && phase == 0) {
                            Row(
                                Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !preparing) { playAlong = !playAlong },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.material3.Checkbox(playAlong, { playAlong = it }, enabled = !preparing)
                                Text("Vorhandene Spuren dabei abspielen", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (playAlong) {
                                Text(
                                    "Am besten mit Kabel-Kopfhörern. Klingt die Aufnahme danach verzögert, " +
                                        "gleichst du das mit dem Regler „Versatz“ aus.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    else -> {
                        val f = file
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceContainerHigh)
                                .clickable {
                                    if (f == null) return@clickable
                                    if (preview.playing != null) preview.toggle()
                                    else preview.play("vorschau", localPath(f))
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (preview.playing != null && !preview.paused) Instruments.Pause else androidx.compose.material.icons.Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = c.primary,
                            )
                            Text(
                                if (preview.playing != null) "  ${duration(preview.position)}" else "  Anhören",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        if (withNote) OutlinedTextField(
                            value = note,
                            onValueChange = { note = it.take(200) },
                            label = { Text("Notiz (freiwillig)") },
                            placeholder = { Text("z. B. Idee für die Bridge") },
                            modifier = Modifier.fillMaxWidth().submitOnEnter {
                                preview.stop()
                                file?.let { onUpload(it, note.trim()) }
                                onClose()
                            },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        )
                    }
                }
                problem?.let {
                    Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = {
            if (phase == 2) {
                TextButton(onClick = {
                    preview.stop()
                    file?.let { onUpload(it, note.trim()) }
                    onClose()
                }) { Text(confirm) }
            }
        },
        dismissButton = {
            Row {
                if (phase == 2) TextButton(onClick = ::discard) { Text("Neu aufnehmen") }
                TextButton(onClick = {
                    discard()
                    onClose()
                }) { Text(if (phase == 0) "Schließen" else "Verwerfen", color = if (phase == 0) c.primary else c.error) }
            }
        },
    )
}

/** Datei-Adresse → Pfad zum Abspielen (file://… → /…). */
private fun localPath(f: PickedFile): String =
    if (f.uri.startsWith("file://")) urlDecode(f.uri.removePrefix("file://")) else f.uri

private fun urlDecode(s: String) = io.github.fabiannxt.bandplan.data.UrlCodec.decode(s)

/** Kommentar anlegen oder ändern (mit Löschen). */
@Composable
fun CommentDialog(
    posMs: Long,
    initial: TrackComment?,
    /** Andere Bandmitglieder (zum Erwähnen mit @) */
    names: List<String> = emptyList(),
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)?,
    onClose: () -> Unit,
) {
    var text by remember { mutableStateOf(initial?.text.orEmpty()) }
    fun save() {
        if (text.isBlank()) return
        onSave(text.trim())
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Kommentar bei ${duration(posMs)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(300) },
                    placeholder = { Text("z. B. Bass hier zu laut – @Name erwähnt jemanden") },
                    modifier = Modifier.fillMaxWidth().submitOnEnter { save() },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                // Zeigt, dass man jemanden erwähnen kann; die Person sieht es in den Neuigkeiten
                MentionChips(names) { n -> text = appendMention(text, n) }
            }
        },
        confirmButton = {
            TextButton(onClick = ::save, enabled = text.isNotBlank()) { Text("Speichern") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = {
                        onDelete()
                        onClose()
                    }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onClose) { Text("Abbrechen") }
            }
        },
    )
}
