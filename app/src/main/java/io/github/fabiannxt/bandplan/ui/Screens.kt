package io.github.fabiannxt.bandplan.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.BandPlanApp
import io.github.fabiannxt.bandplan.BuildConfig
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.Invite
import io.github.fabiannxt.bandplan.data.InviteLink
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Segment
import java.util.UUID

/** Ab dieser Uhrzeit zeigt der gemeinsame Kalender den Tag an. */
private const val DAY_START_HOUR = 8
private const val MAX_WEEK = BandPlanApp.SHARE_DAYS / 7 - 1

// ───────────────────────── Profil ─────────────────────────

@Composable
fun ProfileScreen(initial: Profile?, onBack: (() -> Unit)?, onSave: (Profile) -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var photo by rememberSaveable { mutableStateOf(initial?.photo) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) Photos.fromUri(context, uri)?.let { photo = it }
    }

    Page(if (initial == null) "Willkommen bei BandPlan" else "Dein Profil", onBack) {
        if (initial == null) {
            Text(
                "Leg zuerst dein Profil an. Name und Bild sehen nur " +
                    "die Mitglieder deiner Bands.",
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Avatar(name.ifBlank { "?" }, photo, 72.dp)
            OutlinedButton(onClick = { pick.launch("image/*") }) { Text("Bild auswählen") }
            if (photo != null) {
                TextButton(onClick = { photo = null }) { Text("Entfernen") }
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text("Dein Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                onSave(Profile(initial?.id ?: UUID.randomUUID().toString(), name.trim(), photo))
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Speichern") }
    }
}

// ───────────────────────── Hauptmenü ─────────────────────────

@Composable
fun HomeScreen(app: BandPlanApp, data: AppData, online: Set<String>, go: (Screen) -> Unit) {
    val me = data.profile ?: return
    Page("BandPlan", null) {
        Card(Modifier.fillMaxWidth().clickable { go(Screen.Profile) }) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Avatar(me.name, me.photo)
                Column {
                    Text(me.name, style = MaterialTheme.typography.titleMedium)
                    Text("Profil bearbeiten", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Text("Deine Bands", style = MaterialTheme.typography.titleLarge)
        if (data.bands.isEmpty()) {
            Text(
                "Du bist noch in keiner Band. Gründe eine " +
                    "oder tritt mit einer Einladung bei.",
            )
        }
        data.bands.forEach { band ->
            Card(Modifier.fillMaxWidth().clickable { go(Screen.BandDetail(band.id)) }) {
                Column(Modifier.padding(16.dp)) {
                    Text(band.name, style = MaterialTheme.typography.titleMedium)
                    val status = if (band.id in online) "verbunden" else "nicht verbunden"
                    Text(
                        "${band.members.size + 1} Mitglieder · $status",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { go(Screen.CreateBand) }, modifier = Modifier.weight(1f)) {
                Text("Band gründen")
            }
            OutlinedButton(onClick = { go(Screen.Join()) }, modifier = Modifier.weight(1f)) {
                Text("Band beitreten")
            }
        }

        HorizontalDivider()
        if (data.bands.isNotEmpty()) {
            LoadCalendarButton(app, data.ownSynced)
        }
        OutlinedButton(onClick = { go(Screen.MyCalendar) }, modifier = Modifier.fillMaxWidth()) {
            Text("Mein Kalender")
        }
        OutlinedButton(onClick = { go(Screen.Settings) }, modifier = Modifier.fillMaxWidth()) {
            Text("Einstellungen und Sicherung")
        }
    }
}

// ───────────────────────── Band gründen / beitreten ─────────────────────────

@Composable
fun CreateBandScreen(onBack: () -> Unit, onCreate: (name: String, server: String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var server by rememberSaveable { mutableStateOf("wss://") }
    val valid = name.isNotBlank() && InviteLink.isServerAddress(server.trim())

    Page("Band gründen", onBack) {
        Text("Du gründest die Band und kannst danach deine Mitglieder einladen.")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text("Name der Band") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = server,
            onValueChange = { server = it },
            label = { Text("Server-Adresse") },
            supportingText = {
                Text("Die Adresse eures Weiterleitungs-Servers, z. B. wss://band.example.org")
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onCreate(name.trim(), server.trim()) },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Band gründen") }
    }
}

@Composable
fun JoinScreen(initial: String, bands: List<Band>, onBack: () -> Unit, onJoin: (Invite) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val invite = InviteLink.parse(text)
    val already = invite != null && bands.any { it.id == Crypto.roomId(invite.key) }

    Page("Band beitreten", onBack) {
        Text(
            "Füge hier die Einladung ein, die du bekommen hast. " +
                "Du kannst einfach die ganze Nachricht kopieren.",
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Einladung") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        when {
            text.isBlank() -> Unit
            invite == null -> Text(
                "Das sieht nicht nach einer BandPlan-Einladung aus.",
                color = MaterialTheme.colorScheme.error,
            )
            already -> Text("Du bist schon in „${invite?.name}“.")
            else -> Text("Band: ${invite?.name}", style = MaterialTheme.typography.titleMedium)
        }
        Button(
            onClick = { invite?.let(onJoin) },
            enabled = invite != null && !already,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Beitreten") }
    }
}

// ───────────────────────── Band ─────────────────────────

@Composable
fun BandScreen(
    band: Band,
    me: Profile,
    online: Boolean,
    onBack: () -> Unit,
    onShared: () -> Unit,
    onInvite: () -> Unit,
    onReconnect: () -> Unit,
    onLeave: () -> Unit,
) {
    var confirmLeave by remember { mutableStateOf(false) }

    Page(band.name, onBack) {
        if (online) {
            Text("Mit dem Server verbunden.", style = MaterialTheme.typography.bodySmall)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Nicht mit dem Server verbunden.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onReconnect) { Text("Neu verbinden") }
            }
        }
        Button(onClick = onShared, modifier = Modifier.fillMaxWidth()) {
            Text("Gemeinsamer Kalender")
        }
        OutlinedButton(onClick = onInvite, modifier = Modifier.fillMaxWidth()) {
            Text("Mitglieder einladen")
        }
        Text(
            "Wer die Einladung hat, kann beitreten. " +
                "Schick sie nur an deine Bandmitglieder.",
            style = MaterialTheme.typography.bodySmall,
        )

        Text("Mitglieder", style = MaterialTheme.typography.titleLarge)
        MemberRow(me.name + " (du)", me.photo, null)
        band.members.values.sortedBy { it.name.lowercase() }.forEach {
            val info = if (it.synced > 0) "Kalender vom ${dateTimeText(it.synced)}"
            else "hat noch keinen Kalender geladen"
            MemberRow(it.name, it.photo, info)
        }
        if (band.members.isEmpty()) {
            Text("Noch niemand sonst da. Lade deine Bandmitglieder ein!")
        }

        HorizontalDivider()
        TextButton(onClick = { confirmLeave = true }) {
            Text("Band verlassen", color = MaterialTheme.colorScheme.error)
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Band verlassen?") },
            text = {
                Text(
                    "Die Band wird von deinem Handy entfernt. " +
                        "Zurück kommst du nur mit einer neuen Einladung.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; onLeave() }) { Text("Verlassen") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text("Abbrechen") }
            },
        )
    }
}

@Composable
private fun MemberRow(name: String, photo: String?, info: String?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(name, photo, 40.dp)
        Column {
            Text(name)
            if (info != null) Text(info, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ───────────────────────── Gemeinsamer Kalender ─────────────────────────

@Composable
fun SharedCalendarScreen(
    band: Band,
    me: Profile,
    ownBusy: List<Busy>,
    hasCalendar: Boolean,
    onBack: () -> Unit,
) {
    var week by rememberSaveable { mutableIntStateOf(0) }
    val monday = mondayOf(week)
    val people = listOf(me.name to ownBusy) + band.members.values.map { it.name to it.busy }

    Page("Gemeinsamer Kalender", onBack) {
        WeekSwitcher(monday, week, MAX_WEEK) { week = it }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendItem(FreeColor, "alle haben Zeit")
            LegendItem(BusyColor, "jemand kann nicht")
        }
        if (!hasCalendar) {
            Text(
                "Du hast deinen Kalender noch nicht geladen. " +
                    "Tippe im Hauptmenü auf „Meinen Kalender laden und teilen“.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (band.members.isEmpty()) {
            Text(
                "Bisher siehst du nur deine eigenen Zeiten. " +
                    "Sobald andere beitreten, erscheinen ihre hier.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        for (i in 0..6) {
            val day = monday.plusDays(i.toLong())
            Text(
                day.format(DAY_TITLE),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            val segments = remember(day, people) {
                FreeTime.segments(day.atMs(DAY_START_HOUR), day.plusDays(1).startMs(), people)
            }
            segments.forEach { SegmentRow(it) }
        }
    }
}

@Composable
private fun SegmentRow(segment: Segment) {
    val who = when (segment.blocked.size) {
        0 -> "Alle haben Zeit"
        1 -> "${segment.blocked[0]} kann nicht"
        else -> segment.blocked.joinToString(", ") + " können nicht"
    }
    Surface(
        color = if (segment.free) FreeColor else BusyColor,
        contentColor = OnSlotColor,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                "${timeText(segment.start)}–${timeText(segment.end, isEnd = true)}",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(110.dp),
            )
            Text(who)
        }
    }
}

@Composable
private fun LegendItem(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = color, shape = RoundedCornerShape(4.dp)) { Box(Modifier.size(16.dp)) }
        Text(" $label", style = MaterialTheme.typography.bodySmall)
    }
}

// ───────────────────────── Mein Kalender ─────────────────────────

/**
 * Der einzige Weg, auf den Kalender zuzugreifen: Nur wenn du hier tippst,
 * liest die App deinen Kalender und teilt deine belegten Zeiten.
 */
@Composable
fun LoadCalendarButton(app: BandPlanApp, synced: Long) {
    var loading by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    fun load() {
        loading = true
        app.loadCalendarAndShare { loading = false }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        denied = !ok
        if (ok) load()
    }
    Button(
        onClick = {
            if (app.calendar.hasPermission()) load()
            else ask.launch(Manifest.permission.READ_CALENDAR)
        },
        enabled = !loading,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (loading) "Wird geladen …" else "Meinen Kalender laden und teilen") }
    Text(
        if (synced > 0) "Zuletzt geladen: ${dateTimeText(synced)}. " +
            "Deine Band sieht nur „belegt“, nie den Grund."
        else "Die App liest deinen Kalender nur, wenn du hier tippst. " +
            "Deine Band sieht nur „belegt“, nie den Grund.",
        style = MaterialTheme.typography.bodySmall,
    )
    if (denied) {
        Text(
            "Ohne Zugriff auf deinen Kalender geht das leider nicht. " +
                "Du kannst ihn in den Android-Einstellungen bei BandPlan erlauben.",
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
fun MyCalendarScreen(app: BandPlanApp, data: AppData, onBack: () -> Unit) {
    var week by rememberSaveable { mutableIntStateOf(0) }

    Page("Mein Kalender", onBack) {
        LoadCalendarButton(app, data.ownSynced)
        if (data.ownSynced > 0) {
            val monday = mondayOf(week)
            WeekSwitcher(monday, week, MAX_WEEK) { week = it }
            for (i in 0..6) {
                val day = monday.plusDays(i.toLong())
                val from = day.startMs()
                val to = day.plusDays(1).startMs()
                Text(
                    day.format(DAY_TITLE),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                val today = data.ownEvents.filter { it.s < to && it.e > from }
                if (today.isEmpty()) {
                    Text("Keine Termine", style = MaterialTheme.typography.bodySmall)
                }
                today.forEach { e ->
                    Row {
                        Text(
                            if (e.allDay) "ganztägig"
                            else "${timeText(e.s)}–${timeText(e.e, isEnd = true)}",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(110.dp),
                        )
                        Text(e.title.ifBlank { "(ohne Titel)" } + if (e.busy) "" else " · zählt als frei")
                    }
                }
            }
        }
    }
}

// ───────────────────────── Einstellungen ─────────────────────────

@Composable
fun SettingsScreen(app: BandPlanApp, data: AppData, onBack: () -> Unit) {
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }

    val save = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(app.store.export().toByteArray())
                } ?: error("kein Zugriff")
            }.isSuccess
            message = if (ok) "Sicherung gespeichert." else "Speichern hat nicht geklappt."
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingRestore = uri
    }

    Page("Einstellungen", onBack) {
        Text("Welche Kalender zählen?", style = MaterialTheme.typography.titleLarge)
        var all by remember { mutableStateOf<List<CalendarInfo>?>(null) }
        val list = all
        if (!app.calendar.hasPermission()) {
            Text("Lade zuerst einmal deinen Kalender (Hauptmenü).")
        } else if (list == null) {
            OutlinedButton(
                onClick = { all = app.calendar.calendars() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Kalender-Liste anzeigen") }
        } else {
            Text(
                "Nimm z. B. Geburtstags- oder Feiertagskalender raus, " +
                    "sonst bist du dort den ganzen Tag „belegt“. Die Auswahl " +
                    "gilt ab dem nächsten Laden deines Kalenders.",
                style = MaterialTheme.typography.bodySmall,
            )
            list.forEach { cal ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = data.calendars?.contains(cal.id) ?: true,
                        onCheckedChange = { on ->
                            val current = data.calendars ?: list.map { it.id }.toSet()
                            val updated = if (on) current + cal.id else current - cal.id
                            app.store.update { it.copy(calendars = updated) }
                        },
                    )
                    Column {
                        Text(cal.name)
                        Text(cal.account, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        HorizontalDivider()
        Text("Sicherung", style = MaterialTheme.typography.titleLarge)
        Text(
            "Deine Daten liegen nur auf diesem Handy. Speichere ab und zu eine " +
                "Sicherung, z. B. bevor du das Handy wechselst. Achtung: Die Sicherung " +
                "enthält die Schlüssel deiner Bands. Gib sie nicht weiter.",
        )
        Button(
            onClick = { save.launch("bandplan-sicherung.json") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Sicherung speichern") }
        OutlinedButton(
            onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Sicherung laden") }
        message?.let { Text(it, fontWeight = FontWeight.Bold) }

        HorizontalDivider()
        Text("Über BandPlan", style = MaterialTheme.typography.titleLarge)
        Text(
            "Version ${BuildConfig.VERSION_NAME}\n" +
                "Kein Tracking, keine Werbung, keine Google-Dienste.\n" +
                "Quellcode: github.com/fabiannxt/BandPlan",
        )
    }

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Sicherung laden?") },
            text = { Text("Alle aktuellen Daten auf diesem Handy werden durch die Sicherung ersetzt.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                    }.getOrNull()
                    val ok = text != null && app.store.import(text)
                    message = if (ok) "Sicherung geladen." else "Diese Datei ist keine BandPlan-Sicherung."
                    if (ok) app.connectAll()
                }) { Text("Laden") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text("Abbrechen") }
            },
        )
    }
}
