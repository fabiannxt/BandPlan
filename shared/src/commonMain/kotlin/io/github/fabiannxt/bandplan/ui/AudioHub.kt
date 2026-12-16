package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Was gerade läuft (für die kleine Abspiel-Leiste). */
data class NowPlaying(
    val bandId: String,
    val demoId: String,
    val song: String,
    val track: String,
)

/**
 * Ein Abspieler für die ganze App (eigene Demo-Aufnahmen, nicht Spotify/Tidal):
 * Die Aufnahme läuft weiter, wenn man die Song-Seite verlässt, solange die App offen ist.
 * Geht die App in den Hintergrund, pausiert sie ([pause]); wird die App beendet, ist sie weg.
 */
object AudioHub {
    internal val player = DemoPlayer()
    var now by mutableStateOf<NowPlaying?>(null)
        internal set

    internal fun play(info: NowPlaying, id: String, path: String, startMs: Long = 0) {
        now = info
        player.play(id, path, startMs)
    }

    /**
     * App geht in den Hintergrund: nur pausieren. Die Leiste bleibt mit Song und Stelle erhalten,
     * beim Zurückkommen kann man weiterhören. Wird die App ganz beendet, ist alles weg.
     */
    fun pause() {
        if (player.playing != null && !player.paused) player.toggle()
    }

    /** Anhalten und Leiste ausblenden. */
    fun stop() {
        player.stop()
        now = null
    }
}

/** Hält die Abspielposition aktuell – einmal ganz oben in der App. */
@Composable
internal fun AudioHubTicker() {
    val player = AudioHub.player
    LaunchedEffect(player.playing) {
        while (player.playing != null) {
            player.tick()
            kotlinx.coroutines.delay(250)
        }
        if (player.playing == null) AudioHub.now = null
    }
}

/**
 * Kleine Abspiel-Leiste über der unteren Navigation – nur solange eine Aufnahme läuft:
 * Song und Spur, −10 s, Abspielen/Pause, +10 s, Schließen; dünner Fortschritt oben.
 * Antippen öffnet den Song.
 */
@Composable
internal fun MiniPlayer(onOpen: (NowPlaying) -> Unit) {
    val player = AudioHub.player
    val info = AudioHub.now ?: return
    if (player.playing == null) return
    val c = MaterialTheme.colorScheme
    val len = player.length.coerceAtLeast(1)
    Surface(
        color = c.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column {
            // Fortschritt
            Box(Modifier.fillMaxWidth().height(3.dp).background(c.outlineVariant)) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((player.position.toFloat() / len).coerceIn(0f, 1f))
                        .background(c.primary),
                )
            }
            Row(
                Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpen(info) }
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        info.song,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${info.track.uppercase()} · ${duration(player.position)} / ${duration(player.length)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { player.seek((player.position - 10_000).coerceAtLeast(0)) }) {
                    Text("−10", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = { player.toggle() },
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(c.primary),
                ) {
                    Icon(
                        if (player.paused) Icons.Default.PlayArrow else Instruments.Pause,
                        contentDescription = if (player.paused) "Abspielen" else "Pause",
                        tint = c.onPrimary,
                    )
                }
                IconButton(onClick = { player.seek((player.position + 10_000).coerceAtMost(player.length)) }) {
                    Text("+10", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { AudioHub.stop() }) {
                    Icon(Icons.Default.Close, contentDescription = "Beenden")
                }
            }
        }
    }
}
