package io.github.fabiannxt.bandplan.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.Profile
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun transparentItem(): ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

// ───────────────────────── Kalender-Zugriff ─────────────────────────

class CalendarLoader(val start: () -> Unit, val loading: Boolean, val denied: Boolean)

/**
 * Der einzige Weg, auf den Kalender zuzugreifen: Erst beim Aufruf von
 * [CalendarLoader.start] fragt die App nach dem Zugriff und liest den Kalender.
 */
@Composable
fun rememberCalendarLoader(app: UiActions, action: (done: () -> Unit) -> Unit): CalendarLoader {
    var loading by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val begin = {
        loading = true
        action { loading = false }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        denied = !ok
        if (ok) begin()
    }
    return CalendarLoader(
        start = {
            if (app.hasCalendarPermission()) begin()
            else ask.launch(Manifest.permission.READ_CALENDAR)
        },
        loading = loading,
        denied = denied,
    )
}

@Composable
fun DeniedHint() {
    Text(
        "Ohne Kalender-Zugriff geht das nicht. Du kannst ihn in den " +
            "Android-Einstellungen bei BandPlan erlauben.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

// ───────────────────────── Startseite ─────────────────────────

/**
 * Startseite: direkt die aktuelle Band.
 * Links das Seitenmenü (Bands wechseln, Mein Kalender, Einstellungen),
 * rechts oben das eigene Profilbild (Profil).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: UiActions,
    data: AppData,
    band: Band?,
    reachable: Boolean,
    go: (Screen) -> Unit,
    onSelectBand: (String) -> Unit,
    onInvite: (Band) -> Unit,
    drawerOpen: Boolean = false,
) {
    val me = data.profile ?: return
    val drawer = rememberDrawerState(if (drawerOpen) DrawerValue.Open else DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    fun closeAnd(action: () -> Unit) {
        scope.launch { drawer.close() }
        action()
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                    Text(
                        "BandPlan",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(16.dp),
                    )
                    Text(
                        "Bands",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    data.bands.forEach { b ->
                        NavigationDrawerItem(
                            label = { Text(b.name) },
                            icon = { Avatar(b.name, null, 28.dp) },
                            selected = b.id == band?.id,
                            onClick = { closeAnd { onSelectBand(b.id) } },
                        )
                    }
                    NavigationDrawerItem(
                        label = { Text("Bands verwalten") },
                        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        selected = false,
                        onClick = { closeAnd { go(Screen.Bands) } },
                    )
                    HorizontalDivider(Modifier.padding(16.dp))
                    NavigationDrawerItem(
                        label = { Text("Mein Kalender") },
                        icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                        selected = false,
                        onClick = { closeAnd { go(Screen.MyCalendar) } },
                    )
                    NavigationDrawerItem(
                        label = { Text("Einstellungen") },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        selected = false,
                        onClick = { closeAnd { go(Screen.Settings) } },
                    )
                }
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(band?.name ?: "BandPlan") },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menü")
                        }
                    },
                    actions = {
                        IconButton(onClick = { go(Screen.Profile) }) {
                            Avatar(me.name, me.photo, 32.dp)
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!app.configured) {
                    Text(
                        "Test-Version ohne Server-Verbindung.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (band == null) {
                    NoBand(go)
                } else {
                    BandContent(app, band, me, reachable, go, onInvite)
                }
            }
        }
    }
}

@Composable
private fun NoBand(go: (Screen) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Default.DateRange,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Text("Noch keine Band", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Gründe eine Band oder tritt mit einer Einladung bei.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = { go(Screen.CreateBand) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text("  Band gründen")
        }
        OutlinedButton(onClick = { go(Screen.Join()) }, modifier = Modifier.fillMaxWidth()) {
            Text("Einladung einfügen")
        }
    }
}

@Composable
private fun BandContent(
    app: UiActions,
    band: Band,
    me: Profile,
    reachable: Boolean,
    go: (Screen) -> Unit,
    onInvite: (Band) -> Unit,
) {
    if (!reachable) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Keine Verbindung zum Server",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { app.refresh(band) }) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Erneut versuchen",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }

    NextFreeCard(band, me) { go(Screen.Shared(band.id)) }
    MyShareCard(app, band)

    SectionTitle("Mitglieder · ${band.members.size + 1}") {
        InfoButton(
            "Mitglieder einladen",
            "Tippe auf das Teilen-Symbol und schick die Einladung z. B. per Messenger. " +
                "Wer sie hat, kann beitreten – schick sie also nur an deine Bandmitglieder.",
        )
        FilledTonalIconButton(onClick = { onInvite(band) }) {
            Icon(Icons.Default.Share, contentDescription = "Mitglieder einladen")
        }
    }
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        ListItem(
            headlineContent = { Text(me.name) },
            supportingContent = { Text("Du") },
            leadingContent = { Avatar(me.name, me.photo, 40.dp) },
            colors = transparentItem(),
        )
        band.members.values.sortedBy { it.name.lowercase() }.forEach { m ->
            ListItem(
                headlineContent = { Text(m.name) },
                supportingContent = {
                    Text(
                        if (m.synced > 0) "Kalender geteilt ${relativeText(m.synced)}"
                        else "Kalender noch nicht geteilt",
                    )
                },
                leadingContent = { Avatar(m.name, m.photo, 40.dp) },
                colors = transparentItem(),
            )
        }
        if (band.members.isEmpty()) {
            TextButton(onClick = { onInvite(band) }, modifier = Modifier.padding(8.dp)) {
                Text("Jetzt Mitglieder einladen")
            }
        }
    }
}

/** Große Karte: nächste gemeinsame freie Zeit, führt zum gemeinsamen Kalender. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NextFreeCard(band: Band, me: Profile, onOpen: () -> Unit) {
    val anyShared = band.mySynced > 0 || band.members.values.any { it.synced > 0 }
    val next = remember(band, me.name) {
        if (!anyShared) {
            null
        } else {
            val people = listOf(me.name to band.myBusy) + band.members.values.map { it.name to it.busy }
            val today = LocalDate.now()
            val windows = (0L until 56L).map { d ->
                val day = today.plusDays(d)
                day.atMs(8) to day.plusDays(1).startMs()
            }
            FreeTime.nextFree(
                windows, people,
                minMs = 2 * 60 * 60 * 1000L,
                notBefore = System.currentTimeMillis(),
            )
        }
    }
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Gemeinsamer Kalender", style = MaterialTheme.typography.labelLarge)
                when {
                    !anyShared -> Text(
                        "Noch keine Kalender geteilt",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    next == null -> Text(
                        "Keine gemeinsame Zeit in den nächsten 8 Wochen",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    else -> {
                        Text("Nächste freie Zeit für alle", style = MaterialTheme.typography.bodySmall)
                        Text(
                            localDate(next.start).format(DAY_TITLE),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "${timeText(next.start)} – ${timeText(next.end, isEnd = true)} Uhr",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Öffnen")
        }
    }
}

/** Kleine Karte: eigenen Kalender mit dieser Band teilen. */
@Composable
private fun MyShareCard(app: UiActions, band: Band) {
    val loader = rememberCalendarLoader(app) { done -> app.shareCalendar(band, done) }
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        ListItem(
            headlineContent = { Text("Dein Kalender") },
            supportingContent = {
                Text(
                    if (band.mySynced > 0) "Geteilt ${relativeText(band.mySynced)}"
                    else "Noch nicht geteilt",
                )
            },
            leadingContent = { Icon(Icons.Default.DateRange, contentDescription = null) },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InfoButton(
                        "Kalender teilen",
                        "Nur wenn du auf den Knopf tippst, liest BandPlan deinen Kalender " +
                            "und teilt deine belegten Zeiten mit „${band.name}“. " +
                            "Die Band sieht nur „belegt“, nie den Grund oder Titel. " +
                            "Tippe erneut, wenn sich dein Kalender geändert hat.",
                    )
                    if (loader.loading) {
                        CircularProgressIndicator(Modifier.size(40.dp).padding(8.dp), strokeWidth = 3.dp)
                    } else {
                        FilledTonalIconButton(onClick = loader.start) {
                            Icon(Icons.Default.Refresh, contentDescription = "Kalender jetzt teilen")
                        }
                    }
                }
            },
            colors = transparentItem(),
        )
        if (loader.denied) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { DeniedHint() }
        }
    }
}

