package io.github.fabiannxt.bandplan.ui

import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import io.github.fabiannxt.bandplan.data.nowMs
import io.github.fabiannxt.bandplan.data.TrackComment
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.collectAsState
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

// ───────── Hilfen ─────────


internal fun date(ms: Long) = shortDateTimeText(ms)

private fun megabytes(bytes: Long) = oneDecimal(bytes / 1024.0 / 1024.0) + " MB"

internal fun nameOf(band: Band, me: Profile, id: String) =
    if (id == me.id) me.name else band.members[id]?.name ?: band.info?.formerNames?.get(id) ?: "Ehemaliges Mitglied"

/** Versionsnummer innerhalb der Spur (v1 = älteste). */
private fun versionOf(demo: DemoView, u: TrackUpload) =
    demo.historyOf(u.trackId).sortedBy { it.at }.indexOfFirst { it.id == u.id } + 1

/** Ein gemeinsamer Abspieler für die ganze App: es läuft immer nur eine Spur. */
internal class DemoPlayer : LoopPlayer() {
    var playing by mutableStateOf<String?>(null)
        private set
    var paused by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0L)
    var length by mutableLongStateOf(0L)
        private set
    private var native: NativePlayer? = null
    private var path: String? = null
    /** Für den Loop übernimmt der Mischpult-Abspieler – nur er springt ohne Lücke zurück. */
    private var engine: MixEngine? = null
    private var loadingEngine: MixEngine? = null

    override val total: Long get() = length
    override fun livePosition(): Long = engine?.position() ?: native?.position() ?: position

    override fun applyLoop(startMs: Long, endMs: Long) {
        engine?.let { return it.setLoop(startMs, endMs) }
        // Schon am Laden: beim Umschalten gilt der dann aktuelle Loop
        if (startMs < 0 || loadingEngine != null) return
        val file = path ?: return
        val e = MixEngine()
        loadingEngine = e
        e.load(listOf(file), emptyList()) { lengths ->
            if (loadingEngine !== e) return@load
            loadingEngine = null
            if ((lengths.firstOrNull() ?: 0) <= 0) {
                e.release()
                resetLoop()
                return@load
            }
            val at = pendingSeek ?: native?.position() ?: position
            pendingSeek = null
            native?.release()
            native = null
            engine = e
            length = lengths.first()
            if (loop) e.setLoop(loopStart, minOf(loopEnd, length))
            e.seekTo(at)
            if (!paused) e.play()
        }
    }

    /** Sprung, der während des Umschaltens kam */
    private var pendingSeek: Long? = null

    /** Spur [id] aus der Datei [path] abspielen. */
    fun play(id: String, path: String, startMs: Long = 0) {
        stop()
        playing = id
        this.path = path
        paused = false
        position = startMs
        val p = NativePlayer()
        native = p
        p.start(path, onReady = {
            length = it
            // Direkt an eine Stelle springen (z. B. Kommentar angetippt)
            if (startMs > 0) runOnMain { if (native === p) p.seekTo(startMs) }
        }, onEnd = { runOnMain { if (native === p) stop() } })
    }

    fun toggle() {
        engine?.let { e ->
            if (paused) e.play() else e.pause()
            paused = !paused
            return
        }
        val p = native ?: return
        if (p.isPlaying()) { p.pause(); paused = true } else { p.resume(); paused = false }
    }

    override fun seek(ms: Long) {
        if (loadingEngine != null) pendingSeek = ms
        engine?.seekTo(ms) ?: native?.seekTo(ms)
        position = ms
    }

    fun tick() {
        val e = engine
        if (e != null) {
            if (paused) return
            position = e.position()
            if (!loop && length > 0 && position >= length - 20) stop()
        } else {
            native?.let { if (it.isPlaying()) position = it.position() }
        }
    }

    fun stop() {
        loadingEngine?.release()
        loadingEngine = null
        engine?.release()
        engine = null
        native?.release()
        native = null
        pendingSeek = null
        path = null
        playing = null
        paused = false
        position = 0
        length = 0
        resetLoop()
    }
}

