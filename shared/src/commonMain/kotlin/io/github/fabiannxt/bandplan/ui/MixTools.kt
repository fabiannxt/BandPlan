package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import io.github.fabiannxt.bandplan.data.Mixes
import io.github.fabiannxt.bandplan.data.TrackDef
import io.github.fabiannxt.bandplan.together.AutoMix
import io.github.fabiannxt.bandplan.together.Render
import io.github.fabiannxt.bandplan.together.TOGETHER_UI

/** Panning-Regler im Mischpult zeigen? */
private var showPan by mutableStateOf(false)
/** Verstärkungs-Regler zeigen? */
private var showGain by mutableStateOf(false)

/** Größte Verstärkung (und Absenkung) in dB */
private const val MAX_DB = 18f

/** Leisester angezeigter Pegel in dB */
private const val METER_FLOOR = -48f

private fun toDb(v: Float): Float = if (v <= 0f) -99f else 20 * kotlin.math.log10(v)

/**
 * Pegel einer Spur, wie sie im Mix ankommt (mit Lautstärke und Verstärkung): Balken für den Moment [at] (null = still),
 * daneben der Durchschnitt der lauten Stellen – gleiche Zahlen klingen ungefähr gleich laut.
 */
@Composable
private fun LevelRow(ch: MixPlayer.Channel, at: Long?) {
    val c = MaterialTheme.colorScheme
    val average = remember(ch.envelope) { AutoMix.loudness(ch.envelope) }
    val now = at?.let { Loudness.at(ch.envelope, it - ch.offset) }?.let { toDb(it * it * ch.loudness) } ?: -99f
    val part = ((now - METER_FLOOR) / -METER_FLOOR).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 92.dp, bottom = 4.dp)) {
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.outlineVariant)) {
            Box(
                Modifier.fillMaxWidth(part).height(8.dp)
                    // Rot = am Anschlag, dunkler = gesunder Bereich
                    .background(if (now >= -0.5f) c.error else if (now >= -6f) c.tertiary else c.primary),
            )
        }
        Text(
            average?.let { "Ø ${minus(toDb(it * ch.loudness))} dB" } ?: if (ch.envelope == null) "…" else "still",
            style = MaterialTheme.typography.labelMedium,
            color = c.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.width(80.dp),
        )
    }
}

private fun minus(db: Float): String {
    val v = kotlin.math.round(db).toInt().coerceAtLeast(-99)
    return if (v < 0) "−${-v}" else "$v"
}

/** Regler je Spur: Punkt = gerade Ton, Lautstärke, M/S und auf Wunsch Panning. */
@Composable
internal fun MixChannels(mixer: MixPlayer) {
    val c = MaterialTheme.colorScheme
    val anySolo = mixer.channels.any { it.solo }
    // Eigener, schneller Takt für die Pegelanzeigen
    var live by remember { mutableStateOf(0L) }
    LaunchedEffect(mixer.paused, mixer.ready) {
        while (mixer.ready && !mixer.paused) {
            live = mixer.livePosition()
            kotlinx.coroutines.delay(60)
        }
    }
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
                onValueChangeFinished = { mixer.remember() },
                modifier = with(SwipeGuard) { Modifier.weight(1f).blocksPageSwipe() },
            )
            MixToggle("M", ch.mute, c.error) {
                ch.mute = !ch.mute
                mixer.applyVolumes()
                mixer.remember()
            }
            MixToggle("S", ch.solo, c.tertiary) {
                ch.solo = !ch.solo
                mixer.applyVolumes()
            }
        }
        LevelRow(ch, if (mixer.paused || ch.mute || (anySolo && !ch.solo)) null else live)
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
                    onValueChangeFinished = { mixer.remember() },
                    valueRange = -MAX_DB..MAX_DB,
                    modifier = with(SwipeGuard) { Modifier.weight(1f).blocksPageSwipe() },
                )
                Text(
                    (if (ch.gainDb > 0) "+" else if (ch.gainDb < 0) "−" else "") + "${kotlin.math.abs(ch.gainDb.toInt())} dB",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (tooLoud) c.error else c.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    // Zahl antippen = nur diese Spur zurücksetzen
                    modifier = Modifier.width(80.dp).clip(RoundedCornerShape(6.dp)).clickable(enabled = ch.gainDb != 0f) {
                        ch.gainDb = 0f
                        mixer.applyVolumes()
                        mixer.remember()
                    }.padding(vertical = 6.dp),
                )
            }
            if (tooLoud) Text(
                "Zu laut: Die lautesten Stellen können verzerrt klingen. Dreh zurück, bis die Zahl nicht mehr rot ist.",
                style = MaterialTheme.typography.labelSmall, color = c.error, modifier = Modifier.padding(start = 92.dp),
            )
        }
        if (showPan) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 92.dp)) {
            Text("L", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            Slider(
                value = ch.pan,
                onValueChange = {
                    // In der Mitte leicht einrasten
                    ch.pan = if (kotlin.math.abs(it) < 0.08f) 0f else it
                    mixer.applyVolumes()
                },
                onValueChangeFinished = { mixer.remember() },
                valueRange = -1f..1f,
                modifier = with(SwipeGuard) { Modifier.weight(1f).blocksPageSwipe() },
            )
            Text("R", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            val side = kotlin.math.round(kotlin.math.abs(ch.pan) * 100).toInt()
            Text(
                if (ch.pan == 0f) "Mitte" else if (ch.pan < 0) "L $side" else "R $side",
                style = MaterialTheme.typography.labelMedium,
                color = c.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.width(68.dp).clip(RoundedCornerShape(6.dp)).clickable(enabled = ch.pan != 0f) {
                    ch.pan = 0f
                    mixer.applyVolumes()
                    mixer.remember()
                }.padding(vertical = 6.dp),
            )
        }
    }
    if (showGain) Text(
        "Verstärkung macht leise Aufnahmen lauter und laute leiser (+6 dB = doppelter Pegel). Mehr hebt auch Rauschen an.",
        style = MaterialTheme.typography.labelSmall,
        color = c.onSurfaceVariant,
    )
    if (showGain || showPan) Text(
        "Wert rechts antippen = nur diese Spur zurücksetzen",
        style = MaterialTheme.typography.labelSmall,
        color = c.onSurfaceVariant,
    )
    Text(
        "Balken = Pegel im Moment · Ø = laute Stellen im Schnitt (gleiche Zahl = etwa gleich laut)\n● = gerade Ton auf der Spur · M = stumm · S = solo (nur Solo-Spuren sind zu hören)",
        style = MaterialTheme.typography.labelSmall,
        color = c.onSurfaceVariant,
    )
}

