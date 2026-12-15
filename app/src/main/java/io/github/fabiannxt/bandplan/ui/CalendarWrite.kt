package io.github.fabiannxt.bandplan.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.fabiannxt.bandplan.data.CalendarInfo

/**
 * Fragt nach Lese- und Schreibzugriff auf den Kalender und lässt dann den Kalender
 * wählen, in den feste Proben eingetragen werden. [onDone] true = eingerichtet.
 */
@Composable
fun WriteCalendarChooser(app: UiActions, onDone: (Boolean) -> Unit) {
    var choices by remember { mutableStateOf<List<CalendarInfo>?>(null) }
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) choices = app.calendars().filter { it.writable } else denied = true
    }
    LaunchedEffect(Unit) {
        if (app.canWriteCalendar()) {
            choices = app.calendars().filter { it.writable }
        } else {
            ask.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        }
    }

    val list = choices
    when {
        denied -> AlertDialog(
            onDismissRequest = { onDone(false) },
            text = {
                Text(
                    "Ohne Erlaubnis kann BandPlan keine Proben eintragen. Du kannst sie später " +
                        "in den Android-Einstellungen bei BandPlan erlauben.",
                )
            },
            confirmButton = { TextButton(onClick = { onDone(false) }) { Text("OK") } },
        )
        list != null -> AlertDialog(
            onDismissRequest = { onDone(false) },
            title = { Text("In welchen Kalender?") },
            text = {
                if (list.isEmpty()) {
                    val all = remember { app.calendars() }
                    CalendarMessage(
                        if (all.isEmpty()) {
                            "BandPlan findet auf diesem Handy keinen Kalender. Meist ist die " +
                                "Kalender-Synchronisierung des Google-Kontos aus: Einstellungen → Konten → " +
                                "dein Konto → Kontosynchronisierung → „Kalender“ einschalten.\n" +
                                app.calendarDiagnosis()
                        } else {
                            "Es gibt ${all.size} Kalender, aber in keinen darf BandPlan schreiben " +
                                "(z. B. nur Lese-Kalender wie Feiertage oder geteilte Kalender).\n" +
                                app.calendarDiagnosis()
                        },
                    )
                } else {
                    Column {
                        list.forEach { cal ->
                            ListItem(
                                headlineContent = { Text(cal.name) },
                                supportingContent = {
                                    Text(cal.account + if (!cal.visible) " · in der Kalender-App ausgeblendet" else "")
                                },
                                modifier = Modifier.clickable {
                                    app.setWriteCalendar(true, cal.id)
                                    onDone(true)
                                },
                                colors = transparentItem(),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { onDone(false) }) { Text("Abbrechen") } },
        )
    }
}
