package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.LoopRaster

/** Loop für Mischpult und einzelne Aufnahmen: Stelle merken, genau setzen, an den Abspieler geben. */
internal abstract class LoopPlayer {
    /** Loop an? Dann läuft [loopStart]–[loopEnd] (ms) ohne Pause im Kreis. */
    var loop by mutableStateOf(false)
        private set
    var loopStart by mutableStateOf(0L)
        private set
    var loopEnd by mutableStateOf(0L)
        private set

    /** Rasten Start und Ende im Takt ein? null = frei */
    private var raster: LoopRaster? = null

    /** Raster ein-/ausschalten oder verschieben; ein laufender Loop rastet gleich mit ein. */
    fun useRaster(r: LoopRaster?) {
        if (r == raster) return
        raster = r
        if (r != null && loop) setLoop(loopStart, loopEnd)
    }

    protected abstract val total: Long
    /** Was genau jetzt zu hören ist – nicht die angezeigte Stelle, die nur ein paarmal pro Sekunde nachkommt */
    abstract fun livePosition(): Long
    abstract fun seek(ms: Long)
    protected abstract fun applyLoop(startMs: Long, endMs: Long)

    val canLoop: Boolean get() = total >= MIN_LOOP_MS
    val loopTotal: Long get() = total

    /** Beim Einschalten erst einmal alles; eine schon gewählte Stelle bleibt. */
    fun toggleLoop() {
        if (loop) {
            loop = false
            applyLoop(-1, -1)
        } else {
            val chosen = loopEnd > loopStart
            if (chosen) setLoop(loopStart, loopEnd) else loopAll()
        }
    }

    /** Alles wiederholen, auch bei eingeschaltetem Raster bis ganz zum Schluss */
    fun loopAll() {
        if (!canLoop) return
        loopStart = 0
        loopEnd = total
        loop = true
        applyLoop(loopStart, loopEnd)
    }

    /** An eine Stelle springen (z. B. Zeit in einem Kommentar); liegt sie außerhalb des Loops, geht er aus. */
    fun jumpTo(ms: Long) {
        if (loop && ms !in loopStart until loopEnd) toggleLoop()
        seek(ms)
    }

    /** Nur anzeigen (während man am Regler zieht); [setLoop] übernimmt. */
    fun showLoop(start: Long, end: Long) {
        if (!canLoop) return
        raster?.snap(start, end, total, MIN_LOOP_MS)?.let { (s, e) ->
            loopStart = s
            loopEnd = e
            return
        }
        loopStart = start.coerceIn(0, total - MIN_LOOP_MS) / 10 * 10
        loopEnd = end.coerceIn(loopStart + MIN_LOOP_MS, total)
    }

    /** Stelle setzen (mindestens [MIN_LOOP_MS] lang). [restart]: gleich vom Loop-Start hören. */
    fun setLoop(start: Long, end: Long, restart: Boolean = false) {
        if (!canLoop) return
        showLoop(start, end)
        loop = true
        applyLoop(loopStart, loopEnd)
        if (restart) seek(loopStart)
    }

    fun startHere() {
        val at = livePosition()
        setLoop(at, if (loopEnd >= at + MIN_LOOP_MS) loopEnd else total)
    }

    /** Springt sofort zum Anfang: So hört man gleich, ob die Stelle passt. */
    fun endHere() {
        val at = livePosition()
        setLoop(if (at >= loopStart + MIN_LOOP_MS) loopStart else 0, at, restart = true)
    }

    /** Ein Schritt früher (−1) oder später (+1): [STEP_MS], mit Raster ein Takt bzw. Schlag */
    fun nudgeStart(dir: Int) {
        val gap = maxOf(MIN_LOOP_MS, raster?.stepMs?.toLong() ?: 0)
        setLoop(minOf(loopStart + dir * step, loopEnd - gap), loopEnd, restart = true)
    }
    fun nudgeEnd(dir: Int) = setLoop(loopStart, loopEnd + dir * step, restart = true)
    private val step: Long get() = raster?.stepMs?.toLong() ?: STEP_MS

    protected fun resetLoop() {
        loop = false
        loopStart = 0
        loopEnd = 0
    }

    companion object {
        const val MIN_LOOP_MS = PcmMixLoop.MIN_LOOP_MS
        /** Schritt von „−“ und „+“ */
        const val STEP_MS = 50L
    }
}

/** „0:12,45“ */
private fun exact(ms: Long) = duration(ms) + "," + pad2((ms % 1000 / 10).toInt())

