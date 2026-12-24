package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.LoopRaster
import io.github.fabiannxt.bandplan.data.TrackDef
import io.github.fabiannxt.bandplan.data.TrackUpload
import io.github.fabiannxt.bandplan.data.WaveGrid
import io.github.fabiannxt.bandplan.data.Worker
import kotlin.math.ceil

/*
 * Wellenform mit Taktgitter (gewünscht 24.12.2026, vorerst nur für Songideen): alle Spuren untereinander
 * auf einer gemeinsamen Zeitachse. Mit „Verschieben“ zieht man eine Spur auf den Takt. Geändert wird nur
 * der Versatz, der für die ganze Band gilt – nie die Tondatei.
 */

/** Wellenform einer Aufnahme (Wurzel-Skala, ein Wert je [WaveGrid.STEP_MS]). */
private class Wave(val data: FloatArray) {
    val peak = (data.maxOrNull() ?: 0f).coerceAtLeast(0.05f)
    val onsets = WaveGrid.onsets(data)
    val lengthMs get() = data.size.toLong() * WaveGrid.STEP_MS
}

private val waveWorker = Worker(1)

/** Kürzester sichtbarer Ausschnitt */
private const val MIN_SPAN_MS = 1_000L
private const val NUDGE_MS = 5L

/** Bruchteile von ms beim Ziehen, damit langsames Ziehen bei starker Vergrößerung nicht stehen bleibt */
private var rest = 0.0

@Composable
internal fun WavePanel(app: UiActions, band: Band, demo: DemoView, tracks: List<TrackDef>, onError: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    var open by rememberFold("wave.open", false)
    Surface(color = c.surfaceContainerLow, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = !open }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Wellenform", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Icon(
                    if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (open) "Wellenform zuklappen" else "Wellenform aufklappen",
                )
            }
            if (open) WaveContent(app, band, demo, tracks, onError)
        }
    }
}

