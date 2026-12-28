package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.ioDispatcher
import io.github.fabiannxt.bandplan.data.nowMs
import io.github.fabiannxt.bandplan.together.Offer
import io.github.fabiannxt.bandplan.together.Peer
import io.github.fabiannxt.bandplan.together.Session
import io.github.fabiannxt.bandplan.together.TOGETHER_UI
import io.github.fabiannxt.bandplan.together.Take
import io.github.fabiannxt.bandplan.together.TakeStore
import io.github.fabiannxt.bandplan.together.Together
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * „Zusammen aufnehmen“ (abgesprochen 28.12.2026): Kachel im Demo-Tab, Seite der Sitzung, Leiste unten.
 * Die Seite einer fertigen Aufnahme steht in TakeScreen.kt, die Technik im Paket `together`.
 */

fun showTogether(app: UiActions) = TOGETHER_UI && app.together != null

/** Kennung der Aufnahme, wenn gerade eine (noch nicht behaltene) gemeinsame Aufnahme läuft */
fun takeIdOf(n: NowPlaying): String? =
    if (n.demoId.startsWith(Together.PLAY_PREFIX)) n.demoId.removePrefix(Together.PLAY_PREFIX) else null

/** Läuft die Uhr mit, solange [on]: jetzige Zeit, viermal pro Sekunde aufgefrischt */
@Composable
private fun rememberNow(on: Boolean): Long {
    var now by remember { mutableStateOf(nowMs()) }
    LaunchedEffect(on) {
        while (on) {
            now = nowMs()
            delay(250)
        }
    }
    return now
}

// ───────── Kachel und Leiste ─────────

@Composable
internal fun TogetherTile(app: UiActions, band: Band, onOpen: () -> Unit) {
    val state by (app.together ?: return).ui.collectAsState()
    val c = MaterialTheme.colorScheme
    val session = state.session?.takeIf { it.bandId == band.id }
    val offer = state.offers.firstOrNull { it.bandId == band.id }
    val takes = state.takes.count { it.bandId == band.id && it.trashed == 0L }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(c.secondaryContainer)
            .clickable(onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(if (isTeDesign) RoundedCornerShape(8.dp) else CircleShape).background(c.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(Instruments.Record, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(22.dp)) }
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (isTeDesign) "ZUSAMMEN AUFNEHMEN" else "Zusammen aufnehmen",
                style = MaterialTheme.typography.titleSmall, color = c.onSecondaryContainer,
            )
            Text(
                when {
                    session?.recording?.isNotEmpty() == true -> "Aufnahme läuft"
                    session != null -> "Du bist in einer Sitzung"
                    offer != null -> "${offer.hostName} nimmt gerade auf – beitreten?"
                    takes > 0 -> if (takes == 1) "1 Aufnahme auf diesem Gerät" else "$takes Aufnahmen auf diesem Gerät"
                    else -> "Eure Handys als Mehrspur-Aufnahmegerät"
                },
                style = MaterialTheme.typography.bodySmall, color = c.onSecondaryContainer,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Öffnen", tint = c.onSecondaryContainer)
    }
}

/** Schmale Leiste unten, solange man in einer Sitzung ist (oder jemand aus einer Band gerade aufnimmt). */
@Composable
internal fun TogetherBar(app: UiActions, bands: List<Band>, hidden: Boolean, onOpen: (bandId: String) -> Unit) {
    if (hidden || !showTogether(app)) return
    val state by app.together!!.ui.collectAsState()
    val s = state.session
    val offer = if (s == null) state.offers.firstOrNull { o -> bands.any { it.id == o.bandId } && nowMs() - o.at < 150_000 } else null
    if (s == null && offer == null) return
    val recording = s?.recording?.isNotEmpty() == true
    val now = rememberNow(recording)
    val c = MaterialTheme.colorScheme
    Surface(
        color = if (recording) c.errorContainer else c.secondaryContainer,
        contentColor = if (recording) c.onErrorContainer else c.onSecondaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp)).clickable { onOpen(s?.bandId ?: offer!!.bandId) },
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Instruments.Record, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                "  " + when {
                    recording -> "Aufnahme läuft · ${duration(maxOf(0, now - s!!.since))}"
                    s != null -> "Bereit zum Aufnehmen"
                    else -> "${offer!!.hostName} nimmt auf – beitreten"
                },
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ───────── Seite ─────────