// ───────── Übersicht ─────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DemosScreen(
    app: UiActions,
    band: Band,
    demos: List<DemoView>,
    canDelete: (DemoView) -> Boolean,
    onBack: () -> Unit,
    /** Markierung auf der Kachel („NEU“, „@DICH“) */
    badge: (DemoView) -> String? = { null },
    /** Songideen der Band: feste Kachel ganz oben (null = keine Kachel) */
    ideas: List<DemoView> = emptyList(),
    ideasBadge: String? = null,
    onIdeas: (() -> Unit)? = null,
    onOpen: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    /** Lang gedrückte Songs (Mehrfachauswahl) */
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val selectedDemos = demos.filter { it.id in selectedIds }
    val selected = selectedDemos.singleOrNull()
    val selecting = selectedDemos.isNotEmpty()
    fun toggle(id: String) { selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val listConfirm = rememberConfirm()
    BackHandler(enabled = selecting) { selectedIds = emptySet() }
    // Filter nach Stand (gewünscht 21.12.2026), auf dem Gerät gemerkt
    var hideOpen by rememberFold("demos.hideOpen", false)
    var hideDone by rememberFold("demos.hideDone", false)
    val shown = demos.filter { if (it.finished) !hideDone else !hideOpen }

    Page(
        title = selected?.title ?: if (selecting) "${selectedDemos.size} ausgewählt" else "Demos",
        onBack = if (selecting) ({ selectedIds = emptySet() }) else onBack,
        actions = {
            if (selecting) {
                // Stand für alle ausgewählten Songs auf einmal setzen
                val allDone = selectedDemos.all { it.finished }
                TextButton(onClick = {
                    app.setDemoFinished(band, selectedDemos.map { it.id }, !allDone)
                    selectedIds = emptySet()
                }) { Text(if (allDone) "In Arbeit" else "✓ Fertig") }
                if (selected != null) {
                    IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, contentDescription = "Umbenennen") }
                }
                if (selectedDemos.all { canDelete(it) }) {
                    IconButton(onClick = {
                        val gone = selectedDemos
                        listConfirm.delete(
                            if (gone.size == 1) "„${gone[0].title}“ löschen?" else "${gone.size} Songs löschen?",
                            detail = "Mit allen Spuren und Versionen, für alle in der Band.",
                            undoText = if (gone.size == 1) "„${gone[0].title}“ gelöscht" else "${gone.size} Songs gelöscht",
                            ids = gone.map { it.id }.toSet(),
                        ) { gone.forEach { app.deleteDemo(band, it.id) } }
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
                    }
                }
                return@Page
            }
            IconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, contentDescription = "Neuer Song") }
            InfoButton(
                "Demos",
                "Hier sammelt ihr eure eigenen Songs mit Tonspuren. Jede neue Aufnahme einer Spur wird " +
                    "zusätzlich gespeichert – alte Versionen bleiben im Verlauf („+“ → Verlauf) und lassen sich " +
                    "wiederherstellen. Mit dem Lesezeichen speichert ihr einen benannten Stand aller Spuren. " +
                    "Die Dateien werden auf dem Handy verschlüsselt, bevor sie hochgeladen werden. " +
                    "Lange auf einen Song drücken zum Umbenennen, Löschen oder als „Fertig“ markieren (mehrere möglich). " +
                    "Fertige Songs haben eine gefüllte Taste mit Haken, Songs in Arbeit nur einen Rahmen; oben " +
                    "filterst du die Liste danach. Unter „Songideen“ ganz oben sammelt ihr kurze Schnipsel für neue Songs. " +
                    "Am Griff (≡) links ziehst du einen Song an eine andere Stelle – die Reihenfolge gilt für alle.",
            )
        },
    ) {
        // Songideen: feste Kachel, nimmt nicht am Sortieren und Filtern teil
        if (onIdeas != null) IdeasTile(ideas, ideasBadge) { if (!selecting) onIdeas() }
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
        } else {
            // Beide Designs: dieselben Kacheln (Funktionen gleich: Neuigkeiten, Verschieben)
            val keys = teKeyColors()
            val done = demos.count { it.finished }
            fun show(open: Boolean, finished: Boolean) {
                hideOpen = !open
                hideDone = !finished
                selectedIds = emptySet()
            }
            FilterTiles(
                options = listOf("Alle" to demos.size, "In Arbeit" to demos.size - done, "Fertig" to done),
                selected = if (hideOpen) 2 else if (hideDone) 1 else 0,
            ) { show(open = it != 2, finished = it != 1) }
            if (shown.isEmpty()) {
                Text(
                    if (hideOpen) "Noch kein Song ist fertig. Öffne einen Song und tippe oben auf „Als fertig markieren“ – " +
                        "oder drück in der Liste lange darauf."
                    else "Alle Songs sind fertig.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
            // Reihenfolge am Griff (≡) ändern – gilt für die ganze Band
            ReorderColumn(
                items = shown,
                key = { it.id },
                spacing = 10.dp,
                onMove = { list -> app.reorderDemos(band, Demos.mergeOrder(demos.map { it.id }, list.map { it.id })) },
            ) { at, d, handle ->
                // Nummer und Farbe wie in der ganzen Liste, auch wenn gefiltert ist
                val i = if (shown.size == demos.size) at else demos.indexOfFirst { it.id == d.id }.coerceAtLeast(0)
                val isSelected = d.id in selectedIds
                DemoTile(
                    index = i,
                    demo = d,
                    key = keys[i % keys.size],
                    selected = isSelected,
                    modifier = Modifier.combinedClickable(
                        onClick = { if (selecting) toggle(d.id) else onOpen(d.id) },
                        onLongClick = { selectedIds = selectedIds + d.id },
                    ),
                    badge = badge(d),
                    handle = handle,
                )
            }
            StorageMeter(band, demos, ideas)
        }
    }
    if (creating) {
        TitleDialog("Neuer Song", "") { title ->
            creating = false
            if (title != null) {
                // Neue Songs sind „In Arbeit“ – sie sollen nicht vom Filter versteckt werden
                hideOpen = false
                onOpen(app.createDemo(band, title))
            }
        }
    }
    if (renaming && selected != null) {
        TitleDialog("Umbenennen", selected.title) { title ->
            renaming = false
            if (title != null && title != selected.title) app.renameDemo(band, selected.id, title)
            selectedIds = emptySet()
        }
    }
    if (confirmDelete && selecting) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(selected?.let { "„${it.title}“ löschen?" } ?: "${selectedDemos.size} Songs löschen?") },
            text = {
                Text(
                    if (selected != null) "Der Song verschwindet mit allen Spuren und Versionen für alle."
                    else "Die Songs verschwinden mit allen Spuren und Versionen für alle.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    selectedDemos.forEach { app.deleteDemo(band, it.id) }
                    selectedIds = emptySet()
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
    // Ein Abspieler für die ganze App: läuft weiter, wenn man die Seite verlässt
    val player = AudioHub.player
    // „NEU“: was andere seit meinem letzten Besuch gemacht haben (Besuch zählt ab jetzt)
    val seenBefore = remember(demo.id) { app.markDemoSeen(demo.id) }
    val names = remember(band) { bandNames(band, me) }
    val others = remember(band) { band.members.values.map { it.name } }
    // Für Dateien, die am PC neben eine Spur gezogen werden: dieser Song ist vorausgewählt
    DisposableEffect(demo.id) {
        OpenSong.id = demo.id
        onDispose { if (OpenSong.id == demo.id) OpenSong.id = null }
    }
    /** Upload-ID, deren Datei gerade geladen wird. */
    var loading by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    // Herunterladen: Ordner wählen → Datei dort speichern
    var exporting by remember { mutableStateOf<TrackUpload?>(null) }
    val folderPicker = rememberFolderPicker { folder ->
        val u = exporting
        exporting = null
        if (folder == null || u == null) return@rememberFolderPicker
        val track = demo.tracks.firstOrNull { it.id == u.trackId }?.name ?: "Spur"
        val name = "${demo.title} - $track v${versionOf(demo, u)}.${u.file.ext}".let { n ->
            // Nur unproblematische Zeichen im Dateinamen
            n.map { c -> if (c.isLetterOrDigit() || c in " ._-") c else '_' }.joinToString("")
        }
        info = "Wird gespeichert …"
        error = null
        app.exportAudio(band, u.file, folder, name) { ok ->
            runOnMain {
                info = if (ok) "Gespeichert als „$name“." else null
                if (!ok) error = "Speichern hat nicht geklappt. Bitte einen anderen Ordner wählen."
            }
        }
    }
    fun download(u: TrackUpload) {
        exporting = u
        folderPicker()
    }
    /** Spuren, für die gerade hochgeladen wird. */
    // Laufende Uploads kommen von der App (bleiben sichtbar, auch nach Verlassen der Seite)
    val running by app.uploads().collectAsState()

    fun playOrPause(u: TrackUpload, startMs: Long = 0) {
        if (player.playing == u.id) {
            if (startMs > 0) {
                player.jumpTo(startMs)
                if (player.paused) player.toggle()
            } else player.toggle()
            return
        }
        loading = u.id
        app.demoAudio(band, u.file) { file ->
            runOnMain {
                if (loading != u.id) return@runOnMain
                loading = null
                if (file == null) error = "Die Aufnahme konnte nicht geladen werden: " + (app.demoProblem() ?: "unbekannter Fehler")
                else {
                    val track = demo.tracks.firstOrNull { it.id == u.trackId }?.name ?: "Spur"
                    AudioHub.play(
                        NowPlaying(band.id, demo.id, demo.title, "$track v${versionOf(demo, u)}"),
                        u.id, file, startMs,
                    )
                }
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

    var tracksOpen by rememberFold("demo.tracks", true)
    // Datei wählen → Notiz → hochladen
    var uploadFor by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<PickedFile?>(null) }
    val picker = rememberOpenFile(listOf("audio/*")) { file ->
        if (file != null) picked = file else uploadFor = null
    }

    /** Seitenleiste „Notizen & Ideen“ */
    var notesOpen by remember { mutableStateOf(false) }
    /** Version, die gelöscht werden soll (Rückfrage) */
    var removingUpload by remember { mutableStateOf<TrackUpload?>(null) }
    /** Spur, für die gerade direkt aufgenommen wird */
    var recordFor by remember { mutableStateOf<TrackDef?>(null) }
    /** Kommentar anlegen/ändern: Aufnahme, Stelle, bestehender Kommentar */
    var commenting by remember { mutableStateOf<Triple<TrackUpload, Long, TrackComment?>?>(null) }

    // Am PC: Pfeiltaste → öffnet die Notizen (wie nach links wischen)
    SideKeys.Register(onLeft = {}, onRight = { notesOpen = true })
    Page(
        title = demo.title,
        onBack = onBack,
        // Nach links wischen öffnet die Notizen
        modifier = Modifier.onSwipeLeft { notesOpen = true },
        actions = {
            IconButton(onClick = { notesOpen = true }) {
                val openCount = demo.notes.count { !it.done }
                androidx.compose.material3.BadgedBox(badge = {
                    if (openCount > 0) androidx.compose.material3.Badge { Text("$openCount") }
                }) {
                    Icon(Instruments.Notes, contentDescription = "Notizen")
                }
            }
            IconButton(onClick = { savingSnapshot = true }, enabled = demo.current.isNotEmpty()) {
                Icon(Instruments.Bookmark, contentDescription = "Stand speichern")
            }
            InfoButton(
                "Spuren und Versionen",
                "Oben markierst du den Song als fertig (noch mal antippen: wieder in Arbeit) und gibst Tonart und " +
                    "Tempo an – das sehen alle in der Demo-Liste. Im Mischpult stehen unten die Kommentare aller Spuren. „Loop“ wiederholt den ganzen Song " +
                    "oder eine Stelle; ist das Tempo angegeben, rastet er auf Wunsch auf Takte oder Schläge ein. Tipp auf „+“ an einer Spur, um direkt aufzunehmen, eine Datei hochzuladen oder den " +
                    "Verlauf zu sehen. Die vorige Aufnahme bleibt im Verlauf. Kommentare an Aufnahmen " +
                    "stehen unter der Spur und bei den Notizen; „Antworten“ macht daraus eine Unterhaltung, und Zeiten " +
                    "wie 1:23 springen beim Antippen an die Stelle. Im „+“-Menü findest du außerdem " +
                    "Herunterladen, Name und Symbol ändern und Löschen. Mit dem Lesezeichen oben speicherst du den aktuellen Stand " +
                    "aller Spuren unter einem Namen, z. B. „Probe 12.12.“. WAV- und FLAC-Dateien und " +
                    "Dateien über 20 MB werden automatisch in M4A umgewandelt. Mit dem Notizblock oben (oder " +
                    "nach links wischen) öffnest du Notizen und Ideen zum Song.",
            )
        },
    ) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        // Stand des Songs, für die ganze Band (gewünscht 21.12.2026)
        SongFacts(app, band, demo, withStatus = true)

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
        // Mischpult: alle Spuren zusammen (ohne „Gesamt“), mit Lautstärke, Stumm und Solo
        val mixable = demo.tracks.filter { it.id != Demos.MIX && it.id !in Undo.hidden && demo.current[it.id] != null }
        if (tracksOpen && mixable.size >= 2) MixerPanel(app, band, demo, mixable, { error = it }) {
            MixComments(app, band, me, demo, mixable, names, seenBefore, { error = it }) { u, cm -> commenting = Triple(u, cm.posMs, cm) }
        }

        // Spuren am Griff (≡) verschieben; „Gesamt“ bleibt oben
        if (tracksOpen) ReorderColumn(
            items = demo.tracks.filter { it.id !in Undo.hidden },
            key = { it.id },
            spacing = 8.dp,
            canDrag = { it.id != Demos.MIX },
            onMove = { list -> app.reorderTracks(band, demo.id, list.filter { it.id != Demos.MIX }) },
        ) { i, t, handle ->
                val cur = demo.current[t.id]
                // Alle Aktionen einer Spur stecken im „+“-Menü (kein langes Drücken mehr)
                Column(
                    Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        // Am PC: Datei auf die Spur ziehen = neue Aufnahme für genau diese Spur
                        .dropFiles(listOf("audio/*")) { files ->
                            uploadFor = t.id
                            picked = files.first()
                        },
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    if (handle != null) DragGrip(handle) else Box(Modifier.width(28.dp))
                    Box(Modifier.weight(1f)) {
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
                                // Klassisch: Symbol mittig in einem runden Feld (feste Größe, nichts verrutscht)
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (cur != null) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Instruments.of(t.icon),
                                        contentDescription = null,
                                        tint = if (cur != null) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        },
                        overlineContent = if (te) {
                            { Text(if (t.id == Demos.MIX) "MASTER" else "CH " + pad2(i), style = MaterialTheme.typography.labelSmall) }
                        } else null,
                        headlineContent = { Text(t.name) },
                        supportingContent = {
                            if (te) Text(
                                cur?.let {
                                    (if (it.at > seenBefore && it.by != me.id) "NEU · " else "") +
                                    "V${versionOf(demo, it)} · ${nameOf(band, me, it.by).uppercase()} · ${date(it.at)}" +
                                        demo.commentsOf(it.id).size.let { n -> if (n > 0) " · $n KOMMENTAR" + (if (n > 1) "E" else "") else "" } +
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
                            // Ruhig: nur Abspielen und „+“ (Aufnehmen, Datei, Verlauf im Menü)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (cur != null) {
                                    PlayButton(player, loading, cur) { playOrPause(cur) }
                                }
                                if ("${demo.id}/${t.id}" in running) {
                                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                                } else {
                                    Box {
                                        var menu by remember { mutableStateOf(false) }
                                        IconButton(onClick = { menu = true }) {
                                            Icon(Icons.Default.Add, contentDescription = "Neue Aufnahme")
                                        }
                                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Aufnehmen") },
                                                leadingIcon = { Icon(Instruments.Record, contentDescription = null) },
                                                onClick = { menu = false; recordFor = t },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Datei hochladen") },
                                                leadingIcon = { Icon(Instruments.Upload, contentDescription = null) },
                                                onClick = {
                                                    menu = false
                                                    uploadFor = t.id
                                                    picker()
                                                },
                                            )
                                            if (demo.historyOf(t.id).isNotEmpty()) {
                                                val n = demo.historyOf(t.id).size
                                                DropdownMenuItem(
                                                    text = { Text("Versionen ($n) – anhören, zurücksetzen, löschen") },
                                                    leadingIcon = { Icon(Instruments.History, contentDescription = null) },
                                                    onClick = { menu = false; historyOf = t.id },
                                                )
                                            }
                                            if (cur != null) {
                                                DropdownMenuItem(
                                                    text = { Text("Herunterladen") },
                                                    leadingIcon = { Icon(Instruments.Download, contentDescription = null) },
                                                    onClick = { menu = false; download(cur) },
                                                )
                                            }
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("Name und Symbol ändern") },
                                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                                onClick = { menu = false; editing = t },
                                            )
                                            if (t.id != Demos.MIX) {
                                                DropdownMenuItem(
                                                    text = { Text("Spur löschen", color = MaterialTheme.colorScheme.error) },
                                                    leadingIcon = {
                                                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                                    },
                                                    onClick = {
                                                        menu = false
                                                        confirmSnap.delete(
                                                            "Spur „${t.name}“ löschen?",
                                                            detail = "Die Spur verschwindet für alle. Aufnahmen in gespeicherten Ständen bleiben erhalten.",
                                                            undoText = "Spur „${t.name}“ gelöscht",
                                                            ids = setOf(t.id),
                                                        ) { app.deleteTrack(band, demo.id, t) }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        colors = transparentItem(),
                    )
                    }
                  }
                    if (cur != null && player.playing == cur.id) {
                        PlayerBar(
                            player,
                            comments = demo.commentsOf(cur.id),
                            bpm = demo.bpm,
                            downbeat = demo.downbeats[cur.id]?.ms,
                            onDownbeat = { app.setDownbeats(band, demo.id, mapOf(cur.id to it)) },
                            onAdd = { pos ->
                                if (!player.paused) player.toggle()
                                commenting = Triple(cur, pos, null)
                            },
                        )
                    }
                    // Versatz (kommt aus Songideen mit): nur, wenn für diese Aufnahme einer gesetzt ist
                    if (cur != null && cur.id in demo.offsets) OffsetRow(app, band, demo, cur)
                    // Kommentare immer sichtbar: offene ausgeklappt, erledigte zugeklappt
                    if (cur != null) {
                        TrackComments(
                            comments = demo.commentsOf(cur.id).filter { it.id !in Undo.hidden },
                            foldKey = "comments.done.${cur.id}",
                            nameOf = { nameOf(band, me, it) },
                            names = names,
                            isNew = { cm -> cm.created > seenBefore && cm.by != me.id },
                            highlightMs = if (player.playing == cur.id) player.position else null,
                            onOpen = { cm -> playOrPause(cur, cm.posMs.coerceAtLeast(1)) },
                            onToggle = { cm -> app.saveComment(band, demo.id, cm.copy(done = !cm.done)) },
                            onEdit = { cm -> commenting = Triple(cur, cm.posMs, cm) },
                            maxMs = cur.file.durationMs,
                            onTime = { ms -> playOrPause(cur, ms.coerceAtLeast(1)) },
                            hasNews = { cm -> demo.repliesTo(cm.id).any { it.by != me.id && it.created > seenBefore } },
                        ) { cm ->
                            ReplyThread(app, band, me, demo, cm.id, cm.text, seenBefore, cur.file.durationMs) { ms ->
                                playOrPause(cur, ms.coerceAtLeast(1))
                            }
                        }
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
                demo.snapshots.filter { it.id !in Undo.hidden }.forEach { s ->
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
                } + demo.comments.map { cm ->
                    val u = demo.upload(cm.uploadId)
                    val track = demo.tracks.firstOrNull { it.id == u?.trackId }?.name ?: "einer Spur"
                    val v = u?.let { " v${versionOf(demo, it)}" } ?: ""
                    Triple(cm.created, "${nameOf(band, me, cm.by)} hat $track$v bei ${duration(cm.posMs)} kommentiert", cm.text)
                } + demo.replies.map { r ->
                    val what = if (demo.notes.any { it.id == r.parentId }) "eine Notiz" else "einen Kommentar"
                    Triple(r.created, "${nameOf(band, me, r.by)} hat auf $what geantwortet", r.text)
                } + demo.sheetEdits.map { (who, e) ->
                    val what = when (e.sheet) {
                        "lyrics" -> "den Songtext"
                        "chords" -> "die Akkorde"
                        else -> {
                            val names = e.instruments.mapNotNull { i ->
                                io.github.fabiannxt.bandplan.data.Demos.TAB_PARTS.firstOrNull { it.first == i }?.second
                            }
                            "die Tabs" + if (names.isNotEmpty()) " (${names.joinToString(", ")})" else ""
                        }
                    }
                    Triple(e.at, "${nameOf(band, me, who)} hat $what ${if (e.added) "hinzugefügt" else "bearbeitet"}", "")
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
        fun upload() {
            picked = null
            uploadFor = null
            if (trackId == null) return
            error = null
            // Fehler zeigt die App als Meldung (auch wenn man die Seite schon verlassen hat)
            app.uploadTrack(band, demo.id, trackId, uri, note) { }
        }
        AlertDialog(
            onDismissRequest = { picked = null; uploadFor = null },
            title = { Text("Aufnahme hochladen") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Notiz (freiwillig)") },
                    placeholder = { Text("z. B. neues Solo") },
                    singleLine = true,
                    keyboardOptions = doneKeyboard(capitalize = true),
                    keyboardActions = doneAction { upload() },
                    modifier = Modifier.fillMaxWidth().submitOnEnter { upload() },
                )
            },
            confirmButton = {
                TextButton(onClick = ::upload) { Text("Hochladen") }
            },
            dismissButton = { TextButton(onClick = { picked = null; uploadFor = null }) { Text("Abbrechen") } },
        )
    }

    if (creatingTrack) {
        TrackDialog("Neue Spur", null) { name, icon ->
            creatingTrack = false
            if (name != null) {
                val order = (demo.tracks.maxOfOrNull { it.order } ?: 0.0) + 1
                app.saveTrack(band, demo.id, TrackDef(newId(), name, icon, order, 0))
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
            onDismissRequest = { confirmDeleteTrack = false; selectedTrack = null },
            title = { Text("Spur „${selected.name}“ löschen?") },
            text = { Text("Die Spur verschwindet für alle. Ihre Aufnahmen bleiben in gespeicherten Ständen erhalten.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteTrack = false
                    app.deleteTrack(band, demo.id, selected)
                    selectedTrack = null
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteTrack = false; selectedTrack = null }) { Text("Abbrechen") } },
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
                    demo.historyOf(trackId).filter { it.id !in Undo.hidden }.forEach { u ->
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
                            if (Demos.canRemoveUpload(band, me.id, me.pub, u)) {
                                IconButton(onClick = { removingUpload = u }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Version löschen")
                                }
                            }
                        }
                        // Eigene Zeile, damit nichts gequetscht wird
                        if (u.id != current?.id && u.file.id != current?.file?.id) {
                            TextButton(
                                onClick = { app.restoreUpload(band, demo.id, u) },
                                modifier = Modifier.align(Alignment.End),
                            ) { Text("Diese Version wieder verwenden") }
                        }
                        if (player.playing == u.id) PlayerBar(
                                player, bpm = demo.bpm, downbeat = demo.downbeats[u.id]?.ms,
                                onDownbeat = { app.setDownbeats(band, demo.id, mapOf(u.id to it)) },
                            )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyOf = null }) { Text("Fertig") } },
        )
    }

    // Version löschen: sofort ausblenden, „Rückgängig“ für ein paar Sekunden
    removingUpload?.let { u ->
        LaunchedEffect(u.id) {
            val track = demo.tracks.firstOrNull { it.id == u.trackId }?.name ?: "Spur"
            val only = demo.historyOf(u.trackId).size == 1
            confirmSnap.delete(
                "$track v${versionOf(demo, u)} löschen?",
                detail = "Die Aufnahme verschwindet für alle, mit ihren Kommentaren. " +
                    if (only) "Die Spur ist danach leer." else "Die vorige Version wird wieder die aktuelle.",
                undoText = "$track v${versionOf(demo, u)} gelöscht",
                ids = setOf(u.id),
            ) {
                if (player.playing == u.id) AudioHub.stop()
                app.removeUpload(band, demo.id, u)
            }
            if (only) historyOf = null
            removingUpload = null
        }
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
                            if (player.playing == u.id) PlayerBar(
                                player, bpm = demo.bpm, downbeat = demo.downbeats[u.id]?.ms,
                                onDownbeat = { app.setDownbeats(band, demo.id, mapOf(u.id to it)) },
                            )
                        }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = {
                            openSnapshot = null
                            confirmSnap.delete(
                                "Stand „${s.name}“ löschen?",
                                undoText = "Stand „${s.name}“ gelöscht",
                                ids = setOf(s.id),
                            ) { app.deleteSnapshot(band, demo.id, s.id) }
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
    recordFor?.let { t ->
        RecordDialog(t.name, onUpload = { file, note ->
            error = null
            app.uploadTrack(band, demo.id, t.id, file, note) { }
        }, bpm = demo.bpm) { recordFor = null }
    }
    commenting?.let { (upload, pos, existing) ->
        CommentDialog(
            posMs = pos,
            initial = existing,
            names = others,
            onSave = { text ->
                val now = nowMs()
                app.saveComment(
                    band, demo.id,
                    existing?.copy(text = text)
                        ?: TrackComment(newId(), upload.id, pos, text, by = me.id, created = now),
                )
            },
            onDelete = existing?.let { cm ->
                {
                    confirmSnap.delete(
                        "Kommentar löschen?", repliesGoneToo(demo, cm.id), undoText = "Kommentar gelöscht", ids = setOf(cm.id),
                    ) {
                        app.saveComment(band, demo.id, cm.copy(text = "", deleted = true))
                    }
                }
            },
        ) { commenting = null }
    }
    // Vom rechten Rand nach links wischen öffnet die Notizen
    NotesPanel(app, band, me, demo, notesOpen, newSince = seenBefore, onJump = { u, ms -> playOrPause(u, ms) }) { notesOpen = false }
}

@Composable
internal fun PlayButton(player: DemoPlayer, loading: String?, u: TrackUpload, onClick: () -> Unit) {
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerBar(
    player: DemoPlayer,
    comments: List<TrackComment> = emptyList(),
    bpm: Double = 0.0,
    /** Erste „Eins“ dieser Aufnahme fürs Loop-Raster */
    downbeat: Long? = null,
    onDownbeat: ((Long) -> Unit)? = null,
    onAdd: ((Long) -> Unit)? = null,
) {
    val len = player.length.coerceAtLeast(1)
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(duration(player.position), style = MaterialTheme.typography.labelSmall)
            Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Slider(
                    value = player.position.coerceIn(0, len).toFloat() / len,
                    onValueChange = { player.seek((it * len).toLong()) },
                    // Regler ziehen öffnet nicht die Notizen
                    modifier = with(SwipeGuard) { Modifier.fillMaxWidth().blocksPageSwipe() },
                )
                // Marken der Kommentare unter dem Regler (erledigte blasser)
                if (comments.isNotEmpty() && player.length > 0) {
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(horizontal = 10.dp),
                    ) {
                        comments.forEach { cm ->
                            val f = (cm.posMs.toFloat() / len).coerceIn(0f, 1f)
                            Box(
                                Modifier
                                    .offset(x = maxWidth * f - 2.dp)
                                    .size(width = 4.dp, height = 8.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(if (cm.done) c.outline else c.tertiary),
                            )
                        }
                    }
                }
            }
            Text(duration(player.length), style = MaterialTheme.typography.labelSmall)
        }
        LoopControls(player, bpm, downbeat, onDownbeat)
        if (onAdd != null) {
            TextButton(onClick = { onAdd(player.position) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Icon(Instruments.Comment, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Kommentar bei ${duration(player.position)}")
            }
        }
    }
}

/**
 * Kommentare einer Aufnahme – immer sichtbar. Offene stehen da, erledigte sind zugeklappt
 * („✓ 2 erledigt“). Antippen spielt ab der Stelle, Kästchen hakt ab, lange drücken ändert.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TrackComments(
    comments: List<TrackComment>,
    foldKey: String,
    nameOf: (String) -> String,
    names: List<String>,
    isNew: (TrackComment) -> Boolean,
    highlightMs: Long?,
    onOpen: (TrackComment) -> Unit,
    onToggle: (TrackComment) -> Unit,
    onEdit: (TrackComment) -> Unit,
    /** Länge der Aufnahme: spätere Zeiten im Text sind keine Stellen */
    maxMs: Long = 0,
    /** Zeit im Text angetippt („bei 1:23“) */
    onTime: ((Long) -> Unit)? = null,
    /** Neue Antworten in der Unterhaltung? */
    hasNews: (TrackComment) -> Boolean = { false },
    /** Im Mischpult: Versatz der Spur, Name der Spur, Länge ihrer Aufnahme, Zeit im Text angetippt */
    shiftMs: (TrackComment) -> Long = { 0 },
    trackOf: (TrackComment) -> String? = { null },
    lengthOf: (TrackComment) -> Long = { maxMs },
    onTimeOf: ((TrackComment, Long) -> Unit)? = null,
    /** Unterhaltung unter dem Kommentar */
    thread: @Composable (TrackComment) -> Unit = {},
) {
    if (comments.isEmpty()) return
    val c = MaterialTheme.colorScheme
    val open = comments.filter { !it.done }
    val done = comments.filter { it.done }
    var showDone by rememberFold(foldKey, false)
    @Composable
    fun Item(cm: TrackComment) {
        val pos = maxOf(0, cm.posMs + shiftMs(cm))
        val near = highlightMs != null && kotlin.math.abs(highlightMs - pos) < 2_000
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (near) c.tertiaryContainer else Color.Transparent)
                .combinedClickable(onClick = { onOpen(cm) }, onLongClick = { onEdit(cm) })
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Top,
        ) {
            CheckSquare(cm.done) { onToggle(cm) }
            Text(
                duration(pos),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (cm.done) c.onSurfaceVariant else c.primary,
                modifier = Modifier.padding(start = 10.dp, top = 2.dp).width(42.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    mentionText(cm.text, names, c.primary, lengthOf(cm), onTimeOf?.let { f -> { ms: Long -> f(cm, ms) } } ?: onTime),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (cm.done) c.onSurfaceVariant else c.onSurface,
                    textDecoration = if (cm.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isNew(cm)) {
                        TeTag("NEU", c.primary, filled = true, onFill = c.onPrimary)
                        Text(" ", style = MaterialTheme.typography.labelSmall)
                    }
                    Text(
                        (trackOf(cm)?.let { "$it · " }.orEmpty() + nameOf(cm.by)).uppercase(),
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant,
                    )
                }
                thread(cm)
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        open.forEach { Item(it) }
        if (done.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showDone = !showDone }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text(
                    "  ${done.size} erledigt" + if (done.any { isNew(it) || hasNews(it) }) " · NEU" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (showDone) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (showDone) "Zuklappen" else "Aufklappen",
                    tint = c.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (showDone) done.forEach { Item(it) }
        }
    }
}

/** Name und Symbol einer Spur festlegen. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun TrackDialog(heading: String, initial: TrackDef?, onDone: (String?, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var icon by remember { mutableStateOf(initial?.icon ?: "note") }
    fun save() { if (name.isNotBlank()) onDone(name.trim(), icon) }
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
                    keyboardOptions = doneKeyboard(),
                    keyboardActions = doneAction { save() },
                    modifier = Modifier.fillMaxWidth().submitOnEnter { save() },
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
            TextButton(onClick = ::save, enabled = name.isNotBlank()) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = { onDone(null, icon) }) { Text("Abbrechen") } },
    )
}

/** Aufnahmen aller [tracks] laden (mit Versatz) – im Haupt-Thread fertig; null = eine ließ sich nicht laden. */
internal fun loadMix(
    app: UiActions, band: Band, demo: DemoView, tracks: List<TrackDef>, done: (List<MixPlayer.Source>?) -> Unit,
) {
    val current = tracks.mapNotNull { t -> demo.current[t.id]?.let { t to it } }
    if (current.isEmpty()) return done(null)
    val sources = arrayOfNulls<MixPlayer.Source>(current.size)
    var left = current.size
    current.forEachIndexed { i, (t, u) ->
        app.demoAudio(band, u.file) { path ->
            runOnMain {
                if (path != null) sources[i] = MixPlayer.Source(t.id, t.name, path, demo.offsets[u.id] ?: 0)
                left--
                if (left == 0) done(sources.filterNotNull().takeIf { it.size == current.size })
            }
        }
    }
}

/**
 * Versatz einer Aufnahme: Aufnahmen zu laufender Musik kommen am Handy verzögert an (bei Bluetooth
 * deutlich). Nach links = früher. Wirkt im Mischpult, für alle in der Band.
 */
@Composable
internal fun OffsetRow(app: UiActions, band: Band, demo: DemoView, upload: TrackUpload) {
    val saved = demo.offsets[upload.id] ?: 0
    var ms by remember(upload.id, saved) { mutableStateOf(saved) }
    fun save(v: Long) {
        ms = v.coerceIn(-Demos.MAX_MOVE_MS, Demos.MAX_MOVE_MS)
        if (ms != saved) moveTrack(app, band, demo, upload, ms)
    }
    // In der Wellenform weiter verschoben: Regler reicht bis dorthin
    val max = maxOf(Demos.MAX_OFFSET_MS, kotlin.math.abs(saved)).toFloat()
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 4.dp)) {
        Text(
            "Versatz: " + when {
                ms == 0L -> "keiner"
                ms < 0 -> "${-ms} ms früher"
                else -> "$ms ms später"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { save(ms - 10) }) { Text("−", style = MaterialTheme.typography.titleLarge) }
            Slider(
                value = ms.toFloat(),
                onValueChange = { ms = kotlin.math.round(it / 5f).toLong() * 5 },
                onValueChangeFinished = { save(ms) },
                valueRange = -max..max,
                modifier = with(SwipeGuard) { Modifier.weight(1f).blocksPageSwipe() },
            )
            IconButton(onClick = { save(ms + 10) }) { Text("+", style = MaterialTheme.typography.titleLarge) }
        }
    }
}

/** Alle [tracks] zusammen ab [ms] abspielen; läuft das Mischpult schon, nur dorthin springen. */
internal fun playMixAt(
    app: UiActions, band: Band, demo: DemoView, tracks: List<TrackDef>, ms: Long, onError: (String) -> Unit,
    onLoaded: () -> Unit = {},
) {
    val mixer = AudioHub.mixer
    if (mixer.active && mixer.demoId == demo.id) {
        if (mixer.ready) {
            mixer.jumpTo(ms.coerceIn(0, maxOf(0, mixer.length)))
            if (mixer.paused) mixer.toggle()
        }
        return onLoaded()
    }
    loadMix(app, band, demo, tracks) { sources ->
        onLoaded()
        if (sources == null) {
            onError("Nicht alle Spuren konnten geladen werden: " + (app.demoProblem() ?: "unbekannter Fehler"))
        } else {
            AudioHub.playMix(
                NowPlaying(band.id, demo.id, demo.title, "Mischpult · " + if (tracks.size == 1) "1 Spur" else "${tracks.size} Spuren"),
                demo.id, sources, ms,
            )
        }
    }
}

/**
 * Versatz einer Aufnahme setzen (gilt für alle, sofort zu hören). Das Taktgitter bleibt dabei stehen:
 * Die „Eins“ hängt an den Aufnahmen und würde sonst mitwandern.
 */
internal fun moveTrack(app: UiActions, band: Band, demo: DemoView, upload: TrackUpload, ms: Long) {
    val ids = demo.tracks.filter { it.id != Demos.MIX && demo.current[it.id] != null }.map { it.id }
    val one = demo.mixDownbeat(ids)
    if (AudioHub.mixer.demoId == demo.id) AudioHub.mixer.setOffset(upload.trackId, ms)
    app.setTrackOffset(band, demo.id, upload.id, ms)
    if (one != null && upload.trackId in ids) app.setDownbeats(band, demo.id, mapOf(upload.id to one - ms))
}

/**
 * Kommentare aller Spuren im Mischpult (gewünscht 24.12.2026), nach Zeit sortiert und einklappbar. Der
 * Versatz ist eingerechnet; antippen springt im Mischpult an die Stelle, alle Spuren laufen weiter.
 */
@Composable
internal fun MixComments(
    app: UiActions, band: Band, me: Profile, demo: DemoView, tracks: List<TrackDef>, names: List<String>,
    seenBefore: Long, onError: (String) -> Unit, onEdit: (TrackUpload, TrackComment) -> Unit,
) {
    val owner = tracks.mapNotNull { t -> demo.current[t.id]?.let { u -> u.id to (t to u) } }.toMap()
    fun offset(cm: TrackComment) = demo.offsets[cm.uploadId] ?: 0
    val all = demo.comments.filter { it.uploadId in owner && it.id !in Undo.hidden }.sortedBy { it.posMs + offset(it) }
    if (all.isEmpty()) return
    val c = MaterialTheme.colorScheme
    var open by rememberFold("mix.comments", true)
    val mixer = AudioHub.mixer
    val mine = mixer.active && mixer.demoId == demo.id && mixer.ready
    fun seek(ms: Long) = playMixAt(app, band, demo, tracks, maxOf(0, ms), onError)
    fun fresh(cm: TrackComment) = cm.created > seenBefore && cm.by != me.id
    fun news(cm: TrackComment) = demo.repliesTo(cm.id).any { it.by != me.id && it.created > seenBefore }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = !open }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Instruments.Comment, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
        Text(
            "  Kommentare · ${all.count { !it.done }}" + if (!open && all.any { fresh(it) || news(it) }) " · NEU" else "",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f),
        )
        Icon(
            if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (open) "Kommentare zuklappen" else "Kommentare aufklappen",
        )
    }
    if (open) TrackComments(
        comments = all,
        foldKey = "mix.comments.done",
        nameOf = { nameOf(band, me, it) },
        names = names,
        isNew = ::fresh,
        highlightMs = if (mine) mixer.position else null,
        onOpen = { cm -> seek(cm.posMs + offset(cm)) },
        onToggle = { cm -> app.saveComment(band, demo.id, cm.copy(done = !cm.done)) },
        onEdit = { cm -> owner[cm.uploadId]?.let { onEdit(it.second, cm) } },
        hasNews = ::news,
        shiftMs = ::offset,
        trackOf = { cm -> owner[cm.uploadId]?.first?.name },
        lengthOf = { cm -> owner[cm.uploadId]?.second?.file?.durationMs ?: 0 },
        onTimeOf = { cm, ms -> seek(ms + offset(cm)) },
    ) { cm ->
        ReplyThread(app, band, me, demo, cm.id, cm.text, seenBefore, owner[cm.uploadId]?.second?.file?.durationMs ?: 0) { ms ->
            seek(ms + offset(cm))
        }
    }
}

