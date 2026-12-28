package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.PlaylistLink
import io.github.fabiannxt.bandplan.data.SetlistView
import io.github.fabiannxt.bandplan.data.Setlists
import io.github.fabiannxt.bandplan.data.SongInfo
import io.github.fabiannxt.bandplan.data.linksFor
import androidx.compose.material3.Surface

/** Musikdienste mit Anzeigenamen. */
val MusicServices = listOf("spotify" to "Spotify", "tidal" to "Tidal")

/** Anzeigename eines Dienstes; [id] darf auch ein Konto-Schlüssel sein ([io.github.fabiannxt.bandplan.data.Pairs]). */
fun serviceName(id: String): String {
    val service = io.github.fabiannxt.bandplan.data.Pairs.service(id)
    return MusicServices.firstOrNull { it.first == service }?.second ?: service
}

internal fun duration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "${s / 3600}:${pad2(s / 60 % 60)}:${pad2(s % 60)}" else "${s / 60}:${pad2(s % 60)}"
}

/**
 * Liste mit Spotify/Tidal verknüpfen. Ist der Dienst noch nicht verbunden, öffnet
 * sich zuerst die Anmeldung im Browser; danach wird automatisch verknüpft.
 */
@Composable
fun rememberLinker(app: UiActions): (Band, String, String) -> Unit {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    return remember(app) {
        { band, listId, service ->
            if (app.musicConnected(service)) {
                app.linkSetlist(band, listId, service)
            } else {
                app.musicLoginUrl(service, "${band.id}/$listId")?.let {
                    runCatching { uriHandler.openUri(it) }
                }
            }
        }
    }
}

/**
 * Knöpfe „In Spotify/Tidal“ – nur für verbundene Dienste, die noch nicht verknüpft sind.
 * Ist gar nichts verbunden, ein Hinweis mit Weg in die Einstellungen.
 */
@Composable
fun LinkButtons(app: UiActions, linked: Set<String>, onSettings: () -> Unit, band: Band? = null, onLink: (String) -> Unit) {
    val connected = connectedAccounts(app, band)
    if (connected.isEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Verbinde zuerst Spotify oder Tidal.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSettings) { Text(if (band?.pair == true) "Zu euren Konten" else "Zu den Einstellungen") }
            }
        }
        return
    }
    val open = connected.filter { it.first !in linked }
    if (open.isEmpty()) return
    if (band?.pair == true) {
        // Bis zu vier Konten: untereinander, damit nichts abgeschnitten wird
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (open.size > 1) {
                Button(onClick = { open.forEach { onLink(it.first) } }, modifier = Modifier.fillMaxWidth()) { Text("In alle Konten") }
            }
            open.forEach { (id, name) ->
                OutlinedButton(onClick = { onLink(id) }, modifier = Modifier.fillMaxWidth()) { Text("In $name") }
            }
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        open.forEach { (id, name) ->
            OutlinedButton(onClick = { onLink(id) }) { Text("In $name") }
        }
    }
}

/**
 * Tipp aufs Cover: Song in Spotify/Tidal öffnen, in der verknüpften Playlist der Liste (falls es
 * eine gibt). Sind beide Dienste verbunden, wird gefragt – außer die Wahl ist gemerkt.
 */