@Composable
fun TogetherScreen(app: UiActions, band: Band, me: Profile, onBack: () -> Unit, onOpenTake: (String) -> Unit) {
    val together = app.together ?: return
    val state by together.ui.collectAsState()
    val data by app.store.data.collectAsState()
    val session = state.session
    /** Lang gedrückte Aufnahmen (Mehrfachauswahl, Kopfzeile wie bei den Demos) */
    var marked by remember { mutableStateOf(setOf<String>()) }
    val free = state.takes.filter { it.bandId == band.id && it.trashed == 0L && it.stopNs != 0L }.map { it.id }.toSet()
    val selected = marked intersect free
    BackHandler(enabled = selected.isNotEmpty()) { marked = emptySet() }
    Page(
        title = if (selected.isNotEmpty()) "${selected.size} ausgewählt" else "Zusammen aufnehmen",
        onBack = if (selected.isNotEmpty()) null else onBack,
        actions = {
            if (selected.isNotEmpty()) {
                TextButton(onClick = { marked = free }, enabled = selected.size < free.size) { Text("Alle") }
                IconButton(onClick = { marked = emptySet() }) { Icon(Icons.Default.Close, contentDescription = "Auswahl abbrechen") }
                IconButton(onClick = {
                    AudioHub.now?.let { n -> if (takeIdOf(n) in selected) AudioHub.stop() }
                    together.trashAll(selected)
                    marked = emptySet()
                }) { Icon(Icons.Default.Delete, contentDescription = "In den Papierkorb", tint = MaterialTheme.colorScheme.error) }
                return@Page
            }
            InfoButton(
                "Zusammen aufnehmen",
                "Jedes Handy nimmt ein Instrument auf, alle starten gleichzeitig. Danach legt BandPlan die Spuren genau " +
                    "übereinander.\n\nAm besten seid ihr im selben WLAN oder im Hotspot einer Person; Internet braucht ihr dann " +
                    "nicht. Klappt das nicht, geht es auch über das Internet.\n\nNiemand wird aufgenommen, ohne selbst " +
                    "beigetreten zu sein. Die Aufnahmen bleiben auf euren Geräten, bis jemand „Behalten“ tippt. Nach dem " +
                    "Übertragen löscht BandPlan deine eigene Spur nach 7 Tagen von deinem Gerät.\n\nTipp: „Nicht stören“ " +
                    "einschalten, damit kein Anruf dazwischenkommt.",
            )
        },
    ) {
        state.message?.let { text ->
            MessageCard(text) { together.clearMessage() }
        }
        when {
            session == null -> Lobby(app, together, band, data.takeIcon, data.takeLabel, state.offers.filter { it.bandId == band.id })
            session.bandId != band.id -> Text("Du bist gerade in einer Sitzung einer anderen Band. Verlass sie zuerst (Leiste unten).")
            else -> Room(together, session)
        }
        Takes(app, together, band, state.takes.filter { it.bandId == band.id }, state.working, selected, { id -> if (id in free) marked = if (id in selected) selected - id else selected + id }, onOpenTake)
    }
}

@Composable
internal fun MessageCard(text: String, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(color = c.tertiaryContainer, contentColor = c.onTertiaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
            TextButton(onClick = onClose) { Text("OK") }
        }
    }
}

