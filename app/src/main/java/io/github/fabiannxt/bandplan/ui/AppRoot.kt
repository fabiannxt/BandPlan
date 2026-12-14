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
    data class EditProposal(val id: String, val proposalId: String) : Screen
    data object MyCalendar : Screen
    data object Settings : Screen
}

@Composable
fun AppRoot(app: BandPlanApp, invite: String?, onInviteHandled: () -> Unit) {
    val data by app.store.data.collectAsStateWithLifecycle()
    val reachable by app.sync.reachable.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }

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
        Proposals.views(b, me).any { it.status == ProposalStatus.ACCEPTED && it.proposal.e > now }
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

    /** Probe antippen: eigene bearbeiten, sonst zu den Neuigkeiten. */
    fun openProposal(band: Band, v: ProposalView) {
        if (v.mine) go(Screen.EditProposal(band.id, v.proposal.id)) else go(Screen.News)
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
            SharedCalendarScreen(band, me, ::back, onOpen = { openProposal(band, it) }) { start, end ->
                go(Screen.Propose(band.id, start, end))
            }
        }

        is Screen.BandSettings -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            if (band == null) {
                LaunchedEffect(Unit) { home() }
                return
            }
            BandSettingsScreen(
                band = band,
                myPub = me.pub,
                onBack = ::back,
                onSave = { name, photo, dayStart, dayEnd ->
                    app.updateBand(band, name, photo, dayStart, dayEnd)
                    back()
                },
                onDelete = {
                    app.deleteBand(band)
                    home()
                },
            )
        }

        Screen.News -> NewsScreen(app, data, ::back) { band, v -> openProposal(band, v) }

        is Screen.EditProposal -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            val proposal = band?.myProposals?.firstOrNull { it.id == screen.proposalId }
            if (band == null || proposal == null) {
                LaunchedEffect(Unit) { back() }
                return
            }
            val (titles, places) = recentTitlesAndPlaces(data)
            ProposeScreen(
                band, proposal.s, proposal.e, titles, places, ::back,
                initial = proposal,
                onDelete = {
                    app.withdraw(band, proposal.id)
                    back()
                },
            ) { title, place, start, end ->
                val timeChanged = start != proposal.s || end != proposal.e
                app.updateProposal(
                    band,
                    proposal.copy(
                        title = title, place = place, s = start, e = end,
                        rev = if (timeChanged) proposal.rev + 1 else proposal.rev,
                    ),
                )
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
            ProposeScreen(band, screen.start, screen.end, titles, places, ::back) { title, place, start, end ->
                app.propose(band, title, place, start, end)
                stack.removeAt(stack.lastIndex)
                go(Screen.News)
            }
        }

        Screen.MyCalendar -> MyCalendarScreen(app, data, ::back)

        Screen.Settings -> SettingsScreen(app, data, ::back)
    }
}
