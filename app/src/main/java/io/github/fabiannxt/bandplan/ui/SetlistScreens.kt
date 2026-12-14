package io.github.fabiannxt.bandplan.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.PlaylistLink
import io.github.fabiannxt.bandplan.data.SetlistView
import io.github.fabiannxt.bandplan.data.Setlists
import io.github.fabiannxt.bandplan.data.SongInfo
import java.util.UUID

/** Musikdienste mit Anzeigenamen. */
val MusicServices = listOf("spotify" to "Spotify", "tidal" to "Tidal")

fun serviceName(id: String) = MusicServices.firstOrNull { it.first == id }?.second ?: id

private fun duration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/**
 * Liste mit Spotify/Tidal verknüpfen. Ist der Dienst noch nicht verbunden, öffnet
 * sich zuerst die Anmeldung im Browser; danach wird automatisch verknüpft.
 */
@Composable
fun rememberLinker(app: UiActions): (Band, String, String) -> Unit {
    val context = LocalContext.current
    return remember(app) {
        { band, listId, service ->
            if (app.musicConnected(service)) {
                app.linkSetlist(band, listId, service)
            } else {
                app.musicLoginUrl(service, "${band.id}/$listId")?.let {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)))
                }
            }
        }
    }
}

/** Knöpfe „In Spotify/Tidal übernehmen“ (nur eingerichtete Dienste). */
@Composable
fun LinkButtons(app: UiActions, onLink: (String) -> Unit) {
    val services = MusicServices.filter { app.musicConfigured(it.first) }
    if (services.isEmpty()) {
        Text(
            "Spotify/Tidal sind in dieser Version noch nicht eingerichtet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        services.forEach { (id, name) ->
            OutlinedButton(onClick = { onLink(id) }) { Text("In $name") }
        }
    }
}

// ───────────────────────── Übersicht ─────────────────────────

@Composable
fun SetlistsScreen(
    app: UiActions,
    band: Band,
    lists: List<SetlistView>,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    Page(
        title = "Setlists",
        onBack = onBack,
        actions = {
            IconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, contentDescription = "Neue Liste") }
            InfoButton(
                "Setlists",
                "Hier plant ihr Setlists und Songs, die ihr spielen könntet. Alle Mitglieder können " +
                    "Listen anlegen und Songs hinzufügen, entfernen oder umsortieren. Löschen dürfen " +
                    "nur, wer die Liste angelegt hat, Gründer und Co-Gründer. Jede Liste kann jedes " +
                    "Mitglied als eigene Playlist in Spotify oder Tidal übernehmen – Änderungen " +
                    "werden in beide Richtungen abgeglichen, solange BandPlan offen ist.",
            )
        },
    ) {
        if (lists.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Noch keine Listen", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Leg eine Setlist oder eine Liste mit Song-Ideen an.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("  Neue Liste")
                }
            }
        } else {
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                lists.forEach { l ->
                    val link = band.myLinks[l.id]
                    ListItem(
                        headlineContent = { Text(l.title) },
                        supportingContent = {
                            Text(
                                "${l.songs.size} Songs · ${duration(Setlists.totalMs(l))} · von ${l.creatorName}" +
                                    (link?.let { " · in ${serviceName(it.service)}" } ?: ""),
                            )
                        },
                        modifier = Modifier.clickable { onOpen(l.id) },
                        colors = transparentItem(),
                    )
                }
            }
        }
    }
    if (creating) {
        TitleDialog("Neue Liste", "") { title ->
            creating = false
            if (title != null) onOpen(app.createSetlist(band, title))
        }
    }
}

@Composable
private fun TitleDialog(heading: String, initial: String, onDone: (String?) -> Unit) {
    var title by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(heading) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text("Titel") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onDone(title.trim()) }, enabled = title.isNotBlank()) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Abbrechen") } },
    )
}

// ───────────────────────── Eine Liste ─────────────────────────

