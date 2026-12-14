package io.github.fabiannxt.bandplan.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.BandPlanApp
import io.github.fabiannxt.bandplan.BuildConfig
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
import java.time.LocalDate
import java.util.UUID

private const val MAX_WEEK = BandPlanApp.SHARE_DAYS / 7 - 1

private val cardColor @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow

// ───────────────────────── Profil ─────────────────────────

@Composable
fun ProfileScreen(initial: Profile?, onBack: (() -> Unit)?, onSave: (Profile) -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var photo by rememberSaveable { mutableStateOf(initial?.photo) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) Photos.fromUri(context, uri)?.let { photo = it }
    }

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
            Box(Modifier.clickable { pick.launch("image/*") }) {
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
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                onSave(
                    initial?.copy(name = name.trim(), photo = photo)
                        ?: Profile(UUID.randomUUID().toString(), name.trim(), photo),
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
            modifier = Modifier.fillMaxWidth(),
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
            modifier = Modifier.fillMaxWidth(),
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

// ───────────────────────── Gemeinsamer Kalender ─────────────────────────

@Composable
fun SharedCalendarScreen(
    band: Band,
    me: Profile,
    onBack: () -> Unit,
    onOpen: (ProposalView, Int) -> Unit,
    onPropose: (start: Long, end: Long) -> Unit,
) {
    var week by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val monday = mondayOf(week)
    val now = System.currentTimeMillis()
    // Alle Termine dieser Woche (Serien aufgefächert)
    val events = Proposals.views(band, me)
        .filter { it.status != ProposalStatus.DECLINED }
        .flatMap { v ->
            Proposals.occurrences(v.proposal, monday.startMs(), monday.plusDays(7).startMs()).map { v to it }
        }
    // Feste Proben als eigene „Person“ einrechnen, damit sie im Balken als Probe erscheinen
    val rehearsals = events.filter { it.first.status == ProposalStatus.ACCEPTED }
        .map { Busy(it.second.s, it.second.e) }
    val people = listOf(me.name to band.myBusy) + band.members.values.map { it.name to it.busy } +
        listOf(REHEARSAL to rehearsals)

    Page(
        title = "Gemeinsamer Kalender",
        onBack = onBack,
        actions = {
            IconButton(onClick = {
                // Vorschlag: nächster Tag, an dem 18 Uhr noch bevorsteht (im Zeitfenster der Band)
                var d = LocalDate.now()
                if (d.hourMs(18) <= now) d = d.plusDays(1)
                val from = d.hourMs(band.dayStart)
                val to = d.hourMs(band.dayEnd)
                val s = maxOf(from, minOf(d.hourMs(18), to - 2 * HOUR))
                onPropose(s, minOf(s + 2 * HOUR, to))
            }) {
                Icon(Icons.Default.Add, contentDescription = "Probe vorschlagen")
            }
            InfoButton(
                "So liest du den Kalender",
                "Jede Zeile ist ein Tag (${band.dayStart}–${band.dayEnd} Uhr). Grün: alle haben Zeit. " +
                    "Rot: mindestens eine Person kann nicht. Akzentfarbe: feste Probe. " +
                    "Grau: schon vorbei. Tippe auf eine Probe, um sie zu öffnen. " +
                    "Tippe auf einen Tag für Details. Tippe dort auf eine Zeit, " +
                    "um sie als Probe vorzuschlagen.",
            )
        },
    ) {
        WeekSwitcher(monday, week, MAX_WEEK) { week = it; open = null }

        if (band.mySynced == 0L) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                Text(
                    "Deine eigenen Zeiten fehlen noch – teile deinen Kalender auf der Band-Seite.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HourRuler(band.dayStart, band.dayEnd)
            for (i in 0..6) {
                val day = monday.plusDays(i.toLong())
                val key = day.toString()
                val from = day.hourMs(band.dayStart)
                val to = day.hourMs(band.dayEnd)
                val segments = remember(day, people, from, to) { FreeTime.segments(from, to, people) }
                val dayEvents = events.filter {
                    it.second.s < day.plusDays(1).startMs() && it.second.e > day.startMs()
                }
                DayRow(
                    day = day,
                    segments = segments,
                    events = dayEvents,
                    now = now,
                    expanded = open == key,
                    onClick = { open = if (open == key) null else key },
                    onOpen = onOpen,
                    onPropose = onPropose,
                    defaultSlot = {
                        val s = maxOf(from, minOf(day.hourMs(18), to - 2 * HOUR))
                        s to minOf(s + 2 * HOUR, to)
                    },
                )
            }
        }
    }
}

private const val HOUR = 60 * 60 * 1000L
/** Platzhalter-Name für feste Proben in der Berechnung (wird nie angezeigt). */
private const val REHEARSAL = "\u0000Probe"
private val DAY_LABEL_WIDTH = 64.dp

@Composable
private fun HourRuler(start: Int, end: Int) {
    Row(Modifier.fillMaxWidth()) {
        Spacer(Modifier.width(DAY_LABEL_WIDTH))
        Text("$start", style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.weight(1f))
        Text("${(start + end) / 2}", style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.weight(1f))
        Text("$end", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun DayRow(
    day: LocalDate,
    segments: List<Segment>,
    events: List<Pair<ProposalView, Occurrence>>,
    now: Long,
    expanded: Boolean,
    onClick: () -> Unit,
    onOpen: (ProposalView, Int) -> Unit,
    onPropose: (Long, Long) -> Unit,
    defaultSlot: () -> Pair<Long, Long>,
) {
    val rehearsalColor = MaterialTheme.colorScheme.primary
    val isToday = day == LocalDate.now()
    val past = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                day.format(DAY_SHORT),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(DAY_LABEL_WIDTH),
            )
            Row(Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(6.dp))) {
                segments.forEach { seg ->
                    val color = when {
                        seg.end <= now -> past
                        REHEARSAL in seg.blocked -> rehearsalColor
                        seg.free -> FreeColor
                        else -> BusyColor
                    }
                    Box(
                        Modifier
                            .weight((seg.end - seg.start).toFloat())
                            .fillMaxHeight()
                            .background(color),
                    )
                }
            }
        }
        events.forEach { (v, occ) -> EventLine(v, occ) { onOpen(v, occ.index) } }
        if (expanded) {
            Column(
                modifier = Modifier.padding(start = DAY_LABEL_WIDTH, top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val future = segments.filter { it.end > now }
                future.filter { REHEARSAL !in it.blocked }.forEach { seg ->
                    SegmentLine(seg) { onPropose(maxOf(seg.start, now - now % (15 * 60_000)), seg.end) }
                }
                if (future.isEmpty()) {
                    Text("Schon vorbei.", style = MaterialTheme.typography.bodySmall)
                } else {
                    TextButton(onClick = { defaultSlot().let { onPropose(it.first, it.second) } }) {
                        Text("Probe an diesem Tag vorschlagen")
                    }
                }
            }
        }
    }
}

@Composable
private fun EventLine(v: ProposalView, p: Occurrence, onClick: () -> Unit) {
    val accepted = v.status == ProposalStatus.ACCEPTED
    Row(
        modifier = Modifier
            .padding(start = DAY_LABEL_WIDTH, top = 4.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            color = if (accepted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (accepted) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSecondaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                (if (accepted) "♪ " else "Vorschlag: ") + p.title + " · " +
                    "${timeText(p.s)}–${timeText(p.e, isEnd = true)}" +
                    if (p.place.isNotBlank()) " · ${p.place}" else "",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SegmentLine(segment: Segment, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (segment.free) FreeColor else BusyColor),
        )
        Text(
            "  ${timeText(segment.start)}–${timeText(segment.end, isEnd = true)}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(110.dp),
        )
        Text(
            if (segment.free) "alle frei" else segment.blocked.joinToString(", "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ───────────────────────── Mein Kalender ─────────────────────────

@Composable
fun MyCalendarScreen(app: UiActions, data: AppData, onBack: () -> Unit) {
    var week by rememberSaveable { mutableIntStateOf(0) }
    val loader = rememberCalendarLoader(app) { done -> app.loadCalendar(done) }

    Page(
        title = "Mein Kalender",
        onBack = onBack,
        actions = {
            InfoButton(
                "Mein Kalender",
                "Hier siehst nur du deine Termine mit Titel. BandPlan liest deinen Kalender " +
                    "nur, wenn du auf Aktualisieren tippst. Dabei wird nichts geteilt.",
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
        if (loader.denied) DeniedHint()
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
                            color = if (day == LocalDate.now()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (today.isEmpty()) {
                            Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        today.forEach { e ->
                            val alpha = if (e.busy) 1f else 0.5f
                            Row {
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
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── Einstellungen ─────────────────────────

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(app: UiActions, data: AppData, onBack: () -> Unit) {
    val context = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var calendars by remember { mutableStateOf<List<CalendarInfo>?>(null) }

    val save = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(app.exportBackup().toByteArray())
                } ?: error("kein Zugriff")
            }.isSuccess
            message = if (ok) "Sicherung gespeichert." else "Speichern hat nicht geklappt."
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingRestore = uri
    }

    Page("Einstellungen", onBack) {
        SectionTitle("Anzeige")
        Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Hell / Dunkel", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "Wie Handy", "light" to "Hell", "dark" to "Dunkel").forEach { (id, label) ->
                        FilterChip(
                            selected = data.theme == id,
                            onClick = { app.setTheme(id) },
                            label = { Text(label) },
                        )
                    }
                }
                Text("Frei / belegt im Bandkalender", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SlotColorSets.forEach { set ->
                        FilterChip(
                            selected = data.slotColors == set.id,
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
                Text("Akzentfarbe", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Accents.forEach { accent ->
                        val selected = data.accent == accent.id
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accent.light)
                                .clickable { app.setAccent(accent.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = accent.label, tint = Color.White)
                            }
                        }
                    }
                }
            }
        }

        SectionTitle("Kalender") {
            InfoButton(
                "Welche Kalender zählen?",
                "Nimm z. B. Geburtstags- oder Feiertagskalender raus, sonst bist du dort " +
                    "den ganzen Tag „belegt“. Die Auswahl gilt ab dem nächsten Teilen.",
            )
        }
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
                        supportingContent = { Text(cal.account) },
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

        SectionTitle("Proben in meinen Kalender") {
            InfoButton(
                "Proben eintragen",
                "Steht eine Probe fest (alle haben zugestimmt), trägt BandPlan sie mit Titel, Ort " +
                    "und Zeit in deinen Kalender ein. Wird sie geändert oder abgesagt, passt BandPlan " +
                    "den Termin an oder löscht ihn. Andere Termine fasst BandPlan nie an. " +
                    "Eingetragene Proben zählen im Bandkalender nicht als „belegt“.",
            )
        }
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

        SectionTitle("Sicherung") {
            InfoButton(
                "Sicherung",
                "Deine Daten liegen nur auf diesem Handy. Speichere ab und zu eine Sicherung, " +
                    "z. B. vor einem Handywechsel. Sie enthält die Schlüssel deiner Bands – " +
                    "gib sie nicht weiter.",
            )
        }
        Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
            ListItem(
                headlineContent = { Text("Sicherung speichern") },
                modifier = Modifier.clickable { save.launch("bandplan-sicherung.json") },
                colors = transparentItem(),
            )
            ListItem(
                headlineContent = { Text("Sicherung laden") },
                modifier = Modifier.clickable {
                    open.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
                colors = transparentItem(),
            )
        }
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }

        SectionTitle("Über BandPlan")
        Card(colors = CardDefaults.cardColors(cardColor), modifier = Modifier.fillMaxWidth()) {
            ListItem(
                headlineContent = { Text("Version ${BuildConfig.VERSION_NAME}") },
                supportingContent = {
                    Text("Kein Tracking · keine Werbung · offener Quellcode\ngithub.com/fabiannxt/BandPlan")
                },
                colors = transparentItem(),
            )
        }
    }

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Sicherung laden?") },
            text = { Text("Alle aktuellen Daten auf diesem Handy werden ersetzt.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                    }.getOrNull()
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
