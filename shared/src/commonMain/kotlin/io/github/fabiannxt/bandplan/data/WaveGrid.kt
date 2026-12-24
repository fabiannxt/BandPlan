package io.github.fabiannxt.bandplan.data

/**
 * Rechnen für die Wellenform der Songideen (gewünscht 24.12.2026): Anschläge finden und eine Spur so
 * verschieben, dass ein Anschlag genau auf einer Gitterlinie liegt.
 */
object WaveGrid {
    /** Ein Wert der Wellenform steht für so viele ms */
    const val STEP_MS = 5

    /** Anschläge (Werte-Nummern): Stellen, an denen es nach etwas Ruhe plötzlich laut wird. [wave] in Wurzel-Skala. */
    fun onsets(wave: FloatArray): List<Int> {
        val loud = (wave.maxOrNull() ?: 0f) * 0.4f
        if (loud < 0.04f) return emptyList()
        val out = ArrayList<Int>()
        for (i in wave.indices) {
            if (wave[i] < loud) continue
            if (out.isNotEmpty() && i - out.last() < GAP) continue
            // Vergleich mit 20–50 ms vorher, damit auch weichere Anschläge zählen
            var before = 0f
            for (k in maxOf(0, i - 10)..(i - 4)) before = maxOf(before, wave[k])
            if (wave[i] >= before * 1.4f) out += i
        }
        return out
    }

    /** Der Anschlag, der [ms] am nächsten liegt (ms ab Anfang der Aufnahme); null = keiner in der Nähe. */
    fun nearestOnset(onsets: List<Int>, ms: Long): Long? =
        onsets.map { it.toLong() * STEP_MS }.minByOrNull { kotlin.math.abs(it - ms) }?.takeIf { kotlin.math.abs(it - ms) <= NEAR_MS }

    /** Versatz, mit dem der Anschlag [onsetMs] auf der nächsten Linie von [raster] liegt. */
    fun snap(onsetMs: Long, offset: Long, raster: LoopRaster): Long = raster.nearest(onsetMs + offset) - onsetMs

    /** Erlaubter Versatz: begrenzt, und von der Aufnahme bleibt immer etwas übrig. */
    fun limit(offset: Long, lengthMs: Long): Long =
        offset.coerceIn(maxOf(-Demos.MAX_MOVE_MS, minOf(0, 500 - lengthMs)), Demos.MAX_MOVE_MS)

    /** Mindestabstand zweier Anschläge: 60 ms */
    private const val GAP = 60 / STEP_MS
    private const val NEAR_MS = 2_000L
}