@Composable
fun SetlistScreen(
    app: UiActions,
    band: Band,
    list: SetlistView,
    link: PlaylistLink?,
    canDelete: Boolean,
    onBack: () -> Unit,
    onAddSong: () -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val linker = rememberLinker(app)

    Page(
        title = list.title,
        onBack = onBack,
        actions = {
            IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, contentDescription = "Umbenennen") }
            if (canDelete) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Liste löschen", tint = MaterialTheme.colorScheme.error)
                }
            }
        },
    ) {
        Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (link != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Als Playlist in ${serviceName(link.service)} – wird abgeglichen",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { app.unlinkSetlist(band, list.id) }) { Text("Lösen") }
                    }
                } else {
                    Text("Als eigene Playlist übernehmen", style = MaterialTheme.typography.labelLarge)
                    LinkButtons(app) { service -> linker(band, list.id, service) }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${list.songs.size} Songs · ${duration(Setlists.totalMs(list))}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onAddSong) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Song")
            }
        }

        if (list.songs.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                list.songs.forEachIndexed { i, song ->
                    ListItem(
                        leadingContent = {
                            Text("${i + 1}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(24.dp))
                        },
                        headlineContent = { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Text(
                                listOf(song.artist, if (song.durationMs > 0) duration(song.durationMs) else "")
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = {
                            Row {
                                IconButton(
                                    onClick = {
                                        val o = list.orders
                                        val order = if (i >= 2) (o[i - 2] + o[i - 1]) / 2 else o[i - 1] - 1
                                        app.moveSong(band, list.id, song, order)
                                    },
                                    enabled = i > 0,
                                ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Nach oben") }
                                IconButton(
                                    onClick = {
                                        val o = list.orders
                                        val order = if (i + 2 < o.size) (o[i + 1] + o[i + 2]) / 2 else o[i + 1] + 1
                                        app.moveSong(band, list.id, song, order)
                                    },
                                    enabled = i < list.songs.size - 1,
                                ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Nach unten") }
                                IconButton(onClick = { app.removeSong(band, list.id, song) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Entfernen")
                                }
                            }
                        },
                        colors = transparentItem(),
                    )
                }
            }
        }
    }

    if (renaming) {
        TitleDialog("Umbenennen", list.title) { title ->
            renaming = false
            if (title != null && title != list.title) app.renameSetlist(band, list.id, title)
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("„${list.title}“ löschen?") },
            text = { Text("Die Liste verschwindet für alle – auch die verknüpften Playlists werden gelöscht.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; app.deleteSetlist(band, list.id); onBack() }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

// ───────────────────────── Song hinzufügen ─────────────────────────

@Composable
fun SongSearchScreen(
    app: UiActions,
    band: Band,
    list: SetlistView,
    onBack: () -> Unit,
) {
    val connected = MusicServices.filter { app.musicConnected(it.first) }
    var service by rememberSaveable { mutableStateOf(connected.firstOrNull()?.first) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongInfo>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var manualTitle by rememberSaveable { mutableStateOf("") }
    var manualArtist by rememberSaveable { mutableStateOf("") }
    val inList = list.songs.map { it.key }.toSet()

    fun search() {
        val s = service ?: return
        if (query.isBlank()) return
        loading = true
        failed = false
        app.searchSongs(s, query.trim()) { found ->
            loading = false
            failed = found == null
            results = found.orEmpty()
        }
    }

    Page("Song hinzufügen", onBack) {
        if (connected.isNotEmpty()) {
            if (connected.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    connected.forEach { (id, name) ->
                        FilterChip(selected = service == id, onClick = { service = id; results = null }, label = { Text(name) })
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Suche in ${serviceName(service ?: "")}") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { search() }) { Icon(Icons.Default.Search, contentDescription = "Suchen") }
                },
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { search() }),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (loading) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            if (failed) Text("Die Suche hat nicht geklappt.", color = MaterialTheme.colorScheme.error)
            results?.let { found ->
                if (found.isEmpty() && !failed) Text("Nichts gefunden.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                    found.forEach { song ->
                        val added = song.key in inList
                        ListItem(
                            headlineContent = { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    listOf(song.artist, if (song.durationMs > 0) duration(song.durationMs) else "")
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { if (!added) app.addSong(band, list.id, song) }, enabled = !added) {
                                    Icon(if (added) Icons.Default.Check else Icons.Default.Add, contentDescription = "Hinzufügen")
                                }
                            },
                            colors = transparentItem(),
                        )
                    }
                }
            }
        } else {
            Text(
                "Verbinde Spotify oder Tidal in den Einstellungen, um Songs zu suchen. " +
                    "Du kannst Songs aber auch von Hand eintragen.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionTitle("Von Hand eintragen") {
            InfoButton(
                "Von Hand",
                "Für Songs, die es bei Spotify/Tidal nicht gibt (z. B. eigene Songs). " +
                    "Sie erscheinen in der Band-Liste, aber nicht in den Playlists.",
            )
        }
        OutlinedTextField(
            value = manualTitle,
            onValueChange = { manualTitle = it.take(80) },
            label = { Text("Titel") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = manualArtist,
            onValueChange = { manualArtist = it.take(80) },
            label = { Text("Interpret (freiwillig)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = {
                app.addSong(band, list.id, SongInfo("manual:${UUID.randomUUID()}", manualTitle.trim(), manualArtist.trim()))
                manualTitle = ""
                manualArtist = ""
            },
            enabled = manualTitle.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Hinzufügen") }
    }
}
