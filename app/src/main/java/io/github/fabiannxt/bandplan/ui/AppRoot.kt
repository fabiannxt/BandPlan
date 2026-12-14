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
    data object Bands : Screen
    data object CreateBand : Screen
    data class Join(val text: String = "") : Screen
    data class Shared(val id: String) : Screen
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
            app.store.update { it.copy(profile = profile) }
        }
        return
    }

    val current = data.bands.firstOrNull { it.id == data.currentBand } ?: data.bands.firstOrNull()

    BackHandler(enabled = stack.size > 1) { back() }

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
                val link = InviteLink.create(Invite(band.name, band.key))
                val text = "Komm in meine Band „${band.name}“ bei BandPlan!\n\n" +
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
            onBack = ::back,
            go = ::go,
            onRename = { band, name ->
                app.store.update { d ->
                    d.copy(bands = d.bands.map { if (it.id == band.id) it.copy(name = name) else it })
                }
            },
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
            addBand(Band(id = Crypto.roomId(key), name = name, key = key))
        }

        is Screen.Join -> JoinScreen(screen.text, data.bands, ::back) { inv ->
            addBand(Band(id = Crypto.roomId(inv.key), name = inv.name, key = inv.key))
        }

        is Screen.Shared -> {
            val band = data.bands.firstOrNull { it.id == screen.id }
            if (band == null) {
                LaunchedEffect(Unit) { back() }
                return
            }
            SharedCalendarScreen(band, me, ::back)
        }

        Screen.MyCalendar -> MyCalendarScreen(app, data, ::back)

        Screen.Settings -> SettingsScreen(app, data, ::back)
    }
}
