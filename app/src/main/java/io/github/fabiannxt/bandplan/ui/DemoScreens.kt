package io.github.fabiannxt.bandplan.ui

import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoSnapshot
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.TrackDef
import io.github.fabiannxt.bandplan.data.TrackUpload
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// ───────── Hilfen ─────────

private val dateFmt = DateTimeFormatter.ofPattern("d.M.yy, HH:mm")

private fun date(ms: Long) = dateFmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

private fun megabytes(bytes: Long) = "%.1f MB".format(bytes / 1024.0 / 1024.0)

private fun nameOf(band: Band, me: Profile, id: String) =
    if (id == me.id) me.name else band.members[id]?.name ?: "?"

/** Versionsnummer innerhalb der Spur (v1 = älteste). */
private fun versionOf(demo: DemoView, u: TrackUpload) =
    demo.historyOf(u.trackId).sortedBy { it.at }.indexOfFirst { it.id == u.id } + 1

/** Ein gemeinsamer Abspieler für die ganze Seite: es läuft immer nur eine Spur. */
private class DemoPlayer {
    var playing by mutableStateOf<String?>(null)
        private set
    var paused by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0L)
    var length by mutableLongStateOf(0L)
        private set
    private var mp: MediaPlayer? = null

    fun play(id: String, file: File) {
        stop()
        playing = id
        paused = false
        position = 0
        mp = MediaPlayer().apply {
            setOnPreparedListener {
                length = it.duration.toLong()
                it.start()
            }
            setOnCompletionListener { stop() }
            setOnErrorListener { _, _, _ -> stop(); true }
            runCatching {
                setDataSource(file.absolutePath)
                prepareAsync()
            }.onFailure { stop() }
        }
    }

    fun toggle() {
        val p = mp ?: return
        if (p.isPlaying) { p.pause(); paused = true } else { p.start(); paused = false }
    }

    fun seek(ms: Long) {
        mp?.seekTo(ms.toInt())
        position = ms
    }

    fun tick() {
        mp?.let { if (it.isPlaying) position = it.currentPosition.toLong() }
    }

    fun stop() {
        mp?.let { runCatching { it.stop() }; it.release() }
        mp = null
        playing = null
        paused = false
        position = 0
        length = 0
    }
}

private val main = Handler(Looper.getMainLooper())

