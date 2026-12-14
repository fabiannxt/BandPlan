package io.github.fabiannxt.bandplan

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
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
            BandPlanTheme {
                AppRoot(app, invite, onInviteHandled = { invite = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { invite = it }
    }

    override fun onStart() {
        super.onStart()
        app.refreshAndConnect()
    }

    override fun onStop() {
        super.onStop()
        app.sync.stop()
    }
}