/**
 * Mischpult: spielt alle Spuren gleichzeitig. Je Spur ein Lautstärke-Regler, M (stumm)
 * und S (solo – nur Solo-Spuren sind zu hören). Läuft wie Einzel-Aufnahmen in der App weiter.
 */
@Composable
internal fun MixerPanel(
    app: UiActions, band: Band, demo: DemoView, tracks: List<TrackDef>, onError: (String) -> Unit,
    /** Kommentare der Spuren, unten im Mischpult */
    comments: @Composable () -> Unit = {},
) {
    val mixer = AudioHub.mixer
    val mine = mixer.active && mixer.demoId == demo.id
    var loading by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    fun start() {
        loading = true
        playMixAt(app, band, demo, tracks, 0, onError) { loading = false }
    }
    Surface(color = c.surfaceContainerLow, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Instruments.Mix, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("MISCHPULT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant)
                    Text(
                        if (mine && mixer.ready) "${duration(mixer.position)} / ${duration(mixer.length)}"
                        else "Alle ${tracks.size} Spuren zusammen anhören",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (loading || (mine && !mixer.ready)) {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                } else {
                    if (mine) {
                        IconButton(onClick = { AudioHub.stop() }) { Icon(Icons.Default.Close, contentDescription = "Mischpult beenden") }
                    }
                    androidx.compose.material3.FilledIconButton(
                        onClick = { if (mine) mixer.toggle() else start() },
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Icon(
                            if (mine && !mixer.paused) Instruments.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (mine && !mixer.paused) "Pause" else "Alle abspielen",
                        )
                    }
                }
            }
            if (mine && mixer.ready) {
                val len = mixer.length.coerceAtLeast(1)
                Slider(
                    value = (mixer.position.toFloat() / len).coerceIn(0f, 1f),
                    onValueChange = { mixer.seek((it * len).toLong()) },
                    modifier = with(SwipeGuard) { Modifier.fillMaxWidth().blocksPageSwipe() },
                )
                val ids = tracks.map { it.id }
                LoopControls(mixer, demo.bpm, demo.mixDownbeat(ids)) { app.setDownbeats(band, demo.id, demo.mixDownbeatMarks(ids, it)) }
                val anySolo = mixer.channels.any { it.solo }
                mixer.channels.forEach { ch ->
                    // Ist diese Spur gerade zu hören? (läuft, nicht stumm, laut genug, Solo beachtet –
                    // und hat die Datei an dieser Stelle überhaupt Ton? Ableton-Spuren sind oft still)
                    val level = Loudness.at(ch.envelope, mixer.position - ch.offset)
                    val audible = !mixer.paused && !ch.mute && ch.volume > 0.01f && (!anySolo || ch.solo) &&
                        !Loudness.silent(level)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .padding(end = 6.dp)
                                .size(8.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                // Je lauter die Stelle, desto kräftiger der Punkt
                                .background(
                                    if (audible) c.primary.copy(alpha = (0.45f + 0.55f * (level ?: 1f)).coerceAtMost(1f))
                                    else c.outlineVariant,
                                ),
                        )
                        Text(
                            ch.name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (audible) FontWeight.Bold else FontWeight.Normal,
                            color = if (audible) c.onSurface else c.onSurfaceVariant.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(78.dp),
                        )
                        Slider(
                            value = ch.volume,
                            onValueChange = {
                                ch.volume = it
                                mixer.applyVolumes()
                            },
                            modifier = with(SwipeGuard) { Modifier.weight(1f).blocksPageSwipe() },
                        )
                        MixToggle("M", ch.mute, c.error) {
                            ch.mute = !ch.mute
                            mixer.applyVolumes()
                        }
                        MixToggle("S", ch.solo, c.tertiary) {
                            ch.solo = !ch.solo
                            mixer.applyVolumes()
                        }
                    }
                }
                Text(
                    "● = gerade Ton auf der Spur · M = stumm · S = solo (nur Solo-Spuren sind zu hören)",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant,
                )
            }
            comments()
        }
    }
}

