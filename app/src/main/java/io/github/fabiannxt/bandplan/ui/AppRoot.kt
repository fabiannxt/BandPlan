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

sealed interface Screen {
    data object Home : Screen
    data object Profile : Screen
    data object CreateBand : Screen
    data class Join(val text: String = "") : Screen
    data class BandDetail(val id: String) : Screen
    data class Shared(val id: String) : Screen
    data object MyCalendar : Screen
    data object Settings : Screen
}

@Composable
fun AppRoot(app: BandPlanApp, invite: String?, onInviteHandled: () -> Unit) {
    val data by app.store.data.collectAsStateWithLifecycle()
    val online by app.sync.online.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }

    fun go(screen: Screen) {
        stack.add(screen)
    }
    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    fun replace(screen: Screen) {
        stack[stack.lastIndex] = screen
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
            app.store.update { it.copy(profile = profile) }
            app.refreshAndConnect()
        }
        return
    }

    BackHandler(enabled = stack.size > 1) { back() }

    when (val screen = stack.last()) {
        Screen.Home -> HomeScreen(data, online, ::go)

        Screen.Profile -> ProfileScreen(me, ::back) { profile ->
            app.store.update { it.copy(profile = profile) }
            app.refreshAndPublish()
            back()
        }

        Screen.CreateBand -> CreateBandScreen(::back) { name, server ->
            val key = Crypto.newKey()
            val band = Band(id = Crypto.roomId(key), name = name, key = key, server = server)
            app.store.update { it.copy(bands = it.bands + band) }
            app.connect(band)
            replace(Screen.BandDetail(band.id))
        }

        is Screen.Join -> JoinScreen(screen.text, data.bands, ::back) { inv ->
            val band = Band(
                id = Crypto.roomId(inv.key), name = inv.name, key = inv.key, server = inv.server,
            )
            app.store.update { it.copy(bands = it.bands + band) }
            app.connect(band)
            replace(Screen.BandDetail(band.id))
        }

        is Screen.BandDetail -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            if (band == null) {
                LaunchedEffect(Unit) { back() }
                return
            }
            BandScreen(
                band = band,
                me = me,
                online = band.id in online,
                onBack = ::back,
                onShared = { go(Screen.Shared(band.id)) },
                onInvite = {
                    val link = InviteLink.create(Invite(band.name, band.server, band.key))
                    val text = "Komm in meine Band „${band.name}“ bei BandPlan!\n\n" +
                        "Öffne BandPlan, tippe auf „Band beitreten“ " +
                        "und füge diese ganze Nachricht ein:\n\n$link"
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, "Einladung teilen"))
                },
                onReconnect = { app.connect(band) },
                onLeave = {
                    app.disconnect(band.id)
                    app.store.update { d -> d.copy(bands = d.bands.filterNot { it.id == band.id }) }
                },
            )
        }

        is Screen.Shared -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            if (band == null) {
                LaunchedEffect(Unit) { back() }
                return
            }
            SharedCalendarScreen(band, me, data.ownBusy, app.calendar.hasPermission(), ::back)
        }

        Screen.MyCalendar -> MyCalendarScreen(app, data.calendars, ::back)

        Screen.Settings -> SettingsScreen(app, data, ::back)
    }
}
