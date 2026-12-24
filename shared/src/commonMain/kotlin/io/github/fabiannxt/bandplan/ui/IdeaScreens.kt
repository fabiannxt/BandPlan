package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.Ideas
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.TrackComment
import io.github.fabiannxt.bandplan.data.TrackDef
import io.github.fabiannxt.bandplan.data.TrackUpload
import io.github.fabiannxt.bandplan.data.nowMs

/*
 * Songideen (gewünscht 21.12.2026): Sammlung kleiner Schnipsel, aus denen Songs werden können.
 * Kachel ganz oben im Demo-Tab → Liste → eine Idee mit Spuren, Versatz, Kommentaren und Notizen.
 */

// ───────── Neuigkeiten ─────────

/** Neues an einer Songidee (für die Neuigkeiten-Seite), bis ich sie öffne. */
data class IdeaNews(val band: Band, val idea: DemoView, val text: String)

fun ideaNews(data: AppData, band: Band, me: Profile): List<IdeaNews> = Ideas.merge(band, me).mapNotNull { d ->
    val since = seenSince(data, d.id)
    val fresh = d.uploads.filter { it.by != me.id && it.at > since }
    when {
        d.creatorId != null && d.creatorId != me.id && d.created > since ->
            IdeaNews(band, d, "Neue Songidee von ${nameOf(band, me, d.creatorId)}")
        fresh.isNotEmpty() -> IdeaNews(
            band, d,
            fresh.map { nameOf(band, me, it.by) }.distinct().joinToString(", ") +
                " · neue Spur zu " + if (d.creatorId == me.id) "deiner Idee" else "einer Idee",
        )
        else -> null
    }
}

/** Markierung für die Kachel „Songideen“: Erwähnung vor Anzahl neuer Dinge. */
fun ideasBadge(data: AppData, me: Profile, ideas: List<DemoView>, band: Band): String? {
    val badges = ideas.mapNotNull { demoBadge(data, me, it, band) }
    if (badges.isEmpty()) return null
    if (badges.any { it.startsWith("@") }) return "@DICH"
    return "● ${ideas.sumOf { d -> d.newCountBy({ it != me.id }, seenSince(data, d.id)) }} NEU"
}

// ───────── Kachel im Demo-Tab ─────────

/** Antippen öffnet die Ideen; der Pfeil rechts klappt die Kachel auf eine schmale Zeile zusammen. */
@Composable
internal fun IdeasTile(ideas: List<DemoView>, badge: String?, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val te = isTeDesign
    var open by rememberFold("demos.ideas", true)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(c.primaryContainer)
            .clickable(onClick = onOpen)
            .padding(start = 10.dp, top = if (open) 10.dp else 0.dp, bottom = if (open) 10.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val size = if (!open) 28.dp else if (te) 56.dp else 48.dp
        Box(
            Modifier.size(size).clip(if (te) RoundedCornerShape(8.dp) else CircleShape).background(c.primary),
            contentAlignment = Alignment.Center,
        ) { Icon(Instruments.Note, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(size / 2)) }
        FlowRow(
            Modifier.weight(1f).padding(start = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                (if (te) "SONGIDEEN" else "Songideen") + " · ${ideas.size}",
                style = if (open) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                color = c.onPrimaryContainer,
            )
            if (badge != null) TeTag(badge, c.primary, filled = true, onFill = c.onPrimary)
            if (open) {
                Text(
                    "Riffs, Melodien und Schnipsel für neue Songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onPrimaryContainer,
                )
            }
        }
        IconButton(onClick = { open = !open }) {
            Icon(
                if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (open) "Kachel zuklappen" else "Kachel aufklappen",
                tint = c.onPrimaryContainer,
            )
        }
    }
}

// ───────── Abspielen ─────────

/** Spuren einer Idee, die eine Aufnahme haben und nicht gerade gelöscht werden. */
private fun playable(idea: DemoView) = idea.tracks.filter { idea.current[it.id] != null && it.id !in Undo.hidden }