/** Kleine Taste fürs Mischpult (M/S), leuchtet wenn an. */
@Composable
private fun MixToggle(label: String, on: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(start = 6.dp)
            .size(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (on) color else Color.Transparent)
            .border(1.5.dp, color, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (on) MaterialTheme.colorScheme.surface else color,
        )
    }
}

/** Filter als drei gleich breite Kacheln; zugeklappt nur eine Zeile mit der aktuellen Auswahl. */
@Composable
private fun FilterTiles(options: List<Pair<String, Int>>, selected: Int, onSelect: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    var open by rememberFold("demos.filter", true)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = !open }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (open) "Anzeigen" else "Anzeigen: ${options[selected].first} (${options[selected].second})",
                style = MaterialTheme.typography.labelLarge,
                color = if (!open && selected != 0) c.primary else c.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (open) "Filter zuklappen" else "Filter aufklappen",
                tint = c.onSurfaceVariant,
            )
        }
        if (open) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, (label, count) ->
                val on = i == selected
                Column(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(if (on) c.primary else c.surfaceContainerLow)
                        .clickable { onSelect(i) }
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("$count", style = MaterialTheme.typography.titleLarge, color = if (on) c.onPrimary else c.onSurface)
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (on) c.onPrimary else c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** TE-Kachel für einen Demo-Song: Taste mit Nummer, Titel und ein Pegel mit einem Segment je Spur. */
@Composable
private fun DemoTile(
    index: Int,
    demo: DemoView,
    key: Pair<Color, Color>,
    selected: Boolean,
    modifier: Modifier,
    /** „NEU“ oder „@DICH“ (seit dem letzten Öffnen) */
    badge: String? = null,
    /** Griff zum Verschieben (statt des Pfeils) */
    handle: Modifier? = null,
) {
    if (!isTeDesign) {
        ClassicDemoTile(index, demo, selected, modifier, badge, handle)
        return
    }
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
            .padding(start = if (handle != null) 2.dp else 10.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Griff links: rechts kam man beim Scrollen ständig aus Versehen daran (22.12.2026)
        if (handle != null) DragGrip(handle)
        Box(
            // Fertig = gefüllte Taste mit Haken, in Arbeit = nur der Rahmen
            Modifier.size(76.dp).clip(RoundedCornerShape(8.dp))
                .then(if (demo.finished) Modifier.background(bg) else Modifier.border(2.dp, bg, RoundedCornerShape(8.dp))),
            contentAlignment = Alignment.Center,
        ) {
            val onKey = if (demo.finished) fg else fgText
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(pad2(index + 1), style = MaterialTheme.typography.headlineMedium.copy(fontFamily = DotFont), color = onKey)
                Icon(
                    if (demo.finished) Icons.Default.Check else Instruments.Mix,
                    contentDescription = null,
                    tint = onKey,
                    modifier = Modifier.size(18.dp),
                )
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
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (demo.finished) TeTag("✓ FERTIG", bg, filled = true, onFill = fg) else TeTag("IN ARBEIT", fgText)
                // In Kachel-Textfarbe gefüllt: auf jeder Tastenfarbe sichtbar (auch auf Orange)
                if (badge != null) TeTag(badge, fgText, filled = true, onFill = c.surface)
                TeTag("$filled/${demo.tracks.size} SPUREN", fgText)
                factsText(demo)?.let { TeTag(it.uppercase(), fgText) }
                if (demo.snapshots.isNotEmpty()) TeTag("${demo.snapshots.size} STÄNDE", fgText)
            }
        }
        if (handle == null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Öffnen",
                tint = if (selected) c.onSecondaryContainer else c.onSurfaceVariant,
            )
        }
    }
}

