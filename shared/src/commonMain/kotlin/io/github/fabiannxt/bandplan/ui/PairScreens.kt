package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Blends
import io.github.fabiannxt.bandplan.data.MusicAuth
import io.github.fabiannxt.bandplan.data.MusicLimits
import io.github.fabiannxt.bandplan.data.Pairs
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Setlists

/*
 * Paare (gewünscht 28.12.2026): zwei Personen, ein Gerät. Startseite mit den Konten beider Personen,
 * dazu die gemeinsamen Playlists (Setlist-Seite) und eigene, kurze Einstellungen.
 */

/** Name eines Kontos zur Anzeige: „Spotify“, in Paaren „Spotify · Ben“. */
fun accountLabel(app: UiActions, band: Band, key: String): String {
    val me = app.store.data.value.profile
    if (!band.pair || me == null) return serviceName(key)
    val a = Pairs.accounts(band, me).firstOrNull { it.key == key } ?: return serviceName(key)
    return "${serviceName(a.service)} · ${a.person}"
}

/** „Spotify“ oder beim Partner eines Paars „Spotify von Ben“ */
fun accountText(data: AppData, key: String): String {
    val who = Pairs.bandId(key)?.let { id -> data.bands.firstOrNull { it.id == id } }?.let(Pairs::partner)?.name
    return serviceName(key) + if (who != null) " von $who" else ""
}

/** Verbundene Konten (Konto-Schlüssel, Anzeigename); in Paaren die beider Personen. */
fun connectedAccounts(app: UiActions, band: Band?): List<Pair<String, String>> {
    val me = app.store.data.value.profile
    if (band == null || !band.pair || me == null) return MusicServices.filter { app.musicConnected(it.first) }
    return Pairs.accounts(band, me).filter { app.musicConnected(it.key) }.map { it.key to accountLabel(app, band, it.key) }
}

/** Je Dienst ein verbundenes Konto (zum Suchen und Öffnen): meins, sonst das des Partners. */
fun serviceAccounts(app: UiActions, band: Band): List<Pair<String, String>> {
    val me = app.store.data.value.profile
    if (!band.pair || me == null) return connectedAccounts(app, null)
    return Pairs.onePerService(Pairs.accounts(band, me).filter { app.musicConnected(it.key) }).map { it.key to serviceName(it.service) }
}

