package io.github.fabiannxt.bandplan.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.runtime.collectAsState
import io.github.fabiannxt.bandplan.data.nowMs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.Invite
import io.github.fabiannxt.bandplan.data.InviteLink
import io.github.fabiannxt.bandplan.data.linksFor
import io.github.fabiannxt.bandplan.data.Sign
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.ProposalView
import io.github.fabiannxt.bandplan.data.Proposals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier

sealed interface Screen {
    data object Home : Screen
    data object Profile : Screen
    data object Bands : Screen
    data object CreateBand : Screen
    data class Join(val text: String = "") : Screen
    data class Shared(val id: String) : Screen
    data class BandSettings(val id: String) : Screen
    data object News : Screen
    data class Propose(val id: String, val start: Long, val end: Long) : Screen
    data class EditProposal(val id: String, val proposalId: String, val index: Int) : Screen
    data class Setlists(val id: String) : Screen
    data class Setlist(val id: String, val listId: String) : Screen
    data class Demos(val id: String) : Screen
    data class Demo(val id: String, val demoId: String) : Screen
    data class Ideas(val id: String) : Screen
    data class Idea(val id: String, val ideaId: String) : Screen
    data class Together(val id: String) : Screen
    data class TakePage(val id: String, val takeId: String) : Screen
    data class DemoSheet(val id: String, val demoId: String, val sheet: String) : Screen
    data class SongSearch(val id: String, val listId: String) : Screen
    data object MyCalendar : Screen
    data object Settings : Screen

    companion object {
        /** Song oder Songidee – je nach Kennung */
        fun song(bandId: String, demoId: String): Screen =
            if (io.github.fabiannxt.bandplan.data.Ideas.isIdea(demoId)) Idea(bandId, demoId) else Demo(bandId, demoId)
    }
}

