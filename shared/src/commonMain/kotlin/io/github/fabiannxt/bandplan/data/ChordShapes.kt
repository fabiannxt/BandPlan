package io.github.fabiannxt.bandplan.data

/**
 * Griffbilder für Gitarre (Standardstimmung E A D G H E): zu einem Akkord werden mehrere
 * spielbare Griffe berechnet – offene Griffe, Barré-Griffe und Griffe weiter oben am Hals –,
 * die einfachsten zuerst. Keine feste Tabelle: funktioniert für jeden Grundton und viele Arten.
 */
object ChordShapes {
    /** Leere Saiten von tief nach hoch, als Halbton (0 = C) */
    private val TUNING = intArrayOf(4, 9, 2, 7, 11, 4)

    /** Ein Griff: Bund je Saite (tief → hoch), -1 = nicht anschlagen, 0 = leer. */
    data class Shape(val frets: List<Int>) {
        private val fretted get() = frets.filter { it > 0 }
        /** Erster Bund, der im Bild oben steht (1 = Sattel sichtbar) */
        val startFret: Int get() = if ((fretted.maxOrNull() ?: 0) <= 4) 1 else fretted.min()
        /** Barré-Bund (ein Finger über mehrere Saiten) oder null */
        val barre: Int?
            get() {
                val min = fretted.minOrNull() ?: return null
                return if (fretted.size > 4 && frets.count { it == min } >= 2) min else null
            }
    }

    /** Töne der Akkordart als Abstände zum Grundton; null = unbekannte Art. */
    fun intervals(type: String): List<Int>? = when (type.trim()) {
        "", "maj", "M" -> listOf(0, 4, 7)
        "m", "min", "-" -> listOf(0, 3, 7)
        "7" -> listOf(0, 4, 7, 10)
        "maj7", "M7", "Δ", "Δ7", "j7" -> listOf(0, 4, 7, 11)
        "m7", "min7", "-7" -> listOf(0, 3, 7, 10)
        "mmaj7", "m(maj7)", "mM7" -> listOf(0, 3, 7, 11)
        "6" -> listOf(0, 4, 7, 9)
        "m6" -> listOf(0, 3, 7, 9)
        "sus2" -> listOf(0, 2, 7)
        "sus4", "sus" -> listOf(0, 5, 7)
        "7sus4", "7sus" -> listOf(0, 5, 7, 10)
        "dim", "°" -> listOf(0, 3, 6)
        "dim7", "°7" -> listOf(0, 3, 6, 9)
        "m7b5", "ø", "ø7" -> listOf(0, 3, 6, 10)
        "aug", "+" -> listOf(0, 4, 8)
        "add9", "add2" -> listOf(0, 4, 7, 2)
        "madd9" -> listOf(0, 3, 7, 2)
        "9" -> listOf(0, 4, 7, 10, 2)
        "m9" -> listOf(0, 3, 7, 10, 2)
        "maj9" -> listOf(0, 4, 7, 11, 2)
        "5" -> listOf(0, 7)
        else -> null
    }

    /** Bis zu [max] Griffe für [chord] (z. B. „Am7“, „D/F#“), einfachste zuerst. */
    fun shapes(chord: String, max: Int = 8): List<Shape> {
        val (root, type, bass) = Transpose.parse(chord.trim()) ?: return emptyList()
        val iv = intervals(type) ?: return emptyList()
        val tones = iv.map { (root + it) % 12 }.toSet()
        // Bei vier und mehr Tönen darf die Quinte fehlen
        val required = if (iv.size >= 4) tones - (root + 7) % 12 else tones
        val bassNote = bass ?: root
        val allTones = tones + bassNote
        val minSounding = if (iv.size <= 2) 2 else 4

        val found = HashMap<List<Int>, Double>()
        for (base in 0..10) {
            val low = maxOf(1, base)
            val options = (0..5).map { s ->
                buildList {
                    add(-1)
                    if ((TUNING[s]) in allTones) add(0)
                    for (f in low..base + 3) if ((TUNING[s] + f) % 12 in allTones) add(f)
                }
            }
            val frets = IntArray(6)
            fun search(s: Int) {
                if (s == 6) {
                    score(frets.toList(), required, bassNote, minSounding)?.let { sc ->
                        val key = frets.toList()
                        if (sc < (found[key] ?: Double.MAX_VALUE)) found[key] = sc
                    }
                    return
                }
                for (f in options[s]) {
                    frets[s] = f
                    search(s + 1)
                }
            }
            search(0)
        }
        return found.entries.sortedBy { it.value }.map { Shape(it.key) }.take(max)
    }

    /** Bewertung eines Griffs (kleiner = einfacher); null = nicht spielbar oder falsch. */
    private fun score(frets: List<Int>, required: Set<Int>, bassNote: Int, minSounding: Int): Double? {
        val sounding = frets.indices.filter { frets[it] >= 0 }
        if (sounding.size < minSounding) return null
        // Keine Lücken: nicht angeschlagene Saiten nur außen
        if (sounding.last() - sounding.first() + 1 != sounding.size) return null
        val notes = sounding.map { (TUNING[it] + frets[it]) % 12 }
        if (notes.first() != bassNote) return null
        if (!notes.containsAll(required)) return null
        val fretted = frets.filter { it > 0 }
        val minF = fretted.minOrNull() ?: 0
        val maxF = fretted.maxOrNull() ?: 0
        if (maxF - minF > 3) return null
        var barre = false
        if (fretted.size > 4) {
            // Mehr als vier Finger: nur mit Barré am tiefsten Bund
            val first = frets.indexOfFirst { it == minF }
            val covered = (first..5).map { frets[it] }
            if (covered.any { it <= 0 }) return null
            if (fretted.count { it > minF } > 3) return null
            barre = true
        }
        val open = frets.count { it == 0 }
        val muted = frets.count { it < 0 }
        // Leere Saiten zwischen gegriffenen, wenn weit gegriffen wird: unbequem
        val innerOpen = (sounding.first() + 1..5).count { i -> frets[i] == 0 && (0 until i).any { frets[it] > 0 } }
        return minF * 1.0 + (maxF - minF) * 1.5 + muted * 2.0 +
            (if (maxF <= 4) -open * 0.5 else open * 1.5) +
            (if (maxF >= 4) innerOpen * 1.5 else 0.0) +
            (if (barre) 2.0 else 0.0)
    }
}
