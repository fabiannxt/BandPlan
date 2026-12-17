package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.NotifySettings

/** Was eine Benachrichtigung öffnen soll ("news" oder "demo:Band/Song"); setzt Android/iPhone. */
object NotifyOpen {
    var target by mutableStateOf<String?>(null)
}

/** Einstellungen → Benachrichtigungen (abgesprochen 17.12.2026). */
@Composable
internal fun NotifySection(app: UiActions, data: AppData) {
    val s = data.notify
    var denied by remember { mutableStateOf(false) }
    val ask = rememberNotificationPermission { ok ->
        denied = !ok
        if (ok) app.setNotify(s.copy(on = true))
    }
    fun set(change: (NotifySettings) -> NotifySettings) = app.setNotify(change(s))

    SectionTitle("Benachrichtigungen") {
        InfoButton(
            "Benachrichtigungen",
            "BandPlan schaut im eingestellten Abstand im Hintergrund nach Neuem (auf dem iPhone, " +
                "wann iOS es erlaubt) und meldet es – zusammengefasst je Band. Sind Benachrichtigungen " +
                "aus, schaut BandPlan im Hintergrund gar nicht nach. Dafür kommt kein neuer " +
                "Dienst dazu: Es werden nur eure verschlüsselten Daten geholt, der Text entsteht auf " +
                "dem Handy. Eigene Änderungen werden nie gemeldet.",
        )
    }
    Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text("Benachrichtigungen") },
            supportingContent = {
                Text(
                    when {
                        denied -> "Nicht erlaubt – bitte in den Einstellungen des Handys erlauben."
                        s.on -> "An"
                        else -> "Aus"
                    },
                )
            },
            trailingContent = {
                Switch(checked = s.on, onCheckedChange = { on -> if (on) ask() else set { it.copy(on = false) } })
            },
            colors = transparentItem(),
        )
        if (s.on) {
            NotifyToggle("Neue Songs", s.songs) { v -> set { it.copy(songs = v) } }
            NotifyToggle("Erwähnungen (@Name)", s.mentions) { v -> set { it.copy(mentions = v) } }
            NotifyToggle("Neue Aufnahmen", s.uploads) { v -> set { it.copy(uploads = v) } }
            NotifyToggle("Kommentare", s.comments) { v -> set { it.copy(comments = v) } }
            NotifyToggle("Notizen", s.notes) { v -> set { it.copy(notes = v) } }
            NotifyToggle(
                "Proben",
                s.rehearsals,
                "Vorschläge, feste Proben, Absagen, Änderungen",
            ) { v -> set { it.copy(rehearsals = v) } }
            NotifyToggle("Setlists", s.setlists, "Neue Listen und Änderungen") { v -> set { it.copy(setlists = v) } }
            NotifyToggle("Mitglieder", s.members, "Jemand tritt bei") { v -> set { it.copy(members = v) } }
        }
    }
    if (!s.on) return

    var testSent by remember { mutableStateOf(false) }
    androidx.compose.material3.OutlinedButton(
        onClick = { app.testNotify(); testSent = true },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Test-Benachrichtigung schicken") }
    if (testSent) {
        Text(
            "Kommt in etwa 5 Sekunden. Auf dem iPhone erscheint sie nur, wenn du die App dafür kurz " +
                "verlässt. Kommt nichts, sind Benachrichtigungen in den Einstellungen des Handys aus.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (data.bands.size > 1) {
        Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
            Text(
                "Bands",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp),
            )
            data.bands.forEach { band ->
                val on = band.id !in s.mutedBands
                ListItem(
                    headlineContent = { Text(band.title) },
                    trailingContent = {
                        Checkbox(checked = on, onCheckedChange = { v ->
                            set { it.copy(mutedBands = if (v) it.mutedBands - band.id else it.mutedBands + band.id) }
                        })
                    },
                    modifier = Modifier.clickable {
                        set { it.copy(mutedBands = if (on) it.mutedBands + band.id else it.mutedBands - band.id) }
                    },
                    colors = transparentItem(),
                )
            }
        }
    }

    Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Wie oft nachschauen?", style = MaterialTheme.typography.titleSmall)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                INTERVALS.forEach { (min, label) ->
                    androidx.compose.material3.FilterChip(
                        selected = s.intervalMin == min,
                        onClick = { set { it.copy(intervalMin = min) } },
                        label = { Text(label) },
                    )
                }
            }
            Text(
                "Öfter heißt: schneller Bescheid, aber das Handy wacht öfter auf – das kostet etwas mehr " +
                    "Akku und Datenvolumen (je Abfrage nur wenige KB pro Band). Seltener schont den Akku, " +
                    "Neues kommt dafür später. Öfter als alle 15 Minuten erlaubt Android nicht, und im " +
                    "Energiesparmodus verschiebt das Handy Abfragen auch mal. Auf dem iPhone entscheidet " +
                    "iOS selbst, wie oft es wirklich nachschaut.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        NotifyToggle(
            "Ruhezeiten",
            s.quiet,
            if (s.quiet) "${s.quietFrom}–${s.quietTo} Uhr nichts melden, danach gesammelt" else "Aus",
        ) { v -> set { it.copy(quiet = v) } }
        if (s.quiet) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Von", Modifier.weight(1f))
                HourStepper(s.quietFrom) { h -> set { it.copy(quietFrom = h) } }
                Text("bis", Modifier.padding(start = 8.dp))
                HourStepper(s.quietTo) { h -> set { it.copy(quietTo = h) } }
            }
        }
        NotifyToggle(
            "Auf dem Sperrbildschirm verbergen",
            s.hideContent,
            "Dort steht dann nur „Neues in deiner Band“",
        ) { v -> set { it.copy(hideContent = v) } }
    }
}

/** Wählbare Abstände (Minuten) – Standard 30 (abgesprochen 17.12.2026) */
private val INTERVALS = listOf(15 to "15 min", 30 to "30 min", 60 to "1 Std.", 120 to "2 Std.", 240 to "4 Std.")

@Composable
private fun NotifyToggle(title: String, on: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = detail?.let { { Text(it) } },
        trailingContent = { Switch(checked = on, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!on) },
        colors = transparentItem(),
    )
}

/** Stunde wählen: − 22 Uhr + */
@Composable
private fun HourStepper(hour: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onChange((hour + 23) % 24) }) { Text("−") }
        Text("$hour Uhr", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { onChange((hour + 1) % 24) }) { Text("+") }
    }
}

/** Einmalige Frage nach dem Update: Benachrichtigungen einschalten? */
@Composable
internal fun NotifyQuestion(app: UiActions, data: AppData) {
    if (data.notifyAsked || data.notify.on || data.bands.isEmpty()) return
    val ask = rememberNotificationPermission { ok ->
        app.setNotify(data.notify.copy(on = ok))
    }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Benachrichtigungen?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "BandPlan kann dir Bescheid geben, wenn es in deiner Band etwas Neues gibt – " +
                        "anfangs nur bei neuen Songs und wenn dich jemand mit @Name erwähnt.",
                )
                Text(
                    "Weitere Arten (Aufnahmen, Proben, Setlists …) und Ruhezeiten stellst du in den " +
                        "Einstellungen ein.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = ask) { Text("Einschalten") } },
        dismissButton = { TextButton(onClick = { app.setNotify(data.notify.copy(on = false)) }) { Text("Nein") } },
    )
}
