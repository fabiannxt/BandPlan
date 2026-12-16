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
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.nowMs

/*
 * Seitenleiste „Notizen & Ideen“ zu einem Song: kommt von rechts herein,
 * Notizen lassen sich anlegen, abhaken, ändern und löschen – für die ganze Band.
 */

/**
 * Schmaler, unsichtbarer Streifen am rechten Rand: nach links wischen öffnet die Notizen.
 * Gehört als letztes Element über den Inhalt (in einer Box).
 */
@Composable
fun NotesEdgeHandle(onOpen: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        Box(
            Modifier
                .width(14.dp)
                .fillMaxHeight(0.7f)
                .pointerInput(Unit) {
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onDragEnd = { if (dx < -40.dp.toPx()) onOpen() },
                    ) { change, amount ->
                        change.consume()
                        dx += amount
                    }
                },
        )
    }
}

@Composable
fun NotesPanel(
    app: UiActions,
    band: Band,
    me: Profile,
    demo: DemoView,
    open: Boolean,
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
                NotesContent(app, band, me, demo, onClose)
            }
        }
    }
}

@Composable
private fun NotesContent(app: UiActions, band: Band, me: Profile, demo: DemoView, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val openNotes = demo.notes.filter { !it.done }
    val doneNotes = demo.notes.filter { it.done }
    var text by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<DemoNote?>(null) }
    var showDone by rememberFold("notes.done", false)

    fun add() {
        val t = text.trim()
        if (t.isEmpty()) return
        val now = nowMs()
        app.saveNote(band, demo.id, DemoNote(newId(), t.take(500), by = me.id, created = now))
        text = ""
    }
    fun who(id: String) = if (id == me.id) me.name else band.members[id]?.name ?: "?"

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
            TeTag("${openNotes.size} OFFEN", c.onSurfaceVariant)
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Schließen") }
        }
        // Zähler als Pegel: wie viel ist erledigt?
        if (demo.notes.isNotEmpty()) {
            val total = demo.notes.size.coerceIn(1, 12)
            SegmentMeter(
                filled = (doneNotes.size * total + demo.notes.size / 2) / demo.notes.size,
                total = total,
                height = 8.dp,
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            )
        }
        // Neue Notiz
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Idee oder Notiz …") },
                modifier = Modifier.weight(1f),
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

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (demo.notes.isEmpty()) {
                Text(
                    "Noch keine Notizen. Schreib Ideen zum Song auf – z. B. „Bridge halbes Tempo?“ " +
                        "oder „Bass im Refrain höher“. Alle in der Band sehen sie und können sie abhaken.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, end = 8.dp),
                )
            }
            openNotes.forEach { n ->
                NoteRow(n, who(n.by), onToggle = { app.saveNote(band, demo.id, n.copy(done = true)) }) { editing = n }
            }
            if (doneNotes.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showDone = !showDone }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "ERLEDIGT · ${doneNotes.size}",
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
                if (showDone) {
                    doneNotes.forEach { n ->
                        NoteRow(n, who(n.by), onToggle = { app.saveNote(band, demo.id, n.copy(done = false)) }) { editing = n }
                    }
                }
            }
        }
        Text(
            "Nach rechts wischen schließt",
            style = MaterialTheme.typography.labelSmall,
            color = c.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }

    editing?.let { n ->
        var edit by remember(n.id) { mutableStateOf(n.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Notiz") },
            text = {
                OutlinedTextField(
                    value = edit,
                    onValueChange = { edit = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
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
                        app.saveNote(band, demo.id, n.copy(text = "", deleted = true))
                        editing = null
                    }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { editing = null }) { Text("Abbrechen") }
                }
            },
        )
    }
}

/** Eine Notiz: eckiges Kästchen zum Abhaken, Text (antippen zum Ändern), wer/wann. */
@Composable
private fun NoteRow(n: DemoNote, who: String, onToggle: () -> Unit, onEdit: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (n.done) Color.Transparent else c.surfaceContainerHigh)
            .clickable(onClick = onEdit)
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .then(
                    if (n.done) Modifier.background(c.primary)
                    else Modifier.border(2.dp, c.primary, RoundedCornerShape(5.dp)),
                )
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (n.done) Icon(Icons.Default.Check, contentDescription = "Erledigt", tint = c.onPrimary, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                n.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (n.done) c.onSurfaceVariant else c.onSurface,
                textDecoration = if (n.done) TextDecoration.LineThrough else null,
            )
            Text(
                "${who.uppercase()} · ${shortDateTimeText(n.created)}",
                style = MaterialTheme.typography.labelSmall,
                color = c.onSurfaceVariant,
                fontWeight = FontWeight.Normal,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
