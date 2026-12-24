package io.github.fabiannxt.bandplan.data

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/**
 * Raster für den Loop (gewünscht 22.12.2026): Start und Ende rasten auf ganze Takte ([beats] = 4)
 * oder einzelne Schläge ([beats] = 1) ein. [downbeat] = Stelle der ersten „Eins“ in ms, denn viele
 * Aufnahmen beginnen mit Stille; darf auch negativ sein (Spur mit Versatz).
 */
data class LoopRaster(val bpm: Double, val beats: Int, val downbeat: Long = 0) {
    /** Abstand der Rasterlinien in ms */
    val stepMs: Double get() = beats * 60_000.0 / bpm

    /**
     * Nächste Rasterlinien zu [start] und [end], mindestens [minMs] auseinander und innerhalb von
     * 0..[total]. null = passt nicht in die Aufnahme. Der Start liegt auf vollen 10 ms (so springt
     * der Abspieler), die Länge ist genau ein Vielfaches des Rasters – sonst liefe der Loop aus dem Takt.
     */
    fun snap(start: Long, end: Long, total: Long, minMs: Long): Pair<Long, Long>? {
        val n = ceil(minMs / stepMs - EPS).toLong().coerceAtLeast(1)
        val first = ceil(-downbeat / stepMs - EPS).toLong()
        val last = floor((total - downbeat) / stepMs + EPS).toLong()
        if (last - first < n) return null
        val a = line(start).coerceIn(first, last - n)
        val b = line(end).coerceIn(a + n, last)
        val s = (round((downbeat + a * stepMs) / 10) * 10).toLong().coerceAtLeast(0)
        return s to minOf(s + round((b - a) * stepMs).toLong(), total)
    }

    /** Nächste Rasterlinie zu [ms] */
    fun nearest(ms: Long): Long = round(downbeat + line(ms) * stepMs).toLong()

    private fun line(ms: Long) = round((ms - downbeat) / stepMs).toLong()

    companion object {
        const val BAR = 4
        const val BEAT = 1
        private const val EPS = 1e-6
    }
}
