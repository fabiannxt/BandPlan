package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * „Rückgängig“ statt Rückfrage: Gelöschtes verschwindet sofort aus der Anzeige, gelöscht wird
 * aber erst nach ein paar Sekunden. Wer in der Zeit „Rückgängig“ tippt, hat nichts verloren.
 */
object Undo {
    class Pending(val text: String, val ids: Set<String>, val commit: () -> Unit)

    var pending by mutableStateOf<Pending?>(null)
        private set

    /** Kennungen, die gerade wie gelöscht aussehen sollen */
    val hidden: Set<String> get() = pending?.ids ?: emptySet()

    /** Löschen anbieten: [commit] läuft nach [DELAY_MS], außer es wird rückgängig gemacht. */
    fun offer(text: String, ids: Set<String>, commit: () -> Unit) {
        commitNow() // ein vorheriges Löschen jetzt ausführen
        pending = Pending(text, ids, commit)
    }

    fun undo() {
        pending = null
    }

    /** Sofort ausführen (z. B. wenn die App in den Hintergrund geht). */
    fun commitNow() {
        val p = pending ?: return
        pending = null
        p.commit()
    }

    const val DELAY_MS = 5_000L
}

/** Leiste unten: „… gelöscht · Rückgängig“ – nur solange etwas zum Rückgängigmachen da ist. */
@Composable
internal fun UndoHost() {
    val p = Undo.pending ?: return
    LaunchedEffect(p) {
        kotlinx.coroutines.delay(Undo.DELAY_MS)
        if (Undo.pending === p) Undo.commitNow()
    }
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(p.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
            TextButton(onClick = { Undo.undo() }) {
                Text("RÜCKGÄNGIG", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}
