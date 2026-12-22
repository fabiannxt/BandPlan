package io.github.fabiannxt.bandplan.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoNote
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.TrackComment
import io.github.fabiannxt.bandplan.data.TrackUpload
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.nowMs

/*
 * Seitenleiste „Notizen & Ideen“ zu einem Song: kommt von rechts herein,
 * Notizen lassen sich anlegen, abhaken, ändern und löschen – für die ganze Band.
 */

@Composable
fun NotesPanel(
    app: UiActions,
    band: Band,
    me: Profile,
    demo: DemoView,
    open: Boolean,
    /** Was danach von anderen kam, ist „NEU“ */
    newSince: Long = Long.MAX_VALUE,
    /** Zeit angetippt: diese Aufnahme ab dieser Stelle spielen */
    onJump: (TrackUpload, Long) -> Unit = { _, _ -> },
    onClose: () -> Unit,
) {
    BackHandler(enabled = open) { onClose() }
    // Abdunkeln dahinter; Tippen schließt
    AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        )
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        AnimatedVisibility(
            open,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            var drag by remember { mutableStateOf(0f) }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.86f)
                    .widthIn(max = 440.dp)
                    // Nach rechts wischen schließt
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = { if (drag > 60.dp.toPx()) onClose() },
                        ) { _, amount -> drag += amount }
                    },
            ) {
                NotesContent(app, band, me, demo, newSince, onJump, onClose)
            }
        }
    }
}

