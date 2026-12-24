package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.nowMs

/** „E-Dur · 120 BPM“ (nur, was angegeben ist), sonst null. */
internal fun factsText(d: DemoView): String? = listOfNotNull(
    d.songKey.takeIf { it.isNotBlank() }?.let { keyText(it) },
    d.bpm.takeIf { it > 0 }?.let { "${bpmText(it)} BPM" },
).joinToString(" · ").ifEmpty { null }

/** „120“ oder „92,5“ (höchstens zwei Stellen) */
internal fun bpmText(bpm: Double): String {
    val fine = kotlin.math.round(bpm * 100).toInt()
    val rest = (fine % 100).toString().padStart(2, '0').trimEnd('0')
    return "${fine / 100}" + if (rest.isEmpty()) "" else ",$rest"
}

/** Knöpfe für Tonart und Tempo; antippen ändert sie. */
@Composable
internal fun KeyAndBpmChips(key: String, bpm: Double, onKey: (String) -> Unit, onBpm: (Double) -> Unit) {
    var choosingKey by remember { mutableStateOf(false) }
    var choosingBpm by remember { mutableStateOf(false) }
    AssistChip(onClick = { choosingKey = true }, label = { Text(if (key.isBlank()) "Tonart?" else keyText(key)) })
    AssistChip(onClick = { choosingBpm = true }, label = { Text(if (bpm <= 0) "BPM?" else "${bpmText(bpm)} BPM") })
    if (choosingKey) KeyDialog(key) { choosingKey = false; if (it != null) onKey(it) }
    if (choosingBpm) BpmDialog(bpm) { choosingBpm = false; if (it != null) onBpm(it) }
}

/**
 * Eckdaten von Song oder Songidee, für die ganze Band. [withStatus]: zusätzlich „Fertig“ – ein Knopf
 * zum Abhaken statt eines Umschalters, der wie ein Seitenwechsel aussah (gewünscht 22.12.2026).
 */
@Composable
internal fun SongFacts(app: UiActions, band: Band, demo: DemoView, withStatus: Boolean = false) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (withStatus) {
            FilterChip(
                selected = demo.finished,
                onClick = { app.setDemoFinished(band, listOf(demo.id), !demo.finished) },
                label = { Text(if (demo.finished) "Fertig" else "Als fertig markieren") },
                leadingIcon = if (demo.finished) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else null,
            )
        }
        KeyAndBpmChips(
            demo.songKey, demo.bpm,
            onKey = { app.setDemoKey(band, demo.id, it) },
            onBpm = { app.setDemoBpm(band, demo.id, it) },
        )
    }
}

/** Tempo eingeben oder im Takt antippen; [onDone]: 0 = entfernen, null = abgebrochen. */
@Composable
internal fun BpmDialog(current: Double, onDone: (Double?) -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) bpmText(current) else "") }
    var taps by remember { mutableStateOf(listOf<Long>()) }
    val value = text.replace(',', '.').toDoubleOrNull()?.takeIf { it >= Demos.MIN_BPM && it <= Demos.MAX_BPM }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Tempo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { t -> text = t.filter { it.isDigit() || it == ',' || it == '.' }.take(6) },
                    label = { Text("BPM (${Demos.MIN_BPM}–${Demos.MAX_BPM}, auch 92,5)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().submitOnEnter(value != null) { onDone(value) },
                )
                OutlinedButton(
                    onClick = {
                        val now = nowMs()
                        // Nach 2 Sekunden Pause neu zählen
                        taps = (if (taps.isNotEmpty() && now - taps.last() > 2_000) emptyList() else taps).takeLast(7) + now
                        if (taps.size >= 3) {
                            val beat = (taps.last() - taps.first()).toFloat() / (taps.size - 1)
                            if (beat > 0) text = "${kotlin.math.round(60_000 / beat).toInt().coerceIn(Demos.MIN_BPM, Demos.MAX_BPM)}"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Im Takt hier tippen") }
                Text(
                    "Du kennst das Tempo nicht? Tippe mindestens dreimal im Takt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDone(value) }, enabled = value != null) { Text("Übernehmen") } },
        dismissButton = {
            Row {
                if (current > 0) TextButton(onClick = { onDone(0.0) }) { Text("Entfernen", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { onDone(null) }) { Text("Abbrechen") }
            }
        },
    )
}