@Composable
fun rememberSongPlayer(app: UiActions, band: Band): (listId: String, song: SongInfo) -> Unit {
    /** Cover angetippt und beide Dienste verbunden → fragen, wo abgespielt wird. */
    var choosing by remember { mutableStateOf<Pair<String, SongInfo>?>(null) }
    val playable = serviceAccounts(app, band)
    choosing?.let { (listId, song) ->
        var keep by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { choosing = null },
            title = { Text("Abspielen in …") },
            text = {
                Column {
                    Text(song.title)
                    Row(
                        Modifier
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { keep = !keep },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(checked = keep, onCheckedChange = { keep = it })
                        Text("Diese Entscheidung merken")
                    }
                    if (keep) {
                        Text(
                            "Ändern kannst du das in den Einstellungen unter „Musikdienste“.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Row {
                    playable.forEach { (id, name) ->
                        TextButton(onClick = {
                            choosing = null
                            if (keep) app.setPlayService(serviceKey(id))
                            app.playSong(band, listId, song, id)
                        }) { Text(name) }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { choosing = null }) { Text("Abbrechen") } },
        )
    }
    return { listId, song ->
        when {
            song.key.startsWith("manual:") -> Unit
            playable.isEmpty() -> app.store.update {
                it.copy(notice = "Verbinde zuerst Spotify oder Tidal (${if (band.pair) "Startseite → „Eure Konten“" else "Einstellungen → Musikdienste"}), dann öffnet ein Tipp aufs Cover den Song.")
            }
            playable.size == 1 -> app.playSong(band, listId, song, playable.single().first)
            // Gemerkte Wahl (änderbar in den Einstellungen unter „Musikdienste“)
            playable.any { serviceKey(it.first) == app.playService() } ->
                app.playSong(band, listId, song, playable.first { serviceKey(it.first) == app.playService() }.first)
            else -> choosing = listId to song
        }
    }
}

private fun serviceKey(account: String) = io.github.fabiannxt.bandplan.data.Pairs.service(account)

// ───────────────────────── Übersicht ─────────────────────────

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SetlistsScreen(
    app: UiActions,
    band: Band,
    lists: List<SetlistView>,
    canDelete: (SetlistView) -> Boolean,
    onBack: () -> Unit,
    me: io.github.fabiannxt.bandplan.data.Profile? = null,
    onOpen: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var startingBlend by remember { mutableStateOf(false) }
    /** Lang gedrückte Listen (Mehrfachauswahl): oben erscheinen Umbenennen (nur bei einer) und Löschen. */
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val selectedLists = lists.filter { it.id in selectedIds }
    val selected = selectedLists.singleOrNull()
    val selecting = selectedLists.isNotEmpty()
    fun toggle(id: String) { selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val listConfirm = rememberConfirm()
    BackHandler(enabled = selecting) { selectedIds = emptySet() }

    Page(
        title = selected?.title ?: if (selecting) "${selectedLists.size} ausgewählt" else if (band.pair) "Playlists" else "Setlists",
        onBack = if (selecting) ({ selectedIds = emptySet() }) else onBack,
        actions = {
            if (selecting) {
                if (selected != null) {
                    IconButton(onClick = { renaming = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Umbenennen")
                    }
                }
                if (selectedLists.all { canDelete(it) }) {
                    IconButton(onClick = {
                        val gone = selectedLists
                        listConfirm.delete(
                            if (gone.size == 1) "„${gone[0].title}“ löschen?" else "${gone.size} Listen löschen?",
                            detail = "Für alle – auch die verknüpften Playlists werden gelöscht.",
                            undoText = if (gone.size == 1) "„${gone[0].title}“ gelöscht" else "${gone.size} Listen gelöscht",
                            ids = gone.map { it.id }.toSet(),
                        ) { gone.forEach { app.deleteSetlist(band, it.id) } }
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
                    }
                }
                return@Page
            }
            Box {
                var menu by remember { mutableStateOf(false) }
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.Add, contentDescription = "Neu anlegen") }
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Neue Liste") },
                        onClick = { menu = false; creating = true },
                    )
                    if (me != null) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Neue Musik-Schnittmenge") },
                            onClick = { menu = false; startingBlend = true },
                        )
                    }
                }
            }
            if (band.pair) InfoButton(
                "Playlists",
                "Hier stehen eure gemeinsamen Playlists. Jede neue Playlist erscheint von selbst in allen Konten, die ihr " +
                    "verbunden habt. Ihr könnt sie hier oder direkt in Spotify und Tidal ändern – BandPlan hält alle " +
                    "gleich" + (if (app.isComputer) ", solange es offen ist" else ", auch im Hintergrund (Einstellungen)") + ".\n\n" +
                    "Songs, die es bei einem Dienst nicht gibt, fehlen dort.\n\n" +
                    "„+“ → „Neue Musik-Schnittmenge“: Beide wählen eigene Playlists oder Lieblingssongs, und BandPlan findet " +
                    "die gemeinsamen Songs. Lange auf eine Playlist drücken zum Umbenennen oder Löschen.",
            ) else InfoButton(
                "Setlists",
                "Hier plant ihr Setlists und Songs, die ihr spielen könntet. Lange auf eine Liste " +
                    "drücken zum Umbenennen oder Löschen. Alle Mitglieder können " +
                    "Listen anlegen und Songs hinzufügen, entfernen oder umsortieren. Löschen dürfen " +
                    "nur, wer die Liste angelegt hat, Gründer und Co-Gründer. Jede Liste kann jedes " +
                    "Mitglied als eigene Playlist in Spotify oder Tidal übernehmen – Änderungen " +
                    "werden in beide Richtungen abgeglichen, solange BandPlan offen ist.\n\n" +
                    "„+“ → „Neue Musik-Schnittmenge“: Alle wählen Playlists aus Spotify oder Tidal, und BandPlan " +
                    "findet die Songs, die mehrere von euch haben. Die Karte oben zeigt, wer schon gewählt hat. " +
                    "Ein Tipp auf ein Cover öffnet den Song in Spotify bzw. Tidal. „Statistik“ in der Karte zeigt, wer mit " +
                    "wem wie viele Songs gemeinsam hat.",
            )
        },
    ) {
        // Nur in der Test-App: automatischen Abgleich mit Spotify/Tidal abschalten
        if (io.github.fabiannxt.bandplan.data.AppConfig.isTestApp) {
            var auto by remember { mutableStateOf(app.musicAutoSync()) }
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.tertiaryContainer)) {
                ListItem(
                    headlineContent = { Text("Abgleich mit Spotify/Tidal") },
                    supportingContent = {
                        Text(
                            if (auto) "Automatisch (nur in der Test-App abschaltbar)"
                            else "Aus – nur Suche, Übernehmen und „Playlists aktualisieren“ fragen an",
                        )
                    },
                    trailingContent = {
                        androidx.compose.material3.Switch(checked = auto, onCheckedChange = {
                            auto = it
                            app.setMusicAutoSync(it)
                        })
                    },
                    colors = transparentItem(),
                )
            }
        }
        // Musik-Schnittmenge (Spotify/TIDAL) oben
        if (me != null) {
            MusicExpiredCards(app, app.store.data.collectAsState().value, band)
            BlendSection(app, band, me, startingBlend) { startingBlend = false }
        }
        if (lists.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (band.pair) "Noch keine Playlists" else "Noch keine Listen", style = MaterialTheme.typography.headlineSmall)
                Text(
                    if (band.pair) "Leg eure erste gemeinsame Playlist an." else "Leg eine Setlist oder eine Liste mit Song-Ideen an.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { creating = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("  Neue Liste")
                }
            }
        } else if (isTeDesign) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                lists.forEachIndexed { i, l ->
                    val isSelected = l.id in selectedIds
                    SetlistTile(
                        index = i,
                        list = l,
                        services = band.linksFor(l.id).keys.map { accountLabel(app, band, it) },
                        selected = isSelected,
                        modifier = Modifier.combinedClickable(
                            onClick = { if (selecting) toggle(l.id) else onOpen(l.id) },
                            onLongClick = { selectedIds = selectedIds + l.id },
                        ),
                    )
                }
            }
        } else {
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                lists.forEach { l ->
                    val links = band.linksFor(l.id).keys
                    val isSelected = l.id in selectedIds
                    ListItem(
                        leadingContent = { Cover(l.songs.firstOrNull { it.coverUrl != null }?.coverUrl, 48.dp) },
                        headlineContent = { Text(l.title) },
                        supportingContent = {
                            Text(
                                "${l.songs.size} Songs · ${duration(Setlists.totalMs(l))} · von ${l.creatorName}" +
                                    (if (links.isNotEmpty()) " · in " + links.joinToString(", ") { accountLabel(app, band, it) } else ""),
                            )
                        },
                        modifier = Modifier.combinedClickable(
                            onClick = { if (selecting) toggle(l.id) else onOpen(l.id) },
                            onLongClick = { selectedIds = selectedIds + l.id },
                        ),
                        colors = if (isSelected) {
                            androidx.compose.material3.ListItemDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            )
                        } else {
                            transparentItem()
                        },
                    )
                }
            }
        }
    }
    if (creating) {
        NewListDialog(app, band, onDone = { creating = false }, onOpen = onOpen)
    }
    if (renaming && selected != null) {
        TitleDialog("Umbenennen", selected.title) { title ->
            renaming = false
            if (title != null && title != selected.title) app.renameSetlist(band, selected.id, title)
            selectedIds = emptySet()
        }
    }
    if (confirmDelete && selecting) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = {
                Text(selected?.let { "„${it.title}“ löschen?" } ?: "${selectedLists.size} Listen löschen?")
            },
            text = {
                Text(
                    if (selected != null) "Die Liste verschwindet für alle – auch die verknüpften Playlists werden gelöscht."
                    else "Die Listen verschwinden für alle – auch die verknüpften Playlists werden gelöscht.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    selectedLists.forEach { app.deleteSetlist(band, it.id) }
                    selectedIds = emptySet()
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

/** Neue Liste: Titel eingeben – oder eine bestehende Playlist aus Spotify/Tidal übernehmen. */
@Composable
private fun NewListDialog(app: UiActions, band: Band, onDone: () -> Unit, onOpen: (String) -> Unit) {
    var title by remember { mutableStateOf("") }
    val connected = connectedAccounts(app, band)
    /** Gewählter Dienst zum Übernehmen; null = Titel eingeben. */
    var service by remember { mutableStateOf<String?>(null) }
    var playlists by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(service) {
        val s = service ?: return@LaunchedEffect
        playlists = null
        error = null
        app.musicPlaylists(s) { list, why ->
            runOnMain {
                if (list == null) error = "Die Playlists konnten nicht geladen werden." + (why?.let { "\n$it" } ?: "")
                playlists = list.orEmpty()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (service == null) "Neue Liste" else "Aus ${accountLabel(app, band, service!!)} übernehmen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val s = service
                if (s == null) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(80) },
                        label = { Text("Titel") },
                        singleLine = true,
                        keyboardOptions = doneKeyboard(),
                        keyboardActions = doneAction(title.isNotBlank()) { onDone(); onOpen(app.createSetlist(band, title.trim())) },
                        modifier = Modifier.fillMaxWidth().submitOnEnter(title.isNotBlank()) {
                            onDone()
                            onOpen(app.createSetlist(band, title.trim()))
                        },
                    )
                    connected.forEach { (id, name) ->
                        OutlinedButton(onClick = { service = id }, modifier = Modifier.fillMaxWidth()) {
                            Text("Playlist aus $name übernehmen")
                        }
                    }
                } else {
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    val list = playlists
                    when {
                        list == null || busy -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                        list.isEmpty() && error == null -> Text("Keine eigenen Playlists gefunden.")
                        else -> Column(
                            Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        ) {
                            list.forEach { (id, name) ->
                                ListItem(
                                    headlineContent = { Text(name) },
                                    modifier = Modifier.clickable {
                                        busy = true
                                        app.importPlaylist(band, s, id, name) { listId ->
                                            runOnMain {
                                                busy = false
                                                if (listId == null) {
                                                    error = "Die Playlist konnte nicht übernommen werden."
                                                } else {
                                                    onDone()
                                                    onOpen(listId)
                                                }
                                            }
                                        }
                                    },
                                    colors = transparentItem(),
                                )
                            }
                        }
                    }
                    Text(
                        if (band.pair) "Daraus wird eine gemeinsame Playlist. Sie bleibt mit dieser verbunden und erscheint auch in euren anderen Konten."
                        else "Die Songs kommen in eine neue Band-Liste, die mit dieser Playlist verbunden bleibt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (service == null) {
                TextButton(
                    onClick = { onDone(); onOpen(app.createSetlist(band, title.trim())) },
                    enabled = title.isNotBlank(),
                ) { Text("Anlegen") }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (service != null) service = null else onDone() }) {
                Text(if (service != null) "Zurück" else "Abbrechen")
            }
        },
    )
}