/** Startseite eines Paars. */
@Composable
internal fun PairContent(app: UiActions, band: Band, me: Profile, onPlaylists: () -> Unit) {
    val data by app.store.data.collectAsState()
    val c = MaterialTheme.colorScheme
    val partner = Pairs.partner(band) ?: return
    val lists = remember(band) { Setlists.merge(band, me).size }
    val blends = remember(band) { Blends.merge(band, me).size }
    val accounts = Pairs.accounts(band, me)
    val everyone = accounts.groupBy { it.partner }.values.all { own -> own.any { it.key in data.music } }

    MusicExpiredCards(app, data, band)
    if (!everyone) {
        Card(colors = CardDefaults.cardColors(c.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("So geht’s los", style = MaterialTheme.typography.titleMedium)
                Text("1. Verbindet unten eure Konten, beide auf diesem Gerät.")
                Text("2. Legt gemeinsame Playlists an. Sie erscheinen von selbst in jedem verbundenen Konto.")
                Text("3. Startet eine Schnittmenge und findet die Songs, die ihr beide mögt.")
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KeyTile(
            "01", "Playlists", Icons.AutoMirrored.Filled.List, "$lists", if (lists == 1) "LISTE" else "LISTEN",
            c.primary, c.onPrimary, Modifier.weight(1f), onPlaylists,
        )
        KeyTile(
            "02", "Schnittmenge", Instruments.Note, "$blends", "",
            c.tertiary, c.onTertiary, Modifier.weight(1f), onPlaylists,
        )
    }
    SectionTitle("Eure Konten") {
        InfoButton(
            "Eure Konten",
            "Jede Person kann ein Spotify- und ein TIDAL-Konto verbinden, auch beides. Alles läuft über dieses eine " +
                "Gerät; das andere Handy braucht nur die Spotify- oder TIDAL-App.\n\n" +
                "Die Anmeldung läuft im Browser. Die Zugangsdaten bleiben nur auf diesem Gerät.\n\n" +
                "Spotify lässt BandPlan nur wenige Konten zu, die vorher einzeln freigeschaltet werden. Klappt es nicht, " +
                "frag die Person, von der du BandPlan hast. Bei TIDAL ist das nicht nötig.",
        )
    }
    PersonCard(app, data, band, me.name, me.photo, accounts.filter { !it.partner }, other = partner.name)
    PersonCard(app, data, band, partner.name, null, accounts.filter { it.partner }, other = me.name)
}

/** Eine Person mit ihren Konten bei Spotify und TIDAL. */
@Composable
private fun PersonCard(
    app: UiActions, data: AppData, band: Band, name: String, photo: String?, accounts: List<Pairs.Account>, other: String,
) {
    val c = MaterialTheme.colorScheme
    val login = rememberMusicLogin(app)
    /** Gleicher Dienst wie die andere Person: vorher erklären, wie man das Konto wechselt */
    var ask by remember { mutableStateOf<Pairs.Account?>(null) }
    var off by remember { mutableStateOf<Pairs.Account?>(null) }
    Card(colors = CardDefaults.cardColors(c.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(name, photo, 36.dp)
            Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
        }
        accounts.forEach { a ->
            val on = a.key in data.music
            val until = MusicLimits.pausedUntil(a.service)
            ListItem(
                headlineContent = { Text(serviceName(a.service)) },
                supportingContent = {
                    Text(
                        when {
                            !app.musicConfigured(a.key) -> "In dieser Version noch nicht eingerichtet"
                            on && until != null -> "Verbunden · zu viele Anfragen, Pause ${MusicLimits.untilText(until)}. Danach geht es von selbst weiter."
                            on && app.musicLikesMissing(a.key) -> "Verbunden · für Lieblingssongs einmal trennen und neu verbinden"
                            on -> "Verbunden"
                            a.key in data.musicExpired -> "Anmeldung abgelaufen – bitte neu verbinden"
                            else -> "Nicht verbunden"
                        },
                    )
                },
                trailingContent = {
                    if (app.musicConfigured(a.key)) {
                        TextButton(onClick = {
                            val taken = Pairs.accounts(band, data.profile ?: return@TextButton)
                                .any { it.service == a.service && it.key != a.key && it.key in data.music }
                            if (on) off = a else if (taken) ask = a else login(a.key)
                        }) { Text(if (on) "Trennen" else "Verbinden") }
                    }
                },
                colors = transparentItem(),
            )
        }
    }
    ask?.let { a ->
        val service = serviceName(a.service)
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text("$service von $name") },
            text = {
                Text(
                    "Im Browser ist vielleicht noch $other angemeldet.\n\n" +
                        if (a.service == MusicAuth.SPOTIFY) "Spotify zeigt gleich, wer angemeldet ist. Steht dort nicht $name, tippe auf " +
                            "„Nicht du?“ und melde dich mit dem Konto von $name an."
                        else "Öffnet sich TIDAL ohne nach einem Konto zu fragen, melde dich zuerst auf tidal.com ab. " +
                            "Danach hier noch einmal verbinden.",
                )
            },
            confirmButton = { TextButton(onClick = { ask = null; login(a.key) }) { Text("Weiter") } },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Abbrechen") } },
        )
    }
    off?.let { a ->
        AlertDialog(
            onDismissRequest = { off = null },
            title = { Text("${serviceName(a.service)} von $name trennen?") },
            text = { Text("Die Playlists dort bleiben, werden aber nicht mehr abgeglichen. Nach dem Verbinden geht es mit ihnen weiter.") },
            confirmButton = { TextButton(onClick = { off = null; app.disconnectMusic(a.key) }) { Text("Trennen") } },
            dismissButton = { TextButton(onClick = { off = null }) { Text("Abbrechen") } },
        )
    }
}

/** Einstellungen eines Paars: Namen, Abgleich im Hintergrund (Android), löschen. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PairSettings(app: UiActions, band: Band, onSaveTitle: (String) -> Unit, onDelete: () -> Unit) {
    val data by app.store.data.collectAsState()
    val c = MaterialTheme.colorScheme
    var title by remember(band.id) { mutableStateOf(band.title) }
    var partner by remember(band.id) { mutableStateOf(Pairs.partner(band)?.name.orEmpty()) }
    if (foldTitle("Euer Paar", "band.all")) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(40) },
            label = { Text("Name des Paars") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = partner,
            onValueChange = { partner = it.take(30) },
            label = { Text("Name der zweiten Person") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Deinen eigenen Namen änderst du im Profil.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        Button(
            onClick = {
                app.renamePartner(band, partner.trim())
                onSaveTitle(title.trim())
            },
            enabled = title.isNotBlank() && partner.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Speichern") }
    }
    // Am PC gibt es keinen Hintergrund-Abgleich: Dort gleicht BandPlan ab, solange es offen ist
    if (!app.isComputer && foldTitle("Abgleich im Hintergrund", "pair.sync")) {
        Card(colors = CardDefaults.cardColors(c.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pairs.INTERVALS.forEach { min ->
                        androidx.compose.material3.FilterChip(
                            selected = data.pairSync == min,
                            onClick = { app.setPairSync(min) },
                            label = { Text(if (min == 0) "Aus" else "$min min") },
                        )
                    }
                }
                Text(
                    "Gleicht eure Playlists auch ab, wenn BandPlan zu ist. Dafür fragt das Handy kurz nach, ob sich etwas " +
                        "geändert hat; Songs lädt es nur bei Änderungen. Zum Stromsparen kann Android den Abgleich verschieben. " +
                        "Bei offener App läuft er ständig.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                )
            }
        }
    }
    SectionTitle("Gefahrenzone")
    OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) { Text("Paar löschen", color = c.error) }
}
