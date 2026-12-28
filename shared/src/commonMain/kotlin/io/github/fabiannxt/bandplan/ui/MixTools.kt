package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.TrackDef
import io.github.fabiannxt.bandplan.together.AutoMix
import io.github.fabiannxt.bandplan.together.Render
import io.github.fabiannxt.bandplan.together.TOGETHER_UI

/** Panorama-Regler im Mischpult zeigen? */
private var showPan by mutableStateOf(false)
/** Verstärkungs-Regler zeigen? */
private var showGain by mutableStateOf(false)

/** Größte Verstärkung in dB */
private const val MAX_DB = 18f

/** Regler je Spur: Punkt = gerade Ton, Lautstärke, M/S und auf Wunsch Panorama. */
@Composable
internal fun MixChannels(mixer: MixPlayer) {
    val c = MaterialTheme.colorScheme
    val anySolo = mixer.channels.any { it.solo }
    mixer.channels.forEach { ch ->
        // Ist diese Spur gerade zu hören? (läuft, nicht stumm, laut genug, Solo beachtet –
        // und hat die Datei an dieser Stelle überhaupt Ton? Ableton-Spuren sind oft still)
        val level = Loudness.at(ch.envelope, mixer.position - ch.offset)
        val audible = !mixer.paused && !ch.mute && ch.volume > 0.01f && (!anySolo || ch.solo) &&
            !Loudness.silent(level)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .padding(end = 6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    // Je lauter die Stelle, desto kräftiger der Punkt
                    .background(
                        if (audible) c.primary.copy(alpha = (0.45f + 0.55f * (level ?: 1f)).coerceAtMost(1f))
                        else c.outlineVariant,
                    ),
            )
            Text(
                ch.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (audible) FontWeight.Bold else FontWeight.Normal,
                color = if (audible) c.onSurface else c.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(78.dp),
            )
            Slider(
                value = ch.volume,
                onValueChange = {
                    ch.volume = it
                    mixer.applyVolumes()
                },
                modifier = with(SwipeGuard) { Modifier.weight(1f).blocksPageSwipe() },
            )
            MixToggle("M", ch.mute, c.error) {
                ch.mute = !ch.mute
                mixer.applyVolumes()
            }
            MixToggle("S", ch.solo, c.tertiary) {
                ch.solo = !ch.solo
                mixer.applyVolumes()
            }
        }
        if (showGain) {
            // Lauteste Stelle der Aufnahme (Wurzel-Skala) mal Verstärkung: über 1 wird gestaucht
            val top = remember(ch.envelope) { ch.envelope?.maxOrNull()?.let { it * it } }
            val tooLoud = ch.gainDb > 0f && top != null && top * ch.loudness > 1f
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 92.dp)) {
                Slider(
                    value = ch.gainDb,
                    onValueChange = {
                        ch.gainDb = kotlin.math.round(it)
                        mixer.applyVolumes()
                    },
                    valueRange = 0f..MAX_DB,
                    modifier = with(SwipeGuard) { Modifier.weight(1f).blocksPageSwipe() },
                )
                Text(
                    "+${ch.gainDb.toInt()} dB",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (tooLoud) c.error else c.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.width(80.dp),
                )
            }
            if (tooLoud) Text(
                "Zu viel: Laute Stellen werden gestaucht.",
                style = MaterialTheme.typography.labelSmall, color = c.error, modifier = Modifier.padding(start = 92.dp),
            )
        }
        if (showPan) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 92.dp, end = 80.dp)) {
            Text("L", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Slider(
                value = ch.pan,
                onValueChange = {
                    // In der Mitte leicht einrasten
                    ch.pan = if (kotlin.math.abs(it) < 0.08f) 0f else it
                    mixer.applyVolumes()
                },
                valueRange = -1f..1f,
                modifier = with(SwipeGuard) { Modifier.weight(1f).blocksPageSwipe() },
            )
            Text("R", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
    }
    if (showGain) Text(
        "Verstärkung macht leise Aufnahmen lauter (+6 dB = doppelter Pegel), hebt aber auch Rauschen und Nebengeräusche an.",
        style = MaterialTheme.typography.labelSmall,
        color = c.onSurfaceVariant,
    )
    Text(
        "● = gerade Ton auf der Spur · M = stumm · S = solo (nur Solo-Spuren sind zu hören)",
        style = MaterialTheme.typography.labelSmall,
        color = c.onSurfaceVariant,
    )
}

/**
 * Werkzeuge unter dem Mischpult (28.12.2026): Verstärkung, Panorama, Auto-Mix, Mix als eine Datei. Mit [onAlign] auch
 * „Nach Klang ausrichten“ für Spuren, bei denen jeder selbst auf Aufnahme gedrückt hat.
 */
@Composable
internal fun MixTools(app: UiActions, mixer: MixPlayer, title: String, onAlign: ((done: (String) -> Unit) -> Unit)? = null) {
    if (!TOGETHER_UI || app.together == null) return
    var busy by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    fun save(folder: PickedFile?) {
        val anySolo = mixer.channels.any { it.solo }
        val voices = mixer.channels.filter { if (anySolo) it.solo else !it.mute }
            .map { Render.Voice(it.path, it.offset, it.loudness, it.pan) }
        if (voices.isEmpty()) return
        busy = "Mix wird erstellt …"
        info = null
        app.saveMix(voices, title, folder) { ok ->
            busy = null
            info = if (!ok) "Der Mix konnte nicht erstellt werden." else if (folder != null) "Mix gespeichert." else null
        }
    }
    val picker = rememberFolderPicker { it?.let(::save) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = showGain, onClick = { showGain = !showGain }, label = { Text("Verstärkung") })
            FilterChip(selected = showPan, onClick = { showPan = !showPan }, label = { Text("Panorama") })
            AssistChip(
                onClick = {
                    AutoMix.of(mixer.channels.map { it.name }, mixer.channels.map { it.envelope }).forEachIndexed { i, s ->
                        // Auto-Mix rechnet mit der Aufnahme, wie sie ist
                        mixer.channels[i].gainDb = 0f
                        mixer.channels[i].volume = s.volume
                        mixer.channels[i].pan = s.pan
                    }
                    mixer.applyVolumes()
                    info = "Lautstärken und Panorama sind gesetzt. Dreh nach Geschmack weiter."
                },
                enabled = mixer.channels.any { it.envelope != null },
                label = { Text("Auto-Mix") },
            )
            if (onAlign != null) AssistChip(
                onClick = {
                    busy = "Spuren werden verglichen …"
                    info = null
                    onAlign { text ->
                        busy = null
                        info = text
                    }
                },
                enabled = busy == null,
                label = { Text("Nach Klang ausrichten") },
            )
            AssistChip(onClick = picker, enabled = busy == null, label = { Text("Mix speichern") })
            if (!app.isComputer) AssistChip(onClick = { save(null) }, enabled = busy == null, label = { Text("Mix teilen") })
        }
        busy?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("  $it", style = MaterialTheme.typography.bodySmall)
            }
        }
        info?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Spuren eines Songs am Klang ausrichten und den Versatz für alle speichern. */
