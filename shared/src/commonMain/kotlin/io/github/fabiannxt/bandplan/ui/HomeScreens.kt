package io.github.fabiannxt.bandplan.ui

import io.github.fabiannxt.bandplan.data.nowMs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.RangeSlider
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.linksFor
import io.github.fabiannxt.bandplan.data.Proposals
import io.github.fabiannxt.bandplan.data.Role
import kotlinx.coroutines.launch

@Composable
fun transparentItem(): ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

// ───────────────────────── Kalender-Zugriff ─────────────────────────

class CalendarLoader(val start: () -> Unit, val loading: Boolean, val denied: Boolean, val message: String?)

/**
 * Der einzige Weg, auf den Kalender zuzugreifen: Erst beim Aufruf von
 * [CalendarLoader.start] fragt die App nach dem Zugriff und liest den Kalender.
 */
@Composable
fun rememberCalendarLoader(app: UiActions, action: (done: (String?) -> Unit) -> Unit): CalendarLoader {
    var loading by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val begin = {
        loading = true
        message = null
        action { msg -> runOnMain { loading = false; message = msg } }
    }
    val ask = rememberCalendarPermission(write = false) { ok ->
        denied = !ok
        if (ok) begin()
    }
    return CalendarLoader(
        start = {
            if (app.hasCalendarPermission()) begin()
            else ask()
        },
        loading = loading,
        denied = denied,
        message = message,
    )
}

/** Meldung nach dem Kalender-Lesen; bei „kein Kalender“ mit Knopf zu den Konto-Einstellungen. */
@Composable
fun CalendarMessage(text: String?) {
    text ?: return
    val openSettings = rememberSystemSettings()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        if (text.contains("Kontosynchronisierung")) {
            TextButton(onClick = {
                openSettings()
            }) { Text("Konto-Einstellungen öffnen") }
        }
    }
}

