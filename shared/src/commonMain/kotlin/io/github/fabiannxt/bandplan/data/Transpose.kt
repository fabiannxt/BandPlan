package io.github.fabiannxt.bandplan.data

/**
 * Transponieren in Halbtonschritten – nur für die Anzeige, gespeichert bleibt das Original.
 */
object Transpose {
    private val NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val INDEX = mapOf(
        "C" to 0, "B#" to 0, "C#" to 1, "Db" to 1, "D" to 2, "D#" to 3, "Eb" to 3, "E" to 4, "Fb" to 4,
        "E#" to 5, "F" to 5, "F#" to 6, "Gb" to 6, "G" to 7, "G#" to 8, "Ab" to 8, "A" to 9,
        "A#" to 10, "Bb" to 10, "B" to 11, "Cb" to 11, "H" to 11,
    )
    private val NOTE = Regex("^([A-H])([#b]?)")

    private fun note(n: String, steps: Int): String? {
        val m = NOTE.find(n) ?: return null
        val idx = INDEX[m.value] ?: return null
        return NAMES[((idx + steps) % 12 + 12) % 12] + n.substring(m.value.length)
    }

    /** Grundton (0 = C … 11 = B), Art (z. B. "m7") und Basston eines Akkords; null = unbekannt. */
    fun parse(chord: String): Triple<Int, String, Int?>? {
        val slash = chord.indexOf('/')
        val main = if (slash >= 0) chord.substring(0, slash) else chord
        val m = NOTE.find(main) ?: return null
        val root = INDEX[m.value] ?: return null
        val bass = if (slash >= 0) NOTE.find(chord.substring(slash + 1))?.value?.let { INDEX[it] } else null
        return Triple(root, main.substring(m.value.length), bass)
    }

    /** „Am7/G“ um [steps] Halbtöne: Grundton und Basston werden verschoben, die Art bleibt. */
    fun chord(chord: String, steps: Int): String {
        if (steps % 12 == 0) return chord
        val slash = chord.indexOf('/')
        val main = if (slash >= 0) chord.substring(0, slash) else chord
        val bass = if (slash >= 0) chord.substring(slash + 1) else null
        val t = note(main, steps) ?: return chord
        return if (bass != null) t + "/" + (note(bass, steps) ?: bass) else t
    }

    /**
     * Tabs: Bundzahlen auf Saiten-Zeilen (beginnen mit „e|“, „A|“ …) um [steps] verschieben.
     * Unter Bund 0 geht es eine Oktave höher (+12). Wird eine Zahl länger oder kürzer, gleicht
     * ein folgender bzw. zusätzlicher Strich das aus, damit die Spalten untereinander bleiben.
     */
    fun tab(text: String, steps: Int): String {
        if (steps == 0) return text
        return text.lines().joinToString("\n") { line ->
            val bar = line.indexOf('|')
            if (bar !in 1..3) return@joinToString line
            val head = line.substring(0, bar + 1)
            val body = line.substring(bar + 1)
            val out = StringBuilder()
            var i = 0
            while (i < body.length) {
                val c = body[i]
                if (!c.isDigit()) { out.append(c); i++; continue }
                var j = i
                while (j < body.length && body[j].isDigit()) j++
                val old = body.substring(i, j)
                var fret = old.toInt() + steps
                while (fret < 0) fret += 12
                val new = fret.toString()
                out.append(new)
                when {
                    new.length > old.length && j < body.length && body[j] == '-' -> j++ // Strich schlucken
                    new.length < old.length -> repeat(old.length - new.length) { out.append('-') }
                }
                i = j
            }
            head + out
        }
    }

    /** „Original“, „+2“, „−1“ */
    fun label(steps: Int) = when {
        steps == 0 -> "Original"
        steps > 0 -> "+$steps"
        else -> "−${-steps}"
    }
}
