package io.github.fabiannxt.bandplan.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import io.github.fabiannxt.bandplan.AppCore
import io.github.fabiannxt.bandplan.data.CoreConfig
import io.github.fabiannxt.bandplan.ui.AppRoot
import io.github.fabiannxt.bandplan.ui.BackStack
import io.github.fabiannxt.bandplan.ui.BandPlanTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UIKit.UIViewController

/** Einstieg für die iPhone-App (wird aus Swift aufgerufen: BandPlanIos.shared …). */
object BandPlanIos {
    val core: AppCore by lazy {
        AppCore(
            IosPlatform,
            CoreConfig(
                supabaseUrl = IosConfig.SUPABASE_URL,
                supabaseKey = IosConfig.SUPABASE_KEY,
                spotifyClientId = IosConfig.SPOTIFY_CLIENT_ID,
                tidalClientId = IosConfig.TIDAL_CLIENT_ID,
                scheme = "bandplan",
                version = IosConfig.VERSION,
                isTestApp = false,
            ),
        )
    }

    /** Einladungslink, mit dem die App geöffnet wurde. */
    internal var invite by mutableStateOf<String?>(null)

    private val scope = MainScope()
    private var visible: Job? = null

    /** Adresse bandplan://… (Einladung oder Rücksprung aus der Spotify-/Tidal-Anmeldung). */
    fun openUrl(url: String) {
        if (url.substringAfter("://").startsWith("auth")) core.finishMusicAuth(url) else invite = url
    }

    /** App ist sichtbar: wie auf Android Sofort-Signale, Kalender teilen, regelmäßig abgleichen. */
    fun foreground() {
        IosNowPlaying.start()
        if (visible?.isActive == true) return
        visible = scope.launch {
            core.liveStart()
            core.autoShare()
            launch {
                while (true) {
                    delay(AppCore.MUSIC_OPEN_MS)
                    core.syncMusicNow()
                }
            }
            while (true) {
                core.poll()
                delay(30_000)
            }
        }
    }

    /** Benachrichtigung angetippt: Song bzw. Neuigkeiten öffnen (wie auf Android). */
    fun openNotification(target: String) {
        io.github.fabiannxt.bandplan.ui.NotifyOpen.target = target
    }

    /** Benachrichtigungen an? (Swift plant dann die Hintergrundaktualisierung ein) */
    fun notifyOn(): Boolean = core.store.data.value.notify.on

    /** Eingestellter Abstand in Minuten */
    fun notifyMinutes(): Int = core.store.data.value.notify.intervalMin

    /** Hintergrundaktualisierung von iOS: abgleichen und Neues melden (blockiert, nicht im Haupt-Thread). */
    fun backgroundCheck() = core.backgroundCheck()

    /** App im Hintergrund: Abgleich ruht. Die Wiedergabe läuft weiter (Sperrbildschirm/Kontrollzentrum). */
    fun background() {
        visible?.cancel()
        visible = null
        core.liveStop()
        io.github.fabiannxt.bandplan.ui.Undo.commitNow()
    }
}

@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController = ComposeUIViewController {
    val app = BandPlanIos.core
    val data by app.store.data.collectAsState()
    BandPlanTheme(mode = data.theme, slotColors = data.teSlotColors, signal = data.teSignal) {
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                // Zurück wie bei iPhone-Apps üblich: vom linken Rand nach rechts wischen
                val edge = 24.dp.toPx()
                val far = 80.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.position.x > edge) return@awaitEachGesture
                    var dx = 0f
                    var dy = 0f
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: break
                        val d = change.positionChange()
                        dx += d.x
                        dy += d.y
                        if (!change.pressed) break
                    }
                    if (dx > far && dx > 2 * kotlin.math.abs(dy)) BackStack.back()
                }
            },
        ) {
            AppRoot(app, BandPlanIos.invite, onInviteHandled = { BandPlanIos.invite = null })
        }
    }
}
