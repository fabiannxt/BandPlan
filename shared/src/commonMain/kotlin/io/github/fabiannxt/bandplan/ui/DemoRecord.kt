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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import io.github.fabiannxt.bandplan.data.TrackComment
import io.github.fabiannxt.bandplan.data.nowMs

/*
 * Direkt in der App aufnehmen (Demo-Spuren) und Kommentare mit Zeitmarke an Aufnahmen.
 */

/** Begleitung beim Aufnehmen: vorhandene Spuren laden, mit der Aufnahme starten, wieder stoppen. */
class RecordBacking(val prepare: ((Boolean) -> Unit) -> Unit, val start: () -> Unit, val stop: () -> Unit)

/**
 * Aufnahme-Dialog: großer Knopf zum Starten/Stoppen, Zeit, Pegel. Danach anhören,
 * Notiz eintragen und hochladen – oder verwerfen. [onUpload] bekommt Datei und Notiz.
 */
@Composable
fun RecordDialog(
    trackName: String,
    onUpload: (PickedFile, String) -> Unit,
    /** Vorhandene Spuren, zu denen man spielen kann (abschaltbar) */
    backing: RecordBacking? = null,
    /** Text des letzten Knopfs und ob hier schon eine Notiz abgefragt wird */
    confirm: String = "Hochladen",
    withNote: Boolean = true,
    onClose: () -> Unit,
) {
    val recorder = rememberRecorder()
    /** 0 = bereit, 1 = nimmt auf, 2 = fertig */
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
    /** Dialog schon zu? Dann darf eine spät geladene Begleitung nichts mehr starten. */
    val closed = remember { booleanArrayOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            closed[0] = true
            preview.stop()
            if (preparing || phase == 1) backing?.stop?.invoke()
        }
    }
    if (phase == 1) KeepScreenOn()

    LaunchedEffect(phase) {
        while (phase == 1) {
            elapsed = nowMs() - startedAt
            level = recorder.level()
            kotlinx.coroutines.delay(80)
        }
    }
    LaunchedEffect(preview.playing) {
        while (preview.playing != null) {
            preview.tick()
            kotlinx.coroutines.delay(200)
        }
    }

    fun begin() {
        recorder.start { ok ->
            if (ok) {
                startedAt = nowMs()
                elapsed = 0
                phase = 1
                if (playAlong) backing?.start?.invoke()
            } else {
                if (playAlong) backing?.stop?.invoke()
                problem = "Aufnahme nicht möglich. Hast du das Mikrofon erlaubt? " +
                    "(Einstellungen → Apps → BandPlan → Berechtigungen)"
            }
        }
    }
    fun start() {
        if (preparing) return
        problem = null
        if (backing == null || !playAlong) return begin()
        preparing = true
        backing.prepare { ready ->
            if (!closed[0]) {
                preparing = false
                if (ready) begin() else problem = "Die vorhandenen Spuren konnten nicht geladen werden."
            }
        }
    }
    fun stop() {
        val f = recorder.stop()
        if (playAlong) backing?.stop?.invoke()
        phase = if (f != null) 2 else 0
        file = f
        if (f == null) problem = "Die Aufnahme konnte nicht gespeichert werden."
    }
    fun discard() {
        if (phase == 1 && playAlong) backing?.stop?.invoke()
        preview.stop()
        recorder.cancel()
        file = null
        phase = 0
        elapsed = 0
    }

    val c = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (phase != 1) onClose() },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text("Aufnehmen · $trackName") },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Zeit wie auf einem Gerät
                Text(
                    duration(elapsed),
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
                    0, 1 -> {
                        // Großer runder Knopf: rot = aufnehmen, Quadrat = stoppen
                        Box(
                            Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(3.dp, c.outline, CircleShape)
                                .clickable { if (phase == 0) start() else stop() }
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
                            if (preparing) "Spuren werden geladen …" else if (phase == 0) "Tippen zum Aufnehmen" else "Nimmt auf … tippen zum Stoppen",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.onSurfaceVariant,
                        )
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