internal fun alignByEar(app: UiActions, band: Band, demo: DemoView, tracks: List<TrackDef>, done: (String) -> Unit) {
    app.alignTracks(band, demo, tracks) { found ->
        if (found == null) return@alignTracks done("Die Spuren konnten nicht verglichen werden.")
        val moved = tracks.mapNotNull { t ->
            val ms = found[t.id] ?: return@mapNotNull null
            val u = demo.current[t.id] ?: return@mapNotNull null
            if (kotlin.math.abs(ms - (demo.offsets[u.id] ?: 0)) < 2) return@mapNotNull null
            moveTrack(app, band, demo, u, ms.coerceIn(-io.github.fabiannxt.bandplan.data.Demos.MAX_MOVE_MS, io.github.fabiannxt.bandplan.data.Demos.MAX_MOVE_MS))
            t
        }
        val unknown = tracks.filter { demo.current[it.id] != null && it.id !in found }
        done(
            when {
                unknown.size >= tracks.size - 1 -> "Kein gemeinsamer Klang gefunden. Das geht nur mit Aufnahmen, die gleichzeitig im selben Raum entstanden sind."
                moved.isEmpty() -> "Alles liegt schon richtig."
                else -> "Ausgerichtet: ${moved.joinToString { it.name }}."
            } + if (unknown.isNotEmpty() && unknown.size < tracks.size - 1) " Nicht erkannt: ${unknown.joinToString { it.name }}." else "",
        )
    }
}
