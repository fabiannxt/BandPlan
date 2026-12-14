package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Profile
import kotlinx.coroutines.launch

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
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    Text(
                        "Deine Bands",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                    data.bands.forEach { b ->
                        NavigationDrawerItem(
                            label = { Text(b.name) },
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
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    NavigationDrawerItem(
                        label = { Text("Mein Kalender") },
                        icon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                        selected = false,
                        onClick = { closeAnd { go(Screen.MyCalendar) } },
                    )
                    NavigationDrawerItem(
                        label = { Text("Einstellungen und Sicherung") },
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!app.configured) {
                    Text(
                        "Diese Test-Version ist noch nicht mit dem Server verbunden.",
                        color = MaterialTheme.colorScheme.error,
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
    Text("Willkommen!", style = MaterialTheme.typography.titleLarge)
    Text("Du bist noch in keiner Band. Gründe eine oder tritt mit einer Einladung bei.")
    Button(onClick = { go(Screen.CreateBand) }, modifier = Modifier.fillMaxWidth()) {
        Text("Band gründen")
    }
    OutlinedButton(onClick = { go(Screen.Join()) }, modifier = Modifier.fillMaxWidth()) {
        Text("Band beitreten")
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
    if (reachable) {
        Text("Auf dem neuesten Stand.", style = MaterialTheme.typography.bodySmall)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Server gerade nicht erreichbar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { app.refresh(band) }) { Text("Erneut versuchen") }
        }
    }

    Button(onClick = { go(Screen.Shared(band.id)) }, modifier = Modifier.fillMaxWidth()) {
        Text("Gemeinsamer Kalender")
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Dein Kalender in dieser Band", style = MaterialTheme.typography.titleMedium)
            Text(
                if (band.mySynced > 0) "Zuletzt geteilt: ${dateTimeText(band.mySynced)}"
                else "Noch nicht geteilt.",
            )
            CalendarButton(app, "Meinen Kalender teilen") { done -> app.shareCalendar(band, done) }
            Text(
                "Die App liest deinen Kalender nur, wenn du hier tippst, und teilt ihn " +
                    "nur mit „${band.name}“. Die Band sieht nur „belegt“, nie den Grund.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    Text("Mitglieder", style = MaterialTheme.typography.titleLarge)
    MemberRow(me.name + " (du)", me.photo, null)
    band.members.values.sortedBy { it.name.lowercase() }.forEach {
        val info = if (it.synced > 0) "Kalender vom ${dateTimeText(it.synced)}"
        else "hat den Kalender noch nicht geteilt"
        MemberRow(it.name, it.photo, info)
    }
    if (band.members.isEmpty()) {
        Text("Noch niemand sonst da. Lade deine Bandmitglieder ein!")
    }
    OutlinedButton(onClick = { onInvite(band) }, modifier = Modifier.fillMaxWidth()) {
        Text("Mitglieder einladen")
    }
    Text(
        "Wer die Einladung hat, kann beitreten. Schick sie nur an deine Bandmitglieder.",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun MemberRow(name: String, photo: String?, info: String?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(name, photo, 40.dp)
        Column {
            Text(name)
            if (info != null) Text(info, style = MaterialTheme.typography.bodySmall)
        }
    }
}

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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { go(Screen.CreateBand) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text(" Gründen")
            }
            OutlinedButton(onClick = { go(Screen.Join()) }, modifier = Modifier.weight(1f)) {
                Text("Beitreten")
            }
        }
        if (bands.isEmpty()) Text("Du bist noch in keiner Band.")
        bands.forEach { band ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(band.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${band.members.size + 1} Mitglieder",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row {
                        TextButton(onClick = { renaming = band }) { Text("Umbenennen") }
                        TextButton(onClick = { leaving = band }) {
                            Text("Verlassen", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    renaming?.let { band ->
        var name by remember(band.id) { mutableStateOf(band.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Band umbenennen") },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Der Name ändert sich nur auf deinem Handy.",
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
            text = {
                Text(
                    "Die Band wird von deinem Handy entfernt und deine geteilten Zeiten " +
                        "werden gelöscht. Zurück kommst du nur mit einer neuen Einladung.",
                )
            },
            confirmButton = {
                TextButton(onClick = { onLeave(band); leaving = null }) { Text("Verlassen") }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text("Abbrechen") } },
        )
    }
}
