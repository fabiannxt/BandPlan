package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.Occurrence
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.Invite
import io.github.fabiannxt.bandplan.data.InviteLink
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.ProposalView
import io.github.fabiannxt.bandplan.data.Proposals
import io.github.fabiannxt.bandplan.data.Segment

private const val MAX_WEEK = io.github.fabiannxt.bandplan.data.SHARE_DAYS / 7 - 1

internal val cardColor @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow

// ───────────────────────── Profil ─────────────────────────

@Composable
fun ProfileScreen(initial: Profile?, onBack: (() -> Unit)?, onSave: (Profile) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var photo by rememberSaveable { mutableStateOf(initial?.photo) }
    val pick = rememberPhotoPicker { it?.let { p -> photo = p } }

    Page(
        title = if (initial == null) "Willkommen" else "Profil",
        onBack = onBack,
        actions = {
            InfoButton(
                "Dein Profil",
                "Name und Bild sehen nur die Mitglieder deiner Bands. " +
                    "Es gibt kein Konto und kein Passwort – alles bleibt auf deinem Handy.",
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.dropFiles(listOf("image/*")) { f -> photoFromFile(f.first())?.let { photo = it } }.clickable { pick() }) {
                Avatar(name.ifBlank { "?" }, photo, 112.dp)
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.BottomEnd).size(36.dp),
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Bild ändern",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            if (photo != null) {
                TextButton(onClick = { photo = null }) { Text("Bild entfernen") }
            } else {
                Spacer(Modifier.height(8.dp))
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text("Dein Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().submitOnEnter(name.isNotBlank()) {
                onSave(initial?.copy(name = name.trim(), photo = photo) ?: Profile(newId(), name.trim(), photo))
            },
        )
        Button(
            onClick = {
                onSave(
                    initial?.copy(name = name.trim(), photo = photo)
                        ?: Profile(newId(), name.trim(), photo),
                )
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (initial == null) "Los geht's" else "Speichern") }
    }
}

// ───────────────────────── Band gründen / beitreten ─────────────────────────

@Composable
fun CreateBandScreen(onBack: () -> Unit, onCreate: (name: String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Page("Neue Band", onBack) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text("Name der Band") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().submitOnEnter(name.isNotBlank()) { onCreate(name.trim()) },
        )
        Button(
            onClick = { onCreate(name.trim()) },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Gründen") }
    }
}