/** Ganze Idee abspielen: eine Spur direkt, mehrere über das Mischpult. */
private class IdeaPlay(private val app: UiActions, private val band: Band) {
    /** Idee, die gerade geladen wird */
    var loading by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)

    fun running(idea: DemoView) = AudioHub.now?.demoId == idea.id

    fun toggle(idea: DemoView) {
        if (running(idea)) return AudioHub.toggle()
        error = null
        loading = idea.id
        val tracks = playable(idea)
        loadMix(app, band, idea, tracks) { sources ->
            if (loading != idea.id) return@loadMix
            loading = null
            when {
                sources == null -> error = "Die Idee konnte nicht geladen werden: " + (app.demoProblem() ?: "unbekannter Fehler")
                sources.size == 1 -> idea.current[sources[0].trackId]?.let {
                    AudioHub.play(NowPlaying(band.id, idea.id, idea.title, "Songidee"), it.id, sources[0].path)
                }
                else -> AudioHub.playMix(
                    NowPlaying(band.id, idea.id, idea.title, "Songidee · ${sources.size} Spuren"), idea.id, sources,
                )
            }
        }
    }
}

@Composable
private fun IdeaPlayButton(play: IdeaPlay, idea: DemoView) {
    if (play.loading == idea.id) {
        CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
        return
    }
    val active = play.running(idea) && AudioHub.isPlaying
    FilledIconButton(
        onClick = { play.toggle(idea) },
        enabled = playable(idea).isNotEmpty(),
        shape = if (isTeDesign) RoundedCornerShape(8.dp) else CircleShape,
    ) {
        Icon(
            if (active) Instruments.Pause else Icons.Default.PlayArrow,
            contentDescription = if (active) "Pause" else "Abspielen",
        )
    }
}