/**
 * Klassische Kachel (Material): Karte mit Schatten, runder Kreis mit Nummer, normale Schrift,
 * Fortschrittsbalken für die Spuren und runde Etiketten. Gleiche Bedienung wie die TE-Kachel.
 */
@Composable
private fun ClassicDemoTile(
    index: Int,
    demo: DemoView,
    selected: Boolean,
    modifier: Modifier,
    badge: String?,
    handle: Modifier?,
) {
    val c = MaterialTheme.colorScheme
    val filled = demo.tracks.count { demo.current[it.id] != null }
    androidx.compose.material3.ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = if (selected) c.secondaryContainer else c.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().then(modifier)
                .padding(start = if (handle != null) 4.dp else 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (handle != null) {
                DragGrip(handle)
                Box(Modifier.width(4.dp))
            }
            Box(
                // Fertig = gefüllter Kreis, in Arbeit = nur der Rahmen
                Modifier.size(48.dp).clip(CircleShape)
                    .then(if (demo.finished) Modifier.background(c.primary) else Modifier.border(2.dp, c.outline, CircleShape)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (demo.finished) c.onPrimary else c.onSurface,
                )
            }
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        demo.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badge != null) {
                        androidx.compose.material3.Badge(
                            containerColor = c.error,
                            modifier = Modifier.padding(start = 8.dp),
                        ) { Text(sentenceCase(badge.removePrefix("● "))) }
                    }
                }
                TeTag(if (demo.finished) "✓ Fertig" else "In Arbeit", c.onSurface, filled = demo.finished)
                Text(
                    demo.uploads.maxOfOrNull { it.at }?.let { "Zuletzt ${date(it)}" } ?: "Noch leer",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { if (demo.tracks.isEmpty()) 0f else filled.toFloat() / demo.tracks.size },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                )
                Text(
                    "$filled von ${demo.tracks.size} Spuren" + factsText(demo)?.let { " · $it" }.orEmpty() +
                        if (demo.snapshots.isNotEmpty()) " · ${demo.snapshots.size} Stände" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.onSurfaceVariant,
                )
            }
            if (handle == null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Öffnen", tint = c.onSurfaceVariant)
            }
        }
    }
}

