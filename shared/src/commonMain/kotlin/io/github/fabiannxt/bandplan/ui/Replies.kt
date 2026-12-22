package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.CommentReply
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.Persons
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.nowMs

/** So viele Antworten sind sofort zu sehen, ältere klappt man auf. */
private const val SHOWN_REPLIES = 4

/**
 * Unterhaltung unter einem Kommentar oder einer Notiz (gewünscht 22.12.2026): Antworten der Band,
 * darunter „Antworten“. Eigene Antwort antippen = ändern oder löschen, fremde = darauf antworten.
 */
@Composable
internal fun ReplyThread(
    app: UiActions,
    band: Band,
    me: Profile,
    demo: DemoView,
    /** Kommentar oder Notiz mit dieser Kennung und diesem Text */
    parentId: String,
    parentText: String,
    /** Was danach von anderen kam, ist „NEU“ */
    newSince: Long,
    maxMs: Long = 0,
    onTime: ((Long) -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val confirm = rememberConfirm()
    val names = remember(band) { bandNames(band, me) }
    val partner = remember(band) { Persons.partner(band, me, me.id) }
    val replies = demo.repliesTo(parentId).filter { it.id !in Undo.hidden }
    var all by remember(parentId) { mutableStateOf(false) }
    var editing by remember(parentId) { mutableStateOf<CommentReply?>(null) }
    /** Neue Antwort: Text, mit dem das Feld beginnt */
    var writing by remember(parentId) { mutableStateOf<String?>(null) }
    fun who(id: String) = if (id == me.id) me.name else band.members[id]?.name ?: "?"

    Column(Modifier.fillMaxWidth()) {
        val hidden = if (all) 0 else (replies.size - SHOWN_REPLIES).coerceAtLeast(0)
        if (hidden > 0) SmallAction(if (hidden == 1) "1 ältere Antwort zeigen" else "$hidden ältere Antworten zeigen") { all = true }
        replies.drop(hidden).forEach { r ->
            key(r.id) {
                val mine = r.by == me.id || r.by == partner
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { if (mine) editing = r else writing = appendMention("", who(r.by)) }
                        // Strich links: gehört zum Kommentar darüber
                        .drawBehind { drawRect(if (mine) c.primary else c.outlineVariant, size = Size(2.dp.toPx(), size.height)) },
                ) {
                    Column(Modifier.weight(1f).padding(start = 12.dp, top = 2.dp, bottom = 2.dp)) {
                        Text(
                            mentionText(r.text, names, c.primary, maxMs, onTime),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.onSurface,
                        )
                        Text(
                            (if (r.by != me.id && r.created > newSince) "NEU · " else "") +
                                "${who(r.by).uppercase()} · ${shortDateTimeText(r.created)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Normal,
                            color = c.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        SmallAction("Antworten") { writing = "" }
    }

    writing?.let { start ->
        ReplyDialog("Antworten", parentText, start, band, onSave = { t ->
            app.saveReply(band, demo.id, CommentReply(newId(), parentId, t, by = me.id, created = nowMs()))
        }) { writing = null }
    }
    editing?.let { r ->
        ReplyDialog(
            "Antwort ändern", parentText, r.text, band,
            onSave = { t -> if (t != r.text) app.saveReply(band, demo.id, r.copy(text = t)) },
            onDelete = {
                confirm.delete("Antwort löschen?", undoText = "Antwort gelöscht", ids = setOf(r.id)) {
                    app.saveReply(band, demo.id, r.copy(text = "", deleted = true))
                }
            },
        ) { editing = null }
    }
}

/** Hinweis beim Löschen eines Kommentars oder einer Notiz: Die Unterhaltung geht mit. */
internal fun repliesGoneToo(demo: DemoView, parentId: String): String? = when (val n = demo.repliesTo(parentId).size) {
    0 -> null
    1 -> "Die Antwort darauf verschwindet mit."
    else -> "Die $n Antworten darauf verschwinden mit."
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
    )
}

@Composable
private fun ReplyDialog(
    title: String,
    parentText: String,
    initial: String,
    band: Band,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val others = remember(band) { band.members.values.map { it.name } }
    fun save() {
        if (text.isBlank()) return
        onSave(text.trim())
        onClose()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (parentText.isNotBlank()) {
                    Text(
                        "„$parentText“",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(500) },
                    placeholder = { Text("Deine Antwort – Zeiten wie 1:23 kann man antippen") },
                    modifier = Modifier.fillMaxWidth().submitOnEnter { save() },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                MentionChips(others) { n -> text = appendMention(text, n) }
            }
        },
        confirmButton = { TextButton(onClick = ::save, enabled = text.isNotBlank()) { Text("Speichern") } },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = {
                        onDelete()
                        onClose()
                    }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onClose) { Text("Abbrechen") }
            }
        },
    )
}
