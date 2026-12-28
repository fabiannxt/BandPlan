package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.AppConfig
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.AppNews

/** Anmeldung bei Spotify/Tidal im Browser öffnen (auch zum Erneuern, ohne vorher zu trennen). */
@Composable
fun rememberMusicLogin(app: UiActions): (service: String) -> Unit {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    return { service -> app.musicLoginUrl(service, null)?.let { runCatching { uriHandler.openUri(it) } } }
}

/** „Bitte neu verbinden“, solange eine Anmeldung bei Spotify/Tidal abgelaufen ist. */
@Composable
fun MusicExpiredCards(app: UiActions, data: AppData, band: io.github.fabiannxt.bandplan.data.Band? = null) {
    val login = rememberMusicLogin(app)
    // [band]: nur Konten, die auf dieser Seite eine Rolle spielen (nicht die eines anderen Paars)
    data.musicExpired.filter { k -> band == null || io.github.fabiannxt.bandplan.data.Pairs.bandId(k).let { it == null || it == band.id } }.forEach { service ->
        val name = accountText(data, service)
        val whose = if (io.github.fabiannxt.bandplan.data.Pairs.isPartner(service)) "die" else "deine"
        Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$name neu verbinden", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Die Anmeldung ist abgelaufen (das verlangt ${serviceName(service)} regelmäßig). Bis dahin werden $whose " +
                        "Playlists dort nicht abgeglichen. Alle Verknüpfungen bleiben erhalten.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { login(service) }) { Text("Neu verbinden") }
                    TextButton(onClick = { app.disconnectMusic(service) }) { Text("Nicht mehr nutzen") }
                }
            }
        }
    }
}

/**
 * Nach einem Update einmal von selbst: die wichtigsten Neuerungen, eine Seite je Funktion, mit
 * „Ausprobieren“. Danach steht alles weiter unter „Neu in BandPlan“ auf der Startseite.
 */
@Composable
fun WhatsNewDialog(app: UiActions, data: AppData, onTry: (GuideTarget) -> Unit) {
    val current = AppConfig.version
    // Nur mit Band: Wer gerade erst anfängt, für den ist alles neu
    if (data.bands.isEmpty() || !(data.appNewsSeen.isBlank() || AppNews.newer(current, data.appNewsSeen))) return
    val pages = remember(data.appNewsSeen, current) { AppNews.since(data.appNewsSeen, current) }
    if (pages.isEmpty()) return
    var page by remember { mutableStateOf(0) }
    val e = pages[page.coerceIn(pages.indices)]
    fun done() = app.store.update { it.copy(appNewsSeen = current) }
    AlertDialog(
        onDismissRequest = { done() },
        title = { Text(e.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Neu in BandPlan" + if (pages.size > 1) " · ${page + 1} von ${pages.size}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(e.text, style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = { done(); onTry(e.target) }) { Text("Ausprobieren") }
            }
        },
        confirmButton = {
            if (page < pages.lastIndex) TextButton(onClick = { page++ }) { Text("Weiter") }
            else TextButton(onClick = { done() }) { Text("Fertig") }
        },
        dismissButton = {
            if (page > 0) TextButton(onClick = { page-- }) { Text("Zurück") }
            else if (pages.size > 1) TextButton(onClick = { done() }) { Text("Überspringen") }
        },
    )
}