@Composable
fun AppRoot(app: UiActions, invite: String?, onInviteHandled: () -> Unit) {
    val data by app.store.data.collectAsState()
    val reachable by app.sync.reachable.collectAsState()
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    // Kalender-Zustand bleibt erhalten, egal wohin man von dort aus geht
    val calendarState = remember { CalendarUiState(app.store.data.value.calendarView) }

    fun go(screen: Screen) {
        stack.add(screen)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    /** Einstellungen: zuletzt benutzter Reiter (Band oder App) */
    fun openSettings() {
        val d = app.store.data.value
        val band = d.bands.firstOrNull { it.id == d.currentBand } ?: d.bands.firstOrNull()
        go(if (band == null || app.fold("settings.app") == true) Screen.Settings else Screen.BandSettings(band.id))
    }
    /** Reiter wechseln, ohne einen weiteren Schritt fürs Zurück anzulegen */
    fun switchSettings(toApp: Boolean, bandId: String) {
        app.setFold("settings.app", toApp)
        stack[stack.lastIndex] = if (toApp) Screen.Settings else Screen.BandSettings(bandId)
    }
    fun home() {
        stack.clear()
        stack.add(Screen.Home)
    }
    /** Neue Band speichern, anzeigen und abgleichen. */
    fun addBand(band: Band) {
        app.store.update { it.copy(bands = it.bands + band, currentBand = band.id) }
        app.joined(band)
        home()
    }

    LaunchedEffect(invite) {
        if (invite != null) {
            go(Screen.Join(invite))
            onInviteHandled()
        }
    }

    val me = data.profile
    if (me == null) {
        ProfileScreen(initial = null, onBack = null) { profile ->
            val (priv, pub) = Sign.newKeyPair()
            app.store.update { // Neu dabei: nicht gleich „Was ist neu“ zeigen, für dich ist alles neu
                it.copy(
                    profile = profile.copy(priv = priv, pub = pub),
                    appNewsSeen = it.appNewsSeen.ifBlank { io.github.fabiannxt.bandplan.data.AppConfig.version },
                )
            }
        }
        return
    }

    val current = data.bands.firstOrNull { it.id == data.currentBand } ?: data.bands.firstOrNull()

    BackHandler(enabled = stack.size > 1) { back() }

    // Beim ersten Mal, wenn eine Probe feststeht: fragen, ob sie in den eigenen Kalender soll
    var setupWrite by remember { mutableStateOf(false) }
    val now = nowMs()
    val hasRehearsal = data.bands.any { b ->
        Proposals.views(b, me).any { it.status == ProposalStatus.ACCEPTED && Proposals.next(it.proposal, now) != null }
    }
    if (data.writeCalendar == null && hasRehearsal && !setupWrite && !app.isComputer) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Proben in deinen Kalender?") },
            text = {
                Text(
                    "Eure Band hat eine Probe festgelegt. Soll BandPlan feste Proben automatisch " +
                        "in deinen Kalender (z. B. Google oder Samsung) eintragen – und wieder " +
                        "löschen, wenn sie abgesagt werden? Du kannst das jederzeit in den " +
                        "Einstellungen ändern.",
                )
            },
            confirmButton = { TextButton(onClick = { setupWrite = true }) { Text("Ja, eintragen") } },
            dismissButton = { TextButton(onClick = { app.setWriteCalendar(false, null) }) { Text("Nein") } },
        )
    }
    if (setupWrite) {
        WriteCalendarChooser(app) { ok ->
            setupWrite = false
            if (!ok) app.setWriteCalendar(false, null)
        }
    }

    // Einmal nach dem Update fragen, ob Benachrichtigungen an sollen (nicht gleichzeitig mit der Kalender-Frage)
    if (!app.isComputer && !(data.writeCalendar == null && hasRehearsal)) NotifyQuestion(app, data)

    // Benachrichtigung angetippt: passende Stelle öffnen
    LaunchedEffect(NotifyOpen.target) {
        val t = NotifyOpen.target ?: return@LaunchedEffect
        NotifyOpen.target = null
        stack.clear()
        stack.add(Screen.Home)
        if (t.startsWith("zusammen:")) {
            val bandId = t.removePrefix("zusammen:")
            if (data.bands.any { it.id == bandId }) stack.add(Screen.Together(bandId))
        } else if (t.startsWith("demo:")) {
            val (bandId, demoId) = t.removePrefix("demo:").split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            if (data.bands.any { it.id == bandId }) {
                app.store.update { it.copy(currentBand = bandId) }
                stack.add(Screen.Demos(bandId))
                if (io.github.fabiannxt.bandplan.data.Ideas.isIdea(demoId)) stack.add(Screen.Ideas(bandId))
                stack.add(Screen.song(bandId, demoId))
            }
        } else {
            stack.add(Screen.News)
        }
    }

    /** Warntext, wenn jemand zu den Terminen des Entwurfs laut Kalender nicht kann. */
    fun conflictText(band: Band, d: io.github.fabiannxt.bandplan.data.Draft): String? {
        val start = nowMs()
        val occ = Proposals.draftOccurrences(d, start, start + io.github.fabiannxt.bandplan.data.SHARE_DAYS * 24L * 60 * 60 * 1000)
        val people = io.github.fabiannxt.bandplan.data.Persons.calendarPeople(band, me)
        val c = Proposals.conflicts(occ, people)
        if (c.isEmpty()) return null
        val who = c.entries.joinToString("\n") { (name, hits) ->
            "• $name" + if (d.repeat != null) {
                " (" + hits.take(4).joinToString(", ") { localDate(it.s).format(SHORT_DATE) } +
                    (if (hits.size > 4) " …" else "") + ")"
            } else {
                ""
            }
        }
        return "Laut den geteilten Kalendern ist zu dieser Zeit belegt:\n$who\n\nTrotzdem fortfahren?"
    }

    /** Probe antippen: eigene bearbeiten, sonst zu den Neuigkeiten. */
    fun openProposal(band: Band, v: ProposalView, index: Int) {
        if (v.mine) go(Screen.EditProposal(band.id, v.proposal.id, index)) else go(Screen.News)
    }

    data.notice?.let { text ->
        AlertDialog(
            onDismissRequest = { app.store.update { it.copy(notice = null) } },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { app.store.update { it.copy(notice = null) } }) { Text("OK") }
            },
        )
    }

    // Untere Leiste (nur im neuen Design): schnell zwischen den Hauptbereichen wechseln
    val pair = current?.pair == true
    val tabScreens = listOf("Start", "Kalender", if (pair) "Playlists" else "Setlists", "Demos", "Neues")
    // Paare: nur Start, Playlists und Neues
    val tabIds = if (pair) listOf(0, 2, 4) else listOf(0, 1, 2, 3, 4)
    val top = stack.last()
    val tabIndex = when (top) {
        Screen.Home -> 0
        is Screen.Shared -> 1
        is Screen.Setlists -> 2
        is Screen.Demos, is Screen.Ideas -> 3
        Screen.News -> 4
        else -> -1
    }
    val showNav = current != null && tabIndex >= 0
    // Nur, was ich noch nicht gesehen habe (gewünscht 26.12.2026)
    val openCount = if (!showNav) 0 else remember(data) { io.github.fabiannxt.bandplan.News.count(data) }
    // Demos-Reiter: wie viele Songs und Ideen etwas Neues haben
    val newDemos = if (!showNav) 0 else current?.let { b ->
        (io.github.fabiannxt.bandplan.data.Demos.merge(b, me) + io.github.fabiannxt.bandplan.data.Ideas.merge(b, me)).count { demoBadge(data, me, it, b) != null }
    } ?: 0
    fun openTab(i: Int) {
        val band = current ?: return
        stack.clear()
        stack.add(Screen.Home)
        when (i) {
            1 -> stack.add(Screen.Shared(band.id))
            2 -> stack.add(Screen.Setlists(band.id))
            3 -> stack.add(Screen.Demos(band.id))
            4 -> stack.add(Screen.News)
        }
    }

    val page: @Composable () -> Unit = body@{
        when (val screen = stack.last()) {
            Screen.Home -> HomeScreen(
                app = app,
                data = data,
                band = current,
                reachable = current != null && current.id in reachable,
                go = ::go,
                onSelectBand = { id ->
                    app.store.update { it.copy(currentBand = id) }
                    data.bands.firstOrNull { it.id == id }?.let(app::refresh)
                },
                openSettings = ::openSettings,
            onInvite = { band ->
                    val link = InviteLink.create(Invite(band.title, band.key, band.founderKey, band.server))
                    val text = "Komm in meine Band „${band.title}“ bei BandPlan!\n\n" +
                        "Öffne BandPlan, tippe auf „Band beitreten“ " +
                        "und füge diese ganze Nachricht ein:\n\n$link"
                    app.shareText(text, "Einladung teilen")
                },
            )

            Screen.Profile -> ProfileScreen(me, ::back) { profile ->
                app.store.update { it.copy(profile = profile) }
                app.publish()
                back()
            }

            Screen.Bands -> BandsScreen(
                bands = data.bands,
                myPub = me.pub,
                onBack = ::back,
                go = ::go,
                onLeave = { band ->
                    app.leave(band)
                    app.store.update { d ->
                        d.copy(
                            bands = d.bands.filterNot { it.id == band.id },
                            currentBand = d.currentBand.takeIf { it != band.id },
                        )
                    }
                },
            )

            Screen.CreateBand -> CreateBandScreen(app, ::back, onCreatePair = { name, key, server, partner ->
                addBand(io.github.fabiannxt.bandplan.data.Pairs.create(Crypto.roomId(key), name, key, me.pub, server, partner))
            }) { name, key, server ->
                addBand(Band(id = Crypto.roomId(key), name = name, key = key, founderKey = me.pub, server = server))
            }

            is Screen.Join -> JoinScreen(screen.text, data.bands, ::back) { inv ->
                addBand(
                    Band(id = Crypto.roomId(inv.key), name = inv.name, key = inv.key, founderKey = inv.founderKey, server = inv.server),
                )
            }

            is Screen.Shared -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                if (band == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                SharedCalendarScreen(
                    band, me,
                    state = calendarState,
                    onViewChange = { v -> app.store.update { it.copy(calendarView = v) } },
                    onBack = ::back,
                    onOpen = { v, i -> openProposal(band, v, i) },
                ) { start, end ->
                    go(Screen.Propose(band.id, start, end))
                }
            }

            is Screen.BandSettings -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                SwipeSwitch(onSwipeLeft = { switchSettings(true, band.id) }, onSwipeRight = null) {
                BandSettingsScreen(
                    app = app,
                    band = band,
                    myPub = me.pub,
                    writeOn = data.writeCalendar == true && app.canWriteCalendar(),
                    onBack = ::back,
                    onSave = { name, photo, dayStart, dayEnd, roomUrl ->
                        app.updateBand(band, name, photo, dayStart, dayEnd, roomUrl)
                        back()
                    },
                    onDelete = {
                        app.deleteBand(band)
                        home()
                    },
                    onSettings = { switchSettings(true, band.id) },
                    header = {
                        ModeSwitch(listOf(if (band.pair) "Paar" else "Band", "App"), 0) { if (it == 1) switchSettings(true, band.id) }
                    },
                )
                }
            }

            Screen.News -> NewsScreen(
                app, data, ::back,
                onSettings = { go(Screen.Settings) },
                onOpenDemo = { band, demoId -> go(Screen.song(band.id, demoId)) },
                onOpenSetlists = { band -> go(Screen.Setlists(band.id)) },
            ) { band, v, i ->
                openProposal(band, v, i)
            }

            is Screen.EditProposal -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                val proposal = band?.myProposals?.firstOrNull { it.id == screen.proposalId }
                if (band == null || proposal == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                val (titles, places) = recentTitlesAndPlaces(data)
                val occ = Proposals.occurrence(proposal, screen.index)
                    ?: Proposals.occurrence(proposal, 0)
                    ?: io.github.fabiannxt.bandplan.data.Occurrence(0, proposal.s, proposal.e, proposal.title, proposal.place, proposal.notes)
                ProposeScreen(
                    band, occ.s, occ.e, titles, places, ::back,
                    initial = occ,
                    initialRepeat = proposal.repeat,
                    isSeries = proposal.repeat != null,
                    onDelete = { scope ->
                        app.deleteProposal(band, proposal.id, occ.index, scope)
                        back()
                    },
                    checkConflicts = { d ->
                        // Nur warnen, wenn sich die Zeit geändert hat
                        if (d.s == occ.s && d.e == occ.e && d.repeat == proposal.repeat) null else conflictText(band, d)
                    },
                ) { draft, scope ->
                    app.editProposal(band, proposal.id, occ.index, draft, scope)
                    back()
                }
            }

            is Screen.Propose -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                val (titles, places) = recentTitlesAndPlaces(data)
                ProposeScreen(
                    band, screen.start, screen.end, titles, places, ::back,
                    checkConflicts = { conflictText(band, it) },
                ) { draft, _ ->
                    app.propose(band, draft)
                    stack.removeAt(stack.lastIndex)
                    go(Screen.News)
                }
            }

            is Screen.Setlists -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                SetlistsScreen(
                    app, band, io.github.fabiannxt.bandplan.data.Setlists.merge(band, me).filter { it.id !in Undo.hidden },
                    canDelete = { l -> l.creatorId == me.id || me.pub in band.admins },
                    onBack = ::back,
                    me = me,
                ) { listId ->
                    go(Screen.Setlist(band.id, listId))
                }
            }

            is Screen.Setlist -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                val list = band?.let { io.github.fabiannxt.bandplan.data.Setlists.merge(it, me).firstOrNull { l -> l.id == screen.listId } }
                if (band == null || list == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                // Wischen (am PC Pfeiltasten): zur nächsten/vorigen Liste, ohne extra Schritt fürs Zurück
                val lists = io.github.fabiannxt.bandplan.data.Setlists.merge(band, me).filter { it.id !in Undo.hidden }
                val at = lists.indexOfFirst { it.id == list.id }
                fun switchList(by: Int) {
                    lists.getOrNull(at + by)?.let { stack[stack.lastIndex] = Screen.Setlist(band.id, it.id) }
                }
                SideKeys.Register(onLeft = { switchList(-1) }, onRight = { switchList(1) })
                Box(Modifier.onSwipeSides(onLeft = { switchList(1) }, onRight = { switchList(-1) })) {
                SetlistScreen(
                    app, band, list, band.linksFor(list.id),
                    onBack = ::back,
                    onSettings = { if (band.pair) home() else go(Screen.Settings) },
                    demos = io.github.fabiannxt.bandplan.data.Demos.merge(band, me),
                ) { go(Screen.SongSearch(band.id, list.id)) }
                }
            }

            is Screen.SongSearch -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                val list = band?.let { io.github.fabiannxt.bandplan.data.Setlists.merge(it, me).firstOrNull { l -> l.id == screen.listId } }
                if (band == null || list == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                SongSearchScreen(app, band, list, ::back, io.github.fabiannxt.bandplan.data.Demos.merge(band, me))
            }

            is Screen.Demos -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                val ideas = io.github.fabiannxt.bandplan.data.Ideas.merge(band, me).filter { it.id !in Undo.hidden }
                DemosScreen(
                    app, band, io.github.fabiannxt.bandplan.data.Demos.merge(band, me).filter { it.id !in Undo.hidden },
                    canDelete = { d -> d.creatorId == me.id || me.pub in band.admins },
                    onBack = ::back,
                    badge = { d -> demoBadge(data, me, d, band) },
                    ideas = ideas,
                    ideasBadge = ideasBadge(data, me, ideas, band),
                    onIdeas = { go(Screen.Ideas(band.id)) },
                    onTogether = if (showTogether(app)) ({ go(Screen.Together(band.id)) }) else null,
                ) { demoId -> go(Screen.Demo(band.id, demoId)) }
            }

            is Screen.Together -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                TogetherScreen(app, band, me, ::back) { takeId -> go(Screen.TakePage(band.id, takeId)) }
            }

            is Screen.TakePage -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                if (band == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                TakeScreen(app, band, me, screen.takeId, ::back)
            }

            is Screen.Ideas -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                if (band == null) {
                    LaunchedEffect(Unit) { home() }
                    return@body
                }
                IdeasScreen(
                    app, band, me,
                    io.github.fabiannxt.bandplan.data.Ideas.merge(band, me).filter { it.id !in Undo.hidden },
                    canDelete = { d -> d.creatorId == me.id || me.pub in band.admins },
                    onBack = ::back,
                    badge = { d -> demoBadge(data, me, d, band) },
                ) { ideaId -> go(Screen.Idea(band.id, ideaId)) }
            }

            is Screen.Idea -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                val idea = band?.let { io.github.fabiannxt.bandplan.data.Ideas.merge(it, me).firstOrNull { d -> d.id == screen.ideaId } }
                if (band == null || idea == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                IdeaScreen(app, band, me, idea, canDelete = idea.creatorId == me.id || me.pub in band.admins, onBack = ::back)
            }

            is Screen.Demo -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                val demo = band?.let { io.github.fabiannxt.bandplan.data.Demos.merge(it, me).firstOrNull { d -> d.id == screen.demoId } }
                if (band == null || demo == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                DemoScreen(app, band, me, demo, ::back) { sheet -> go(Screen.DemoSheet(band.id, demo.id, sheet)) }
            }

            is Screen.DemoSheet -> {
                val band = data.bands.firstOrNull { it.id == screen.id }
                val demo = band?.let { io.github.fabiannxt.bandplan.data.Demos.merge(it, me).firstOrNull { d -> d.id == screen.demoId } }
                if (band == null || demo == null) {
                    LaunchedEffect(Unit) { back() }
                    return@body
                }
                SheetScreen(app, band, demo, screen.sheet, ::back) { other ->
                    stack[stack.lastIndex] = Screen.DemoSheet(band.id, demo.id, other)
                }
            }

            Screen.MyCalendar -> MyCalendarScreen(app, data, ::back)

            Screen.Settings -> SwipeSwitch(
                onSwipeLeft = null,
                onSwipeRight = current?.let { band -> { switchSettings(false, band.id) } },
            ) {
                SettingsScreen(app, data, ::back) {
                    current?.let { band ->
                        ModeSwitch(listOf(if (band.pair) "Paar" else "Band", "App"), 1) { if (it == 0) switchSettings(false, band.id) }
                    }
                }
            }
        }
    }

    val body: @Composable () -> Unit = {
        KeepScroll(stack, isForm = {
            it is Screen.Profile || it is Screen.CreateBand || it is Screen.Join || it is Screen.Propose || it is Screen.EditProposal ||
                it is Screen.SongSearch || it is Screen.BandSettings
        }) { page() }
    }

    CompositionLocalProvider(LocalFolds provides remember { Folds(app::fold, app::setFold) }) {
    AudioHubTicker()
    // Kleine Abspiel-Leiste: überall, außer auf der Seite des Songs, der gerade läuft
    val onPlayingSong = ((top as? Screen.Demo)?.demoId ?: (top as? Screen.Idea)?.ideaId) == AudioHub.now?.demoId
    val openPlaying: (NowPlaying) -> Unit = { n ->
        // Auf der Seite des laufenden Songs nichts tun, sonst Song öffnen
        if (!onPlayingSong && data.bands.any { it.id == n.bandId }) {
            val take = takeIdOf(n)
            if (take == null) go(Screen.song(n.bandId, n.demoId))
            else if ((top as? Screen.TakePage)?.takeId != take) go(Screen.TakePage(n.bandId, take))
        }
    }
    /** Laufende gemeinsame Aufnahme öffnen */
    fun openTogether(bandId: String) {
        app.store.update { it.copy(currentBand = bandId) }
        go(Screen.Together(bandId))
    }
    if (showNav) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { body() }
            }
            // Leisten unten: auf breiten Bildschirmen mittig und nicht über die ganze Breite
            Column(Modifier.responsiveWidth(640.dp)) {
            UndoHost()
            TogetherBar(app, data.bands, hidden = false) { openTogether(it) }
            // Abspiel-Leiste überall, auch auf der Seite des laufenden Songs (gewünscht 17.12.2026)
            MiniPlayer(openPlaying)
            BottomNav(
                tabs = listOf(
                    NavTab(tabScreens[0], Icons.Default.Home),
                    NavTab(tabScreens[1], Icons.Default.DateRange),
                    NavTab(tabScreens[2], Icons.AutoMirrored.Filled.List),
                    NavTab(tabScreens[3], Instruments.Guitar, newDemos),
                    NavTab(tabScreens[4], Icons.Default.Notifications, openCount),
                ).filterIndexed { i, _ -> i in tabIds },
                selected = tabIds.indexOf(tabIndex),
                modifier = Modifier.navigationBarsPadding(),
                onSelect = { openTab(tabIds[it]) },
            )
            }
        }
    } else {
        // Undurchsichtiger Hintergrund, damit nie das helle Fenster durchscheint
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(Modifier.weight(1f)) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { body() }
            }
            Column(Modifier.navigationBarsPadding()) {
                UndoHost()
                TogetherBar(app, data.bands, hidden = top is Screen.Together) { openTogether(it) }
                if (AudioHub.now != null) MiniPlayer(openPlaying)
            }
        }
    }
    }
}


/**
 * Wischen nach links/rechts wechselt die Seite (z. B. Band- ↔ App-Einstellungen).
 * Senkrechtes Scrollen bleibt unberührt; erst ein deutlich waagerechter Wisch zählt.
 */
@Composable
private fun SwipeSwitch(
    onSwipeLeft: (() -> Unit)?,
    onSwipeRight: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().pointerInput(onSwipeLeft, onSwipeRight) {
            val far = 80.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var dx = 0f
                var dy = 0f
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes
                        .firstOrNull { it.id == down.id } ?: break
                    dx += change.position.x - change.previousPosition.x
                    dy += change.position.y - change.previousPosition.y
                    if (!change.pressed) break
                }
                if (kotlin.math.abs(dx) > far && kotlin.math.abs(dx) > 2 * kotlin.math.abs(dy)) {
                    if (dx < 0) onSwipeLeft?.invoke() else onSwipeRight?.invoke()
                }
            }
        },
    ) { content() }
}