// ───────── Liste ─────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IdeasScreen(
    app: UiActions,
    band: Band,
    me: Profile,
    ideas: List<DemoView>,
    canDelete: (DemoView) -> Boolean,
    onBack: () -> Unit,
    badge: (DemoView) -> String? = { null },
    onOpen: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val play = remember(band.id) { IdeaPlay(app, band) }
    val running by app.uploads().collectAsState()
    val confirm = rememberConfirm()
    /** Ausgewählte Ideen, in der Reihenfolge des Antippens (die erste gibt beim Zusammenlegen den Namen) */
    var selectedIds by remember { mutableStateOf(listOf<String>()) }
    val selected = selectedIds.mapNotNull { id -> ideas.firstOrNull { it.id == id } }
    val selecting = selected.isNotEmpty()
    fun toggle(id: String) { selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id }
    BackHandler(enabled = selecting) { selectedIds = emptyList() }

    var menu by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    /** Aufnahmen oder Dateien, die noch einen Namen brauchen (nacheinander gefragt) */
    var fresh by remember { mutableStateOf<List<PickedFile>>(emptyList()) }
    /** Vorschlag aus dem Dateinamen; bei Aufnahmen (sprechen nicht) „Idee n“ */
    var fromFile by remember { mutableStateOf(false) }
    /** Tempo, das beim Aufnehmen fürs Metronom gewählt wurde */
    var recordedBpm by remember { mutableStateOf(0.0) }
    fun take(files: List<PickedFile>) { fromFile = true; fresh = fresh + files }
    val picker = rememberOpenFile(listOf("audio/*")) { file -> if (file != null) take(listOf(file)) }

    Page(
        title = if (selecting) "${selected.size} ausgewählt" else "Songideen",
        onBack = if (selecting) ({ selectedIds = emptyList() }) else onBack,
        // Am PC: Dateien auf die Seite ziehen = neue Ideen
        modifier = Modifier.dropFiles(listOf("audio/*")) { take(it) },
        actions = {
            if (selecting) {
                if (selected.size > 1) {
                    TextButton(onClick = {
                        val target = selected.first()
                        val others = selected.drop(1)
                        confirm.undoable(
                            "${selected.size} Ideen zusammenlegen?",
                            detail = "Aus " + selected.joinToString(", ") { "„${it.title}“" } + " wird eine Idee mit allen " +
                                "Spuren, Notizen und Kommentaren. Sie heißt „${target.title}“ (die zuerst gewählte).",
                            button = "Zusammenlegen",
                            undoText = "Zusammengelegt zu „${target.title}“",
                            ids = others.map { it.id }.toSet(),
                        ) { app.mergeIdeas(band, target.id, others.map { it.id }) }
                        selectedIds = emptyList()
                    }) { Text("Zusammenlegen") }
                }
                if (selected.all(canDelete)) {
                    IconButton(onClick = {
                        val gone = selected
                        confirm.delete(
                            if (gone.size == 1) "„${gone[0].title}“ löschen?" else "${gone.size} Ideen löschen?",
                            detail = "Mit allen Spuren, Notizen und Kommentaren, für alle in der Band.",
                            undoText = if (gone.size == 1) "„${gone[0].title}“ gelöscht" else "${gone.size} Ideen gelöscht",
                            ids = gone.map { it.id }.toSet(),
                        ) { gone.forEach { stopIf(it.id); app.deleteDemo(band, it.id) } }
                        selectedIds = emptyList()
                    }) { Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = c.error) }
                }
                return@Page
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.Add, contentDescription = "Neue Idee") }
                SourceMenu(menu, { menu = false }, onRecord = { recording = true }, onFile = picker)
            }
            InfoButton(
                "Songideen",
                "Hier sammelt ihr kurze Schnipsel für neue Songs: ein Riff, eine Melodie, eine Basslinie. Mit „+“ " +
                    "nimmst du etwas auf oder lädst eine Datei hoch (am PC auch einfach hierher ziehen). Öffne eine Idee, um Spuren dazuzuspielen, zu " +
                    "kommentieren oder sie in eine Demo umzuwandeln. Lange drücken wählt Ideen aus – mehrere lassen " +
                    "sich zusammenlegen. Jeder in der Band kann alle Ideen hören und ergänzen; löschen kann sie, wer " +
                    "sie angelegt hat, Gründer und Co-Gründer.",
            )
        },
    ) {
        play.error?.let { Text(it, color = c.error) }
        if (UiActions.NEW_IDEA in running) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("  Idee wird hochgeladen …", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (ideas.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Noch keine Ideen", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Dir ist gerade ein Riff oder eine Melodie eingefallen? Nimm sie hier kurz auf – " +
                        "daraus kann später ein Song werden.",
                    textAlign = TextAlign.Center,
                    color = c.onSurfaceVariant,
                )
                Button(onClick = { recording = true }) {
                    Icon(Instruments.Record, contentDescription = null)
                    Text("  Idee aufnehmen")
                }
                TextButton(onClick = picker) { Text("Datei hochladen") }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ideas.forEach { idea ->
                val isSelected = idea.id in selectedIds
                val fg = if (isSelected) c.onSecondaryContainer else c.onSurface
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (isSelected) c.secondaryContainer else c.surfaceContainerLow)
                        .combinedClickable(
                            onClick = { if (selecting) toggle(idea.id) else onOpen(idea.id) },
                            onLongClick = { if (!isSelected) toggle(idea.id) },
                        )
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IdeaPlayButton(play, idea)
                    Column(Modifier.weight(1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(idea.title, style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            idea.creatorId?.let { nameOf(band, me, it) + " · " }.orEmpty() + date(idea.created),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) fg else c.onSurfaceVariant,
                        )
                        idea.notes.firstOrNull { !it.done }?.let {
                            Text(
                                mentionText(it.text, bandNames(band, me), c.primary),
                                style = MaterialTheme.typography.bodyMedium, color = fg,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val tracks = idea.tracks.count { idea.current[it.id] != null }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            badge(idea)?.let { TeTag(it, c.primary, filled = true, onFill = c.onPrimary) }
                            factsText(idea)?.let { TeTag(it.uppercase(), fg) }
                            TeTag(if (tracks == 1) "1 SPUR" else "$tracks SPUREN", fg)
                            if (idea.comments.isNotEmpty()) {
                                TeTag(if (idea.comments.size == 1) "1 KOMMENTAR" else "${idea.comments.size} KOMMENTARE", fg)
                            }
                            if (idea.notes.isNotEmpty()) TeTag(if (idea.notes.size == 1) "1 NOTIZ" else "${idea.notes.size} NOTIZEN", fg)
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Öffnen", tint = fg)
                }
            }
        }
    }

    if (recording) {
        RecordDialog("Songidee", onUpload = { file, _ -> fromFile = false; fresh = fresh + file }, confirm = "Weiter", withNote = false, onBpm = { recordedBpm = it }) {
            recording = false
        }
    }
    fresh.firstOrNull()?.let { file ->
        androidx.compose.runtime.key(fresh.size, file.uri) {
            val name = if (fromFile) fileTitle(file) else null
            NewIdeaDialog(suggestion = name ?: "Idee ${ideas.size + 1}", tempo = if (fromFile) 0.0 else recordedBpm) { title, note, key, bpm ->
                fresh = fresh.drop(1)
                if (title != null) app.addIdea(band, title, file, note, key, bpm) { }
            }
        }
    }
}