/**
 * Werkzeuge unter dem Mischpult (28.12.2026): Verstärkung, Panning, Auto-Mix, Mix als eine Datei. Mit [onAlign] auch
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
    var resetting by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    if (copying) CopyMixDialog(app, mixer) { text ->
        copying = false
        if (text != null) info = text
    }
    val picker = rememberFolderPicker { it?.let(::save) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = showGain, onClick = { showGain = !showGain }, label = { Text("Verstärkung") })
            FilterChip(selected = showPan, onClick = { showPan = !showPan }, label = { Text("Panning") })
            AssistChip(
                onClick = {
                    AutoMix.of(mixer.channels.map { it.name }, mixer.channels.map { it.envelope }, MAX_DB)
                        .forEachIndexed { i, db -> mixer.channels[i].gainDb = db }
                    showGain = true
                    mixer.applyVolumes()
                    mixer.remember()
                    info = "Die Verstärkung ist gesetzt. Dreh nach Geschmack weiter."
                },
                enabled = mixer.channels.any { it.envelope != null },
                label = { Text("Auto-Mix") },
            )
            Box {
                AssistChip(onClick = { resetting = true }, label = { Text("Zurücksetzen") })
                DropdownMenu(expanded = resetting, onDismissRequest = { resetting = false }) {
                    @Composable
                    fun item(name: String, reset: (MixPlayer.Channel) -> Unit) = DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            resetting = false
                            mixer.channels.forEach(reset)
                            mixer.applyVolumes()
                            mixer.remember()
                            info = "Zurückgesetzt: $name."
                        },
                    )
                    item("Lautstärke") { it.volume = 1f }
                    item("Verstärkung") { it.gainDb = 0f }
                    item("Panning") { it.pan = 0f }
                    item("Stumm und Solo") { it.mute = false; it.solo = false }
                    item("Alles") { it.volume = 1f; it.gainDb = 0f; it.pan = 0f; it.mute = false; it.solo = false }
                }
            }
            AssistChip(onClick = { copying = true }, label = { Text("Übernehmen von …") })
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

/** Einstellungen einer anderen Aufnahme übernehmen; [onDone] mit einer Meldung oder null (abgebrochen). */
@Composable
private fun CopyMixDialog(app: UiActions, mixer: MixPlayer, onDone: (String?) -> Unit) {
    val data by app.store.data.collectAsState()
    val band = data.bands.firstOrNull { it.id == AudioHub.now?.bandId }
    val choices = remember { band?.let { app.savedMixes(it, mixer.demoId.orEmpty()) }.orEmpty() }
    var picked by remember { mutableStateOf(choices.firstOrNull()) }
    var volume by remember { mutableStateOf(true) }
    var gain by remember { mutableStateOf(true) }
    var pan by remember { mutableStateOf(true) }
    val found = picked?.let { Mixes.match(mixer.channels.map { c -> c.trackId to c.name }, it.second) }.orEmpty()
    val c = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Einstellungen übernehmen") },
        text = {
            if (choices.isEmpty()) {
                Text("Noch keine andere Aufnahme dieser Band hat eigene Einstellungen im Mischpult.")
                return@AlertDialog
            }
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                Text("Von welcher Aufnahme?", style = MaterialTheme.typography.labelLarge)
                choices.forEach { ch ->
                    Row(Modifier.fillMaxWidth().clickable { picked = ch }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = picked?.first == ch.first, onClick = { picked = ch })
                        Text(ch.second.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text("Was?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                @Composable
                fun option(name: String, on: Boolean, set: (Boolean) -> Unit) =
                    Row(Modifier.fillMaxWidth().clickable { set(!on) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, onCheckedChange = set)
                        Text(name)
                    }
                option("Lautstärke", volume) { volume = it }
                option("Verstärkung", gain) { gain = it }
                option("Panning", pan) { pan = it }
                Text(
                    if (found.isEmpty()) "Keine passende Spur mit eigenen Einstellungen gefunden (verglichen wird der Name, z. B. „Bass“)."
                    else "Passt zu: " + mixer.channels.filter { it.trackId in found }.joinToString { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (found.isEmpty()) c.error else c.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            if (choices.isNotEmpty()) TextButton(
                enabled = found.isNotEmpty() && (volume || gain || pan),
                onClick = {
                    mixer.channels.forEach { ch ->
                        val s = found[ch.trackId] ?: return@forEach
                        if (volume) ch.volume = s.volume
                        if (gain) ch.gainDb = s.gain
                        if (pan) ch.pan = s.pan
                    }
                    mixer.applyVolumes()
                    mixer.remember()
                    onDone("Übernommen von „${picked?.second?.title}“.")
                },
            ) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text(if (choices.isEmpty()) "Schließen" else "Abbrechen") } },
    )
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