/**
 * Loop-Leiste und Tasten; gehört direkt unter die Abspielleiste. Eigene Farbe, damit man beide
 * Leisten unterscheidet. [bpm]: zusätzlich ganze Takte als Länge und ein Raster (Takte/Schläge).
 * [downbeat]: Stelle der ersten „Eins“ (null = noch nicht gesetzt), [onDownbeat] setzt sie für alle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoopControls(p: LoopPlayer, bpm: Double, downbeat: Long? = null, onDownbeat: ((Long) -> Unit)? = null) {
    val folds = LocalFolds.current
    val beats = if (bpm > 0) LoopGrid.beats(folds) else 0
    SideEffect { p.useRaster(if (beats > 0) LoopRaster(bpm, beats, downbeat ?: 0) else null) }
    if (!p.canLoop) return
    val c = MaterialTheme.colorScheme
    val len = p.loopTotal.coerceAtLeast(1).toFloat()
    Column(Modifier.fillMaxWidth()) {
        if (p.loop) {
            RangeSlider(
                value = (p.loopStart / len).coerceIn(0f, 1f)..(p.loopEnd / len).coerceIn(0f, 1f),
                onValueChange = { r -> p.showLoop((r.start * len).toLong(), (r.endInclusive * len).toLong()) },
                onValueChangeFinished = { p.setLoop(p.loopStart, p.loopEnd, restart = true) },
                colors = SliderDefaults.colors(
                    thumbColor = c.tertiary,
                    activeTrackColor = c.tertiary,
                    inactiveTrackColor = c.tertiary.copy(alpha = 0.2f),
                ),
                modifier = with(SwipeGuard) { Modifier.fillMaxWidth().blocksPageSwipe() },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = p.loop, onClick = { p.toggleLoop() }, label = { Text("Loop") })
            if (p.loop) {
                // Ganze Takte ab dem Start (4/4), wenn das Tempo bekannt ist
                if (bpm > 0) listOf(1, 2, 4, 8).forEach { bars ->
                    val ms = (bars * 4 * 60_000 / bpm).toLong()
                    if (ms >= LoopPlayer.MIN_LOOP_MS && p.loopStart + ms <= p.loopTotal) {
                        AssistChip(
                            onClick = { p.setLoop(p.loopStart, p.loopStart + ms, restart = true) },
                            label = { Text(if (bars == 1) "1 Takt" else "$bars Takte") },
                        )
                    }
                }
                if (p.loopStart > 0 || p.loopEnd < p.loopTotal) {
                    AssistChip(onClick = { p.loopAll() }, label = { Text("Alles") })
                }
            }
        }
        if (p.loop) {
            LoopEdge("Start", p.loopStart, { p.nudgeStart(-1) }, { p.nudgeStart(1) }) { p.startHere() }
            LoopEdge("Ende", p.loopEnd, { p.nudgeEnd(-1) }, { p.nudgeEnd(1) }) { p.endHere() }
            // Einrasten nur, wenn man es will (gewünscht 22.12.2026) – noch mal antippen = aus
            if (bpm > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Einrasten:", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    listOf(LoopRaster.BAR to "Takte", LoopRaster.BEAT to "Schläge").forEach { (n, label) ->
                        FilterChip(
                            selected = beats == n,
                            onClick = { LoopGrid.set(folds, if (beats == n) 0 else n) },
                            label = { Text(label) },
                        )
                    }
                }
            }
            if (beats > 0 && onDownbeat != null) {
                val one = downbeat ?: 0
                LoopEdge("Eins", shownOne(one, bpm), { onDownbeat(one - ONE_STEP_MS) }, { onDownbeat(one + ONE_STEP_MS) }) {
                    onDownbeat(p.livePosition())
                }
                if (downbeat == null) {
                    Text(
                        "Tipp beim Hören auf „Eins hier“, wenn ein Takt beginnt. Das gilt dann für die ganze Band.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Kleiner Schritt, um die „Eins“ nachzustellen */
internal const val ONE_STEP_MS = 10L

/** Liegt die „Eins“ vor dem Anfang (Spur mit Versatz), die erste danach anzeigen */
internal fun shownOne(ms: Long, bpm: Double): Long {
    val bar = LoopRaster(bpm, LoopRaster.BAR).stepMs
    return if (ms >= 0) ms else (ms + kotlin.math.ceil(-ms / bar) * bar).toLong()
}

/** Gewähltes Raster: 0 = aus, sonst Schläge je Schritt. Gilt für jeden Loop und bleibt gemerkt. */
private object LoopGrid {
    private var chosen by mutableStateOf<Int?>(null)

    fun beats(folds: Folds): Int = chosen ?: when {
        folds.get("loop.raster.takte") == true -> LoopRaster.BAR
        folds.get("loop.raster.schlaege") == true -> LoopRaster.BEAT
        else -> 0
    }

    fun set(folds: Folds, beats: Int) {
        chosen = beats
        folds.set("loop.raster.takte", beats == LoopRaster.BAR)
        folds.set("loop.raster.schlaege", beats == LoopRaster.BEAT)
    }
}

@Composable
internal fun LoopEdge(name: String, ms: Long, onLess: () -> Unit, onMore: () -> Unit, onHere: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AssistChip(onClick = onHere, label = { Text("$name hier") })
        IconButton(onClick = onLess) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(
            exact(ms),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = c.tertiary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onMore) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}