@Composable
private fun NotesContent(
    app: UiActions, band: Band, me: Profile, demo: DemoView, newSince: Long,
    onJump: (TrackUpload, Long) -> Unit, onClose: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val notes = demo.notes.filter { it.id !in Undo.hidden }
    val comments = demo.comments.filter { it.id !in Undo.hidden }
    val openNotes = notes.filter { !it.done }
    val doneNotes = notes.filter { it.done }
    // Kommentare an Aufnahmen gehören mit dazu (abhakbar wie Notizen)
    val openComments = comments.filter { !it.done }
    val doneComments = comments.filter { it.done }
    val total = notes.size + comments.size
    val doneCount = doneNotes.size + doneComments.size
    var text by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<DemoNote?>(null) }
    var editingComment by remember { mutableStateOf<TrackComment?>(null) }
    val noteConfirm = rememberConfirm()
    fun who(id: String) = if (id == me.id) me.name else band.members[id]?.name ?: "?"
    val names = remember(band) { bandNames(band, me) }
    val others = remember(band) { band.members.values.map { it.name } }
    /** Ein Eintrag der Liste: Notiz oder Kommentar, nach Anlegezeit sortiert */
    fun entries(notes: List<DemoNote>, comments: List<TrackComment>): List<Pair<Long, Any>> =
        (notes.map { it.created to (it as Any) } + comments.map { it.created to (it as Any) }).sortedBy { it.first }
    /** Zur Stelle springen; die Notizen gehen zu, damit man die laufende Spur sieht */
    fun jump(u: TrackUpload, ms: Long) {
        onJump(u, ms.coerceAtLeast(1))
        onClose()
    }
    fun answered(id: String) = demo.repliesTo(id).any { it.by != me.id && it.created > newSince }
    @Composable
    fun Thread(id: String, text: String, u: TrackUpload?) =
        ReplyThread(app, band, me, demo, id, text, newSince, u?.file?.durationMs ?: 0, u?.let { up -> { ms: Long -> jump(up, ms) } })
    @Composable
    fun Entry(e: Any) {
        when (e) {
            is DemoNote -> NoteRow(
                e.text, e.done,
                (if (e.audio != null) "AUDIO · " + duration(e.audio.durationMs) + " · " else "") +
                    "${who(e.by).uppercase()} · ${shortDateTimeText(e.created)}",
                names = names, isNew = e.by != me.id && e.created > newSince,
                leading = e.audio?.let { audio -> { AudioNoteButton(app, band, demo, e, audio) } },
                onToggle = { app.saveNote(band, demo.id, e.copy(done = !e.done)) },
                // Notizen gehören zum ganzen Song: Zeiten meinen die Spur „Gesamt“
                maxMs = demo.songUpload?.file?.durationMs ?: 0,
                onTime = demo.songUpload?.let { u -> { ms: Long -> jump(u, ms) } },
                thread = { Thread(e.id, e.text, demo.songUpload) },
            ) { editing = e }
            is TrackComment -> {
                val u = demo.upload(e.uploadId)
                val track = demo.tracks.firstOrNull { it.id == u?.trackId }?.name ?: "Spur"
                NoteRow(
                    e.text, e.done,
                    "${track.uppercase()} · ${duration(e.posMs)} · ${who(e.by).uppercase()}",
                    marker = duration(e.posMs),
                    names = names,
                    isNew = e.by != me.id && e.created > newSince,
                    onToggle = { app.saveComment(band, demo.id, e.copy(done = !e.done)) },
                    onMarker = u?.let { up -> { jump(up, e.posMs) } },
                    maxMs = u?.file?.durationMs ?: 0,
                    onTime = u?.let { up -> { ms: Long -> jump(up, ms) } },
                    thread = { Thread(e.id, e.text, u) },
                ) { editingComment = e }
            }
        }
    }
    var showDone by rememberFold("notes.done", false)
    var recording by remember { mutableStateOf(false) }
    var audioBusy by remember { mutableStateOf(false) }
    if (recording) {
        RecordDialog(
            trackName = "Audio-Notiz",
            onUpload = { file, note ->
                recording = false
                audioBusy = true
                // Text aus dem Eingabefeld gilt mit, falls die Notiz im Dialog leer bleibt
                val t = note.ifBlank { text }
                app.addAudioNote(band, demo.id, file, t) { runOnMain { audioBusy = false } }
                if (note.isBlank()) text = ""
            },
            bpm = demo.bpm,
            onClose = { recording = false },
        )
    }

    fun add() {
        val t = text.trim()
        if (t.isEmpty()) return
        val now = nowMs()
        app.saveNote(band, demo.id, DemoNote(newId(), t.take(500), by = me.id, created = now))
        text = ""
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Kopf: Titel wie ein Geräte-Display
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "NOTIZEN",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = DotFont),
                    color = c.primary,
                )
                Text(
                    demo.title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            TeTag("${openNotes.size + openComments.size} OFFEN", c.onSurfaceVariant)
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Schließen") }
        }
        // Tonart und Tempo gehören mit zu den Notizen (gewünscht 22.12.2026)
        SongFacts(app, band, demo)
        // Zähler als Pegel: wie viel ist erledigt?
        if (total > 0) {
            val segs = total.coerceIn(1, 12)
            SegmentMeter(
                filled = (doneCount * segs + total / 2) / total,
                total = segs,
                height = 8.dp,
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            )
        }
        // Neue Notiz
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Idee oder Notiz … (@Name erwähnt jemanden)") },
                modifier = Modifier.weight(1f).submitOnEnter { add() },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { add() }),
            )
            IconButton(
                onClick = ::add,
                enabled = text.isNotBlank(),
                modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (text.isNotBlank()) c.primary else c.surfaceContainerHighest),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Hinzufügen",
                    tint = if (text.isNotBlank()) c.onPrimary else c.onSurfaceVariant,
                )
            }
        }

        // Audio-Notiz aufnehmen (gewünscht 18.12.2026): Aufnahme + Text, abhakbar wie Notizen
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = { recording = true }, enabled = !audioBusy) {
                Icon(Instruments.Record, contentDescription = null)
                Text("  Audio-Notiz aufnehmen")
            }
            if (audioBusy) Text("wird hochgeladen …", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
        // Zeigt, dass man jemanden erwähnen kann (@Name); die Person sieht es in den Neuigkeiten
        MentionChips(others) { n -> text = appendMention(text, n) }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (total == 0) {
                Text(
                    "Noch keine Notizen. Schreib Ideen zum Song auf – z. B. „Bridge halbes Tempo?“ " +
                        "oder „Bass im Refrain höher“. Kommentare an Aufnahmen erscheinen hier auch. " +
                        "Alle in der Band sehen sie, können antworten und sie abhaken. " +
                        "Zeiten wie 1:23 kann man antippen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, end = 8.dp),
                )
            }
            entries(openNotes, openComments).forEach { (_, e) -> Entry(e) }
            if (doneCount > 0) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showDone = !showDone }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "ERLEDIGT · $doneCount" +
                            if ((doneNotes.map { it.id } + doneComments.map { it.id }).any { answered(it) }) " · NEU" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        if (showDone) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (showDone) "Zuklappen" else "Aufklappen",
                        tint = c.onSurfaceVariant,
                    )
                }
                if (showDone) entries(doneNotes, doneComments).forEach { (_, e) -> Entry(e) }
            }
        }
        Text(
            "Nach rechts wischen schließt",
            style = MaterialTheme.typography.labelSmall,
            color = c.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }

    editingComment?.let { cm ->
        CommentDialog(
            posMs = cm.posMs,
            initial = cm,
            names = others,
            onSave = { t -> app.saveComment(band, demo.id, cm.copy(text = t)) },
            onDelete = {
                noteConfirm.delete(
                    "Kommentar löschen?", repliesGoneToo(demo, cm.id), undoText = "Kommentar gelöscht", ids = setOf(cm.id),
                ) {
                    app.saveComment(band, demo.id, cm.copy(text = "", deleted = true))
                }
            },
        ) { editingComment = null }
    }
    editing?.let { n ->
        var edit by remember(n.id) { mutableStateOf(n.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Notiz") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = edit,
                        onValueChange = { edit = it.take(500) },
                        modifier = Modifier.fillMaxWidth().submitOnEnter {
                            if (edit.isNotBlank() && edit != n.text) app.saveNote(band, demo.id, n.copy(text = edit.trim()))
                            editing = null
                        },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    MentionChips(others) { n -> edit = appendMention(edit, n) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (edit.isNotBlank() && edit != n.text) app.saveNote(band, demo.id, n.copy(text = edit.trim()))
                    editing = null
                }) { Text("Speichern") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        // Gelöscht: Text leeren, damit nichts übrig bleibt
                        noteConfirm.delete(
                            "Notiz löschen?", repliesGoneToo(demo, n.id), undoText = "Notiz gelöscht", ids = setOf(n.id),
                        ) {
                            app.saveNote(band, demo.id, n.copy(text = "", deleted = true))
                        }
                        editing = null
                    }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { editing = null }) { Text("Abbrechen") }
                }
            },
        )
    }
}