@Composable
fun DeniedHint(computer: Boolean = false) {
    Text(
        if (computer) "Am PC brauchst du dafür den Abo-Link deines Outlook-Kalenders. Tippe noch einmal auf " +
            "den Knopf, die Anleitung steht im Fenster."
        else "Ohne Kalender-Zugriff geht das nicht. Du kannst ihn in den " +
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
    /** Einstellungen öffnen (Zahnrad und Seitenmenü führen auf dieselbe Seite) */
    openSettings: () -> Unit = {},
) {
    val me = data.profile ?: return
    var showGuides by remember { mutableStateOf(false) }
    fun openTarget(t: GuideTarget) {
        // Paare haben weder Kalender noch Demos
        if (band?.pair == true && t !in PAIR_TARGETS) return
        when (t) {
            GuideTarget.CALENDAR -> band?.let { go(Screen.Shared(it.id)) }
            GuideTarget.SETLISTS -> band?.let { go(Screen.Setlists(it.id)) }
            GuideTarget.DEMOS -> band?.let { go(Screen.Demos(it.id)) }
            GuideTarget.TOGETHER -> band?.let { go(if (showTogether(app)) Screen.Together(it.id) else Screen.Demos(it.id)) }
            GuideTarget.IDEAS -> band?.let { go(Screen.Ideas(it.id)) }
            GuideTarget.NEWS -> go(Screen.News)
            GuideTarget.SETTINGS -> openSettings()
            GuideTarget.HOME -> {}
        }
    }
    if (showGuides) GuidesDialog(app.isComputer, pair = band?.pair == true, onTry = ::openTarget) { showGuides = false }
    // Nach einem Update einmal die wichtigsten Neuerungen vorstellen (nicht über anderen Fragen)
    else if (data.notice == null) WhatsNewDialog(app, data, ::openTarget)
    val drawer = rememberDrawerState(if (drawerOpen) DrawerValue.Open else DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    fun closeAnd(action: () -> Unit) {
        scope.launch { drawer.close() }
        action()
    }

    // Responsiv: Auf breiten Bildschirmen (PC, Tablet quer) steht das Menü fest links,
    // sonst klappt es aus – höchstens 360 dp breit, damit es nie den Bildschirm füllt
    androidx.compose.foundation.layout.BoxWithConstraints {
    val wide = maxWidth >= WIDE_SCREEN
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = !wide,
        drawerContent = {
            ModalDrawerSheet(
                // Gut drei Viertel der Breite, höchstens 360 dp: rechts bleibt die Startseite sichtbar
                modifier = Modifier.fillMaxWidth(0.78f).widthIn(max = 360.dp),
                drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
                drawerContainerColor = MaterialTheme.colorScheme.background,
            ) {
                MenuPanel(
                    me = me,
                    bands = data.bands,
                    current = band?.id,
                    onClose = { scope.launch { drawer.close() } },
                    onSelectBand = { id -> closeAnd { onSelectBand(id) } },
                    onBands = { closeAnd { go(Screen.Bands) } },
                    onCalendar = { closeAnd { go(Screen.MyCalendar) } },
                    onSettings = { closeAnd(openSettings) },
                    onProfile = { closeAnd { go(Screen.Profile) } },
                )
            }
        },
    ) {
      Row(Modifier.fillMaxSize()) {
        if (wide) {
            androidx.compose.material3.Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.width(300.dp).fillMaxHeight(),
            ) {
                MenuPanel(
                    me = me,
                    bands = data.bands,
                    current = band?.id,
                    onClose = {},
                    onSelectBand = onSelectBand,
                    onBands = { go(Screen.Bands) },
                    onCalendar = { go(Screen.MyCalendar) },
                    onSettings = openSettings,
                    onProfile = { go(Screen.Profile) },
                    permanent = true,
                )
            }
        }
      Box(Modifier.weight(1f)) {
        val new = isNewDesign
        Scaffold(
            modifier = Modifier.background(MaterialTheme.colorScheme.background).dotGrid(),
            containerColor = if (new) Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            band?.title ?: "BandPlan",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = if (new) 12.dp else 0.dp),
                        )
                    },
                    colors = if (new) {
                        TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                    } else {
                        TopAppBarDefaults.topAppBarColors()
                    },
                    navigationIcon = {
                        if (wide) {
                            // Menü steht schon links
                        } else if (new) {
                            FilledIconButton(
                                onClick = { scope.launch { drawer.open() } },
                                modifier = Modifier.padding(start = 4.dp).size(44.dp),
                                shape = if (isTeDesign) RoundedCornerShape(10.dp) else CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                ),
                            ) {
                                Icon(Icons.Default.Menu, contentDescription = "Menü")
                            }
                        } else IconButton(onClick = { scope.launch { drawer.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menü")
                        }
                    },
                    actions = {
                        // Funktionen kennenlernen: Anleitung je Funktion (gewünscht 21.12.2026)
                        IconButton(onClick = { showGuides = true }) {
                            Icon(Icons.Default.Info, contentDescription = "Funktionen kennenlernen")
                        }
                        if (band != null) {
                            IconButton(
                                onClick = openSettings,
                                modifier = Modifier.roundOutline(),
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = "Einstellungen")
                            }
                        }
                        // Nur, was ich noch nicht gesehen habe (gewünscht 26.12.2026)
                        val open = remember(data) { io.github.fabiannxt.bandplan.News.count(data) }
                        if (!new || band == null) IconButton(onClick = { go(Screen.News) }) {
                            BadgedBox(badge = { if (open > 0) Badge { Text("$open") } }) {
                                Icon(Icons.Default.Notifications, contentDescription = "Neuigkeiten")
                            }
                        }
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
                    .responsiveWidth()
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
    }
    }
}

/** Diese Seiten gibt es auch für Paare */
internal val PAIR_TARGETS = setOf(GuideTarget.HOME, GuideTarget.SETLISTS, GuideTarget.NEWS, GuideTarget.SETTINGS)

private const val PAIR_DELETE = "Eure gemeinsamen Playlists und Schnittmengen verschwinden aus BandPlan. In Spotify und TIDAL " +
    "bleiben die Playlists stehen. Das lässt sich nicht rückgängig machen."

/** Ab dieser Breite gilt der Bildschirm als „breit“ (Menü fest links, zwei Spalten). */
val WIDE_SCREEN = 1000.dp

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
            "Gründe eine Band oder tritt mit einer Einladung bei.\n\nNur zu zweit? Beim Gründen „Paar“ wählen: gemeinsame " +
                "Playlists und eure Musik-Schnittmenge.",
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
    // Ganz oben, damit man es nicht übersieht (gewünscht 23.12.2026)
    UpdateBanner()
    if (!reachable) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        "Keine Verbindung zum Server",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    app.serverProblem()?.let {
                        Text(it, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                    }
                }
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

    if (band.founderKey.isEmpty()) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
            Text(
                "Alte Test-Band ohne Rollen. Bitte neu gründen, um einladen zu können.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
            )
        }
    }

    if (band.pair) {
        PairContent(app, band, me) { go(Screen.Setlists(band.id)) }
        AppNewsSection(app)
        return
    }

    NextRehearsalCard(app, band, me) { go(Screen.News) }
    val setlistCount = io.github.fabiannxt.bandplan.data.Setlists.merge(band, me).size
    val demoCount = io.github.fabiannxt.bandplan.data.Demos.merge(band, me).size
    if (isTeDesign) {
        // TE: drei Tasten nebeneinander wie auf einem Gerät
        val c = MaterialTheme.colorScheme
        val week = today().isoWeek()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KeyTile(
                "01", "Kalender", Icons.Default.DateRange, "$week", "KW",
                c.primary, c.onPrimary, Modifier.weight(1f),
            ) { go(Screen.Shared(band.id)) }
            KeyTile(
                "02", "Setlists", Icons.AutoMirrored.Filled.List, "$setlistCount",
                if (setlistCount == 1) "LISTE" else "LISTEN",
                c.secondaryContainer, c.onSecondaryContainer, Modifier.weight(1f),
            ) { go(Screen.Setlists(band.id)) }
            KeyTile(
                "03", "Demos", Instruments.Guitar, "$demoCount",
                if (demoCount == 1) "SONG" else "SONGS",
                c.tertiary, c.onTertiary, Modifier.weight(1f),
            ) { go(Screen.Demos(band.id)) }
        }
    } else {
        CalendarCard { go(Screen.Shared(band.id)) }
        SetlistCard(setlistCount) { go(Screen.Setlists(band.id)) }
        DemoCard(demoCount) { go(Screen.Demos(band.id)) }
    }

    AppNewsSection(app)

    val admins = band.admins
    val iAmAdmin = me.pub in admins
    var selected by remember { mutableStateOf<MemberState?>(null) }
    var showMembers by rememberFold("home.members", false)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { showMembers = !showMembers },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (showMembers) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (showMembers) "Zuklappen" else "Aufklappen",
            tint = MaterialTheme.colorScheme.primary,
        )
        Row(Modifier.weight(1f)) {
            SectionTitle("Mitglieder · ${band.members.size + 1}") {
        InfoButton(
            "Rollen",
            "Gründer und Co-Gründer können die Band bearbeiten, Mitglieder einladen, " +
                "entfernen und zu Co-Gründern ernennen. Nur der Gründer kann die Band auflösen. " +
                "Tippe als Gründer oder Co-Gründer auf ein Mitglied, um seine Rolle zu ändern.",
        )
        if (iAmAdmin) {
            FilledTonalIconButton(onClick = { onInvite(band) }) {
                Icon(Icons.Default.Share, contentDescription = "Mitglieder einladen")
            }
        }
            }
        }
    }
    if (isTeDesign && !showMembers) {
        // TE: Mitglieder als Leiste mit Gesichtern und großer Zahl
        val people = listOf(me.name to me.photo) +
            band.members.values.sortedBy { it.name.lowercase() }.map { it.name to it.photo }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable { showMembers = true }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                people.take(6).forEach { (n, p) ->
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(2.dp),
                    ) { Avatar(n, p, 36.dp) }
                }
            }
            // Verknüpfte Konten (Handy + PC) zählen als eine Person
            val count = io.github.fabiannxt.bandplan.data.Persons.canonical(band, me).values.distinct().size
            Text("$count", style = MaterialTheme.typography.displaySmall)
            Text(
                if (count == 1) " PERSON" else " LEUTE",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
    if (showMembers) Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        val myPartner = io.github.fabiannxt.bandplan.data.Persons.partner(band, me, me.id)
        @Composable
        fun meRow() {
            ListItem(
                headlineContent = { Text(me.name) },
                supportingContent = {
                    Text(
                        "Du" +
                            (if (io.github.fabiannxt.bandplan.data.Persons.isPassive(band, me, me.id)) " · passiv" else "") +
                            when {
                                myPartner != null -> " · verknüpft mit „${band.members[myPartner]?.name}“"
                                band.myLinkedTo != null ->
                                    " · Verknüpfung mit „${band.members[band.myLinkedTo]?.name ?: "?"}“ wartet: dort auch „Das bin auch ich“ wählen"
                                else -> ""
                            },
                    )
                },
                leadingContent = { Avatar(me.name, me.photo, 40.dp) },
                trailingContent = { RoleLabel(band.roleOf(me.pub)) },
                colors = transparentItem(),
            )
        }
        // Sortiert nach Rang (Gründer, Co-Gründer, Mitglied, passiv), darin alphabetisch (gewünscht 21.12.2026)
        fun rank(pub: String, id: String) = when (band.roleOf(pub)) {
            Role.FOUNDER -> 0
            Role.CO_FOUNDER -> 1
            else -> if (io.github.fabiannxt.bandplan.data.Persons.isPassive(band, me, id)) 3 else 2
        }
        val ordered: List<MemberState?> = (listOf<MemberState?>(null) + band.members.values).sortedWith(
            compareBy({ m -> if (m == null) rank(me.pub, me.id) else rank(m.pub, m.id) }, { m -> (m?.name ?: me.name).lowercase() }),
        )
        ordered.forEach { m ->
            if (m == null) {
                meRow()
                return@forEach
            }
            val role = band.roleOf(m.pub)
            val partner = io.github.fabiannxt.bandplan.data.Persons.partner(band, me, m.id)
            ListItem(
                headlineContent = { Text(m.name) },
                supportingContent = {
                    Text(
                        when {
                            m.demosOnly -> "Computer, nur für Demos"
                            m.synced > 0 -> "Kalender geteilt ${relativeText(m.synced)}"
                            // Verknüpftes Konto teilt den Kalender schon (z. B. Handy statt PC)
                            partner != null && (if (partner == me.id) band.mySynced else band.members[partner]?.synced ?: 0) > 0 ->
                                "Kalender über „${if (partner == me.id) me.name else band.members[partner]?.name}“ geteilt"
                            else -> "Kalender noch nicht geteilt"
                        } +
                            (if (io.github.fabiannxt.bandplan.data.Persons.isPassive(band, me, m.id)) " · passiv" else "") +
                            when (partner) {
                                null -> ""
                                me.id -> " · dein anderes Konto"
                                else -> " · gleiche Person wie „${band.members[partner]?.name}“"
                            },
                    )
                },
                leadingContent = { Avatar(m.name, m.photo, 40.dp) },
                trailingContent = { RoleLabel(role) },
                // Alle können „Das bin auch ich“ wählen; Rollen ändern nur Gründer/Co-Gründer
                modifier = if (m.pub.isNotEmpty()) Modifier.clickable { selected = m } else Modifier,
                colors = transparentItem(),
            )
        }
        if (band.members.isEmpty() && iAmAdmin) {
            TextButton(onClick = { onInvite(band) }, modifier = Modifier.padding(8.dp)) {
                Text("Jetzt Mitglieder einladen")
            }
        }
    }

    selected?.let { m -> MemberDialog(app, band, me, m, iAmAdmin) { selected = null } }
}