// ───────── Übersicht ─────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DemosScreen(
    app: UiActions,
    band: Band,
    demos: List<DemoView>,
    canDelete: (DemoView) -> Boolean,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = demos.firstOrNull { it.id == selectedId }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = selected != null) { selectedId = null }

    Page(
        title = selected?.title ?: "Demos",
        onBack = if (selected != null) ({ selectedId = null }) else onBack,
        actions = {
            if (selected != null) {
                IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, contentDescription = "Umbenennen") }
                if (canDelete(selected)) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
                    }
                }
                return@Page
            }
            IconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, contentDescription = "Neuer Song") }
            InfoButton(
                "Demos",
                "Hier sammelt ihr eure eigenen Songs mit Tonspuren. Jede neue Aufnahme einer Spur wird " +
                    "zusätzlich gespeichert – alte Versionen bleiben im Verlauf (Uhr-Symbol) und lassen sich " +
                    "wiederherstellen. Mit dem Lesezeichen speichert ihr einen benannten Stand aller Spuren. " +
                    "Die Dateien werden auf dem Handy verschlüsselt, bevor sie hochgeladen werden. " +
                    "Lange auf einen Song drücken zum Umbenennen oder Löschen.",
            )
        },
    ) {
        if (demos.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Noch keine Demos", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Leg einen Song an und lade Aufnahmen für die einzelnen Spuren hoch.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("  Neuer Song")
                }
            }
        } else if (isTeDesign) {
            val keys = teKeyColors()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                demos.forEachIndexed { i, d ->
                    val isSelected = d.id == selectedId
                    DemoTile(
                        index = i,
                        demo = d,
                        key = keys[i % keys.size],
                        selected = isSelected,
                        modifier = Modifier.combinedClickable(
                            onClick = { if (selectedId != null) selectedId = if (isSelected) null else d.id else onOpen(d.id) },
                            onLongClick = { selectedId = d.id },
                        ),
                    )
                }
            }
            StorageMeter(demos.sumOf { it.bytes })
        } else {
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                demos.forEach { d ->
                    val isSelected = d.id == selectedId
                    val filled = d.tracks.count { d.current[it.id] != null }
                    ListItem(
                        leadingContent = { Icon(Instruments.Mix, contentDescription = null) },
                        headlineContent = { Text(d.title) },
                        supportingContent = {
                            Text(
                                "$filled von ${d.tracks.size} Spuren · " +
                                    (d.uploads.maxOfOrNull { it.at }?.let { "zuletzt ${date(it)}" } ?: "noch leer"),
                            )
                        },
                        modifier = Modifier.combinedClickable(
                            onClick = { if (selectedId != null) selectedId = if (isSelected) null else d.id else onOpen(d.id) },
                            onLongClick = { selectedId = d.id },
                        ),
                        colors = if (isSelected) {
                            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        } else {
                            transparentItem()
                        },
                    )
                }
            }
            Text(
                "Speicher dieser Band: ${megabytes(demos.sumOf { it.bytes })}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (creating) {
        TitleDialog("Neuer Song", "") { title ->
            creating = false
            if (title != null) onOpen(app.createDemo(band, title))
        }
    }
    if (renaming && selected != null) {
        TitleDialog("Umbenennen", selected.title) { title ->
            renaming = false
            if (title != null && title != selected.title) app.renameDemo(band, selected.id, title)
            selectedId = null
        }
    }
    if (confirmDelete && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("„${selected.title}“ löschen?") },
            text = { Text("Der Song verschwindet mit allen Spuren und Versionen für alle.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    app.deleteDemo(band, selected.id)
                    selectedId = null
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

// ───────── Ein Song ─────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DemoScreen(app: UiActions, band: Band, me: Profile, demo: DemoView, onBack: () -> Unit, onSheet: (String) -> Unit) {
    val player = remember { DemoPlayer() }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    LaunchedEffect(player.playing) {
        while (player.playing != null) {
            player.tick()
            kotlinx.coroutines.delay(250)
        }
    }
    /** Upload-ID, deren Datei gerade geladen wird. */
    var loading by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    // Herunterladen: Ordner wählen → Datei dort speichern
    var exporting by remember { mutableStateOf<TrackUpload?>(null) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        val u = exporting
        exporting = null
        if (folder == null || u == null) return@rememberLauncherForActivityResult
        val track = demo.tracks.firstOrNull { it.id == u.trackId }?.name ?: "Spur"
        val name = "${demo.title} - $track v${versionOf(demo, u)}.${u.file.ext}".let { n ->
            // Nur unproblematische Zeichen im Dateinamen
            n.map { c -> if (c.isLetterOrDigit() || c in " ._-") c else '_' }.joinToString("")
        }
        info = "Wird gespeichert …"
        error = null
        app.exportAudio(band, u.file, folder, name) { ok ->
            main.post {
                info = if (ok) "Gespeichert als „$name“." else null
                if (!ok) error = "Speichern hat nicht geklappt. Bitte einen anderen Ordner wählen."
            }
        }
    }
    fun download(u: TrackUpload) {
        exporting = u
        folderPicker.launch(null)
    }
    /** Spuren, für die gerade hochgeladen wird. */
    val uploading = remember { mutableStateMapOf<String, Boolean>() }

    fun playOrPause(u: TrackUpload) {
        if (player.playing == u.id) { player.toggle(); return }
        loading = u.id
        app.demoAudio(band, u.file) { file ->
            main.post {
                if (loading != u.id) return@post
                loading = null
                if (file == null) error = "Die Aufnahme konnte nicht geladen werden: " + (app.demoProblem() ?: "unbekannter Fehler")
                else player.play(u.id, file)
            }
        }
    }

    var selectedTrack by remember { mutableStateOf<String?>(null) }
    val selected = demo.tracks.firstOrNull { it.id == selectedTrack }
    var editing by remember { mutableStateOf<TrackDef?>(null) }
    var creatingTrack by remember { mutableStateOf(false) }
    var confirmDeleteTrack by remember { mutableStateOf(false) }
    var historyOf by remember { mutableStateOf<String?>(null) }
    var savingSnapshot by remember { mutableStateOf(false) }
    var openSnapshot by remember { mutableStateOf<DemoSnapshot?>(null) }
    val confirmSnap = rememberConfirm()
    var showAllEvents by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = selected != null) { selectedTrack = null }

    var tracksOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    // Datei wählen → Notiz → hochladen
    var uploadFor by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) picked = uri else uploadFor = null
    }

    Page(
        title = selected?.name ?: demo.title,
        onBack = if (selected != null) ({ selectedTrack = null }) else onBack,
        actions = {
            if (selected != null) {
                demo.current[selected.id]?.let { cur ->
                    IconButton(onClick = { selectedTrack = null; download(cur) }) {
                        Icon(Instruments.Download, contentDescription = "Herunterladen")
                    }
                }
                IconButton(onClick = { editing = selected }) { Icon(Icons.Default.Edit, contentDescription = "Bearbeiten") }
                if (selected.id != Demos.MIX) {
                    IconButton(onClick = { confirmDeleteTrack = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
                    }
                }
                return@Page
            }
            IconButton(onClick = { savingSnapshot = true }, enabled = demo.current.isNotEmpty()) {
                Icon(Instruments.Bookmark, contentDescription = "Stand speichern")
            }
            InfoButton(
                "Spuren und Versionen",
                "Tipp aufs Hochladen-Symbol, um eine Aufnahme für eine Spur hochzuladen. Die vorige " +
                    "Aufnahme bleibt im Verlauf (Uhr-Symbol). Lange auf eine Spur drücken zum Herunterladen " +
                    "in einen Ordner deiner Wahl, Umbenennen, Symbol ändern oder Löschen. Mit dem Lesezeichen oben speicherst du den aktuellen Stand " +
                    "aller Spuren unter einem Namen, z. B. „Probe 12.12.“. WAV- und FLAC-Dateien und " +
                    "Dateien über 20 MB werden automatisch in M4A umgewandelt.",
            )
        },
    ) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        // Spuren
        val te = isTeDesign
        val keys = teKeyColors()
        // Spuren ein-/ausklappen (Titel antippen)
        Box(Modifier.clip(MaterialTheme.shapes.small).clickable { tracksOpen = !tracksOpen }) {
            SectionTitle("Spuren · ${demo.tracks.count { demo.current[it.id] != null }}/${demo.tracks.size}") {
                Icon(
                    if (tracksOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (tracksOpen) "Spuren zuklappen" else "Spuren aufklappen",
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
        if (!tracksOpen && te) {
            // Zugeklappt: Pegel zeigt, welche Spuren schon eine Aufnahme haben
            SegmentMeter(
                filled = demo.tracks.size,
                total = demo.tracks.size,
                colors = demo.tracks.map { t ->
                    if (demo.current[t.id] == null) Color.Transparent
                    else if (t.id == Demos.MIX) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                },
            )
        }
        if (tracksOpen) TrackContainer {
            demo.tracks.forEachIndexed { i, t ->
                if (i > 0 && !te) HorizontalDivider()
                val cur = demo.current[t.id]
                val isSelected = t.id == selectedTrack
                Column(
                    (
                        if (te) {
                            Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                )
                        } else Modifier
                        ).combinedClickable(
                        onClick = { if (selectedTrack != null) selectedTrack = if (isSelected) null else t.id },
                        onLongClick = { selectedTrack = t.id },
                    ),
                ) {
                    ListItem(
                        leadingContent = {
                            if (te) {
                                // Kanal-Taste: Gesamt in Signalfarbe, sonst Blau/Graphit im Wechsel
                                val (bg, fg) = if (t.id == Demos.MIX) keys[0] else keys[1 + i % 2]
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (cur != null) bg else Color.Transparent)
                                        .border(1.5.dp, bg, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Instruments.of(t.icon),
                                        contentDescription = null,
                                        tint = if (cur != null) fg else bg,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                            } else {
                                Icon(Instruments.of(t.icon), contentDescription = null, Modifier.size(28.dp))
                            }
                        },
                        overlineContent = if (te) {
                            { Text(if (t.id == Demos.MIX) "MASTER" else "CH %02d".format(i), style = MaterialTheme.typography.labelSmall) }
                        } else null,
                        headlineContent = { Text(t.name) },
                        supportingContent = {
                            if (te) Text(
                                cur?.let {
                                    "V${versionOf(demo, it)} · ${nameOf(band, me, it.by).uppercase()} · ${date(it.at)}" +
                                        (if (it.note.isNotBlank()) "\n„${it.note}“" else "")
                                } ?: "LEER",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            ) else Text(
                                cur?.let {
                                    "v${versionOf(demo, it)} · ${nameOf(band, me, it.by)} · ${date(it.at)}" +
                                        (if (it.note.isNotBlank()) "\n„${it.note}“" else "")
                                } ?: "Noch keine Aufnahme",
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (cur != null) {
                                    PlayButton(player, loading, cur) { playOrPause(cur) }
                                }
                                if (uploading[t.id] == true) {
                                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                                } else {
                                    IconButton(onClick = {
                                        uploadFor = t.id
                                        picker.launch(arrayOf("audio/*"))
                                    }) { Icon(Instruments.Upload, contentDescription = "Aufnahme hochladen") }
                                }
                                if (demo.historyOf(t.id).size > 1) {
                                    IconButton(onClick = { historyOf = t.id }) {
                                        Icon(Instruments.History, contentDescription = "Verlauf")
                                    }
                                }
                            }
                        },
                        colors = if (isSelected) {
                            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        } else {
                            transparentItem()
                        },
                    )
                    if (cur != null && player.playing == cur.id) PlayerBar(player)
                }
            }
        }
        if (tracksOpen) OutlinedButton(onClick = { creatingTrack = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text("  Spur")
        }

        // Songtext, Akkorde, Tabs
        SheetButtons(demo, onSheet)

        // Gespeicherte Stände
        if (demo.snapshots.isNotEmpty()) {
            SectionTitle("Gespeicherte Stände")
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                demo.snapshots.forEach { s ->
                    ListItem(
                        leadingContent = { Icon(Instruments.Bookmark, contentDescription = null) },
                        headlineContent = { Text(s.name) },
                        supportingContent = { Text("${nameOf(band, me, s.by)} · ${date(s.at)}") },
                        modifier = Modifier.combinedClickable(onClick = { openSnapshot = s }),
                        colors = transparentItem(),
                    )
                }
            }
        }

        // Was ist passiert?
        val events = remember(demo) {
            (
                demo.uploads.map { u ->
                    val track = demo.tracks.firstOrNull { it.id == u.trackId }?.name ?: "gelöschte Spur"
                    val what = if (u.restoredFrom != null) "hat $track auf eine ältere Version zurückgesetzt"
                    else "hat $track hochgeladen (v${versionOf(demo, u)})"
                    Triple(u.at, "${nameOf(band, me, u.by)} $what", u.note)
                } + demo.snapshots.map { s ->
                    Triple(s.at, "${nameOf(band, me, s.by)} hat den Stand „${s.name}“ gespeichert", "")
                }
                ).sortedByDescending { it.first }
        }
        if (events.isNotEmpty()) {
            SectionTitle("Was ist passiert?")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (if (showAllEvents) events else events.take(5)).forEach { (at, text, note) ->
                    if (isTeDesign) Row {
                        Text(
                            date(at),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(84.dp).padding(top = 2.dp),
                        )
                        Box(
                            Modifier
                                .padding(top = 6.dp, end = 10.dp)
                                .size(6.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(text, style = MaterialTheme.typography.bodyMedium)
                            if (note.isNotBlank()) {
                                Text(
                                    "„$note“",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else Column {
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            date(at) + if (note.isNotBlank()) " · „$note“" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (events.size > 5) {
                    TextButton(onClick = { showAllEvents = !showAllEvents }) {
                        Text(if (showAllEvents) "Weniger" else "Alle ${events.size} anzeigen")
                    }
                }
            }
        }
    }

    // ── Dialoge ──

    picked?.let { uri ->
        val trackId = uploadFor
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { picked = null; uploadFor = null },
            title = { Text("Aufnahme hochladen") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Notiz (freiwillig)") },
                    placeholder = { Text("z. B. neues Solo") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    picked = null
                    uploadFor = null
                    if (trackId == null) return@TextButton
                    uploading[trackId] = true
                    error = null
                    app.uploadTrack(band, demo.id, trackId, uri, note) { msg ->
                        main.post {
                            uploading.remove(trackId)
                            error = msg
                        }
                    }
                }) { Text("Hochladen") }
            },
            dismissButton = { TextButton(onClick = { picked = null; uploadFor = null }) { Text("Abbrechen") } },
        )
    }

    if (creatingTrack) {
        TrackDialog("Neue Spur", null) { name, icon ->
            creatingTrack = false
            if (name != null) {
                val order = (demo.tracks.maxOfOrNull { it.order } ?: 0.0) + 1
                app.saveTrack(band, demo.id, TrackDef(java.util.UUID.randomUUID().toString(), name, icon, order, 0))
            }
        }
    }
    editing?.let { t ->
        TrackDialog("Spur bearbeiten", t) { name, icon ->
            editing = null
            selectedTrack = null
            if (name != null && (name != t.name || icon != t.icon)) app.saveTrack(band, demo.id, t.copy(name = name, icon = icon))
        }
    }
    if (confirmDeleteTrack && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteTrack = false },
            title = { Text("Spur „${selected.name}“ löschen?") },
            text = { Text("Die Spur verschwindet für alle. Ihre Aufnahmen bleiben in gespeicherten Ständen erhalten.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteTrack = false
                    app.deleteTrack(band, demo.id, selected)
                    selectedTrack = null
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteTrack = false }) { Text("Abbrechen") } },
        )
    }

    historyOf?.let { trackId ->
        val track = demo.tracks.firstOrNull { it.id == trackId }
        val current = demo.current[trackId]
        AlertDialog(
            onDismissRequest = { historyOf = null },
            title = { Text("Verlauf: ${track?.name ?: ""}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    demo.historyOf(trackId).forEach { u ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PlayButton(player, loading, u) { playOrPause(u) }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "v${versionOf(demo, u)}" + if (u.id == current?.id) " · aktuell" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    "${nameOf(band, me, u.by)} · ${date(u.at)}" +
                                        (u.restoredFrom?.let { r -> demo.upload(r)?.let { " · wie v${versionOf(demo, it)}" } } ?: "") +
                                        (if (u.note.isNotBlank()) "\n„${u.note}“" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            IconButton(onClick = { download(u) }) {
                                Icon(Instruments.Download, contentDescription = "Herunterladen")
                            }
                            if (u.id != current?.id && u.file.id != current?.file?.id) {
                                TextButton(onClick = { app.restoreUpload(band, demo.id, u) }) { Text("Zurück-\nsetzen") }
                            }
                        }
                        if (player.playing == u.id) PlayerBar(player)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyOf = null }) { Text("Fertig") } },
        )
    }

    if (savingSnapshot) {
        TitleDialog("Stand speichern", "") { name ->
            savingSnapshot = false
            if (name != null) app.saveSnapshot(band, demo.id, name)
        }
    }

    openSnapshot?.let { s ->
        AlertDialog(
            onDismissRequest = { openSnapshot = null },
            title = { Text(s.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${nameOf(band, me, s.by)} · ${date(s.at)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    s.picks.mapNotNull { (trackId, uploadId) -> demo.upload(uploadId)?.let { trackId to it } }
                        .sortedBy { (trackId, _) -> demo.tracks.firstOrNull { it.id == trackId }?.order ?: 99.0 }
                        .forEach { (trackId, u) ->
                            val t = demo.tracks.firstOrNull { it.id == trackId }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PlayButton(player, loading, u) { playOrPause(u) }
                                Icon(Instruments.of(t?.icon ?: "note"), contentDescription = null, Modifier.size(20.dp))
                                Text(
                                    "  ${t?.name ?: "gelöschte Spur"} · v${versionOf(demo, u)}",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (player.playing == u.id) PlayerBar(player)
                        }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = {
                            confirmSnap.ask("Stand „${s.name}“ löschen?") {
                                app.deleteSnapshot(band, demo.id, s.id)
                                openSnapshot = null
                            }
                        }) { Text("Stand löschen", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    app.restoreSnapshot(band, demo.id, s.id)
                    openSnapshot = null
                }) { Text("Wiederherstellen") }
            },
            dismissButton = { TextButton(onClick = { openSnapshot = null }) { Text("Schließen") } },
        )
    }
}

@Composable
private fun PlayButton(player: DemoPlayer, loading: String?, u: TrackUpload, onClick: () -> Unit) {
    if (loading == u.id) {
        CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
        return
    }
    val active = player.playing == u.id && !player.paused
    if (isTeDesign) {
        androidx.compose.material3.FilledIconButton(
            onClick = onClick,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.padding(end = 4.dp),
        ) {
            Icon(
                if (active) Instruments.Pause else Icons.Default.PlayArrow,
                contentDescription = if (active) "Pause" else "Abspielen",
            )
        }
        return
    }
    IconButton(onClick = onClick) {
        Icon(
            if (active) Instruments.Pause else Icons.Default.PlayArrow,
            contentDescription = if (active) "Pause" else "Abspielen",
        )
    }
}

@Composable
private fun PlayerBar(player: DemoPlayer) {
    val len = player.length.coerceAtLeast(1)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(duration(player.position), style = MaterialTheme.typography.labelSmall)
        Slider(
            value = player.position.coerceIn(0, len).toFloat() / len,
            onValueChange = { player.seek((it * len).toLong()) },
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text(duration(player.length), style = MaterialTheme.typography.labelSmall)
    }
}

/** Name und Symbol einer Spur festlegen. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TrackDialog(heading: String, initial: TrackDef?, onDone: (String?, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var icon by remember { mutableStateOf(initial?.icon ?: "note") }
    AlertDialog(
        onDismissRequest = { onDone(null, icon) },
        title = { Text(heading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Symbol", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Instruments.all.forEach { (id, pair) ->
                        FilterChip(
                            selected = icon == id,
                            onClick = {
                                // Name vorschlagen, solange noch keiner eingetragen ist
                                if (name.isBlank() || Instruments.all.any { it.second.first == name }) name = pair.first
                                icon = id
                            },
                            label = { Icon(pair.second, contentDescription = pair.first, Modifier.size(22.dp)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(name.trim(), icon) }, enabled = name.isNotBlank()) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = { onDone(null, icon) }) { Text("Abbrechen") } },
    )
}

/** Spuren: im TE-Design einzelne Kanäle untereinander, sonst eine gemeinsame Karte. */
@Composable
private fun TrackContainer(content: @Composable ColumnScope.() -> Unit) {
    if (isTeDesign) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    } else {
        Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) { content() }
    }
}

/** TE-Kachel für einen Demo-Song: Taste mit Nummer, Titel und ein Pegel mit einem Segment je Spur. */
@Composable
private fun DemoTile(index: Int, demo: DemoView, key: Pair<Color, Color>, selected: Boolean, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = key
    val filled = demo.tracks.count { demo.current[it.id] != null }
    val fgText = if (selected) c.onSecondaryContainer else c.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) c.secondaryContainer else c.surfaceContainerLow)
            .then(modifier)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(76.dp).clip(RoundedCornerShape(8.dp)).background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%02d".format(index + 1), style = MaterialTheme.typography.headlineMedium.copy(fontFamily = DotFont), color = fg)
                Icon(Instruments.Mix, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                (demo.uploads.maxOfOrNull { it.at }?.let { "ZULETZT ${date(it)}" } ?: "NOCH LEER"),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) fgText else c.onSurfaceVariant,
                maxLines = 1,
            )
            Text(demo.title, style = MaterialTheme.typography.titleMedium, color = fgText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Ein Segment je Spur: leuchtet, wenn es eine Aufnahme gibt
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                demo.tracks.forEach { t ->
                    val on = demo.current[t.id] != null
                    val col = if (t.id == Demos.MIX) c.primary else c.tertiary
                    Box(
                        Modifier
                            .weight(1f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .then(if (on) Modifier.background(col) else Modifier.border(1.dp, c.outline, RoundedCornerShape(3.dp))),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TeTag("$filled/${demo.tracks.size} SPUREN", fgText)
                if (demo.snapshots.isNotEmpty()) TeTag("${demo.snapshots.size} STÄNDE", fgText)
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Öffnen",
            tint = if (selected) c.onSecondaryContainer else c.onSurfaceVariant,
        )
    }
}

/** Speicherverbrauch der Band als Pegel (kostenloser Speicher: 1 GB). */
@Composable
private fun StorageMeter(bytes: Long) {
    val c = MaterialTheme.colorScheme
    val mb = bytes / 1024.0 / 1024.0
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(c.surfaceContainerLow)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("SPEICHER DER BAND", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("%.0f".format(mb), style = MaterialTheme.typography.displaySmall)
            Text(" / 1024 MB", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(bottom = 6.dp))
        }
        SegmentMeter(filled = ((mb / 1024.0) * 12).toInt().coerceIn(if (bytes > 0) 1 else 0, 12), total = 12)
    }
}
