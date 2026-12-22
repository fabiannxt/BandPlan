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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Loop für Mischpult und einzelne Aufnahmen: Stelle merken, genau setzen, an den Abspieler geben. */
internal abstract class LoopPlayer {
    /** Loop an? Dann läuft [loopStart]–[loopEnd] (ms) ohne Pause im Kreis. */
    var loop by mutableStateOf(false)
        private set
    var loopStart by mutableStateOf(0L)
        private set
    var loopEnd by mutableStateOf(0L)
        private set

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
            setLoop(if (chosen) loopStart else 0, if (chosen) loopEnd else total)
        }
    }

    /** Nur anzeigen (während man am Regler zieht); [setLoop] übernimmt. */
    fun showLoop(start: Long, end: Long) {
        if (!canLoop) return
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

    fun nudgeStart(ms: Long) = setLoop(minOf(loopStart + ms, loopEnd - MIN_LOOP_MS), loopEnd, restart = true)
    fun nudgeEnd(ms: Long) = setLoop(loopStart, loopEnd + ms, restart = true)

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
 * Leisten unterscheidet. [bpm]: zusätzlich ganze Takte als Länge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LoopControls(p: LoopPlayer, bpm: Int) {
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
                    val ms = bars * 4 * 60_000L / bpm
                    if (ms >= LoopPlayer.MIN_LOOP_MS && p.loopStart + ms <= p.loopTotal) {
                        AssistChip(
                            onClick = { p.setLoop(p.loopStart, p.loopStart + ms, restart = true) },
                            label = { Text(if (bars == 1) "1 Takt" else "$bars Takte") },
                        )
                    }
                }
                if (p.loopStart > 0 || p.loopEnd < p.loopTotal) {
                    AssistChip(onClick = { p.setLoop(0, p.loopTotal) }, label = { Text("Alles") })
                }
            }
        }
        if (p.loop) {
            LoopEdge("Start", p.loopStart, { p.nudgeStart(-LoopPlayer.STEP_MS) }, { p.nudgeStart(LoopPlayer.STEP_MS) }) { p.startHere() }
            LoopEdge("Ende", p.loopEnd, { p.nudgeEnd(-LoopPlayer.STEP_MS) }, { p.nudgeEnd(LoopPlayer.STEP_MS) }) { p.endHere() }
        }
    }
}

@Composable
private fun LoopEdge(name: String, ms: Long, onLess: () -> Unit, onMore: () -> Unit, onHere: () -> Unit) {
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