@Composable
fun JoinScreen(initial: String, bands: List<Band>, onBack: () -> Unit, onJoin: (Invite) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var text by rememberSaveable { mutableStateOf(initial) }
    val invite = InviteLink.parse(text)
    val already = invite != null && bands.any { it.id == Crypto.roomId(invite.key) }

    Page(
        title = "Band beitreten",
        onBack = onBack,
        actions = {
            InfoButton(
                "Einladung",
                "Lass dir von einem Bandmitglied eine Einladung schicken. " +
                    "Kopiere die ganze Nachricht und füge sie hier ein.",
            )
        },
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Einladung") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().submitOnEnter(invite != null && !already) { invite?.let(onJoin) },
        )
        if (text.isBlank()) {
            TextButton(onClick = { clipboard.getText()?.text?.let { text = it } }) {
                Text("Aus Zwischenablage einfügen")
            }
        }
        when {
            text.isBlank() -> Unit
            invite == null -> Text(
                "Das ist keine BandPlan-Einladung.",
                color = MaterialTheme.colorScheme.error,
            )
            already -> Text("Du bist schon in „${invite?.name}“.")
            else -> Card(
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Avatar(invite?.name.orEmpty(), null, 48.dp)
                    Text(invite?.name.orEmpty(), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        Button(
            onClick = { invite?.let(onJoin) },
            enabled = invite != null && !already,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Beitreten") }
    }
}

// ───────────────────────── Mein Kalender ─────────────────────────

@Composable
fun MyCalendarScreen(app: UiActions, data: AppData, onBack: () -> Unit) {
    var week by rememberSaveable { mutableIntStateOf(0) }
    val loader = rememberCalendarLoader(app) { done -> app.loadCalendar(done) }
    /** Angetippter Termin: zählt er als belegt? */
    var asking by remember { mutableStateOf<io.github.fabiannxt.bandplan.data.OwnEvent?>(null) }

    SideKeys.Register(onLeft = { if (week > 0) week-- }, onRight = { if (week < MAX_WEEK) week++ })
    Page(
        title = "Mein Kalender",
        onBack = onBack,
        // Wischen wechselt die Woche (wie im Bandkalender)
        modifier = Modifier.onSwipeSides(
            onLeft = { if (week < MAX_WEEK) week++ },
            onRight = { if (week > 0) week-- },
        ),
        actions = {
            InfoButton(
                "Mein Kalender",
                "Hier siehst nur du deine Termine mit Titel. BandPlan liest deinen Kalender " +
                    "nur, wenn du auf Aktualisieren tippst. Dabei wird nichts geteilt. Tippe auf einen " +
                    "Termin, wenn er für die Band nicht als belegt zählen soll (z. B. eine Erinnerung " +
                    "oder etwas Verschiebbares) – er bleibt in deinem Kalender, blockiert aber keine Probe.",
            )
            if (loader.loading) {
                CircularProgressIndicator(Modifier.size(48.dp).padding(12.dp), strokeWidth = 3.dp)
            } else {
                IconButton(onClick = loader.start) {
                    Icon(Icons.Default.Refresh, contentDescription = "Kalender laden")
                }
            }
        },
    ) {
        if (loader.denied) DeniedHint(app.isComputer)
        CalendarMessage(loader.message)
        if (data.ownSynced == 0L) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Lade deinen Kalender, um deine Termine hier zu sehen.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = loader.start, enabled = !loader.loading) { Text("Kalender laden") }
            }
        } else {
            Text(
                "Stand: ${relativeText(data.ownSynced)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val monday = mondayOf(week)
            WeekSwitcher(monday, week, MAX_WEEK) { week = it }
            for (i in 0..6) {
                val day = monday.plusDays(i.toLong())
                val from = day.startMs()
                val to = day.plusDays(1).startMs()
                val today = data.ownEvents.filter { it.s < to && it.e > from }
                Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            day.format(DAY_TITLE),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (day == today()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (today.isEmpty()) {
                            Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        today.forEach { e ->
                            val counts = e.busy && !e.ignored
                            val alpha = if (counts) 1f else 0.5f
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { asking = e },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (e.allDay) "ganztägig"
                                    else "${timeText(e.s)}–${timeText(e.e, isEnd = true)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                                    modifier = Modifier.width(110.dp),
                                )
                                Text(
                                    e.title.ifBlank { "(ohne Titel)" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                                    modifier = Modifier.weight(1f),
                                )
                                if (e.ignored) TeTag("ZÄHLT NICHT", MaterialTheme.colorScheme.primary)
                                else if (!e.busy) TeTag("FREI", MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    asking?.let { e ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(e.title.ifBlank { "(ohne Titel)" }) },
            text = {
                Text(
                    when {
                        e.ignored -> "Dieser Termin zählt für die Band gerade nicht als belegt. Wieder als belegt zählen?"
                        !e.busy -> "Dieser Termin ist in deinem Kalender als „frei“ markiert und zählt deshalb nicht " +
                            "als belegt."
                        else -> "Soll dieser Termin für die Band nicht als belegt zählen? Er bleibt in deinem " +
                            "Kalender; die anderen sehen zu der Zeit, dass du kannst. Gilt nur für diesen einen Termin."
                    },
                )
            },
            confirmButton = {
                if (e.busy || e.ignored) {
                    TextButton(onClick = {
                        app.setEventIgnored(e.key, !e.ignored)
                        asking = null
                    }) { Text(if (e.ignored) "Wieder als belegt zählen" else "Zählt nicht als belegt") }
                }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Abbrechen") } },
        )
    }
}

// ───────────────────────── Einstellungen ─────────────────────────

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    app: UiActions,
    data: AppData,
    onBack: () -> Unit,
    /** Oben: Wahlschalter Band / App */
    header: @Composable () -> Unit = {},
) {
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<PickedFile?>(null) }
    var calendars by remember { mutableStateOf<List<CalendarInfo>?>(null) }

    val save = rememberCreateFile("application/json") { file ->
        if (file != null) {
            val ok = app.writeTextFile(file, app.exportBackup())
            message = if (ok) "Sicherung gespeichert." else "Speichern hat nicht geklappt."
        }
    }
    val open = rememberOpenFile(listOf("application/json", "text/plain", "application/octet-stream")) { file ->
        pendingRestore = file
    }

    Page("Einstellungen", onBack) {
        header()
        if (foldTitle("Kalender", "settings.calendar") {
            InfoButton(
                "Welche Kalender zählen?",
                "Nimm z. B. Geburtstags- oder Feiertagskalender raus, sonst bist du dort " +
                    "den ganzen Tag „belegt“. Die Auswahl gilt ab dem nächsten Teilen.",
            )
        }) {
            Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
                val list = calendars
                when {
                    !app.hasCalendarPermission() -> ListItem(
                        headlineContent = { Text("Noch kein Kalender-Zugriff") },
                        supportingContent = { Text("Teile zuerst einmal deinen Kalender.") },
                        colors = transparentItem(),
                    )
                    list == null -> ListItem(
                        headlineContent = { Text("Kalender auswählen") },
                        modifier = Modifier.clickable { calendars = app.calendars() },
                        colors = transparentItem(),
                    )
                    else -> list.forEach { cal ->
                        val checked = data.calendars?.contains(cal.id) ?: true
                        val toggle = {
                            val current = data.calendars ?: list.map { it.id }.toSet()
                            app.setCalendars(if (checked) current - cal.id else current + cal.id)
                        }
                        ListItem(
                            headlineContent = { Text(cal.name) },
                            supportingContent = {
                                Text(cal.account + if (!cal.visible) " · in der Kalender-App ausgeblendet" else "")
                            },
                            trailingContent = { Checkbox(checked = checked, onCheckedChange = { toggle() }) },
                            modifier = Modifier.clickable { toggle() },
                            colors = transparentItem(),
                        )
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = { Text("„Frei“-Markierung beachten") },
                    supportingContent = {
                        Text("Termine, die im Kalender als „frei“ markiert sind, nicht als belegt zählen")
                    },
                    trailingContent = {
                        Switch(checked = data.respectFree, onCheckedChange = { app.setRespectFree(it) })
                    },
                    colors = transparentItem(),
                )
            }
        }

        // Am PC kann BandPlan nichts eintragen (nur lesen über den Abo-Link) – dort gibt es die Kalenderdatei
        if (app.isComputer) {
            rememberCalendarLinkEditor()?.let { edit ->
                OutlinedButton(onClick = edit, modifier = Modifier.fillMaxWidth()) { Text("Outlook-Link ändern") }
            }
            Text(
                "Feste Proben trägst du am PC über eine Datei ein: Neuigkeiten → „Als Kalenderdatei“ → " +
                    "Datei per Doppelklick öffnen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (foldTitle("Proben in meinen Kalender", "settings.write") {
            InfoButton(
                "Proben eintragen",
                "Steht eine Probe fest (alle haben zugestimmt), trägt BandPlan sie mit Titel, Ort " +
                    "und Zeit in deinen Kalender ein. Wird sie geändert oder abgesagt, passt BandPlan " +
                    "den Termin an oder löscht ihn. Andere Termine fasst BandPlan nie an. " +
                    "Eingetragene Proben zählen im Bandkalender nicht als „belegt“.",
            )
        }) {
            var chooseWrite by remember { mutableStateOf(false) }
            Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
                val target = if (data.writeCalendar == true && app.canWriteCalendar()) {
                    app.calendars().firstOrNull { it.id == data.writeCalendarId }
                } else {
                    null
                }
                ListItem(
                    headlineContent = { Text("Feste Proben eintragen") },
                    supportingContent = {
                        Text(target?.let { "In „${it.name}“ · tippen zum Ändern" } ?: "Aus")
                    },
                    trailingContent = {
                        Switch(
                            checked = target != null,
                            onCheckedChange = { on ->
                                if (on) chooseWrite = true else app.setWriteCalendar(false, null)
                            },
                        )
                    },
                    modifier = Modifier.clickable { chooseWrite = true },
                    colors = transparentItem(),
                )
            }
            if (chooseWrite) WriteCalendarChooser(app) { chooseWrite = false }
        }

        // Am PC gibt es keine Benachrichtigungen (abgesprochen) – Neues steht in den Neuigkeiten
        if (!app.isComputer) NotifySection(app, data)

        if (foldTitle("Musikdienste", "settings.music") {
            InfoButton(
                "Spotify und Tidal",
                "Verbinde dein Konto, um Songs zu suchen und Setlists als eigene Playlists zu " +
                    "übernehmen. Die Anmeldung läuft im Browser bei Spotify bzw. Tidal; die " +
                    "Zugangsdaten bleiben nur auf diesem Handy. Spotify verlangt alle 6 Monate eine " +
                    "neue Anmeldung.",
            )
        }) {
            val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
            Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
                MusicServices.forEach { (id, name) ->
                    val configured = app.musicConfigured(id)
                    val connected = app.musicConnected(id)
                    ListItem(
                        headlineContent = { Text(name) },
                        supportingContent = {
                            Text(
                                when {
                                    !configured -> "In dieser Version noch nicht eingerichtet"
                                    connected && io.github.fabiannxt.bandplan.data.MusicLimits.pausedUntil(id) != null ->
                                        "Verbunden · $name hat BandPlan wegen zu vieler Anfragen " +
                                            io.github.fabiannxt.bandplan.data.MusicLimits.untilText(
                                                io.github.fabiannxt.bandplan.data.MusicLimits.pausedUntil(id)!!,
                                            ) + " gesperrt. Bis dahin wird nicht abgeglichen."
                                    connected && app.musicLikesMissing(id) ->
                                        "Verbunden · Für Lieblingssongs einmal trennen und neu verbinden"
                                    connected -> "Verbunden"
                                    id in data.musicExpired -> "Anmeldung abgelaufen – bitte neu verbinden"
                                    else -> "Nicht verbunden"
                                },
                            )
                        },
                        trailingContent = {
                            if (configured) {
                                TextButton(onClick = {
                                    if (connected) {
                                        app.disconnectMusic(id)
                                    } else {
                                        app.musicLoginUrl(id, null)?.let {
                                            runCatching { uriHandler.openUri(it) }
                                        }
                                    }
                                }) { Text(if (connected) "Trennen" else "Verbinden") }
                            }
                        },
                        colors = transparentItem(),
                    )
                }
                // Beide verbunden: wo Songs aus Setlists abgespielt werden
                val both = MusicServices.filter { app.musicConnected(it.first) }
                if (both.size > 1) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Songs abspielen in", style = MaterialTheme.typography.labelLarge)
                        val options = listOf("" to "Fragen") + both
                        ModeSwitch(
                            options.map { it.second },
                            options.indexOfFirst { it.first == data.playService }.coerceAtLeast(0),
                        ) { app.setPlayService(options[it].first) }
                    }
                }
            }
        }

        if (foldTitle("Anzeige", "settings.display")) {
            Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Design", style = MaterialTheme.typography.labelLarge)
                    val designs = listOf("te" to "TE", "classic" to "Klassisch")
                    ModeSwitch(designs.map { it.second }, designs.indexOfFirst { it.first == data.design }.coerceAtLeast(0)) {
                        app.setDesign(designs[it].first)
                    }
                    Text("Hell / Dunkel", style = MaterialTheme.typography.labelLarge)
                    val modes = listOf("system" to if (app.isComputer) "Wie Windows" else "Wie Handy", "light" to "Hell", "dark" to "Dunkel")
                    ModeSwitch(modes.map { it.second }, modes.indexOfFirst { it.first == data.theme }) {
                        app.setTheme(modes[it].first)
                    }
                    Text("Frei / belegt im Bandkalender", style = MaterialTheme.typography.labelLarge)
                    Column {
                        SlotColorSets.forEach { set ->
                            FilterChip(
                                selected = data.teSlotColors == set.id,
                                onClick = { app.setSlotColors(set.id) },
                                label = { Text(set.label) },
                                leadingIcon = {
                                    Row {
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(set.free))
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(set.busy))
                                    }
                                },
                            )
                        }
                    }
                    Text("Signalfarbe", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Signals.forEach { sig ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(sig.color)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                    .clickable { app.setSignal(sig.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (data.teSignal == sig.id) {
                                    Icon(Icons.Default.Check, contentDescription = sig.label, tint = sig.on)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (foldTitle("Sicherung", "settings.backup") {
            InfoButton(
                "Sicherung",
                "Deine Daten liegen nur auf diesem ${if (app.isComputer) "Computer" else "Handy"}. Speichere ab und zu eine Sicherung, " +
                    "z. B. vor einem Wechsel auf ein neues Gerät. Sie enthält die Schlüssel deiner Bands – " +
                    "gib sie nicht weiter.",
            )
        }) {
            Card(
                colors = CardDefaults.cardColors(cardColor),
                modifier = Modifier.fillMaxWidth().dropFiles(listOf("application/json")) { pendingRestore = it.first() },
            ) {
                ListItem(
                    headlineContent = { Text("Sicherung speichern") },
                    modifier = Modifier.clickable { save("bandplan-sicherung.json") },
                    colors = transparentItem(),
                )
                ListItem(
                    headlineContent = { Text("Sicherung laden") },
                    modifier = Modifier.clickable {
                        open()
                    },
                    colors = transparentItem(),
                )
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        if (foldTitle("Über BandPlan", "settings.about")) {
            Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = { Text("Version ${io.github.fabiannxt.bandplan.data.AppConfig.version}") },
                    supportingContent = {
                        Text("Kein Tracking · keine Werbung · offener Quellcode\ngithub.com/fabiannxt/BandPlan")
                    },
                    colors = transparentItem(),
                )
                // Von Hand nach einer neuen Version schauen (gewünscht 21.12.2026)
                ListItem(
                    headlineContent = { Text("Nach Updates suchen") },
                    modifier = Modifier.clickable { app.checkUpdate() },
                    colors = transparentItem(),
                )
            }
            if (app.isComputer) OnlyDemosSwitch(app)
            val updateMsg by io.github.fabiannxt.bandplan.data.AppUpdate.message.collectAsState()
            updateMsg?.let {
                AlertDialog(
                    onDismissRequest = { io.github.fabiannxt.bandplan.data.AppUpdate.message.value = null },
                    text = { Text(it) },
                    confirmButton = {
                        TextButton(onClick = { io.github.fabiannxt.bandplan.data.AppUpdate.message.value = null }) { Text("OK") }
                    },
                )
            }
        }
    }

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Sicherung laden?") },
            text = {
                Text(
                    "Alle aktuellen Daten auf diesem Handy werden ersetzt.\n\n" +
                        "Wichtig: Eine Sicherung ist zum Umziehen auf ein neues Handy gedacht. " +
                        "Danach BandPlan auf dem alten Handy nicht mehr benutzen (am besten löschen) – " +
                        "sonst überschreiben sich beide Handys gegenseitig und Daten gehen verloren.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    val text = app.readTextFile(uri)
                    val ok = text != null && app.importBackup(text)
                    message = if (ok) "Sicherung geladen." else "Das ist keine BandPlan-Sicherung."
                }) { Text("Laden") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) { Text("Abbrechen") }
            },
        )
    }
}

/** Windows-App: von der ganzen App zurück zu „nur Demos“ (Zweitgerät). */
@Composable
private fun OnlyDemosSwitch(app: UiActions) {
    var ask by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { ask = true }, modifier = Modifier.fillMaxWidth()) { Text("Auf diesem PC nur Demos nutzen") }
    if (!ask) return
    AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Nur noch Demos?") },
        text = {
            Text(
                "Dieser PC zeigt dann nur Demos und Songideen und zählt nicht mehr bei Proben und im Kalender. " +
                    "Sinnvoll, wenn du schon mit dem Handy in der Band bist. Nichts wird gelöscht; zurück geht " +
                    "es mit „Ganze App nutzen“ auf der Startseite.",
            )
        },
        confirmButton = {
            TextButton(onClick = {
                ask = false
                app.store.update { d -> d.copy(profile = d.profile?.copy(demosOnly = true)) }
                app.publish()
            }) { Text("Nur Demos") }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Abbrechen") } },
    )
}
