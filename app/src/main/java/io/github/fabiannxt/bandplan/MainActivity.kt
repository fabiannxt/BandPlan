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
    private val app get() = application as BandPlanApp

    /** Einladungslink, mit dem die App geöffnet wurde. */
    private var invite by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        setContent {
            val data by app.store.data.collectAsStateWithLifecycle()
            BandPlanTheme(mode = data.theme, accent = data.accent, slotColors = data.slotColors) {
                AppRoot(app, invite, onInviteHandled = { invite = null })
            }
        }
        // Solange die App sichtbar ist: Sofort-Signale empfangen,
        // dazu einmal pro Minute nachschauen (falls ein Signal verloren ging)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.liveStart()
                try {
                    var tick = 0
                    while (true) {
                        // Alle 60 s der allgemeine Abgleich, dazwischen alle 20 s die Playlists
                        if (tick % 3 == 0) app.poll() else app.syncMusicNow()
                        tick++
                        delay(20_000)
                    }
                } finally {
                    app.liveStop()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** Einladungslink oder Rücksprung aus der Spotify-/Tidal-Anmeldung. */
    private fun handle(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.host == "auth") app.finishMusicAuth(data) else invite = intent.dataString
    }

}
