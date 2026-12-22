package io.github.fabiannxt.bandplan

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.fabiannxt.bandplan.ui.AppRoot
import io.github.fabiannxt.bandplan.ui.BandPlanTheme

class MainActivity : ComponentActivity() {
    private val app get() = (application as BandPlanApp).core

    /** Einladungslink, mit dem die App geöffnet wurde. */
    private var invite by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        setContent {
            val data by app.store.data.collectAsStateWithLifecycle()
            BandPlanTheme(
                mode = data.theme,
                slotColors = data.teSlotColors,
                signal = data.teSignal,
                design = data.design,
            ) {
                AppRoot(app, invite, onInviteHandled = { invite = null })
                // Sobald etwas abgespielt wird: Abspiel-Benachrichtigung (läuft auch bei geschlossener App)
                val playing = io.github.fabiannxt.bandplan.ui.AudioHub.now
                androidx.compose.runtime.LaunchedEffect(playing != null) {
                    if (playing != null) io.github.fabiannxt.bandplan.data.PlaybackService.start(this@MainActivity)
                }
            }
        }
        // Solange die App sichtbar ist: Sofort-Signale empfangen,
        // dazu einmal pro Minute nachschauen (falls ein Signal verloren ging)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.liveStart()
                // Beim Öffnen und beim Zurückkehren aus einer anderen App: eigenen Kalender einmal
                // lesen und geänderte Zeiten an die Bands geben (vor dem ersten Abgleich)
                app.autoShare()
                // Spotify/Tidal melden Änderungen nicht von sich aus: alle 15 s nachfragen (offene Liste)
                // (pro Playlist nur eine kleine Abfrage, alles laden nur bei Änderungen)
                launch {
                    while (true) {
                        delay(AppCore.MUSIC_OPEN_MS)
                        app.syncMusicNow()
                    }
                }
                // Neue Version? Erst nach dem Abgleich, der ist wichtiger
                launch {
                    delay(2_000)
                    app.checkUpdateOnOpen()
                }
                try {
                    // Beim Öffnen: alles aktualisieren. Danach alle 30 s (nur solange die App offen ist;
                    // bei geschlossener App passiert nichts).
                    while (true) {
                        app.poll()
                        delay(30_000)
                    }
                } finally {
                    app.liveStop()
                }
            }
        }
    }

    /**
     * App nicht mehr sichtbar: Die Wiedergabe läuft weiter (Abspiel-Benachrichtigung,
     * abgesprochen 17.12.2026). Wegwischen aus „Zuletzt verwendet“ stoppt sie (PlaybackService).
     */
    override fun onStop() {
        super.onStop()
        // Offenes „Rückgängig“ jetzt ausführen, damit nichts verloren geht
        io.github.fabiannxt.bandplan.ui.Undo.commitNow()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** Einladungslink oder Rücksprung aus der Spotify-/Tidal-Anmeldung. */
    private fun handle(intent: Intent?) {
        // Angetippte Benachrichtigung: passende Stelle öffnen
        intent?.getStringExtra(io.github.fabiannxt.bandplan.data.AndroidNotify.EXTRA_OPEN)?.let {
            io.github.fabiannxt.bandplan.ui.NotifyOpen.target = it
            intent.removeExtra(io.github.fabiannxt.bandplan.data.AndroidNotify.EXTRA_OPEN)
        }
        val data = intent?.data ?: return
        if (data.host == "auth") app.finishMusicAuth(data.toString()) else invite = intent.dataString
    }

}