/** Dateiname ohne Ordner und Endung als Vorschlag; null, wenn er nichts Lesbares enthält (Handy-Adressen). */
private fun fileTitle(f: PickedFile): String? {
    if (f.uri.startsWith("content:")) return null
    return f.uri.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.').take(60).ifBlank { null }
}

/** Läuft gerade etwas aus dieser Idee? Dann anhalten (sie verschwindet gleich). */
private fun stopIf(ideaId: String) {
    if (AudioHub.now?.demoId == ideaId) AudioHub.stop()
}

/** Auswahl „Aufnehmen“ / „Datei hochladen“ */
@Composable
private fun SourceMenu(open: Boolean, onClose: () -> Unit, onRecord: () -> Unit, onFile: () -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onClose) {
        DropdownMenuItem(
            text = { Text("Aufnehmen") },
            leadingIcon = { Icon(Instruments.Record, contentDescription = null) },
            onClick = { onClose(); onRecord() },
        )
        DropdownMenuItem(
            text = { Text("Datei hochladen") },
            leadingIcon = { Icon(Instruments.Upload, contentDescription = null) },
            onClick = { onClose(); onFile() },
        )
    }
}

/** Name und Notiz einer neuen Idee; null = verworfen. */
@Composable
private fun NewIdeaDialog(suggestion: String, tempo: Double, onDone: (title: String?, note: String, key: String, bpm: Double) -> Unit) {
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var bpm by remember { mutableStateOf(tempo) }
    fun save() = onDone(title.trim().ifEmpty { suggestion }, note.trim(), key, bpm)
    AlertDialog(
        onDismissRequest = {},
        // Nicht versehentlich verwerfen: die Aufnahme ist noch nicht hochgeladen
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text("Neue Songidee") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text("Name") },
                    placeholder = { Text(suggestion) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    label = { Text("Notiz (freiwillig)") },
                    placeholder = { Text("z. B. langsam gedacht, für die Strophe") },
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyAndBpmChips(key, bpm, onKey = { key = it }, onBpm = { bpm = it })
                }
            }
        },
        confirmButton = { TextButton(onClick = ::save) { Text("Hochladen") } },
        dismissButton = { TextButton(onClick = { onDone(null, "", "", 0.0) }) { Text("Verwerfen", color = MaterialTheme.colorScheme.error) } },
    )
}

// ───────── Eine Idee ─────────

