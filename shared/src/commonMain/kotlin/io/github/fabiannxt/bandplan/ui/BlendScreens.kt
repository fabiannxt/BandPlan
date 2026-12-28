package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.BlendView
import io.github.fabiannxt.bandplan.data.Blends
import io.github.fabiannxt.bandplan.data.MusicAuth
import io.github.fabiannxt.bandplan.data.Profile

/*
 * Musik-Schnittmenge (gewünscht 18.12.2026): oben auf der Setlist-Seite.
 * Starten („+“ der Seite) → alle wählen ihre Playlists (Spotify oder TIDAL) → Listen „genau k Leute“ …
 */

/**
 * Gefragte Personen (verknüpfte Konten zusammen), inkl. mir – als Personen-IDs. Ohne
 * Demo-Zweitgeräte und ohne passive Mitglieder (die werden nicht gefragt, dürfen aber freiwillig).
 */
private fun persons(band: Band, me: Profile): List<String> {
    val c = io.github.fabiannxt.bandplan.data.Persons.canonical(band, me)
    return (listOf(me.id) + band.calendarMembers.map { it.id })
        .filter { !io.github.fabiannxt.bandplan.data.Persons.isPassive(band, me, it) }
        .map { c[it] ?: it }.distinct()
}

@Composable
fun BlendSection(
    app: UiActions,
    band: Band,
    me: Profile,
    /** „+“ → „Neue Musik-Schnittmenge“ gewählt (gewünscht 21.12.2026: Anlegen im Plus-Menü der Seite) */
    starting: Boolean = false,
    onStarted: () -> Unit = {},
) {
    // Geladene Songlisten: Ergebnis neu berechnen, sobald eine Datei da ist
    val loaded by Blends.cache.collectAsState()
    LaunchedEffect(band.id) { app.refreshBlends() }
    val blends = remember(band, loaded) { Blends.merge(band, me) }
    /** Schnittmenge und Person (true = Partner in einem Paar), für die gerade Playlists gewählt werden */
    var picking by remember { mutableStateOf<Pair<BlendView, Boolean>?>(null) }
    val c = MaterialTheme.colorScheme
    fun who(id: String) = if (band.members[id] == null && id != me.id) band.info?.formerNames?.get(id) ?: "?"
    else io.github.fabiannxt.bandplan.data.Persons.name(band, me, id)

    // Karte mit dem Stand – nur, wenn es eine Schnittmenge gibt
    val everyone = persons(band, me)
    // Einklappbar; sind alle durch, von Anfang an zugeklappt
    var open by rememberFold("setlists.blends", blends.any { b -> everyone.any { it !in b.joined } })
    val waitsForMe = remember(band) { Blends.waitingForMe(band, me).isNotEmpty() }
    if (blends.isNotEmpty()) Card(colors = CardDefaults.cardColors(c.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = !open },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Musik-Schnittmenge · ${blends.size}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (waitsForMe && !open) TeTag("WARTET AUF DICH", c.primary, filled = true, onFill = c.onPrimary)
                Icon(
                    if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (open) "Zuklappen" else "Aufklappen",
                )
            }
            if (open) Text(
                if (band.pair) "Songs, die ihr beide in euren Playlists habt (Spotify und TIDAL)."
                else "Songs, die mehrere von euch in ihren Playlists haben (Spotify und TIDAL).",
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
            )
            if (open) blends.forEach { b -> BlendCard(app, band, me, b, ::who) { partner -> picking = b to partner } }
        }
    }

    if (starting) StartBlendDialog(persons(band, me).size, pair = band.pair, existing = blends.map { it.title.ifBlank { "Schnittmenge" } }) { title, k ->
        onStarted()
        if (title != null) {
            val id = app.startBlend(band, title, k)
            open = true
            // Wer startet, wählt gleich seine Playlists
            picking = BlendView(id, title, k, me.id, 0, emptyList(), emptyList()) to false
        }
    }
    picking?.let { (b, partner) ->
        androidx.compose.runtime.key(b.id, partner) {
            PickPlaylistsDialog(app, band, b, partner) { done ->
                // Paar: gleich danach die zweite Person fragen
                val next = done && band.pair && !partner &&
                    io.github.fabiannxt.bandplan.data.Pairs.partner(band)?.blends.orEmpty().none { it.id == b.id && it.joined }
                picking = if (next) b to true else null
            }
        }
    }
}

