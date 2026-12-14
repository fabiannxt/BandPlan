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
        if (savedInstanceState == null) invite = intent?.dataString
        setContent {
            val data by app.store.data.collectAsStateWithLifecycle()
            BandPlanTheme(mode = data.theme, accent = data.accent) {
                AppRoot(app, invite, onInviteHandled = { invite = null })
            }
        }
        // Solange die App sichtbar ist: alle 10 Sekunden nach Änderungen der anderen schauen
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    app.poll()
                    delay(10_000)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { invite = it }
    }

}