@Composable
fun IdeaScreen(app: UiActions, band: Band, me: Profile, idea: DemoView, canDelete: Boolean, onBack: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val player = AudioHub.player
    val seenBefore = remember(idea.id) { app.markDemoSeen(idea.id) }
    val names = remember(band) { bandNames(band, me) }
    val others = remember(band) { band.members.values.map { it.name } }
    val running by app.uploads().collectAsState()
    val confirm = rememberConfirm()
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf<String?>(null) }
    var notesOpen by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TrackDef?>(null) }
    var commenting by remember { mutableStateOf<Triple<TrackUpload, Long, TrackComment?>?>(null) }
    /** Neue Spur: erst Name und Symbol, dann aufnehmen (true) oder Datei wählen (false) */
    var naming by remember { mutableStateOf<Boolean?>(null) }
    var newTrack by remember { mutableStateOf<Pair<String, String>?>(null) }
    var recording by remember { mutableStateOf(false) }
    /** Hereingezogene Dateien, die noch Name und Symbol brauchen */
    var dropped by remember { mutableStateOf<List<PickedFile>>(emptyList()) }
    /** Vorlauf der letzten Aufnahme mit Metronom, wird als Versatz ausgeglichen */
    var lead by remember { mutableStateOf(0L) }
    fun addTrack(file: PickedFile, note: String) {
        val (name, icon) = newTrack ?: return
        newTrack = null
        app.addIdeaTrack(band, idea.id, name, icon, file, note, offsetMs = -lead) { }
        lead = 0
    }
    val picker = rememberOpenFile(listOf("audio/*")) { file -> if (file != null) addTrack(file, "") else newTrack = null }
    val tracks = playable(idea)

    // Herunterladen: Ordner wählen → Datei dort speichern
    var exporting by remember { mutableStateOf<Pair<TrackDef, TrackUpload>?>(null) }
    val folderPicker = rememberFolderPicker { folder ->
        val (t, u) = exporting ?: return@rememberFolderPicker
        exporting = null
        if (folder == null) return@rememberFolderPicker
        val name = "${idea.title} - ${t.name}.${u.file.ext}".map { ch -> if (ch.isLetterOrDigit() || ch in " ._-") ch else '_' }.joinToString("")
        info = "Wird gespeichert …"
        app.exportAudio(band, u.file, folder, name) { ok ->
            runOnMain {
                info = if (ok) "Gespeichert als „$name“." else null
                if (!ok) error = "Speichern hat nicht geklappt. Bitte einen anderen Ordner wählen."
            }
        }
    }

    fun playOrPause(t: TrackDef, u: TrackUpload, startMs: Long = 0) {
        if (player.playing == u.id) {
            if (startMs > 0) {
                player.jumpTo(startMs)
                if (player.paused) player.toggle()
            } else player.toggle()
            return
        }
        loading = u.id
        app.demoAudio(band, u.file) { path ->
            runOnMain {
                if (loading != u.id) return@runOnMain
                loading = null
                if (path == null) error = "Die Aufnahme konnte nicht geladen werden: " + (app.demoProblem() ?: "unbekannter Fehler")
                else AudioHub.play(NowPlaying(band.id, idea.id, idea.title, t.name), u.id, path, startMs)
            }
        }
    }

    SideKeys.Register(onLeft = {}, onRight = { notesOpen = true })
    Page(
        title = idea.title,
        onBack = onBack,
        // Am PC: Dateien auf die Seite ziehen = neue Spuren
        modifier = Modifier.onSwipeLeft { notesOpen = true }.dropFiles(listOf("audio/*")) { dropped = dropped + it },
        actions = {
            IconButton(onClick = { notesOpen = true }) {
                val open = idea.notes.count { !it.done }
                androidx.compose.material3.BadgedBox(badge = {
                    if (open > 0) androidx.compose.material3.Badge { Text("$open") }
                }) { Icon(Instruments.Notes, contentDescription = "Notizen") }
            }
            IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, contentDescription = "Umbenennen") }
            InfoButton(
                "Eine Songidee",
                "„Spur dazu“: Spiel etwas zu dem, was schon da ist – die vorhandenen Spuren laufen beim Aufnehmen " +
                    "mit. Klingt die neue Spur verzögert (bei Bluetooth oft), schieb den „Versatz“ nach links, bis es passt. " +
                    "Das Mischpult spielt alle Spuren zusammen; mit „Loop“ wiederholst du alles oder eine Stelle, auf Wunsch im Takt. Darunter stehen die Kommentare aller Spuren. „Wellenform“ zeigt alle Spuren mit Taktgitter; mit „Verschieben“ ziehst du eine Spur auf den Takt. Beim Abspielen einer Spur kannst du an der " +
                    "aktuellen Stelle kommentieren und auf Kommentare antworten; Zeiten wie 1:23 kann man antippen. Der Notizblock (oder nach links wischen) öffnet die Notizen. " +
                    "Wird mehr daraus: „In Demo umwandeln“ – Aufnahmen, Notizen und Kommentare kommen mit.",
            )
        },
    ) {
        error?.let { Text(it, color = c.error) }
        info?.let { Text(it, color = c.primary) }
        Text(
            idea.creatorId?.let { "Von ${nameOf(band, me, it)} · " }.orEmpty() + date(idea.created),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant,
        )
        SongFacts(app, band, idea)
        if (tracks.size >= 2) MixerPanel(app, band, idea, tracks, { error = it }) {
            MixComments(app, band, me, idea, tracks, names, seenBefore, { error = it }) { u, cm -> commenting = Triple(u, cm.posMs, cm) }
        }
        if (tracks.isNotEmpty()) WavePanel(app, band, idea, tracks) { error = it }

        SectionTitle("Spuren · ${tracks.size}")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tracks.forEach { t ->
                val u = idea.current[t.id] ?: return@forEach
                androidx.compose.runtime.key(t.id) {
                    Column(Modifier.clip(MaterialTheme.shapes.medium).background(c.surfaceContainerLow)) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Instruments.of(t.icon), contentDescription = null, tint = c.primary, modifier = Modifier.size(28.dp))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(t.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    (if (u.at > seenBefore && u.by != me.id) "Neu · " else "") +
                                        "${nameOf(band, me, u.by)} · ${date(u.at)}" +
                                        if (u.note.isNotBlank()) "\n„${u.note}“" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.onSurfaceVariant,
                                )
                            }
                            PlayButton(player, loading, u) { playOrPause(t, u) }
                            TrackMenu(
                                canDelete = tracks.size > 1 && Ideas.canDeleteTrack(band, idea, t.id, me.id, me.pub),
                                onDownload = { exporting = t to u; folderPicker() },
                                onEdit = { editing = t },
                                onDelete = {
                                    confirm.delete(
                                        "Spur „${t.name}“ löschen?",
                                        detail = "Die Spur verschwindet für alle, mit ihren Kommentaren.",
                                        undoText = "Spur „${t.name}“ gelöscht",
                                        ids = setOf(t.id),
                                    ) {
                                        stopIf(idea.id)
                                        app.deleteTrack(band, idea.id, t)
                                    }
                                },
                            )
                        }
                        if (player.playing == u.id) {
                            PlayerBar(
                                player,
                                comments = idea.commentsOf(u.id),
                                bpm = idea.bpm,
                                downbeat = idea.downbeats[u.id]?.ms,
                                onDownbeat = { app.setDownbeats(band, idea.id, mapOf(u.id to it)) },
                                onAdd = { pos ->
                                    if (!player.paused) player.toggle()
                                    commenting = Triple(u, pos, null)
                                },
                            )
                        }
                        // Versatz ergibt nur Sinn, wenn es etwas gibt, zu dem die Spur passen soll
                        if (tracks.size >= 2) OffsetRow(app, band, idea, u)
                        TrackComments(
                            comments = idea.commentsOf(u.id).filter { it.id !in Undo.hidden },
                            foldKey = "comments.done.${u.id}",
                            nameOf = { nameOf(band, me, it) },
                            names = names,
                            isNew = { cm -> cm.created > seenBefore && cm.by != me.id },
                            highlightMs = if (player.playing == u.id) player.position else null,
                            onOpen = { cm -> playOrPause(t, u, cm.posMs.coerceAtLeast(1)) },
                            onToggle = { cm -> app.saveComment(band, idea.id, cm.copy(done = !cm.done)) },
                            onEdit = { cm -> commenting = Triple(u, cm.posMs, cm) },
                            maxMs = u.file.durationMs,
                            onTime = { ms -> playOrPause(t, u, ms.coerceAtLeast(1)) },
                            hasNews = { cm -> idea.repliesTo(cm.id).any { it.by != me.id && it.created > seenBefore } },
                        ) { cm ->
                            ReplyThread(app, band, me, idea, cm.id, cm.text, seenBefore, u.file.durationMs) { ms ->
                                playOrPause(t, u, ms.coerceAtLeast(1))
                            }
                        }
                    }
                }
            }
        }

        if ("${idea.id}/${UiActions.NEW_TRACK}" in running) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("  Spur wird hochgeladen …", style = MaterialTheme.typography.bodyMedium)
            }
        } else Box {
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Spur dazu")
            }
            SourceMenu(menu, { menu = false }, onRecord = { naming = true }, onFile = { naming = false })
        }

        Button(
            enabled = tracks.isNotEmpty(),
            onClick = {
                confirm.undoable(
                    "„${idea.title}“ in eine Demo umwandeln?",
                    detail = (
                        if (tracks.size == 1) "Die Aufnahme wird die Gesamtspur eines neuen Songs."
                        else "Jede der ${tracks.size} Spuren wird eine eigene Spur in einem neuen Song."
                        ) + " Notizen und Kommentare gehen mit; die Idee verschwindet aus den Songideen.",
                    button = "Umwandeln",
                    undoText = "„${idea.title}“ ist jetzt eine Demo",
                    ids = setOf(idea.id),
                    then = onBack,
                ) {
                    stopIf(idea.id)
                    app.ideaToDemo(band, idea.id)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("In Demo umwandeln") }
        if (canDelete) {
            TextButton(
                onClick = {
                    confirm.undoable(
                        "„${idea.title}“ löschen?",
                        detail = "Mit allen Spuren, Notizen und Kommentaren, für alle in der Band.",
                        button = "Löschen",
                        undoText = "„${idea.title}“ gelöscht",
                        ids = setOf(idea.id),
                        then = onBack,
                    ) {
                        stopIf(idea.id)
                        app.deleteDemo(band, idea.id)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Idee löschen", color = c.error) }
        }
    }

    // ── Dialoge ──

    if (renaming) {
        TitleDialog("Umbenennen", idea.title) { title ->
            renaming = false
            if (title != null && title != idea.title) app.renameDemo(band, idea.id, title)
        }
    }
    editing?.let { t ->
        TrackDialog("Spur bearbeiten", t) { name, icon ->
            editing = null
            if (name != null && (name != t.name || icon != t.icon)) app.saveTrack(band, idea.id, t.copy(name = name, icon = icon))
        }
    }
    dropped.firstOrNull()?.let { file ->
        androidx.compose.runtime.key(dropped.size) {
            TrackDialog("Neue Spur" + fileTitle(file)?.let { ": $it" }.orEmpty(), null) { name, icon ->
                dropped = dropped.drop(1)
                if (name != null) app.addIdeaTrack(band, idea.id, name, icon, file, "") { }
            }
        }
    }
    naming?.let { record ->
        TrackDialog("Neue Spur", null) { name, icon ->
            naming = null
            if (name != null) {
                newTrack = name to icon
                if (record) recording = true else picker()
            }
        }
    }
    if (recording) {
        val backing = remember(idea.id) { RecordBacking { done -> loadMix(app, band, idea, tracks, done) } }
        RecordDialog(
            newTrack?.first ?: "Spur",
            onUpload = { file, note -> addTrack(file, note) },
            backing = backing.takeIf { tracks.isNotEmpty() },
            bpm = idea.bpm,
            // Tempo im Dialog gewählt und an der Idee noch keins angegeben: gleich merken
            onBpm = { if (idea.bpm <= 0 && it > 0) app.setDemoBpm(band, idea.id, it) },
            onLead = { lead = it },
        ) { recording = false }
    }
    commenting?.let { (upload, pos, existing) ->
        CommentDialog(
            posMs = pos,
            initial = existing,
            names = others,
            onSave = { text ->
                app.saveComment(
                    band, idea.id,
                    existing?.copy(text = text) ?: TrackComment(newId(), upload.id, pos, text, by = me.id, created = nowMs()),
                )
            },
            onDelete = existing?.let { cm ->
                {
                    confirm.delete(
                        "Kommentar löschen?", repliesGoneToo(idea, cm.id), undoText = "Kommentar gelöscht", ids = setOf(cm.id),
                    ) {
                        app.saveComment(band, idea.id, cm.copy(text = "", deleted = true))
                    }
                }
            },
        ) { commenting = null }
    }
    NotesPanel(app, band, me, idea, notesOpen, newSince = seenBefore, onJump = { u, ms ->
        idea.tracks.firstOrNull { it.id == u.trackId }?.let { t -> playOrPause(t, u, ms) }
    }) { notesOpen = false }
}

@Composable
private fun TrackMenu(canDelete: Boolean, onDownload: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.Add, contentDescription = "Mehr zu dieser Spur") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Herunterladen") },
                leadingIcon = { Icon(Instruments.Download, contentDescription = null) },
                onClick = { open = false; onDownload() },
            )
            DropdownMenuItem(
                text = { Text("Name und Symbol ändern") },
                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                onClick = { open = false; onEdit() },
            )
            if (canDelete) {
                DropdownMenuItem(
                    text = { Text("Spur löschen", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { open = false; onDelete() },
                )
            }
        }
    }
}