@Composable
internal fun TitleDialog(heading: String, initial: String, onDone: (String?) -> Unit) {
    var title by remember { mutableStateOf(initial) }
    fun save() { if (title.isNotBlank()) onDone(title.trim()) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(heading) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text("Titel") },
                singleLine = true,
                keyboardOptions = doneKeyboard(),
                keyboardActions = doneAction { save() },
                modifier = Modifier.fillMaxWidth().submitOnEnter { save() },
            )
        },
        confirmButton = {
            TextButton(onClick = ::save, enabled = title.isNotBlank()) { Text("Speichern") }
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
    links: Map<String, PlaylistLink>,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    /** Demos der Band (für eigene Songs in der Liste) */
    demos: List<io.github.fabiannxt.bandplan.data.DemoView> = emptyList(),
    onAddSong: () -> Unit,
) {
    var removing by remember { mutableStateOf<SongInfo?>(null) }
    // Eigene Songs: Master-Spur direkt hier abspielen
    // Ein Abspieler für die ganze App: läuft weiter, wenn man die Liste verlässt
    val demoPlayer = AudioHub.player
    var demoLoading by remember { mutableStateOf<String?>(null) }
    fun playDemo(u: io.github.fabiannxt.bandplan.data.TrackUpload, demoId: String, title: String) {
        if (demoPlayer.playing == u.id) { demoPlayer.toggle(); return }
        demoLoading = u.id
        app.demoAudio(band, u.file) { file ->
            runOnMain {
                if (demoLoading != u.id) return@runOnMain
                demoLoading = null
                if (file != null) AudioHub.play(NowPlaying(band.id, demoId, title, "Gesamt"), u.id, file)
            }
        }
    }
    val playSong = rememberSongPlayer(app, band)
    // Liste einer Schnittmenge: wer hat welchen Song in seinen Playlists?
    val blendFiles by io.github.fabiannxt.bandplan.data.Blends.cache.collectAsState()
    val owners = remember(band, list.id, blendFiles) {
        app.store.data.value.profile?.let { io.github.fabiannxt.bandplan.data.Blends.ownersOf(band, it, list.id) }
    }
    var checking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<String?>(null) }
    // Solange diese Liste offen ist, wird sie öfter abgeglichen
    androidx.compose.runtime.DisposableEffect(list.id) {
        app.setOpenList(list.id)
        onDispose { app.setOpenList(null) }
    }
    val linker = rememberLinker(app)
    Page(title = list.title, onBack = onBack) {
        Card(
            colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (band.pair) "In euren Konten" else "Als eigene Playlist", style = MaterialTheme.typography.labelLarge)
                links.values.forEach { link ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "  In ${accountLabel(app, band, link.service)} – wird abgeglichen",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { app.unlinkSetlist(band, list.id, link.service) }) { Text("Lösen") }
                    }
                }
                LinkButtons(app, links.keys, onSettings, band) { service -> linker(band, list.id, service) }
                if (links.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            checking = true
                            checkResult = null
                            app.checkPlaylists(band, list.id) { msg ->
                                runOnMain {
                                    checking = false
                                    checkResult = msg
                                }
                            }
                        },
                        enabled = !checking,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Playlists aktualisieren")
                    }
                    checkResult?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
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
            // Lange Listen (bis 400 Songs) nach und nach zeichnen, damit die Seite sofort aufgeht
            var drawn by remember(list.id) { mutableStateOf(40) }
            LaunchedEffect(list.id, list.songs.size) {
                while (drawn < list.songs.size) {
                    androidx.compose.runtime.withFrameNanos { }
                    drawn += 10
                }
            }
            Card(
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                list.songs.take(drawn).forEachIndexed { i, song ->
                    if (isTeDesign && i > 0) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                    // Oben Nummer, Cover und Tasten, darunter Titel und Interpret in voller Breite
                    // (gewünscht 21.12.2026, vorher kaum lesbar)
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isTeDesign) {
                                    Text(
                                        pad2(i + 1),
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = DotFont),
                                        color = if (i % 2 == 0) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.width(40.dp),
                                    )
                                } else Text(
                                    "${i + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(22.dp),
                                )
                                val demo = song.demoId?.let { id -> demos.firstOrNull { it.id == id } }
                                val master = demo?.current?.get(io.github.fabiannxt.bandplan.data.Demos.MIX)
                                if (song.demoId != null) {
                                    // Eigener Song: orange Taste, spielt die Master-Spur
                                    Box(
                                        Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                            .clickable(enabled = master != null) { if (master != null && demo != null) playDemo(master, demo.id, demo.title) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when {
                                            master != null && demoLoading == master.id -> CircularProgressIndicator(
                                                Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary,
                                            )
                                            else -> Icon(
                                                if (master != null && demoPlayer.playing == master.id && !demoPlayer.paused) {
                                                    Instruments.Pause
                                                } else if (master != null) {
                                                    Icons.Default.PlayArrow
                                                } else {
                                                    Instruments.Mix
                                                },
                                                contentDescription = if (master != null) "Master abspielen" else null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                            )
                                        }
                                    }
                                } else Box(Modifier.clip(RoundedCornerShape(6.dp)).clickable { playSong(list.id, song) }) {
                                    Cover(song.coverUrl)
                                }
                            }
                            }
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
                                IconButton(onClick = { removing = song }) {
                                    Icon(Icons.Default.Close, contentDescription = "Entfernen")
                                }
                            }
                        }
                        Column(Modifier.padding(end = 12.dp, top = 4.dp)) {
                            val demoTitle = song.demoId?.let { id -> demos.firstOrNull { it.id == id }?.title }
                            Text(
                                demoTitle ?: song.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (song.demoId != null) {
                                val has = demos.firstOrNull { it.id == song.demoId }?.current?.get(io.github.fabiannxt.bandplan.data.Demos.MIX) != null
                                Text(
                                    if (has) "EIGENER SONG · MASTER" else "EIGENER SONG · NOCH KEINE MASTER-AUFNAHME",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                            } else if (isTeDesign) Text(
                                listOf(song.artist.uppercase(), if (song.durationMs > 0) duration(song.durationMs) else "")
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            ) else Text(
                                listOf(song.artist, if (song.durationMs > 0) duration(song.durationMs) else "")
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            owners?.get(io.github.fabiannxt.bandplan.data.Blends.matchKey(song.title, song.artist))?.let { who ->
                                Text(
                                    "Bei: " + who.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    removing?.let { song ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Song entfernen?") },
            text = { Text("„${song.title}“ wird aus der Liste entfernt – auch aus den verknüpften Playlists aller.") },
            confirmButton = {
                TextButton(onClick = { app.removeSong(band, list.id, song); removing = null }) {
                    Text("Entfernen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Abbrechen") } },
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
    /** Demos der Band – als „Eigene Songs“ hinzufügbar */
    demos: List<io.github.fabiannxt.bandplan.data.DemoView> = emptyList(),
) {
    val connected = serviceAccounts(app, band)
    var service by rememberSaveable { mutableStateOf(connected.firstOrNull()?.first) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongInfo>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    var manualTitle by rememberSaveable { mutableStateOf("") }
    var manualArtist by rememberSaveable { mutableStateOf("") }
    val inList = list.songs.map { it.key }.toSet()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    /** Nur die Antwort auf die jeweils neueste Suche zählt. */
    var searchNo by remember { mutableStateOf(0) }

    fun search() {
        val s = service ?: return
        if (query.isBlank()) return
        val no = ++searchNo
        loading = true
        app.searchSongs(s, query.trim()) { found, code, detail ->
            if (no != searchNo) return@searchSongs
            loading = false
            failed = if (found != null) null else when (code) {
                401 -> "Die Anmeldung bei ${serviceName(s)} ist abgelaufen. Bitte in den Einstellungen trennen und neu verbinden."
                403 -> "${serviceName(s)} erlaubt BandPlan die Suche nicht (Fehler 403). Prüfe im Entwicklerbereich " +
                    "von ${serviceName(s)}, ob die Berechtigung für die Suche aktiviert ist, und verbinde dann neu."
                0 -> "Keine Verbindung. Bitte später nochmal versuchen."
                else -> "Die Suche hat nicht geklappt (Fehler $code)."
            }?.let { msg -> if (detail != null && code !in listOf(0, 401)) "$msg\n${serviceName(s)} meldet: $detail" else msg }
            results = found.orEmpty()
        }
    }

    // Vorschläge während des Tippens: kurz nach der letzten Eingabe suchen
    LaunchedEffect(query, service) {
        // Erst ab 3 Zeichen und nach kurzer Tipp-Pause suchen (spart Anfragen bei Spotify/Tidal)
        if (query.trim().length < 3) {
            searchNo++
            results = null
            failed = null
            loading = false
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(600)
        search()
    }

    val toast = remember { Toast() }
    Box(Modifier.fillMaxSize()) {
    Page("Song hinzufügen", onBack) {
        // Eigene Songs aus den Demos (ohne Spotify/Tidal, passend zur Eingabe gefiltert)
        val own = demos.filter { d -> query.isBlank() || d.title.contains(query.trim(), ignoreCase = true) }
        if (own.isNotEmpty()) {
            SectionTitle("Eigene Songs")
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                own.forEach { d ->
                    val key = "demo:${d.id}"
                    val added = key in inList
                    ListItem(
                        modifier = Modifier.clickable(enabled = !added) {
                            app.addSong(band, list.id, SongInfo(key = key, title = d.title, artist = "Eigener Song"))
                            toast.show("„${d.title}“ hinzugefügt")
                        },
                        leadingContent = {
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Instruments.Mix, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary) }
                        },
                        headlineContent = { Text(d.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("EIGENER SONG · DEMOS", style = MaterialTheme.typography.labelSmall) },
                        trailingContent = {
                            Icon(if (added) Icons.Default.Check else Icons.Default.Add, contentDescription = "Hinzufügen")
                        },
                        colors = transparentItem(),
                    )
                }
            }
            SectionTitle("Spotify / Tidal")
        }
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
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (loading) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Leeren") }
                    }
                },
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keyboard?.hide() }),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            failed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            results?.let { found ->
                if (found.isEmpty() && failed == null && !loading) {
                    Text("Nichts gefunden.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Song wählen → hinzufügen, Vorschläge schließen, Suchfeld leeren
                fun pick(song: SongInfo) {
                    if (song.key !in inList) {
                        app.addSong(band, list.id, song)
                        toast.show("„${song.title}“ hinzugefügt")
                    }
                    query = ""
                    keyboard?.hide()
                }
                if (found.isNotEmpty()) Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                    found.forEach { song ->
                        val added = song.key in inList
                        ListItem(
                            modifier = Modifier.clickable(enabled = !added) { pick(song) },
                            leadingContent = { Cover(song.coverUrl) },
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
                                IconButton(onClick = { pick(song) }, enabled = !added) {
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
                app.addSong(band, list.id, SongInfo("manual:${newId()}", manualTitle.trim(), manualArtist.trim()))
                toast.show("„${manualTitle.trim()}“ hinzugefügt")
                manualTitle = ""
                manualArtist = ""
            },
            enabled = manualTitle.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Hinzufügen") }
    }
    ToastHost(toast, Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * TE-Kachel für eine Liste: links ein Cover-Mosaik (oder eine farbige Taste mit Nummer),
 * daneben Titel und kleine Etiketten wie auf einem Gerät.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SetlistTile(
    index: Int,
    list: io.github.fabiannxt.bandplan.data.SetlistView,
    services: List<String>,
    selected: Boolean,
    modifier: Modifier,
) {
    val c = MaterialTheme.colorScheme
    val keyColors = listOf(c.primary to c.onPrimary, c.tertiary to c.onTertiary, c.secondaryContainer to c.onSecondaryContainer)
    val (keyBg, keyFg) = keyColors[index % keyColors.size]
    val covers = list.songs.mapNotNull { it.coverUrl }.distinct().take(4)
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
            Modifier.size(76.dp).clip(RoundedCornerShape(8.dp)).background(keyBg),
            contentAlignment = Alignment.Center,
        ) {
            if (covers.size >= 4) {
                Column {
                    Row { Cover(covers[0], 38.dp); Cover(covers[1], 38.dp) }
                    Row { Cover(covers[2], 38.dp); Cover(covers[3], 38.dp) }
                }
            } else if (covers.isNotEmpty()) {
                Cover(covers[0], 76.dp)
            } else {
                Text(pad2(index + 1), style = MaterialTheme.typography.headlineMedium.copy(fontFamily = DotFont), color = keyFg)
            }
        }
        Column(
            Modifier.weight(1f).padding(start = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val fg = if (selected) c.onSecondaryContainer else c.onSurface
            Text(
                "LISTE ${pad2(index + 1)} · ${list.creatorName.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) fg else c.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                list.title,
                style = MaterialTheme.typography.titleMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Etiketten brechen um, statt abgeschnitten zu werden (z. B. „SPOTIFY · TIDAL“)
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Tag("${list.songs.size} ${if (list.songs.size == 1) "SONG" else "SONGS"}", fg)
                if (list.songs.isNotEmpty()) Tag(duration(Setlists.totalMs(list)), fg)
                if (services.isNotEmpty()) {
                    Tag(services.joinToString(" · ") { it.uppercase() }, keyBg, filled = true, onFill = keyFg)
                }
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Öffnen",
            tint = if (selected) c.onSecondaryContainer else c.onSurfaceVariant,
        )
    }
}

/** Kleines Etikett mit Rahmen (oder gefüllt), Mono-Schrift. */
@Composable
private fun Tag(text: String, color: Color, filled: Boolean = false, onFill: Color = color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (filled) onFill else color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .then(if (filled) Modifier.background(color) else Modifier.border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(4.dp)))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