// ───────────────────────── Bands verwalten ─────────────────────────

/** Alle Bands verwalten: gründen, beitreten, umbenennen, verlassen. */
@Composable
fun BandsScreen(
    bands: List<Band>,
    onBack: () -> Unit,
    go: (Screen) -> Unit,
    onRename: (Band, String) -> Unit,
    onLeave: (Band) -> Unit,
) {
    var renaming by remember { mutableStateOf<Band?>(null) }
    var leaving by remember { mutableStateOf<Band?>(null) }

    Page("Bands verwalten", onBack) {
        if (bands.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                bands.forEach { band ->
                    ListItem(
                        headlineContent = { Text(band.name) },
                        supportingContent = { Text("${band.members.size + 1} Mitglieder") },
                        leadingContent = { Avatar(band.name, null, 40.dp) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { renaming = band }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Umbenennen")
                                }
                                IconButton(onClick = { leaving = band }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Verlassen",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        },
                        colors = transparentItem(),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { go(Screen.CreateBand) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Gründen")
            }
            OutlinedButton(onClick = { go(Screen.Join()) }, modifier = Modifier.weight(1f)) {
                Text("Beitreten")
            }
        }
    }

    renaming?.let { band ->
        var name by remember(band.id) { mutableStateOf(band.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Umbenennen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Ändert den Namen nur auf deinem Handy.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onRename(band, name.trim()); renaming = null },
                    enabled = name.isNotBlank(),
                ) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Abbrechen") } },
        )
    }

    leaving?.let { band ->
        AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text("„${band.name}“ verlassen?") },
            text = { Text("Deine geteilten Zeiten werden gelöscht. Zurück nur mit neuer Einladung.") },
            confirmButton = {
                TextButton(onClick = { onLeave(band); leaving = null }) {
                    Text("Verlassen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text("Abbrechen") } },
        )
    }
}