/** Eine Notiz oder ein Kommentar: eckiges Kästchen zum Abhaken, Text (antippen zum Ändern), Herkunft. */
@Composable
internal fun NoteRow(
    text: String,
    done: Boolean,
    meta: String,
    marker: String? = null,
    names: List<String> = emptyList(),
    isNew: Boolean = false,
    /** Z. B. Abspielknopf einer Audio-Notiz */
    leading: (@Composable () -> Unit)? = null,
    onToggle: () -> Unit,
    /** Zeitmarke antippen: an die Stelle springen */
    onMarker: (() -> Unit)? = null,
    maxMs: Long = 0,
    /** Zeit im Text antippen */
    onTime: ((Long) -> Unit)? = null,
    /** Unterhaltung darunter */
    thread: @Composable () -> Unit = {},
    onEdit: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (done) Color.Transparent else c.surfaceContainerHigh)
            .clickable(onClick = onEdit)
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CheckSquare(done, onToggle)
        leading?.let { Box(Modifier.padding(start = 8.dp)) { it() } }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (marker != null) {
                    // Kommentar an einer Aufnahme: Zeitmarke wie ein Etikett
                    Box(
                        if (onMarker == null) Modifier
                        else Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "An dieser Stelle abspielen", onClick = onMarker),
                    ) { TeTag(if (onMarker != null) "▶ $marker" else marker, c.tertiary) }
                    Text(" ", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    mentionText(text, names, c.primary, maxMs, onTime),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (done) c.onSurfaceVariant else c.onSurface,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
            }
            Text(
                (if (isNew) "NEU · " else "") + meta,
                style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant,
                fontWeight = FontWeight.Normal,
                modifier = Modifier.padding(top = 2.dp),
            )
            thread()
        }
    }
}

/** Eckiges Kästchen zum Abhaken (Notizen und Kommentare). */
@Composable
internal fun CheckSquare(done: Boolean, onToggle: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .padding(top = 1.dp)
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .then(
                if (done) Modifier.background(c.primary)
                else Modifier.border(2.dp, c.primary, RoundedCornerShape(5.dp)),
            )
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Default.Check, contentDescription = "Erledigt", tint = c.onPrimary, modifier = Modifier.size(16.dp))
    }
}

/** Abspielen einer Audio-Notiz (lädt die verschlüsselte Datei bei Bedarf). */
@Composable
private fun AudioNoteButton(
    app: UiActions,
    band: Band,
    demo: DemoView,
    note: DemoNote,
    audio: io.github.fabiannxt.bandplan.data.DemoFile,
) {
    var loading by remember { mutableStateOf(false) }
    val playing = !AudioHub.mixing && AudioHub.player.playing == note.id
    IconButton(
        onClick = {
            if (playing) {
                AudioHub.toggle()
            } else {
                loading = true
                app.demoAudio(band, audio) { path ->
                    runOnMain {
                        loading = false
                        if (path != null) AudioHub.play(NowPlaying(band.id, demo.id, demo.title, "Audio-Notiz"), note.id, path)
                    }
                }
            }
        },
        modifier = Modifier.size(36.dp),
    ) {
        if (loading) {
            androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                if (playing && AudioHub.isPlaying) Instruments.Pause else Icons.Default.PlayArrow,
                contentDescription = if (playing) "Pause" else "Abspielen",
            )
        }
    }
}
