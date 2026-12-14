package io.github.fabiannxt.bandplan.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.fabiannxt.bandplan.BandPlanApp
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
    data class SongSearch(val id: String, val listId: String) : Screen
    data object MyCalendar : Screen
    data object Settings : Screen
}

@Composable
fun AppRoot(app: BandPlanApp, invite: String?, onInviteHandled: () -> Unit) {
    val data by app.store.data.collectAsStateWithLifecycle()
    val reachable by app.sync.reachable.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    // Kalender-Zustand bleibt erhalten, egal wohin man von dort aus geht
    val calendarState = remember { CalendarUiState(app.store.data.value.calendarView) }

    fun go(screen: Screen) {
        stack.add(screen)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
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
            app.store.update { it.copy(profile = profile.copy(priv = priv, pub = pub)) }
        }
        return
    }

    val current = data.bands.firstOrNull { it.id == data.currentBand } ?: data.bands.firstOrNull()

    BackHandler(enabled = stack.size > 1) { back() }

    // Beim ersten Mal, wenn eine Probe feststeht: fragen, ob sie in den eigenen Kalender soll
    var setupWrite by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val hasRehearsal = data.bands.any { b ->
        Proposals.views(b, me).any { it.status == ProposalStatus.ACCEPTED && Proposals.next(it.proposal, now) != null }
    }
    if (data.writeCalendar == null && hasRehearsal && !setupWrite) {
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

    /** Warntext, wenn jemand zu den Terminen des Entwurfs laut Kalender nicht kann. */
    fun conflictText(band: Band, d: io.github.fabiannxt.bandplan.data.Draft): String? {
        val start = System.currentTimeMillis()
        val occ = Proposals.draftOccurrences(d, start, start + BandPlanApp.SHARE_DAYS * 24L * 60 * 60 * 1000)
        val people = listOf("Du" to band.myBusy) + band.members.values.map { it.name to it.busy }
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
            onInvite = { band ->
                val link = InviteLink.create(Invite(band.title, band.key, band.founderKey))
                val text = "Komm in meine Band „${band.title}“ bei BandPlan!\n\n" +
                    "Öffne BandPlan, tippe auf „Band beitreten“ " +
                    "und füge diese ganze Nachricht ein:\n\n$link"
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Einladung teilen"))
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

        Screen.CreateBand -> CreateBandScreen(::back) { name ->
            val key = Crypto.newKey()
            addBand(Band(id = Crypto.roomId(key), name = name, key = key, founderKey = me.pub))
        }

        is Screen.Join -> JoinScreen(screen.text, data.bands, ::back) { inv ->
            addBand(
                Band(id = Crypto.roomId(inv.key), name = inv.name, key = inv.key, founderKey = inv.founderKey),
            )
        }

        is Screen.Shared -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            if (band == null) {
                LaunchedEffect(Unit) { back() }
                return
            }
            // Verschobene Probe: bei Serien erst fragen, wofür die Änderung gilt
            var pendingMove by remember {
                mutableStateOf<Triple<ProposalView, io.github.fabiannxt.bandplan.data.Occurrence, Long>?>(null)
            }
            fun move(v: ProposalView, o: io.github.fabiannxt.bandplan.data.Occurrence, shift: Long, scope: io.github.fabiannxt.bandplan.data.Scope) {
                val p = v.proposal
                app.editProposal(
                    band, p.id, o.index,
                    io.github.fabiannxt.bandplan.data.Draft(o.title, o.place, o.notes, o.s + shift, o.e + shift, p.repeat),
                    scope,
                )
            }
            SharedCalendarScreen(
                band, me,
                state = calendarState,
                onViewChange = { v -> app.store.update { it.copy(calendarView = v) } },
                onBack = ::back,
                onOpen = { v, i -> openProposal(band, v, i) },
                onMove = { v, o, shift ->
                    if (v.proposal.repeat == null) move(v, o, shift, io.github.fabiannxt.bandplan.data.Scope.SINGLE)
                    else pendingMove = Triple(v, o, shift)
                },
            ) { start, end ->
                go(Screen.Propose(band.id, start, end))
            }
            pendingMove?.let { (v, o, shift) ->
                AlertDialog(
                    onDismissRequest = { pendingMove = null },
                    title = { Text("Probe verschieben") },
                    text = { Text("„${o.title}“ ist eine regelmäßige Probe. Wofür soll die neue Zeit gelten?") },
                    confirmButton = {
                        androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                            listOf(
                                io.github.fabiannxt.bandplan.data.Scope.SINGLE to "Nur diese Probe",
                                io.github.fabiannxt.bandplan.data.Scope.FROM to "Diese und alle folgenden",
                                io.github.fabiannxt.bandplan.data.Scope.ALL to "Alle Proben der Serie",
                            ).forEach { (scope, label) ->
                                TextButton(onClick = { pendingMove = null; move(v, o, shift, scope) }) { Text(label) }
                            }
                            TextButton(onClick = { pendingMove = null }) { Text("Abbrechen") }
                        }
                    },
                )
            }
        }

        is Screen.BandSettings -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            if (band == null) {
                LaunchedEffect(Unit) { home() }
                return
            }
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
            )
        }

        Screen.News -> NewsScreen(app, data, ::back, onSettings = { go(Screen.Settings) }) { band, v, i ->
            openProposal(band, v, i)
        }

        is Screen.EditProposal -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            val proposal = band?.myProposals?.firstOrNull { it.id == screen.proposalId }
            if (band == null || proposal == null) {
                LaunchedEffect(Unit) { back() }
                return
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
                return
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
                return
            }
            SetlistsScreen(
                app, band, io.github.fabiannxt.bandplan.data.Setlists.merge(band, me),
                canDelete = { l -> l.creatorId == me.id || me.pub in band.admins },
                onBack = ::back,
            ) { listId ->
                go(Screen.Setlist(band.id, listId))
            }
        }

        is Screen.Setlist -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            val list = band?.let { io.github.fabiannxt.bandplan.data.Setlists.merge(it, me).firstOrNull { l -> l.id == screen.listId } }
            if (band == null || list == null) {
                LaunchedEffect(Unit) { back() }
                return
            }
            SetlistScreen(
                app, band, list, band.linksFor(list.id),
                onBack = ::back,
                onSettings = { go(Screen.Settings) },
            ) { go(Screen.SongSearch(band.id, list.id)) }
        }

        is Screen.SongSearch -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            val list = band?.let { io.github.fabiannxt.bandplan.data.Setlists.merge(it, me).firstOrNull { l -> l.id == screen.listId } }
            if (band == null || list == null) {
                LaunchedEffect(Unit) { back() }
                return
            }
            SongSearchScreen(app, band, list, ::back)
        }

        is Screen.Demos -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            if (band == null) {
                LaunchedEffect(Unit) { home() }
                return
            }
            DemosScreen(
                app, band, io.github.fabiannxt.bandplan.data.Demos.merge(band, me),
                canDelete = { d -> d.creatorId == me.id || me.pub in band.admins },
                onBack = ::back,
            ) { demoId -> go(Screen.Demo(band.id, demoId)) }
        }

        is Screen.Demo -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            val demo = band?.let { io.github.fabiannxt.bandplan.data.Demos.merge(it, me).firstOrNull { d -> d.id == screen.demoId } }
            if (band == null || demo == null) {
                LaunchedEffect(Unit) { back() }
                return
            }
            DemoScreen(app, band, me, demo, ::back)
        }

        Screen.MyCalendar -> MyCalendarScreen(app, data, ::back)

        Screen.Settings -> SettingsScreen(app, data, ::back)
    }
}