/** Speicherverbrauch der Band als Pegel (kostenloser Speicher: 1 GB). */
@Composable
private fun StorageMeter(band: Band, demos: List<DemoView>, ideas: List<DemoView>) {
    val c = MaterialTheme.colorScheme
    // Aufteilung nach Funktion (gewünscht 21.12.2026): Aufnahmen, Audio-Notizen, Schnittmengen-Listen
    val recordings = demos.sumOf { it.bytes }
    val notes = demos.sumOf { it.noteBytes }
    val blends = (band.myBlends + band.members.values.flatMap { it.blends })
        .filter { !it.deleted }.mapNotNull { it.file }.distinctBy { it.id }.sumOf { it.size }
    val ideaBytes = ideas.sumOf { it.bytes + it.noteBytes }
    val bytes = recordings + notes + ideaBytes + blends
    val mb = bytes / 1024.0 / 1024.0
    var open by rememberFold("demos.storage", false)
    fun size(b: Long): String = when {
        b >= 1024L * 1024 -> "${kotlin.math.round(b / 1024.0 / 1024.0 * 10) / 10.0} MB"
        b >= 1024 -> "${b / 1024} KB"
        else -> "$b B"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(c.surfaceContainerLow)
            .clickable { open = !open }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SPEICHER DER BAND", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(if (open) "WENIGER" else "AUFTEILUNG", style = MaterialTheme.typography.labelSmall, color = c.primary)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(kotlin.math.round(mb).toLong().toString(), style = MaterialTheme.typography.displaySmall)
            Text(" / 1024 MB", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(bottom = 6.dp))
        }
        SegmentMeter(filled = ((mb / 1024.0) * 12).toInt().coerceIn(if (bytes > 0) 1 else 0, 12), total = 12)
        if (open) {
            @Composable
            fun line(name: String, b: Long, strong: Boolean = false) = Row {
                Text(
                    name,
                    style = if (strong) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(size(b) + if (bytes > 0) " · ${(b * 100 / bytes)} %" else "", style = MaterialTheme.typography.bodySmall)
            }
            line("Demo-Aufnahmen", recordings, true)
            line("Audio-Notizen", notes, true)
            line("Songideen", ideaBytes, true)
            line("Musik-Schnittmenge (Songlisten)", blends, true)
            Text("JE SONG", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            demos.map { it.title to it.bytes + it.noteBytes }.sortedByDescending { it.second }.forEach { (t, b) ->
                line(t, b)
            }
        }
    }
}