@Composable
private fun RoleLabel(role: Role) {
    if (role == Role.MEMBER) return
    Surface(
        color = if (role == Role.FOUNDER) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (role == Role.FOUNDER) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            role.label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * Mitglied: „Das bin auch ich“ (Konten verknüpfen, alle); Rolle, passiv, entfernen (nur Gründer und
 * Co-Gründer; den Gründer selbst kann niemand ändern).
 */
@Composable
private fun MemberDialog(app: UiActions, band: Band, me: Profile, member: MemberState, iAmAdmin: Boolean, onDismiss: () -> Unit) {
    val isCo = band.roleOf(member.pub) == Role.CO_FOUNDER
    val canManage = iAmAdmin && band.roleOf(member.pub) != Role.FOUNDER
    val passive = member.id in band.info?.passive.orEmpty()
    val linkedByMe = band.myLinkedTo == member.id
    var confirmRemove by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Avatar(member.name, member.photo, 56.dp) },
        title = { Text(member.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (confirmRemove) {
                    Text(
                        "Wirklich aus „${band.title}“ entfernen? Die Person sieht die Band dann nicht mehr. " +
                            "Ihre Songs, Aufnahmen und Kommentare bleiben für die Band erhalten.",
                    )
                } else {
                    TextButton(onClick = {
                        app.linkAccount(band, if (linkedByMe) null else member.id)
                        onDismiss()
                    }) {
                        Text(if (linkedByMe) "Verknüpfung lösen" else "Das bin auch ich (Konten verknüpfen)")
                    }
                    if (!linkedByMe) {
                        Text(
                            "Zum Beispiel Handy und PC: Beide Konten zählen dann als eine Person – eine Stimme bei " +
                                "Proben, Termine beider Geräte im Kalender. Gilt, sobald du es auch am anderen Gerät wählst.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (canManage) TextButton(onClick = {
                        app.setPassive(band, member.id, !passive)
                        onDismiss()
                    }) {
                        Text(if (passive) "Wieder aktives Mitglied" else "Passives Mitglied (stimmt nicht ab)")
                    }
                    if (canManage) TextButton(onClick = {
                        if (app.setCoFounder(band, member.pub, !isCo)) onDismiss()
                        else error = "Das geht nicht: Du würdest dir damit selbst die Rechte entziehen."
                    }) {
                        Text(if (isCo) "Co-Gründer-Rolle entziehen" else "Zum Co-Gründer ernennen")
                    }
                    if (canManage) TextButton(onClick = { confirmRemove = true }) {
                        Text("Aus der Band entfernen", color = MaterialTheme.colorScheme.error)
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            if (confirmRemove) {
                TextButton(onClick = { app.removeMember(band, member.pub); onDismiss() }) {
                    Text("Entfernen", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/**
 * Karten mit den nächsten festen Proben als Karussell: immer eine sichtbar,
 * nach links/rechts wischen zeigt die nächste bzw. vorige. Punkte darunter zeigen die Stelle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NextRehearsalCard(app: UiActions, band: Band, me: Profile, onOpen: () -> Unit) {
    val now = nowMs()
    val upcoming = Proposals.views(band, me)
        .filter { it.status == ProposalStatus.ACCEPTED }
        .flatMap { v -> Proposals.occurrences(v.proposal, now, now + 120L * 24 * 3600 * 1000).map { v.proposal to it } }
        .sortedBy { it.second.s }
        .take(12)
    if (upcoming.isEmpty()) return
    val pager = androidx.compose.foundation.pager.rememberPagerState { upcoming.size }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            pageSpacing = 10.dp,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val (proposal, p) = upcoming[page]
            RehearsalPage(app, band, me, proposal, p, first = page == 0, onOpen = onOpen)
        }
        if (upcoming.size > 1) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                upcoming.indices.forEach { i ->
                    val on = i == pager.currentPage
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = if (on) 16.dp else 6.dp, height = 6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (on) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                    )
                }
            }
        }
    }
}

/** Eine Probe im Karussell. Dezent: Karte in Grau, nur ein oranger Streifen und die Uhrzeit leuchten. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RehearsalPage(
    app: UiActions,
    band: Band,
    me: Profile,
    proposal: io.github.fabiannxt.bandplan.data.Proposal,
    p: io.github.fabiannxt.bandplan.data.Occurrence,
    first: Boolean,
    onOpen: () -> Unit,
) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(
                Modifier.width(6.dp).fillMaxHeight().background(
                    if (first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                ),
            )
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (first) "NÄCHSTE PROBE" else "DANACH",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        localDate(p.s).format(DAY_TITLE),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        timeText(p.s),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = DotFont),
                        color = if (first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "  bis ${timeText(p.e, isEnd = true)} · ${p.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                if (p.place.isNotBlank()) Text(p.place, style = MaterialTheme.typography.bodySmall)
                if (p.notes.isNotBlank()) {
                    Text(p.notes, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                }
                RoomRow(app, band, me, proposal, p)
            }
        }
    }
}

/**
 * Proberaum: Knopf zum Buchungsplan (in der Woche des Termins) und Markierung „reserviert“.
 * Erscheint nur, wenn in den Band-Einstellungen ein Link hinterlegt ist.
 */
@Composable
fun RoomRow(
    app: UiActions,
    band: Band,
    me: Profile,
    proposal: io.github.fabiannxt.bandplan.data.Proposal,
    occ: io.github.fabiannxt.bandplan.data.Occurrence,
    onPrimary: Boolean = false,
) {
    if (band.roomUrl.isBlank()) return
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val key = io.github.fabiannxt.bandplan.data.Room.key(proposal, occ)
    val by = io.github.fabiannxt.bandplan.data.Room.bookedBy(band, me, key)
    val color = if (onPrimary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (by != null) {
            // Auch reserviert noch antippbar: öffnet den Buchungsplan (z. B. zum Nachsehen)
            TextButton(
                onClick = { runCatching { uri.openUri(io.github.fabiannxt.bandplan.data.Room.link(band.roomUrl, occ.s)) } },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Text(
                    "  Raum reserviert" + (if (by != me.id) " (${band.members[by]?.name ?: "?"})" else "") + " ↗",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            TextButton(onClick = { app.setRoomBooked(band, key, false) }) { Text("Rückgängig", color = color) }
        } else {
            TextButton(onClick = {
                runCatching { uri.openUri(io.github.fabiannxt.bandplan.data.Room.link(band.roomUrl, occ.s)) }
            }) { Text("Raum reservieren ↗", color = color) }
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            TextButton(onClick = { app.setRoomBooked(band, key, true) }) {
                Icon(Icons.Default.Check, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Text(" Reserviert", color = color)
            }
        }
    }
}

/** Karte: führt zu den Setlists. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetlistCard(count: Int, onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(32.dp))
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Setlists", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (count == 0) "Songs und Setlists planen" else "$count ${if (count == 1) "Liste" else "Listen"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Öffnen")
        }
    }
}

/** Karte: führt zu den Demos (eigene Songs mit Tonspuren). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DemoCard(count: Int, onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Instruments.Guitar, contentDescription = null, modifier = Modifier.size(32.dp))
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Demos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (count == 0) "Eigene Songs mit Tonspuren" else "$count ${if (count == 1) "Song" else "Songs"}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Öffnen")
        }
    }
}

/** Neue Listen anderer, bei denen ich noch nicht gefragt wurde, ob ich sie übernehmen will. */
fun newSetlists(band: Band, me: Profile) =
    io.github.fabiannxt.bandplan.data.Setlists.merge(band, me).filter {
        it.id !in band.linkAsked && band.linksFor(it.id).isEmpty() && it.creatorId != me.id
    }

/** Große Karte: führt zum gemeinsamen Kalender. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarCard(onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(32.dp))
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Gemeinsamer Kalender",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("Freie Zeiten sehen, Proben vorschlagen", style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Öffnen")
        }
    }
}

/** Kleine Karte: eigenen Kalender mit dieser Band teilen. */
@Composable
private fun MyShareCard(app: UiActions, band: Band, writeOn: Boolean, onSettings: () -> Unit) {
    val loader = rememberCalendarLoader(app) { done -> app.shareCalendar(band, done) }
    // Verknüpftes Konto (z. B. Handy) teilt schon: hier muss nichts geteilt werden
    val me = app.store.data.value.profile
    val partner = me?.let { io.github.fabiannxt.bandplan.data.Persons.partner(band, it, it.id) }?.let { band.members[it] }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        ListItem(
            headlineContent = { Text("Dein Kalender") },
            supportingContent = {
                Text(
                    when {
                        band.mySynced > 0 -> "Zeiten geteilt ${relativeText(band.mySynced)}"
                        partner != null && partner.synced > 0 ->
                            "Kommt von deinem verknüpften Konto „${partner.name}“ (${relativeText(partner.synced)}) – " +
                                "hier musst du nichts teilen"
                        else -> "Zeiten noch nicht geteilt"
                    },
                )
            },
            leadingContent = { Icon(Icons.Default.DateRange, contentDescription = null) },
            trailingContent = {
                InfoButton(
                    "Dein Kalender",
                    if (app.isComputer) "„Zeiten hochladen“: BandPlan liest deinen Outlook-Kalender über den Abo-Link " +
                        "und teilt nur deine belegten Zeiten mit „${band.title}“ – nie Titel oder Grund. Tippe " +
                        "erneut, wenn sich dein Kalender geändert hat. Den Link änderst oder trennst du mit " +
                        "„Outlook-Link ändern“.\n\nEintragen kann BandPlan am PC nichts: Speichere feste Proben in " +
                        "den Neuigkeiten mit „Als Kalenderdatei“ und öffne die Datei per Doppelklick."
                    else "„Hochladen“ (Pfeil nach oben): BandPlan liest deinen Kalender und teilt nur " +
                        "deine belegten Zeiten mit „${band.title}“ – nie Titel oder Grund. Tippe erneut, " +
                        "wenn sich dein Kalender geändert hat.\n\n" +
                        "„Aktualisieren“ (Pfeile im Kreis): BandPlan prüft deinen eigenen Kalender " +
                        "und sorgt dafür, dass dort genau die Proben aus der App stehen – fehlende werden " +
                        "eingetragen, doppelte oder abgesagte gelöscht. Andere Termine bleiben unberührt.",
                )
            },
            colors = transparentItem(),
        )
        // Untereinander, damit die Beschriftung auch auf schmalen Handys ganz zu sehen ist
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = loader.start, enabled = !loader.loading, modifier = Modifier.fillMaxWidth()) {
                if (loader.loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Instruments.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Zeiten hochladen")
            }
            // Am PC: Abo-Link ändern oder trennen; eintragen geht dort nur über die Kalenderdatei
            rememberCalendarLinkEditor()?.let { edit ->
                OutlinedButton(onClick = edit, modifier = Modifier.fillMaxWidth()) { Text("Outlook-Link ändern") }
            }
            if (!app.isComputer) OutlinedButton(
                onClick = {
                    if (!writeOn) {
                        onSettings()
                        return@OutlinedButton
                    }
                    checking = true
                    result = null
                    app.checkRehearsalCalendar { r ->
                        runOnMain {
                            checking = false
                            result = when {
                                r == null -> "Proben-Eintragen ist ausgeschaltet oder die Berechtigung fehlt."
                                r.added + r.removed + r.updated == 0 -> "Alles stimmt – dein Kalender ist auf dem neuesten Stand."
                                else -> listOfNotNull(
                                    r.added.takeIf { it > 0 }?.let { "$it eingetragen" },
                                    r.updated.takeIf { it > 0 }?.let { "$it aktualisiert" },
                                    r.removed.takeIf { it > 0 }?.let { "$it gelöscht" },
                                ).joinToString(", ") + "."
                            }
                        }
                    }
                },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Proben aktualisieren")
            }
        }
        if (!writeOn && !app.isComputer) {
            Text(
                "Zum Abgleichen zuerst in den Einstellungen „Proben in meinen Kalender“ einschalten.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
        result?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
        if (loader.denied || loader.message != null) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                if (loader.denied) DeniedHint(app.isComputer)
                CalendarMessage(loader.message)
            }
        }
    }
}

// ───────────────────────── Bands verwalten ─────────────────────────

/** Alle Bands: gründen, beitreten, bearbeiten (Gründer/Co-Gründer), verlassen. */
@Composable
fun BandsScreen(
    bands: List<Band>,
    myPub: String,
    onBack: () -> Unit,
    go: (Screen) -> Unit,
    onLeave: (Band) -> Unit,
) {
    var leaving by remember { mutableStateOf<Band?>(null) }

    Page("Bands verwalten", onBack) {
        if (bands.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                bands.forEach { band ->
                    val role = band.roleOf(myPub)
                    ListItem(
                        headlineContent = { Text(band.title) },
                        supportingContent = { Text(if (band.pair) "Paar" else "${band.members.size + 1} Mitglieder · ${role.label}") },
                        leadingContent = { Avatar(band.title, band.photo, 40.dp) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { go(Screen.BandSettings(band.id)) }) {
                                    Icon(Icons.Default.Settings, contentDescription = if (band.pair) "Einstellungen des Paars" else "Band-Einstellungen")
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

    leaving?.let { band ->
        val founder = band.roleOf(myPub) == Role.FOUNDER
        AlertDialog(
            onDismissRequest = { leaving = null },
            title = { Text(if (band.pair) "„${band.title}“ löschen?" else "„${band.title}“ verlassen?") },
            text = {
                Text(
                    if (band.pair) PAIR_DELETE else "Deine geteilten Zeiten werden gelöscht. Zurück nur mit neuer Einladung." +
                        if (founder) " Die Band bleibt für die anderen bestehen. Zum Auflösen " +
                            "nutze Einstellungen → Band." else "",
                )
            },
            confirmButton = {
                TextButton(onClick = { onLeave(band); leaving = null }) {
                    Text(if (band.pair) "Löschen" else "Verlassen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { leaving = null }) { Text("Abbrechen") } },
        )
    }
}

// ───────────────────────── Band bearbeiten ─────────────────────────

/**
 * Band-Einstellungen. „Nur für dich“ (Farbe im eigenen Kalender) sieht jedes Mitglied;
 * Name, Bild und Probenzeiten nur Gründer/Co-Gründer; auflösen nur der Gründer.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BandSettingsScreen(
    app: UiActions,
    band: Band,
    myPub: String,
    writeOn: Boolean,
    onBack: () -> Unit,
    onSave: (name: String, photo: String?, dayStart: Int, dayEnd: Int, roomUrl: String) -> Unit,
    onDelete: () -> Unit,
    onSettings: () -> Unit = {},
    /** Oben: Wahlschalter Band / App */
    header: @Composable () -> Unit = {},
) {
    var hours by remember(band.id) {
        mutableStateOf(band.dayStart.toFloat()..band.dayEnd.toFloat())
    }
    var name by remember(band.id) { mutableStateOf(band.title) }
    var photo by remember(band.id) { mutableStateOf(band.photo) }
    var roomUrl by remember(band.id) { mutableStateOf(band.roomUrl) }
    var confirmDelete by remember { mutableStateOf(false) }
    val pick = rememberPhotoPicker { it?.let { p -> photo = p } }

    val isAdmin = band.roleOf(myPub) != Role.MEMBER
    Page("Einstellungen", onBack) {
        header()
        if (band.pair) {
            PairSettings(
                app, band,
                onSaveTitle = { onSave(it, band.photo, band.dayStart, band.dayEnd, band.roomUrl) },
                onDelete = { confirmDelete = true },
            )
            return@Page
        }
        // Reihenfolge nach Häufigkeit: eigener Kalender → Band → eigene Farbe → Auflösen
        if (foldTitle("Dein Kalender", "band.calendar")) {
            MyShareCard(app, band, writeOn, onSettings)
        }

        if (isAdmin) {
        if (foldTitle("Für alle in der Band", "band.all")) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier.dropFiles(listOf("image/*")) { f -> photoFromFile(f.first())?.let { photo = it } }.clickable { pick() },
                ) {
                    Avatar(name.ifBlank { "?" }, photo, 112.dp)
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = androidx.compose.foundation.shape.CircleShape,
                        modifier = Modifier.align(Alignment.BottomEnd).size(36.dp),
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Bild ändern",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
                if (photo != null) TextButton(onClick = { photo = null }) { Text("Bild entfernen") }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text("Name der Band") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (foldTitle("Probenzeiten im Bandkalender", "band.hours", defaultOpen = false) {
                InfoButton(
                    "Probenzeiten",
                    "Der gemeinsame Kalender und die „nächste freie Zeit“ betrachten nur " +
                        "diesen Bereich jedes Tages. Gilt für alle Mitglieder.",
                )
            }) {
                Text(
                    "${hours.start.toInt()}:00 – ${hours.endInclusive.toInt()}:00 Uhr",
                    style = MaterialTheme.typography.titleMedium,
                )
                RangeSlider(
                    value = hours,
                    onValueChange = { r ->
                        val s = r.start.toInt().coerceIn(0, 23)
                        val e = r.endInclusive.toInt().coerceIn(s + 1, 24)
                        hours = s.toFloat()..e.toFloat()
                    },
                    valueRange = 0f..24f,
                    steps = 23,
                )
            }
            if (foldTitle("Proberaum", "band.room", defaultOpen = false) {
                InfoButton(
                    "Proberaum reservieren",
                    "Link zum Buchungsplan eures Proberaums (z. B. SuperSaaS). Dann gibt es bei jeder " +
                        "Probe einen Knopf „Raum reservieren“, der den Plan in der richtigen Woche öffnet. " +
                        "Danach könnt ihr die Probe als „Raum reserviert“ markieren. BandPlan selbst " +
                        "verbindet sich nicht mit dem Buchungsplan.",
                )
            }) {
                OutlinedTextField(
                    value = roomUrl,
                    onValueChange = { roomUrl = it.trim().take(300) },
                    label = { Text("Link zum Buchungsplan (freiwillig)") },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                    isError = roomUrl.isNotEmpty() && !roomUrl.startsWith("https://"),
                    supportingText = if (roomUrl.isNotEmpty() && !roomUrl.startsWith("https://")) {
                        { Text("Der Link muss mit https:// beginnen.") }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Button(
                onClick = { onSave(name.trim(), photo, hours.start.toInt(), hours.endInclusive.toInt(), roomUrl) },
                enabled = name.isNotBlank() && (roomUrl.isEmpty() || roomUrl.startsWith("https://")),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Für alle speichern") }
        }
        }

        if (foldTitle("Farbe der Proben", "band.color") {
            InfoButton(
                "Farbe im eigenen Kalender",
                "In dieser Farbe trägt BandPlan die Proben von „${band.title}“ in deinen " +
                    "Kalender ein. Die anderen sehen deine Wahl nicht. Angeboten werden die " +
                    "Farben, die dein Kalender (z. B. Google) selbst kennt – nur die kommen " +
                    "dort auch an.",
            )
        }) {
            Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Farbe der Proben in deinem Kalender", style = MaterialTheme.typography.labelLarge)
                    if (!writeOn) {
                        Text(
                            "Schalte zuerst in den Einstellungen „Proben in meinen Kalender“ ein.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val colors = remember { app.eventColors() }
                        val selected = colors.firstOrNull {
                            (band.myColorKey != null && it.key == band.myColorKey) ||
                                (band.myColorKey == null && band.myColor != null && it.color == band.myColor)
                        }
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // „Standard“ = Farbe des Kalenders
                            ColorDot(null, selected == null && band.myColor == null) { app.setBandColor(band, null) }
                            colors.forEach { c ->
                                ColorDot(Color(c.color), c == selected) { app.setBandColor(band, c) }
                            }
                        }
                    }
                }
            }
        }

        DatabaseSection(app, band, myPub)

        if (band.roleOf(myPub) == Role.FOUNDER) {
            SectionTitle("Gefahrenzone")
            OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Band auflösen", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (band.pair) "„${band.title}“ löschen?" else "„${band.title}“ auflösen?") },
            text = { Text(if (band.pair) PAIR_DELETE else "Die Band verschwindet bei allen Mitgliedern. Das lässt sich nicht rückgängig machen.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(if (band.pair) "Löschen" else "Auflösen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

/** Runder Farbknopf; [color] null = „Standard“ (Farbe des Kalenders). */
@Composable
private fun ColorDot(color: Color?, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(40.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .then(
                if (color != null) Modifier.background(color)
                else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> Icon(
                androidx.compose.material.icons.Icons.Default.Check,
                contentDescription = "Ausgewählt",
                tint = if (color != null) Color.White else MaterialTheme.colorScheme.onSurface,
            )
            color == null -> Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Seitenmenü im TE-Stil, bewusst schlicht: kleine Kopfzeile, Bands als Zeilen mit Nummer
 * und „LED“, darunter Einträge mit kleinen farbigen Tasten-Symbolen.
 */
@Composable
private fun MenuPanel(
    me: Profile,
    bands: List<Band>,
    current: String?,
    onClose: () -> Unit,
    onSelectBand: (String) -> Unit,
    onBands: () -> Unit,
    onCalendar: () -> Unit,
    onSettings: () -> Unit,
    onProfile: () -> Unit,
    /** Dauerhaft sichtbar (breiter Bildschirm): kein Schließen-Pfeil */
    permanent: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
            if (!permanent) IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Menü schließen")
            } else androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
            SignalDot()
            Text("BANDPLAN", style = MaterialTheme.typography.titleLarge.copy(fontFamily = DotFont))
        }
        MenuRow(onClick = onProfile) {
            Avatar(me.name, me.photo, 28.dp)
            Text(me.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 12.dp))
            Text("PROFIL", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }

        Box(Modifier.padding(top = 8.dp)) { SectionTitle("Bands") }
        bands.forEachIndexed { i, b ->
            val on = b.id == current
            MenuRow(selected = on, onClick = { onSelectBand(b.id) }) {
                Text(
                    pad2(i + 1),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (on) c.onSecondaryContainer else c.onSurfaceVariant,
                    modifier = Modifier.width(26.dp),
                )
                Avatar(b.title, b.photo, 28.dp)
                Text(
                    b.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                // „LED“: leuchtet bei der gewählten Band
                Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(if (on) c.primary else c.outlineVariant))
            }
        }
        MenuRow(onClick = onBands) {
            MenuKey(Icons.Default.Edit, c.surfaceContainerHighest, c.onSurface)
            Text("Bands verwalten", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
        }

        Box(Modifier.padding(top = 8.dp)) { SectionTitle("Mehr") }
        // Wer nur ein Paar hat, braucht keinen Kalender
        if (bands.isEmpty() || bands.any { !it.pair }) MenuRow(onClick = onCalendar) {
            MenuKey(Icons.Default.DateRange, c.tertiary, c.onTertiary)
            Text("Mein Kalender", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
        }
        MenuRow(onClick = onSettings) {
            MenuKey(Icons.Default.Settings, c.primary, c.onPrimary)
            Text("Einstellungen", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
        }
        Text(
            "VERSION ${io.github.fabiannxt.bandplan.data.AppConfig.version}",
            style = MaterialTheme.typography.labelSmall,
            color = c.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp, top = 16.dp),
        )
    }
}

/** Eine Zeile im Seitenmenü; gewählt = Graphit-Taste. */
@Composable
private fun MenuRow(selected: Boolean = false, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides if (selected) c.onSecondaryContainer else c.onSurface,
        ) { content() }
    }
}

/** Kleines Symbol auf einer farbigen Taste. */
@Composable
private fun MenuKey(icon: androidx.compose.ui.graphics.vector.ImageVector, bg: Color, fg: Color) {
    Box(
        Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)).background(bg),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp)) }
}

/**
 * „Neu in BandPlan“ (gewünscht 21.12.2026): über den Mitgliedern, einklappbar. Zeigt alles, was
 * seit der zuletzt gelesenen Version neu ist (auch über mehrere Versionen), Wichtiges zuerst.
 * Ungelesen: aufgeklappt mit „Gelesen“; danach eingeklappt, die neueste Version bleibt abrufbar.
 */
@Composable
private fun AppNewsSection(app: UiActions) {
    val data by app.store.data.collectAsState()
    val current = io.github.fabiannxt.bandplan.data.AppConfig.version
    val news = io.github.fabiannxt.bandplan.data.AppNews
    val unread = news.since(data.appNewsSeen, current).takeIf { data.appNewsSeen.isBlank() || news.newer(current, data.appNewsSeen) }.orEmpty()
    val shown = unread.ifEmpty { news.since("", current) }
    if (shown.isEmpty()) return
    var open by rememberFold("home.appnews", false)
    val expanded = open || unread.isNotEmpty()
    val c = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (unread.isNotEmpty()) c.primaryContainer else c.surfaceContainerLow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (expanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (expanded) "Zuklappen" else "Aufklappen",
                tint = c.primary,
            )
            Text(
                if (unread.isNotEmpty()) "Neu in BandPlan · ${unread.size}" else "Neu in BandPlan $current",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
        }
        if (expanded) {
            shown.forEach { e ->
                Column {
                    Text(
                        e.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(e.text, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (unread.isNotEmpty()) {
                TextButton(onClick = { app.store.update { it.copy(appNewsSeen = current) }; open = false }) { Text("Gelesen") }
            }
        }
    }
}

/** Hinweis: neue BandPlan-Version verfügbar (Android; am PC gibt es den eigenen Update-Dialog). */
@Composable
private fun UpdateBanner() {
    val update by io.github.fabiannxt.bandplan.data.AppUpdate.available.collectAsState()
    val (version, url) = update ?: return
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Update verfügbar: BandPlan $version", style = MaterialTheme.typography.titleMedium)
            Text(
                "Du hast ${io.github.fabiannxt.bandplan.data.AppConfig.version}. Mit Obtainium: dort aktualisieren. " +
                    "Sonst die neue Version herunterladen und installieren – deine Daten bleiben erhalten.",
                style = MaterialTheme.typography.bodySmall,
            )
            androidx.compose.material3.Button(onClick = { runCatching { uri.openUri(url) } }) { Text("Herunterladen") }
        }
    }
}