@Composable
private fun WaveContent(app: UiActions, band: Band, demo: DemoView, tracks: List<TrackDef>, onError: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val mixer = AudioHub.mixer
    val mine = mixer.active && mixer.demoId == demo.id && mixer.ready
    val lanes = tracks.mapNotNull { t -> demo.current[t.id]?.let { t to it } }
    val waves = remember(demo.id) { mutableStateMapOf<String, Wave>() }
    val failed = remember(demo.id) { mutableStateListOf<String>() }
    LaunchedEffect(demo.id, lanes.map { it.second.id }) {
        lanes.forEach { (_, u) ->
            if (u.id in waves) return@forEach
            app.demoAudio(band, u.file) { path ->
                if (path == null) runOnMain { failed += u.id }
                else waveWorker.execute {
                    val data = Loudness.wave(path)
                    runOnMain { if (data == null || data.isEmpty()) failed += u.id else waves[u.id] = Wave(data) }
                }
            }
        }
    }

    fun lengthOf(u: TrackUpload) = waves[u.id]?.lengthMs ?: u.file.durationMs
    fun offsetOf(u: TrackUpload) = demo.offsets[u.id] ?: 0
    val total = lanes.maxOfOrNull { (_, u) -> lengthOf(u) + offsetOf(u) }?.coerceAtLeast(MIN_SPAN_MS) ?: MIN_SPAN_MS

    /** Sichtbarer Ausschnitt: Anfang und Länge in ms (0 = alles) */
    var start by remember(demo.id) { mutableLongStateOf(0L) }
    var zoom by remember(demo.id) { mutableLongStateOf(0L) }
    val span = if (zoom == 0L) total else zoom.coerceIn(MIN_SPAN_MS, maxOf(MIN_SPAN_MS, total))
    val from = start.coerceIn(0, maxOf(0, total - span))

    // Abspiellinie flüssig nachführen; läuft sie aus dem Bild, blättert die Ansicht mit
    var head by remember { mutableLongStateOf(0L) }
    val view by rememberUpdatedState(from to span)
    LaunchedEffect(mine, mixer.paused) {
        if (!mine || mixer.paused) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val before = head
            head = mixer.livePosition()
            val (a, n) = view
            if (before in a..a + n && head !in a..a + n) start = maxOf(0, head - n / 20)
        }
    }

    val ids = lanes.map { it.first.id }
    val one = demo.mixDownbeat(ids)
    val raster = if (demo.bpm > 0) LoopRaster(demo.bpm, LoopRaster.BEAT, one ?: 0) else null
    var moving by remember(demo.id) { mutableStateOf(false) }
    var snap by rememberFold("wave.snap", true)
    var selected by remember(demo.id) { mutableStateOf<String?>(null) }
    /** Vorherige Versätze (Aufnahme-ID, ms) für „Rückgängig“ */
    val undo = remember(demo.id) { mutableStateListOf<Pair<String, Long>>() }
    /** Spur, die gerade gezogen wird: Aufnahme-ID, Weg in ms, angefasste Stelle ab Anfang der Aufnahme */
    var drag by remember(demo.id) { mutableStateOf<Triple<String, Long, Long>?>(null) }

    fun move(u: TrackUpload, ms: Long, remember: Boolean = true) {
        val to = WaveGrid.limit(ms, lengthOf(u))
        if (to == offsetOf(u)) return
        if (remember) undo += u.id to offsetOf(u)
        moveTrack(app, band, demo, u, to)
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
        IconButton(onClick = { if (mine) mixer.toggle() else playMixAt(app, band, demo, tracks, 0, onError) }) {
            val on = mine && !mixer.paused
            Icon(if (on) Instruments.Pause else Icons.Default.PlayArrow, contentDescription = if (on) "Pause" else "Alle abspielen")
        }
        TextButton(enabled = span < total, onClick = {
            val next = span * 2
            start = maxOf(0, from - span / 2)
            zoom = if (next >= total) 0 else next
        }) { Text("Kleiner") }
        TextButton(enabled = span > MIN_SPAN_MS, onClick = {
            val next = maxOf(MIN_SPAN_MS, span / 2)
            // Zur Abspiellinie hin vergrößern, wenn sie zu sehen ist
            val middle = if (mine && head in from..from + span) head else from + span / 2
            start = maxOf(0, middle - next / 2)
            zoom = next
        }) { Text("Größer") }
        FilterChip(selected = moving, onClick = { moving = !moving }, label = { Text("Verschieben") })
        if (moving && raster != null) FilterChip(selected = snap, onClick = { snap = !snap }, label = { Text("Einrasten") })
    }

    // Gesten lesen immer den neuesten Stand
    val laneHeight = 64.dp
    val rulerHeight = 20.dp
    val onDragStart by rememberUpdatedState { lane: Int, ms: Long ->
        val u = lanes.getOrNull(lane)?.second
        if (moving && u != null) {
            selected = u.id
            drag = Triple(u.id, 0L, ms - offsetOf(u))
        }
    }
    val onDrag by rememberUpdatedState { dx: Float, width: Int ->
        val ms = (dx * span / width).toDouble()
        val d = drag
        rest += ms
        val whole = rest.toLong()
        rest -= whole
        if (d != null) drag = d.copy(second = d.second + whole) else start = (from - whole).coerceIn(0, maxOf(0, total - span))
    }
    val onDragEnd by rememberUpdatedState { ok: Boolean ->
        val d = drag
        drag = null
        val u = lanes.firstOrNull { it.second.id == d?.first }?.second
        if (ok && d != null && u != null) {
            val free = offsetOf(u) + d.second
            val onset = if (snap && raster != null) waves[u.id]?.let { WaveGrid.nearestOnset(it.onsets, d.third) } else null
            move(u, if (onset != null && raster != null) WaveGrid.snap(onset, free, raster) else free)
        }
    }
    val onTap by rememberUpdatedState { lane: Int, ms: Long ->
        if (moving) lanes.getOrNull(lane)?.let { selected = it.second.id }
        else playMixAt(app, band, demo, tracks, ms, onError)
    }

    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelSmall
    Canvas(
        with(SwipeGuard) {
            Modifier.fillMaxWidth().height(rulerHeight + laneHeight * lanes.size).clipToBounds().blocksPageSwipe()
        }
            .pointerInput(Unit) {
                fun lane(y: Float) = kotlin.math.floor((y - rulerHeight.toPx()) / laneHeight.toPx()).toInt()
                detectHorizontalDragGestures(
                    onDragStart = { p -> rest = 0.0; onDragStart(lane(p.y), view.first + (p.x / size.width * view.second).toLong()) },
                    onDragEnd = { onDragEnd(true) },
                    onDragCancel = { onDragEnd(false) },
                ) { change, dx ->
                    change.consume()
                    onDrag(dx, size.width)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val lane = kotlin.math.floor((p.y - rulerHeight.toPx()) / laneHeight.toPx()).toInt()
                    onTap(lane, view.first + (p.x / size.width * view.second).toLong())
                }
            },
    ) {
        val ruler = rulerHeight.toPx()
        val laneH = laneHeight.toPx()
        val pxPerMs = size.width / span
        fun x(ms: Double) = ((ms - from) * pxPerMs).toFloat()

        lanes.forEachIndexed { i, (_, u) ->
            if (moving && u.id == selected) {
                drawRect(c.primary.copy(alpha = 0.12f), Offset(0f, ruler + i * laneH), Size(size.width, laneH))
            }
        }

        // Gitter: Schläge dünn, Takte kräftig; zu enge Linien fallen weg
        if (raster != null) {
            val beatPx = raster.stepMs * pxPerMs
            var step = 1
            while (beatPx * step < 7.dp.toPx()) step *= if (step == 1) 4 else 2
            var label = 4
            while (beatPx * label < 30.dp.toPx()) label *= 2
            var n = ceil((from - raster.downbeat) / raster.stepMs).toLong()
            while (n.mod(step) != 0) n++
            while (true) {
                val at = raster.downbeat + n * raster.stepMs
                if (at > from + span) break
                val bar = n.mod(4) == 0
                drawLine(
                    if (bar) c.outline else c.outlineVariant,
                    Offset(x(at), if (bar) ruler * 0.5f else ruler), Offset(x(at), size.height),
                    strokeWidth = (if (bar) 1.5.dp else 0.75.dp).toPx(),
                )
                if (n.mod(label) == 0 && n >= 0) {
                    drawText(measurer.measure("${n / 4 + 1}", small), c.onSurfaceVariant, Offset(x(at) + 3.dp.toPx(), 0f))
                }
                n += step
            }
        } else {
            // Ohne Tempo: Zeitachse in Sekunden
            var step = 1_000L
            for (s in listOf(1_000L, 2_000L, 5_000L, 10_000L, 30_000L, 60_000L, 300_000L)) {
                step = s
                if (s * pxPerMs >= 44.dp.toPx()) break
            }
            var at = (from + step - 1) / step * step
            while (at <= from + span) {
                drawLine(c.outlineVariant, Offset(x(at.toDouble()), ruler * 0.5f), Offset(x(at.toDouble()), ruler), strokeWidth = 1.dp.toPx())
                drawText(measurer.measure(duration(at), small), c.onSurfaceVariant, Offset(x(at.toDouble()) + 3.dp.toPx(), 0f))
                at += step
            }
        }

        val barW = 2.dp.toPx()
        lanes.forEachIndexed { i, (t, u) ->
            val top = ruler + i * laneH
            val mid = top + laneH / 2
            val offset = offsetOf(u) + (drag?.takeIf { it.first == u.id }?.second ?: 0)
            drawLine(c.outlineVariant, Offset(0f, top), Offset(size.width, top), strokeWidth = 1.dp.toPx())
            waves[u.id]?.let { w ->
                val color = if (moving && u.id == selected) c.primary else c.tertiary
                var px = 0f
                while (px < size.width) {
                    val a = (from + px / pxPerMs - offset) / WaveGrid.STEP_MS
                    val b = (from + (px + barW) / pxPerMs - offset) / WaveGrid.STEP_MS
                    if (b > 0 && a < w.data.size) {
                        var v = 0f
                        val first = maxOf(0, a.toInt())
                        for (k in first..minOf(w.data.size - 1, maxOf(first, b.toInt() - 1))) v = maxOf(v, w.data[k])
                        // Wurzel-Skala zurückrechnen, lauteste Stelle füllt die Spur
                        val h = maxOf(0.5.dp.toPx(), (v / w.peak) * (v / w.peak) * laneH * 0.42f)
                        drawLine(color, Offset(px, mid - h), Offset(px, mid + h), strokeWidth = barW * 0.75f)
                    }
                    px += barW
                }
            }
            // Kommentare als Punkte
            demo.commentsOf(u.id).forEach { cm ->
                drawCircle(
                    if (cm.done) c.outline else c.primary, 3.5.dp.toPx(),
                    Offset(x((cm.posMs + offset).toDouble()), top + laneH - 7.dp.toPx()),
                )
            }
            val name = measurer.measure(t.name.take(24), small)
            drawRect(
                c.surfaceContainerLow.copy(alpha = 0.8f), Offset(2.dp.toPx(), top + 2.dp.toPx()),
                Size(name.size.width + 6.dp.toPx(), name.size.height.toFloat()),
            )
            drawText(name, c.onSurface, Offset(5.dp.toPx(), top + 2.dp.toPx()))
        }

        if (mine) {
            val at = x((if (mixer.paused) mixer.position else head).toDouble())
            drawLine(c.error, Offset(at, 0f), Offset(at, size.height), strokeWidth = 2.dp.toPx())
        }
    }

    if (lanes.any { it.second.id !in waves && it.second.id !in failed }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.padding(end = 8.dp).height(16.dp), strokeWidth = 2.dp)
            Text("Wellenform wird berechnet …", style = MaterialTheme.typography.bodySmall)
        }
    }
    val broken = lanes.filter { it.second.id in failed && it.second.id !in waves }
    if (broken.isNotEmpty()) {
        Text(
            "Keine Wellenform für: " + broken.joinToString(", ") { it.first.name },
            style = MaterialTheme.typography.bodySmall, color = c.error,
        )
    }

    // „Eins“: wo Takt 1 beginnt (gilt wie beim Loop für die ganze Band)
    if (raster == null) {
        Text(
            "Gib oben das Tempo (BPM) an, dann erscheint das Taktgitter.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
    } else if (!moving && (mine || one != null)) {
        fun setOne(ms: Long) = app.setDownbeats(band, demo.id, demo.mixDownbeatMarks(ids, ms))
        LoopEdge("Eins", shownOne(one ?: 0, demo.bpm), { setOne((one ?: 0) - ONE_STEP_MS) }, { setOne((one ?: 0) + ONE_STEP_MS) }) {
            if (mine) setOne(mixer.livePosition())
        }
    }

    if (!moving) return
    val chosen = lanes.firstOrNull { it.second.id == selected }
    if (chosen == null) {
        Text(
            "Fass eine Spur an einem lauten Schlag an und zieh sie. " +
                (if (raster != null) "Mit „Einrasten“ springt dieser Schlag auf die nächste Linie. " else "") + "Das gilt für die ganze Band.",
            style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
        )
        return
    }
    val (track, upload) = chosen
    val now = offsetOf(upload)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { move(upload, now - NUDGE_MS) }) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(
            "${track.name}: " + when {
                now == 0L -> "nicht verschoben"
                now < 0 -> "${-now} ms früher"
                else -> "$now ms später"
            },
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { move(upload, now + NUDGE_MS) }) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(enabled = undo.isNotEmpty(), onClick = {
            val (id, ms) = undo.removeAt(undo.size - 1)
            lanes.firstOrNull { it.second.id == id }?.let { selected = id; move(it.second, ms, remember = false) }
        }) { Text("Rückgängig") }
        TextButton(enabled = now != 0L, onClick = { move(upload, 0) }) { Text("Zurücksetzen") }
    }
}