/** Vor der Sitzung: Instrument wählen, starten oder beitreten. */
@Composable
private fun Lobby(app: UiActions, together: Together, band: Band, savedIcon: String, savedLabel: String, offers: List<Offer>) {
    var icon by remember { mutableStateOf(savedIcon.ifEmpty { "guitar" }) }
    var label by remember { mutableStateOf(savedLabel.ifEmpty { "Gitarre" }) }
    var problem by remember { mutableStateOf<String?>(null) }
    var typing by remember { mutableStateOf(false) }
    var next by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun name() = label.trim().ifEmpty { Instruments.all.firstOrNull { it.first == icon }?.second?.first ?: "Spur" }
    // Erst das Mikrofon, dann (nur Android 13+) die Benachrichtigung erfragen; ohne sie geht es trotzdem
    val notify = rememberNotificationPermission {
        next?.invoke()
        next = null
    }
    val mic = rememberMicPermission { ok ->
        if (!ok) {
            next = null
            problem = "Ohne Mikrofon geht es nicht. Du kannst es in den Einstellungen des Handys erlauben: Apps → BandPlan → Berechtigungen."
        } else if (app.isComputer) {
            next?.invoke()
            next = null
        } else notify()
    }
    fun go(action: () -> Unit) {
        problem = null
        app.store.update { it.copy(takeIcon = icon, takeLabel = name()) }
        next = action
        mic()
    }
    // Solange die Seite offen ist, nach einer laufenden Sitzung suchen
    LaunchedEffect(band.id) {
        var n = 0
        while (true) {
            val online = n++ % 4 == 0
            withContext(ioDispatcher()) { runCatching { together.look(band.id, online) } }
            delay(3_000)
        }
    }
    val c = MaterialTheme.colorScheme
    offers.forEach { o ->
        Surface(color = c.primaryContainer, contentColor = c.onPrimaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${o.hostName} hat eine Sitzung gestartet", style = MaterialTheme.typography.titleMedium)
                Button(onClick = { go { together.join(o, icon, name()) } }, modifier = Modifier.fillMaxWidth()) { Text("Beitreten") }
            }
        }
    }
    SectionTitle("Was nimmt dieses Gerät auf?")
    InstrumentPicker(icon, label) { i, l -> icon = i; label = l }
    problem?.let { Text(it, color = c.error) }
    if (offers.isEmpty()) {
        Button(onClick = { go { together.host(band.id, icon, name()) } }, modifier = Modifier.fillMaxWidth()) { Text("Sitzung starten") }
        Text(
            "Eine Person startet, die anderen öffnen dieselbe Seite und tippen auf „Beitreten“. " +
                "Seid dafür im selben WLAN oder im Hotspot einer Person.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
    } else TextButton(onClick = { go { together.host(band.id, icon, name()) } }) { Text("Lieber eine eigene Sitzung starten") }
    TextButton(onClick = { typing = true }) { Text("Sitzung nicht gefunden? Adresse eingeben") }
    if (typing) {
        var address by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { typing = false },
            title = { Text("Adresse eingeben") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sie steht bei der Person, die die Sitzung leitet, unter „Verbindung“, z. B. 192.168.43.1. Beide Geräte müssen im selben WLAN sein.")
                    OutlinedTextField(
                        value = address,
                        onValueChange = { t -> address = t.filter { it.isDigit() || it == '.' || it == ':' }.take(21) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = address.count { it == '.' } == 3,
                    onClick = { typing = false; go { together.joinAddress(band.id, address, icon, name()) } },
                ) { Text("Verbinden") }
            },
            dismissButton = { TextButton(onClick = { typing = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun InstrumentPicker(icon: String, label: String, onChange: (icon: String, label: String) -> Unit) {
    val all = Instruments.all.filter { it.first != "mix" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            all.forEach { (id, pair) ->
                FilterChip(
                    selected = icon == id,
                    // Eigenen Namen behalten, einen vorgeschlagenen mitwechseln
                    onClick = { onChange(id, if (label.isBlank() || all.any { it.second.first == label }) pair.first else label) },
                    label = { Text(pair.first) },
                    leadingIcon = { Icon(pair.second, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
        }
        OutlinedTextField(
            value = label, onValueChange = { onChange(icon, it.take(30)) },
            label = { Text("Name der Spur") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ───────── In der Sitzung ─────────

@Composable
private fun Room(together: Together, s: Session) {
    val c = MaterialTheme.colorScheme
    val recording = s.recording.isNotEmpty()
    val now = rememberNow(recording || !s.connected)
    var leaving by remember { mutableStateOf(false) }

    if (!s.connected) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text("  Verbinde mit ${s.hostName.ifEmpty { "der Sitzung" }} …", style = MaterialTheme.typography.titleMedium)
        }
        if (now - s.connectingSince > 12_000) Text(
            "Das dauert länger als sonst. Seid ihr im selben WLAN? Manche Gäste-WLANs trennen die Geräte voneinander – " +
                "dann hilft ein Hotspot. BandPlan versucht es weiter.",
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
        )
        OutlinedButton(onClick = { together.leave() }, modifier = Modifier.fillMaxWidth()) { Text("Abbrechen") }
        return
    }

    RecordPanel(together, s, now)
    Peers(s)
    if (!recording) {
        val check = s.soundcheck
        OutlinedButton(onClick = { together.setSoundcheck(!check) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (check) "Soundcheck beenden" else "Soundcheck")
        }
        if (check) Text(
            "Spielt alle kurz so laut wie im Song. „Übersteuert“? Handy weiter weg legen. „Zu leise“? Näher ran.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
    }
    if (s.host && !recording) HostSettings(together, s)
    Connection(s)
    TextButton(onClick = { if (s.host || recording) leaving = true else together.leave() }) {
        Text(if (s.host) "Sitzung beenden" else "Sitzung verlassen", color = c.error)
    }
    if (leaving) {
        val waiting = s.peers.any { it.sending >= 0 }
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(if (s.host) "Sitzung für alle beenden?" else "Mitten in der Aufnahme gehen?") },
            text = {
                Text(
                    when {
                        s.host && waiting -> "Es werden gerade noch Spuren übertragen. Beendest du jetzt, kommen sie erst in eurer nächsten Sitzung an, wenn du sie wieder leitest."
                        recording -> "Die laufende Aufnahme wird gestoppt. Alles bis hierhin bleibt erhalten."
                        else -> "Fertige Aufnahmen bleiben hier auf diesem Gerät."
                    },
                )
            },
            confirmButton = { TextButton(onClick = { leaving = false; together.leave() }) { Text(if (s.host) "Beenden" else "Verlassen", color = c.error) } },
            dismissButton = { TextButton(onClick = { leaving = false }) { Text("Bleiben") } },
        )
    }
}

/** Zeit, großer Knopf, „Gute Stelle!“ */
@Composable
private fun RecordPanel(together: Together, s: Session, now: Long) {
    val c = MaterialTheme.colorScheme
    val recording = s.recording.isNotEmpty()
    val count = if (s.countTo > now && recording) ((s.countTo - now) / (60_000 / maxOf(1.0, s.bpm))).toInt() + 1 else 0
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.title.isNotBlank() || s.rehearsal) Text(
            s.title.ifBlank { "Ganze Probe" }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        )
        Text(
            if (count > 0) "$count" else duration(if (recording) maxOf(0, now - s.since) else 0),
            style = MaterialTheme.typography.displayMedium.copy(fontFamily = DotFont),
            color = if (recording) c.error else c.onSurface,
        )
        Box(
            Modifier.size(96.dp).clip(CircleShape).border(3.dp, c.outline, CircleShape)
                .clickable { if (recording) together.stop() else together.start() }.padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(if (recording) 36.dp else 72.dp)
                    .clip(if (recording) RoundedCornerShape(6.dp) else CircleShape).background(c.error),
            )
        }
        Text(
            if (recording) "Tippen stoppt alle" else if (s.all.size == 1) "Tippen startet – noch ist niemand beigetreten" else "Tippen startet alle ${s.all.size} Geräte",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
        if (recording) FilledTonalButton(onClick = { together.mark() }) {
            Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Gute Stelle!" + if (s.marks > 0) " · ${s.marks}" else "")
        }
        if (recording && !s.host) TextButton(onClick = { together.stopOnlyMe() }) { Text("Nur mein Gerät stoppen") }
    }
}

/** Was mit dem Pegel los ist, in einem Wort; true = alles gut */
private fun verdict(p: Peer, checking: Boolean): Pair<String, Boolean>? = when {
    !p.online -> "Verbindung weg – nimmt bei sich weiter auf" to false
    p.micProblem -> "Mikrofon nicht verfügbar" to false
    p.blocked -> "Mikrofon blockiert (Anruf oder andere App?)" to false
    p.sending >= 0 -> "Überträgt … ${p.sending} %" to true
    p.level < 0 -> null
    p.clipped -> "Übersteuert – weiter weg legen" to false
    checking && p.peak < 0.06f -> "Zu leise – näher ran" to false
    checking -> "Gut" to true
    p.recording.isNotEmpty() -> "Nimmt auf" to true
    else -> null
}

@Composable
private fun Peers(s: Session) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        s.all.forEach { p ->
            Surface(color = c.surfaceContainerLow, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Instruments.of(p.icon), contentDescription = null, tint = c.primary, modifier = Modifier.size(26.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(p.label.ifBlank { "Spur" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                (if (p.id == s.me.id) "Dieses Gerät" else p.name) + if (p.id == s.hostId) " · leitet" else "",
                                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                            )
                        }
                        val low = p.battery in 0..15
                        val full = p.minutes in 0..29
                        Text(
                            listOfNotNull(
                                p.battery.takeIf { it >= 0 }?.let { "Akku $it %" },
                                p.minutes.takeIf { full }?.let { "noch $it min Platz" },
                            ).joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End,
                            color = if (low || full) c.error else c.onSurfaceVariant,
                        )
                    }
                    if (p.level >= 0) SegmentMeter(
                        // Wurzel: leise Stellen sind so auch zu sehen
                        filled = (kotlin.math.sqrt(p.level) * 16).toInt().coerceIn(0, 16), total = 16, height = 8.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    verdict(p, s.soundcheck)?.let { (text, ok) ->
                        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, color = if (ok) c.onSurfaceVariant else c.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun HostSettings(together: Together, s: Session) {
    var title by remember(s.sid) { mutableStateOf(s.title) }
    var tempo by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    SectionTitle("Einstellungen")
    OutlinedTextField(
        value = title,
        onValueChange = { title = it.take(60); together.setup(title = title) },
        label = { Text(if (s.rehearsal) "Name der Probe" else "Song (Takes werden durchgezählt)") },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    AssistChip(onClick = { tempo = true }, label = { Text(if (s.bpm > 0) "${bpmText(s.bpm)} BPM" else "Tempo?") })
    @Composable
    fun option(name: String, text: String, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, color = if (enabled) c.onSurface else c.onSurfaceVariant)
                Text(text, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            Switch(checked = on, onCheckedChange = set, enabled = enabled)
        }
    }
    option(
        "Vorzählen", if (s.bpm > 0) "Vier Klicks aus diesem Gerät, dann geht es los" else "Dafür zuerst das Tempo angeben",
        s.countIn, s.bpm > 0 && !s.rehearsal,
    ) { together.setup(countIn = it) }
    option(
        "Vorlauf merken", "Rettet die letzten 30 Sekunden vor dem Start. Dafür ist bei allen das Mikrofon schon vorher an, der Ton bleibt nur im Arbeitsspeicher.",
        s.preRoll,
    ) { together.setup(preRoll = it) }
    option(
        "Ganze Probe mitschneiden", "Eine lange Aufnahme; BandPlan schlägt danach die einzelnen Songs vor.",
        s.rehearsal,
    ) { together.setup(rehearsal = it, countIn = if (it) false else null) }
    if (tempo) BpmDialog(s.bpm) { picked ->
        tempo = false
        if (picked != null) together.setup(bpm = picked)
    }
}

@Composable
private fun Connection(s: Session) {
    val c = MaterialTheme.colorScheme
    val text = when {
        s.host && s.peers.isEmpty() -> "Warte auf die anderen. Sie öffnen Demos → „Zusammen aufnehmen“ und tippen auf „Beitreten“."
        s.host && s.peers.any { !it.lan } -> "Übers Internet verbunden: " + s.peers.filter { !it.lan }.joinToString { it.name } + ". Im selben WLAN geht es schneller und genauer."
        !s.host && !s.lan -> "Übers Internet verbunden. Im selben WLAN geht es schneller und genauer."
        else -> "Direkt im WLAN verbunden."
    }
    Text(
        "Verbindung: $text" + if (s.host && s.addrs.isNotEmpty()) "\nAdresse dieses Geräts: ${s.addrs.joinToString(" oder ")}" else if (s.host) "\nDieses Gerät ist in keinem WLAN." else "",
        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
    )
}

// ───────── Liste der Aufnahmen ─────────

@Composable
private fun Takes(
    app: UiActions, together: Together, band: Band, all: List<Take>, working: Map<String, Float>,
    selected: Set<String>, toggle: (String) -> Unit, onOpen: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val current = all.filter { it.trashed == 0L }.sortedWith(compareByDescending<Take> { it.star }.thenByDescending { it.created })
    val trash = all.filter { it.trashed > 0 }
    if (current.isNotEmpty()) SectionTitle("Aufnahmen auf diesem Gerät")
    if (selected.isNotEmpty()) {
        if (current.any { it.id in selected && !it.mine && it.delivered == 0L }) Text(
            "Achtung: Darunter ist eine Spur, die noch nicht übertragen wurde.",
            style = MaterialTheme.typography.bodySmall, color = c.error,
        )
    } else if (current.size > 1) Text(
        "Lange drücken, um mehrere auszuwählen und zu löschen.",
        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        current.forEach { t -> TakeRow(t, working[t.id], t.id in selected, onLong = { toggle(t.id) }) { if (selected.isNotEmpty()) toggle(t.id) else onOpen(t.id) } }
    }
    if (trash.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        var emptying by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("Papierkorb · ${trash.size}") }
        // Eigenes Fenster: aufgeklappt am Seitenende war der Inhalt nicht zu sehen
        if (open) AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Papierkorb") },
            text = { TrashList(trash, onBack = { together.trash(it.id, false) }, onDelete = { together.deleteForever(it.id) }) },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Schließen") } },
            dismissButton = { TextButton(onClick = { emptying = true }) { Text("Papierkorb leeren", color = c.error) } },
        )
        if (emptying) AlertDialog(
            onDismissRequest = { emptying = false },
            title = { Text("Papierkorb leeren?") },
            text = {
                Text(
                    (if (trash.size == 1) "Die Aufnahme wird" else "Alle ${trash.size} Aufnahmen werden") + " endgültig von diesem Gerät gelöscht. " +
                        "Songideen und Demos, die daraus entstanden sind, bleiben.",
                )
            },
            confirmButton = {
                TextButton(onClick = { emptying = false; open = false; together.emptyTrash(band.id) }) { Text("Endgültig löschen", color = c.error) }
            },
            dismissButton = { TextButton(onClick = { emptying = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
internal fun TrashList(trash: List<Take>, onBack: (Take) -> Unit, onDelete: (Take) -> Unit) {
    val c = MaterialTheme.colorScheme
    /** Erst „Löschen“, dann noch einmal bestätigen */
    var asking by remember { mutableStateOf<String?>(null) }
    Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Nach ${TakeStore.TRASH_DAYS} Tagen wird automatisch endgültig gelöscht.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
        trash.forEach { t ->
            Column {
                Text(t.title, style = MaterialTheme.typography.titleSmall, color = c.onSurface)
                Text(
                    date(t.created) + if (t.lengthSec > 0) " · ${duration((t.lengthSec * 1000).toLong())}" else "",
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                )
                Row {
                    if (asking == t.id) {
                        TextButton(onClick = { asking = null; onDelete(t) }) { Text("Wirklich löschen", color = c.error) }
                        TextButton(onClick = { asking = null }) { Text("Abbrechen") }
                    } else {
                        TextButton(onClick = { onBack(t) }) { Text("Zurückholen") }
                        TextButton(onClick = { asking = t.id }) { Text("Löschen", color = c.error) }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TakeRow(t: Take, working: Float?, selected: Boolean, onLong: () -> Unit, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val soft = if (selected) c.onSecondaryContainer else c.onSurfaceVariant
    Surface(
        color = if (selected) c.secondaryContainer else c.surfaceContainerLow,
        contentColor = if (selected) c.onSecondaryContainer else c.onSurface, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).combinedClickable(onClick = onOpen, onLongClick = onLong),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (t.star) Icon(Icons.Default.Star, contentDescription = "Markiert", tint = c.primary, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(date(t.created) + if (t.lengthSec > 0) " · ${duration((t.lengthSec * 1000).toLong())}" else "", style = MaterialTheme.typography.bodySmall, color = soft)
                Text(
                    when {
                        t.stopNs == 0L -> "Nimmt gerade auf"
                        !t.mine && t.delivered > 0 -> "An ${t.hostName} übertragen"
                        !t.mine -> "Noch nicht an ${t.hostName} übertragen"
                        working != null -> "Wird ausgerichtet … ${(working * 100).toInt()} %"
                        t.keptAs.isNotEmpty() -> "Behalten"
                        !t.done && t.missing.isNotEmpty() -> "Wartet auf " + t.missing.joinToString { it.name }
                        !t.done -> "Noch nicht ausgerichtet"
                        else -> if (t.parts.size == 1) "1 Spur" else "${t.parts.size} Spuren"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (!t.mine && t.delivered == 0L && t.stopNs != 0L) c.error else soft,
                )
                if (working != null) LinearProgressIndicator(progress = { working }, modifier = Modifier.fillMaxWidth())
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Öffnen", tint = soft)
        }
    }
}
