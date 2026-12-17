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

    /** Bildschirm gesperrt? (iOS meldet das über „geschützte Daten nicht mehr verfügbar“) */
    private var locked = false
    private var lockObservers: List<Any>? = null

    private fun watchLock() {
        if (lockObservers != null) return
        val center = platform.Foundation.NSNotificationCenter.defaultCenter
        lockObservers = listOf(
            center.addObserverForName(
                platform.UIKit.UIApplicationProtectedDataWillBecomeUnavailable, null, null,
            ) { _ -> locked = true },
            center.addObserverForName(
                platform.UIKit.UIApplicationProtectedDataDidBecomeAvailable, null, null,
            ) { _ -> locked = false },
        )
    }

    /** Benachrichtigungen an? (Swift plant dann die Hintergrundaktualisierung ein) */
    fun notifyOn(): Boolean = core.store.data.value.notify.on

    /** Eingestellter Abstand in Minuten */
    fun notifyMinutes(): Int = core.store.data.value.notify.intervalMin

    /** Hintergrundaktualisierung von iOS: abgleichen und Neues melden (blockiert, nicht im Haupt-Thread). */
    fun backgroundCheck() = core.backgroundCheck()

    /** App im Hintergrund: nichts mehr tun (außer der Hintergrundaktualisierung für Benachrichtigungen). */
    fun background() {
        watchLock()
        visible?.cancel()
        visible = null
        core.liveStop()
        io.github.fabiannxt.bandplan.ui.Undo.commitNow()
        // Eigene Aufnahmen pausieren, wenn die App verlassen wurde (Stelle bleibt).
        // Beim Sperren des Bildschirms läuft die Wiedergabe weiter (wie auf Android).
        scope.launch {
            delay(1_500) // die Sperr-Meldung kommt kurz nach dem Wechsel in den Hintergrund
            if (!locked) io.github.fabiannxt.bandplan.ui.AudioHub.pause()
        }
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