@Composable
private fun BlendCard(
    app: UiActions,
    band: Band,
    me: Profile,
    b: BlendView,
    who: (String) -> String,
    /** true = Playlists des Partners (nur in Paaren) */
    onPick: (partner: Boolean) -> Unit,
) {
    val partner = io.github.fabiannxt.bandplan.data.Pairs.partner(band)
    val c = MaterialTheme.colorScheme
    val playSong = rememberSongPlayer(app, band)
    val total = persons(band, me).size
    val iJoined = (io.github.fabiannxt.bandplan.data.Persons.canonical(band, me)[me.id] ?: me.id) in b.joined
    var open by rememberFold("blend.${b.id}", false)
    var editing by remember { mutableStateOf(false) }
    // Bearbeiten darf, wer gestartet hat (auf dem Gerät, auf dem gestartet wurde)
    val canEdit = band.myBlends.any { it.id == b.id && it.k > 0 }
    val canDelete = b.starterId == (io.github.fabiannxt.bandplan.data.Persons.canonical(band, me)[me.id] ?: me.id) || me.pub in band.admins
    var deleting by remember { mutableStateOf(false) }
    /** „Jetzt aktualisieren“: läuft gerade / Ergebnis */
    var updating by remember { mutableStateOf(false) }
    var updated by remember { mutableStateOf<String?>(null) }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("„${b.title}“ löschen?") },
            text = { Text("Die Schnittmenge verschwindet für alle. Die Setlists, die daraus entstanden sind, bleiben.") },
            confirmButton = {
                TextButton(onClick = { deleting = false; app.deleteBlend(band, b.id) }) { Text("Löschen", color = c.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Abbrechen") } },
        )
    }
    Card(colors = CardDefaults.cardColors(c.surfaceContainerHigh), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(b.title.ifBlank { "Schnittmenge" }, fontWeight = FontWeight.Bold)
                    Text(
                        if (partner != null) "${b.joined.size} von $total haben gewählt"
                        else "von ${who(b.starterId)} · ab ${b.k} Leuten · ${b.joined.size} von $total haben gewählt",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                    )
                }
                // Bearbeiten geht immer, auch wenn schon alle gewählt haben
                Box {
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.Edit, contentDescription = "Schnittmenge bearbeiten") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (iJoined) "Meine Playlists ändern" else "Playlists wählen") },
                            onClick = { menu = false; onPick(false) },
                        )
                        if (partner != null) DropdownMenuItem(
                            text = { Text("Playlists von ${partner.name} " + if (partner.id in b.joined) "ändern" else "wählen") },
                            onClick = { menu = false; onPick(true) },
                        )
                        if (band.myBlends.any { it.id == b.id && it.joined && it.picks.isNotEmpty() }) {
                            DropdownMenuItem(
                                text = { Text("Jetzt aktualisieren") },
                                enabled = !updating,
                                onClick = {
                                    menu = false
                                    updating = true
                                    updated = null
                                    app.updateMyBlend(band, b.id) { runOnMain { updating = false; updated = it } }
                                },
                            )
                        }
                        if (canEdit) {
                            DropdownMenuItem(
                                text = { Text(if (partner != null) "Name ändern" else "Name / Genauigkeit ändern") },
                                onClick = { menu = false; editing = true },
                            )
                        }
                        if (canDelete) {
                            DropdownMenuItem(
                                text = { Text("Schnittmenge löschen", color = c.error) },
                                onClick = { menu = false; deleting = true },
                            )
                        }
                    }
                }
                IconButton(onClick = { open = !open }) {
                    Icon(
                        if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (open) "Ergebnis zuklappen" else "Ergebnis aufklappen",
                    )
                }
            }
            if (editing) {
                StartBlendDialog(total, pair = partner != null, initialTitle = b.title, initialK = b.k) { t, k ->
                    editing = false
                    if (t != null) app.editBlend(band, b.id, t, k)
                }
            }
            (if (updating) (if (partner != null) "Eure Playlists werden eingelesen …" else "Deine Playlists werden eingelesen …") else updated)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.primary)
            }
            // Wer hat zugesagt, wer fehlt noch? Immer sichtbar (auch zugeklappt)
            val waiting = persons(band, me).filter { it !in b.joined }
            if (waiting.isEmpty()) {
                Text("✓ Alle dabei", style = MaterialTheme.typography.bodySmall, color = c.primary)
            } else if (b.joined.isNotEmpty()) {
                Text("✓ Dabei: " + b.joined.joinToString(", ") { who(it) }, style = MaterialTheme.typography.bodySmall)
            }
            if (waiting.isNotEmpty()) {
                Text(
                    "Noch nicht gewählt: " + waiting.joinToString(", ") { who(it) },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
            val iAmPassive = io.github.fabiannxt.bandplan.data.Persons.isPassive(band, me, me.id)
            if (!iJoined && !iAmPassive) {
                Button(onClick = { onPick(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (partner != null) "Playlists von ${me.name} wählen" else "Wartet auf dich: Playlists wählen")
                }
            } else if (!iJoined) {
                // Passiv: nicht gefragt, aber freiwillig möglich
                TextButton(onClick = { onPick(false) }) { Text("Freiwillig mitmachen") }
            }
            if (partner != null && partner.id !in b.joined) {
                Button(onClick = { onPick(true) }, modifier = Modifier.fillMaxWidth()) { Text("Playlists von ${partner.name} wählen") }
            }
            if (open) {
                val levels = b.levels
                if (levels.isEmpty()) {
                    Text(
                        if (b.joined.size < b.k) if (partner != null) "Ergebnis, sobald ihr beide gewählt habt." else "Ergebnis, sobald mindestens ${b.k} gewählt haben."
                        else "Keine gemeinsamen Songs gefunden.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (levels.isNotEmpty()) {
                    if (partner != null) Text(
                        "Das Ergebnis steht unten auch als Playlist „${b.title}“ (bis zu ${Blends.AUTO_LIST_MAX} Songs). Öffne sie, " +
                            "um sie in eure Konten zu übertragen. Sie bleibt danach aktuell.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                    ) else Text(
                        "Jede Liste steht automatisch auch als Setlist „${b.title} · genau …“ unten (bis zu " +
                            "${Blends.AUTO_LIST_MAX} Songs) – dort zu Spotify/TIDAL übertragen. Wählt noch jemand, " +
                            "werden sie aktualisiert.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                    )
                }
                levels.forEach { (count, songs) ->
                    var showSongs by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (partner != null) "Ihr beide · ${songs.size} Songs"
                            else "Genau $count ${if (count == 1) "Person" else "Leute"} · ${songs.size} Songs",
                            modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.Medium,
                        )
                        TextButton(onClick = { showSongs = !showSongs }) { Text(if (showSongs) "Weniger" else "Songs") }

                    }
                    if (showSongs) {
                        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                            songs.forEach { s ->
                                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    // Tipp aufs Cover öffnet den Song (in der verknüpften Playlist dieser Liste)
                                    Box(
                                        Modifier.clip(MaterialTheme.shapes.small)
                                            .clickable { playSong(b.lists[count].orEmpty(), Blends.songInfo(s)) },
                                    ) { Cover(s.coverUrl, 40.dp) }
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                        Text(s.title, style = MaterialTheme.typography.bodyMedium)
                                        Text(s.artist, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                                        Text(
                                            "Bei: " + s.who.joinToString(", ") { who(it) },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.tertiary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (b.joined.size > 1) BlendStats(b, who = who)
            }
        }
    }
}

/** Wie viele Songs je Genauigkeit, und wer stimmt mit wem wie stark überein? */
@Composable
internal fun BlendStats(b: BlendView, startOpen: Boolean = false, who: (String) -> String) {
    val c = MaterialTheme.colorScheme
    var open by rememberFold("blend.stats.${b.id}", startOpen)
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = !open }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Statistik", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Icon(
            if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (open) "Statistik zuklappen" else "Statistik aufklappen",
        )
    }
    if (!open) return
    if (b.loading.isNotEmpty()) {
        Text(
            "Songlisten werden noch geladen: " + b.loading.joinToString(", ") { who(it) },
            style = MaterialTheme.typography.bodySmall,
            color = c.onSurfaceVariant,
        )
        return
    }
    Text("Songs je Genauigkeit", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
    val perLevel = remember(b) { Blends.perLevel(b) }
    perLevel.forEach { (level, songs) ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Genau $level Leute", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (songs == 1) "1 Song" else "$songs Songs",
                    fontWeight = FontWeight.Bold,
                    color = if (songs > 0) c.primary else c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            // Warum gibt es (k)eine Setlist dazu?
            val note = when {
                level < b.k -> "Keine Setlist, weil „ab ${b.k} Leuten“ eingestellt ist"
                songs == 0 -> "Keine gemeinsamen Songs, deshalb keine Songs für eine Setlist"
                b.lists[level] == null -> "Setlist entsteht, sobald ${who(b.starterId)} BandPlan öffnet"
                songs > Blends.AUTO_LIST_SURE -> "In der Setlist stehen bis zu ${Blends.AUTO_LIST_MAX}, je nach freiem Platz"
                else -> null
            }
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
    }
    Text(
        "Wer mit wem?",
        style = MaterialTheme.typography.labelLarge,
        color = c.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
    val pairs = remember(b) { Blends.pairs(b) }
    pairs.forEach { p ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${who(p.a)} + ${who(p.b)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (p.shared == 1) "1 Song" else "${p.shared} Songs",
                    fontWeight = FontWeight.Bold,
                    color = if (p.shared > 0) c.primary else c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            if (p.shared > 0) {
                Text(
                    "${p.percentA} der Songs von ${who(p.a)} · ${p.percentB} der Songs von ${who(p.b)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
        }
    }
    val (unique, count) = remember(b) { Blends.mostUnique(b) }
    if (unique.isNotEmpty()) {
        Text(
            "Eigenster Geschmack: ${unique.joinToString(", ") { who(it) }} " +
                "($count ${if (count == 1) "Song" else "Songs"}, die sonst niemand hat)",
            style = MaterialTheme.typography.bodySmall,
            color = c.tertiary,
        )
    }
}

/** Titel und Genauigkeit festlegen (neu) oder ändern ([initialTitle] gesetzt). */
@Composable
private fun StartBlendDialog(
    total: Int,
    /** Paar: Genauigkeit ist immer „ihr beide“ */
    pair: Boolean = false,
    existing: List<String> = emptyList(),
    initialTitle: String? = null,
    initialK: Int = 2,
    onDone: (String?, Int) -> Unit,
) {
    val edit = initialTitle != null
    var title by remember { mutableStateOf(initialTitle.orEmpty()) }
    // Mindestens 2: „genau 1“ wäre keine Schnittmenge
    val maxK = maxOf(2, total)
    var k by remember { mutableStateOf(initialK.coerceIn(2, maxK)) }
    AlertDialog(
        onDismissRequest = { onDone(null, k) },
        title = { Text(if (edit) "Schnittmenge ändern" else "Neue Schnittmenge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!edit && existing.isNotEmpty()) {
                    // Hinweis: Es gibt schon eine – die lässt sich bearbeiten (gewünscht 21.12.2026)
                    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer)) {
                        Text(
                            "Es gibt schon: " + existing.joinToString(", ") { "„$it“" } + ". Eine bestehende " +
                                "Schnittmenge bearbeitest du mit dem Stift auf ihrer Karte: „Name / Genauigkeit ändern“ " +
                                "und „Meine Playlists ändern“. Eine neue brauchst du nur für ein " +
                                "anderes Thema.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                OutlinedTextField(title, { title = it }, label = { Text("Name, z. B. „Coversongs“") }, singleLine = true)
                if (pair) {
                    if (!edit) Text(
                        "Danach wählt ihr nacheinander eure Playlists. BandPlan sucht die Songs, die ihr beide habt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    return@Column
                }
                Text("Genauigkeit: ab wie vielen Leuten kommt ein Song in eine Liste?")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { if (k > 2) k-- }) { Text("–") }
                    Text("$k", style = MaterialTheme.typography.headlineSmall)
                    OutlinedButton(onClick = { if (k < maxK) k++ }) { Text("+") }
                }
                Text(
                    "Es entsteht je eine Liste für genau $k" + (if (k < total) " bis $total" else "") + " Leute. " +
                        if (edit) "Fehlende Listen entstehen neu, Listen unter $k fallen weg."
                        else "Alle anderen werden gebeten, ihre Playlists zu wählen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDone(title.ifBlank { "Schnittmenge" }, k) }) { Text(if (edit) "Speichern" else "Starten") } },
        dismissButton = { TextButton(onClick = { onDone(null, k) }) { Text("Abbrechen") } },
    )
}

/** Eigene Playlists (und Spotify-Lieblingssongs) auswählen und beitragen. */
@Composable
private fun PickPlaylistsDialog(app: UiActions, band: Band, b: BlendView, partner: Boolean = false, onClose: (done: Boolean) -> Unit) {
    val services = listOf(MusicAuth.SPOTIFY, MusicAuth.TIDAL)
        .map { if (partner) io.github.fabiannxt.bandplan.data.Pairs.partnerAccount(it, band.id) else it }
        .filter { app.musicConnected(it) }
    val other = if (partner) io.github.fabiannxt.bandplan.data.Pairs.partner(band) else null
    /** In Paaren steht immer dabei, um wen es geht */
    val whose = other?.name ?: if (band.pair) app.store.data.value.profile?.name else null
    /** Dienst → (ID, Name) */
    var lists by remember { mutableStateOf<Map<String, List<Pair<String, String>>>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    // Meine bisherige Auswahl vorab anhaken („Meine Auswahl ändern“)
    var chosen by remember {
        mutableStateOf(
            (other?.blends ?: band.myBlends).firstOrNull { it.id == b.id }?.picks.orEmpty()
                .mapNotNull { k -> k.split('|').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toSet(),
        )
    }
    var busy by remember { mutableStateOf(false) }
    val reconnect = rememberMusicLogin(app)
    LaunchedEffect(Unit) {
        services.forEach { svc ->
            app.musicPlaylists(svc) { list, err ->
                runOnMain {
                    if (list != null) {
                        val extra = listOf("liked" to "♥ Lieblingssongs")
                        lists = lists + (svc to extra + list)
                    } else {
                        error = err
                    }
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose(false) },
        title = { Text(if (whose != null) "Playlists von $whose für „${b.title}“" else "Deine Playlists für „${b.title}“") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                // Drehendes Ladesymbol: beim Laden der Playlists und beim Einlesen (immer oben sichtbar)
                val loadingLists = services.isNotEmpty() && lists.size < services.size && error == null
                if (loadingLists || busy) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(
                            if (busy) "  Wird eingelesen … (bei vielen Songs bis zu einer Minute)" else "  Playlists werden geladen …",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (services.isEmpty()) {
                    Text(
                        if (whose != null) "Verbindet zuerst Spotify oder TIDAL von $whose (Startseite → „Eure Konten“)."
                        else "Verbinde zuerst Spotify oder TIDAL (Einstellungen → Musikdienste). " +
                            "Danach kannst du hier deine Playlists wählen.",
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                lists.forEach { (svc, items) ->
                    Text(serviceName(svc), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    // Vorher sagen statt erst nach dem Fehlversuch
                    if (app.musicLikesMissing(svc)) {
                        Text(
                            "Für „♥ Lieblingssongs“ braucht BandPlan eine neue Erlaubnis von ${serviceName(svc)}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(onClick = { reconnect(svc) }) { Text("${serviceName(svc)} neu verbinden") }
                    }
                    items.forEach { (id, name) ->
                        val key = svc to id
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = key in chosen,
                                onCheckedChange = { chosen = if (it) chosen + key else chosen - key },
                            )
                            Text(name)
                        }
                    }
                }
                Text(
                    "Songs, die in mehreren gewählten Playlists stehen, zählen nur einmal. Änderungen in den Playlists " +
                        "übernimmt BandPlan höchstens einmal am Tag, wenn du die ${if (band.pair) "Playlists" else "Setlists"} öffnest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )

            }
        },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty() && !busy, onClick = {
                busy = true
                val picks = chosen.map { (svc, id) ->
                    Triple(svc, id, lists[svc]?.firstOrNull { it.first == id }?.second ?: id)
                }
                app.contributeBlend(band, b.id, picks) { err ->
                    runOnMain {
                        busy = false
                        if (err == null) onClose(true) else error = err
                    }
                }
            }) { Text("Beitragen") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { onClose(false) }) { Text("Später") } },
    )
}
