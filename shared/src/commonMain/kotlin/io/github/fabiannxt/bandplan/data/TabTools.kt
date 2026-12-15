package io.github.fabiannxt.bandplan.data

/**
 * Werkzeuge für Tabs: Eingabe über das Griffbrett (Töne anhängen, Spalten automatisch
 * ausrichten) und Entwürfe aus Akkorden (Griffe für die Rhythmus-Gitarre, Grundtöne für den Bass).
 *
 * Tabs bleiben normaler Text („e|--3--|“), damit man sie weiterhin frei bearbeiten kann.
 * Zeilen-Reihenfolge wie üblich: höchste Saite oben.
 */
object TabTools {
    /** Saiten von oben nach unten (wie im Tab) */
    fun strings(instrument: String) =
        if (instrument == "bass") listOf("G", "D", "A", "E") else listOf("e", "B", "G", "D", "A", "E")

    /** Tonhöhe der leeren Saiten (0 = C), von oben nach unten */
    private fun openNotes(instrument: String) =
        if (instrument == "bass") listOf(7, 2, 9, 4) else listOf(4, 11, 7, 2, 9, 4)

    /** Zeichen, die direkt an einen Ton anschließen (Hammer-on, Pull-off, Slide, Bending, Vibrato) */
    const val TECHNIQUES = "hp/\\b~"

    // ───────── Griffbrett-Eingabe ─────────

    /** Zeilen-Nummern des letzten vollständigen Blocks (eine Zeile je Saite) oder null. */
    private fun lastBlock(lines: List<String>, n: Int): List<Int>? {
        val stringLines = lines.indices.filter { isStringLine(lines[it]) }
        if (stringLines.size < n) return null
        val block = stringLines.takeLast(n)
        // Die Zeilen müssen direkt untereinander stehen
        return if (block.last() - block.first() == n - 1) block else null
    }

    private fun isStringLine(line: String): Boolean {
        val bar = line.indexOf('|')
        return bar in 1..2 && line.substring(0, bar).all { it.isLetter() }
    }

    /** Text mit einem leeren Block am Ende (falls noch keiner passt). */
    fun ensureBlock(text: String, instrument: String): String {
        val n = strings(instrument).size
        if (lastBlock(text.lines(), n) != null) return text
        val empty = strings(instrument).joinToString("\n") { "$it|----------------|" }
        return if (text.isBlank()) empty else text.trimEnd() + "\n\n" + empty
    }

    /** Spalte (im Bereich nach „e|“), an der der nächste Ton landet. */
    fun cursor(text: String, instrument: String): Int {
        val lines = text.lines()
        val block = lastBlock(lines, strings(instrument).size) ?: return 1
        var end = -1
        var lastChar = '-'
        for (i in block) {
            val body = body(lines[i])
            for (c in body.indices.reversed()) {
                if (body[c] != '-') {
                    if (c > end) { end = c; lastChar = body[c] }
                    break
                }
            }
        }
        if (end < 0) return 1
        return end + if (lastChar in TECHNIQUES) 1 else 2
    }

    /** Inhalt einer Saiten-Zeile ohne Kopf („e|“) und ohne abschließenden Strich „|“. */
    private fun body(line: String): String {
        val b = line.substring(line.indexOf('|') + 1)
        return if (b.endsWith("|")) b.dropLast(1) else b
    }

    /**
     * Schreibt [tokens] (Saite → Zeichen, Saite 0 = oben) ab Spalte [col] in den letzten Block.
     * Reicht der Platz nicht, werden alle Saiten mit Strichen verlängert.
     */
    fun write(text: String, instrument: String, col: Int, tokens: Map<Int, String>): String {
        val t = ensureBlock(text, instrument)
        val lines = t.lines().toMutableList()
        val block = lastBlock(lines, strings(instrument).size) ?: return t
        val width = (tokens.values.maxOfOrNull { it.length } ?: 1)
        val need = col + width + 1
        block.forEachIndexed { stringIdx, li ->
            val line = lines[li]
            val head = line.substring(0, line.indexOf('|') + 1)
            val closed = line.endsWith("|") && line.length > head.length
            val body = StringBuilder(body(line))
            while (body.length < need) body.append('-')
            tokens[stringIdx]?.let { tok -> body.setRange(col, col + tok.length, tok) }
            lines[li] = head + body + if (closed) "|" else ""
        }
        return lines.joinToString("\n")
    }

    /** Taktstrich über alle Saiten an Spalte [col]. */
    fun bar(text: String, instrument: String, col: Int): String =
        write(text, instrument, col, strings(instrument).indices.associateWith { "|" })

    // ───────── Entwürfe aus Akkorden ─────────

    /** Offene Griffe (tiefe E → hohe e, -1 = nicht anschlagen) für gängige Akkorde. */
    private val OPEN = mapOf(
        "C" to listOf(-1, 3, 2, 0, 1, 0), "D" to listOf(-1, -1, 0, 2, 3, 2), "E" to listOf(0, 2, 2, 1, 0, 0),
        "F" to listOf(1, 3, 3, 2, 1, 1), "G" to listOf(3, 2, 0, 0, 0, 3), "A" to listOf(-1, 0, 2, 2, 2, 0),
        "Am" to listOf(-1, 0, 2, 2, 1, 0), "Dm" to listOf(-1, -1, 0, 2, 3, 1), "Em" to listOf(0, 2, 2, 0, 0, 0),
        "Bm" to listOf(-1, 2, 4, 4, 3, 2),
        "C7" to listOf(-1, 3, 2, 3, 1, 0), "D7" to listOf(-1, -1, 0, 2, 1, 2), "E7" to listOf(0, 2, 0, 1, 0, 0),
        "G7" to listOf(3, 2, 0, 0, 0, 1), "A7" to listOf(-1, 0, 2, 0, 2, 0), "B7" to listOf(-1, 2, 1, 2, 0, 2),
        "Cmaj7" to listOf(-1, 3, 2, 0, 0, 0), "Dmaj7" to listOf(-1, -1, 0, 2, 2, 2), "Emaj7" to listOf(0, 2, 1, 1, 0, 0),
        "Fmaj7" to listOf(-1, -1, 3, 2, 1, 0), "Gmaj7" to listOf(3, 2, 0, 0, 0, 2), "Amaj7" to listOf(-1, 0, 2, 1, 2, 0),
        "Am7" to listOf(-1, 0, 2, 0, 1, 0), "Dm7" to listOf(-1, -1, 0, 2, 1, 1), "Em7" to listOf(0, 2, 2, 0, 3, 0),
        "Asus2" to listOf(-1, 0, 2, 2, 0, 0), "Asus4" to listOf(-1, 0, 2, 2, 3, 0), "Dsus2" to listOf(-1, -1, 0, 2, 3, 0),
        "Dsus4" to listOf(-1, -1, 0, 2, 3, 3), "Esus4" to listOf(0, 2, 2, 2, 0, 0), "Cadd9" to listOf(-1, 3, 2, 0, 3, 0),
    )

    /** Barré-Griffe relativ zum Grundton-Bund: E-Form (Grundton auf tiefer E) und A-Form (auf A). */
    private val E_SHAPE = mapOf(
        "" to listOf(0, 2, 2, 1, 0, 0), "m" to listOf(0, 2, 2, 0, 0, 0), "7" to listOf(0, 2, 0, 1, 0, 0),
        "maj7" to listOf(0, 2, 1, 1, 0, 0), "m7" to listOf(0, 2, 0, 0, 0, 0), "sus4" to listOf(0, 2, 2, 2, 0, 0),
    )
    private val A_SHAPE = mapOf(
        "" to listOf(-1, 0, 2, 2, 2, 0), "m" to listOf(-1, 0, 2, 2, 1, 0), "7" to listOf(-1, 0, 2, 0, 2, 0),
        "maj7" to listOf(-1, 0, 2, 1, 2, 0), "m7" to listOf(-1, 0, 2, 0, 1, 0), "sus2" to listOf(-1, 0, 2, 2, 0, 0),
        "sus4" to listOf(-1, 0, 2, 2, 3, 0), "add9" to listOf(-1, 0, 2, 4, 2, 0), "6" to listOf(-1, 0, 2, 2, 2, 2),
        "9" to listOf(-1, 0, 2, 4, 2, 3), "dim" to listOf(-1, 0, 1, 2, 1, -1),
        "aug" to listOf(-1, 0, 3, 2, 2, 1),
    )

    /**
     * Griff für einen Akkord als Bundzahlen (tiefe E → hohe e, -1 = nicht anschlagen).
     * [open]: offene Griffe bevorzugen, sonst Barré.
     */
    fun voicing(chord: String, open: Boolean): List<Int>? {
        val (root, quality, _) = Transpose.parse(chord) ?: return null
        val name = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")[root] + quality
        if (open) OPEN[name]?.let { return it }
        // Unbekannte Arten auf die nächstliegende einfache Form zurückführen
        val q = when {
            quality in A_SHAPE || quality in E_SHAPE -> quality
            quality.startsWith("m") && "7" in quality -> "m7"
            quality.startsWith("m") -> "m"
            "maj" in quality -> "maj7"
            "7" in quality -> "7"
            else -> ""
        }
        val eFret = ((root - 4) % 12 + 12) % 12
        val aFret = ((root - 9) % 12 + 12) % 12
        val useE = q in E_SHAPE && (q !in A_SHAPE || eFret <= aFret)
        val shape = if (useE) E_SHAPE.getValue(q) else A_SHAPE[q] ?: A_SHAPE.getValue("")
        val base = if (useE) eFret else aFret
        return shape.map { if (it < 0) -1 else it + base }
    }

    /** Bass: Saite (0 = G oben) und Bund des Grundtons (bzw. Basstons bei „C/E“), tief gespielt. */
    fun bassNote(chord: String): Pair<Int, Int>? {
        val (root, _, bass) = Transpose.parse(chord) ?: return null
        val n = bass ?: root
        val onE = ((n - 4) % 12 + 12) % 12
        return if (onE <= 7) 3 to onE else 2 to ((n - 9) % 12 + 12) % 12
    }

    /**
     * Tab-Entwurf aus Akkord-Progressionen. [style]: Gitarre "open"/"barre", Bass "root"/"octave".
     * Jede Progression wird einmal ausgeschrieben; Wiederholungen stehen als „×n“ darüber.
     */
    /** Pfeile für die Anzeige: „↓ · ↓↑ · ↑↓↑“ */
    fun strumText(pattern: String) = pattern.map {
        when (it) { 'D' -> "↓"; 'U' -> "↑"; 'x' -> "✕"; else -> "·" }
    }.joinToString(" ")

    fun fromChords(parts: List<SheetPart>, instrument: String, style: String): String {
        val names = strings(instrument)
        val blocks = parts.filter { it.bars.isNotEmpty() }.map { p ->
            val rows = List(names.size) { StringBuilder("-") }
            // Zeile mit Anschlagpfeilen über dem Tab (nur bei Anschlagmuster)
            val arrows = StringBuilder(" ")
            val strum = p.strum.filter { it in "DU-x" }.takeIf { it.isNotEmpty() && instrument != "bass" }
            // Eine Spalte anhängen: Töne (Saite → Zeichen), danach [gap] Striche
            fun column(tokens: Map<Int, String>, gap: Int, arrow: Char = ' ') {
                val width = tokens.values.maxOfOrNull { it.length } ?: 1
                rows.forEachIndexed { i, r ->
                    val t = tokens[i]
                    r.append(t ?: "").append("-".repeat(width - (t?.length ?: 0)))
                    r.append("-".repeat(gap.coerceAtLeast(1)))
                }
                arrows.append(arrow).append(" ".repeat(width - 1 + gap.coerceAtLeast(1)))
            }
            p.bars.forEach { chords ->
                if (strum != null && chords.isNotEmpty()) {
                    // Je Schlag eine Spalte; mehrere Akkorde teilen sich das Muster
                    strum.forEachIndexed { step, c ->
                        val chord = chords[(step * chords.size / strum.length).coerceAtMost(chords.lastIndex)]
                        val shape = voicing(chord, style == "open")
                            ?.reversed()?.mapIndexedNotNull { i, f -> if (f < 0) null else i to f.toString() }?.toMap().orEmpty()
                        when (c) {
                            'D' -> column(shape, 1, '↓')
                            'U' -> column(shape, 1, '↑')
                            'x' -> column(names.indices.associateWith { "x" }, 1, '✕')
                            else -> column(emptyMap(), 1, ' ')
                        }
                    }
                } else if (chords.isEmpty()) {
                    rows.forEach { it.append("-".repeat(8)) }
                    arrows.append(" ".repeat(8))
                } else {
                    val slot = (8 / chords.size).coerceAtLeast(2)
                    chords.forEach { chord ->
                        if (instrument == "bass") {
                            val (s, f) = bassNote(chord) ?: return@forEach column(emptyMap(), slot - 1)
                            if (style == "octave" && slot >= 4) {
                                column(mapOf(s to f.toString()), slot / 2 - f.toString().length)
                                column(mapOf(s - 2 to (f + 2).toString()), slot - slot / 2 - (f + 2).toString().length)
                            } else {
                                column(mapOf(s to f.toString()), slot - f.toString().length)
                            }
                        } else {
                            val v = voicing(chord, style == "open")
                            // Griff ist tiefe E → hohe e, im Tab steht hohe e oben
                            val tokens = v?.reversed()?.mapIndexedNotNull { i, f -> if (f < 0) null else i to f.toString() }?.toMap()
                                .orEmpty()
                            column(tokens, slot - (tokens.values.maxOfOrNull { it.length } ?: 1))
                        }
                    }
                }
                rows.forEach { it.append('|') }
                arrows.append(' ')
            }
            val text = names.indices.joinToString("\n") { i -> names[i] + "|" + rows[i] }
            (if (p.repeat > 1) "×${p.repeat}\n" else "") +
                (if (strum != null) "  " + arrows.toString().trimEnd() + "\n" else "") + text
        }
        return blocks.joinToString("\n\n")
    }

    // ───────── Zeilenumbruch für die Ansicht ─────────

    /**
     * Bricht Tabs so um, dass keine Zeile breiter als [maxChars] Zeichen ist.
     * Geschnitten wird bevorzugt hinter einem Taktstrich, sonst an einer Stelle, an der auf
     * allen Saiten nur Striche stehen – nie mitten in einer Bundzahl. Jeder Abschnitt bekommt
     * wieder die Saitennamen; eine Pfeilzeile darüber wird mitgeschnitten.
     */
    fun wrapTab(text: String, maxChars: Int): String {
        if (maxChars < 8) return text
        val lines = text.lines()
        val out = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            // Block = aufeinanderfolgende Saiten-Zeilen, evtl. mit Pfeilzeile davor
            if (!isStringLine(lines[i])) {
                val arrowsAhead = i + 1 < lines.size && isStringLine(lines[i + 1]) && lines[i].isNotBlank() &&
                    lines[i].none { it == '|' } && lines[i].any { it in "↓↑✕" }
                if (!arrowsAhead) { out += lines[i]; i++; continue }
            }
            val arrow = if (!isStringLine(lines[i])) lines[i++] else null
            val block = mutableListOf<String>()
            while (i < lines.size && isStringLine(lines[i])) block += lines[i++]
            out += wrapBlock(arrow, block, maxChars)
        }
        return out.joinToString("\n")
    }

    private fun wrapBlock(arrow: String?, block: List<String>, maxChars: Int): List<String> {
        val heads = block.map { it.substring(0, it.indexOf('|') + 1) }
        val headLen = heads.maxOf { it.length }
        val bodies = block.map { it.substring(it.indexOf('|') + 1) }
        val len = bodies.maxOf { it.length }
        if (headLen + len <= maxChars) return listOfNotNull(arrow) + block
        val padded = bodies.map { it.padEnd(len, '-') }
        val arrowBody = arrow?.drop(headLen)?.padEnd(len, ' ')
        val avail = maxChars - headLen
        fun allAt(c: Int, chars: String) = padded.all { it[c] in chars }
        val result = mutableListOf<String>()
        var start = 0
        while (start < len) {
            var end = (start + avail).coerceAtMost(len)
            if (end < len) {
                // Hinter dem letzten Taktstrich im Bereich schneiden …
                val barCut = (end - 1 downTo start + avail / 3).firstOrNull { allAt(it, "|") }?.plus(1)
                // … sonst an einer Spalte, an der überall nur Striche stehen
                val dashCut = (end - 1 downTo start + 1).firstOrNull { allAt(it, "-") && allAt(it - 1, "-|") }
                end = barCut ?: dashCut ?: end
            }
            if (result.isNotEmpty()) result += ""
            arrowBody?.let { result += " ".repeat(headLen) + it.substring(start, end).trimEnd() }
            padded.forEachIndexed { k, b ->
                var piece = b.substring(start, end)
                // Neuer Abschnitt beginnt nicht mit einem doppelten Strich
                if (start > 0 && piece.startsWith("|")) piece = piece.drop(1).ifEmpty { "-" }
                result += heads[k].padEnd(headLen) + piece
            }
            start = end
        }
        return result
    }

    /** Akkord-Takte auf Zeilen verteilen (nie mitten im Takt umbrechen). */
    fun wrapBars(bars: List<String>, suffix: String, maxChars: Int): List<String> {
        val lines = mutableListOf<String>()
        var line = StringBuilder("|")
        bars.forEach { b ->
            val piece = "  $b  |"
            if (line.length > 1 && line.length + piece.length > maxChars) {
                lines += line.toString()
                line = StringBuilder("|")
            }
            line.append(piece)
        }
        if (suffix.isNotEmpty() && line.length + suffix.length > maxChars && line.length > 1) {
            lines += line.toString()
            line = StringBuilder()
        }
        lines += (line.toString() + suffix).trim()
        return lines
    }

    /**
     * Wiederholungen ausschreiben: Eine Zeile „×n“ gilt für alles bis zur nächsten „×“-Zeile;
     * dieser Block wird n-mal hintereinander gezeigt (mit Leerzeile dazwischen).
     */
    fun expandRepeats(text: String): String {
        val marker = Regex("""^\s*×(\d+)\s*$""")
        val out = mutableListOf<String>()
        var times = 1
        var block = mutableListOf<String>()
        fun flush() {
            val body = block.dropLastWhile { it.isBlank() }.dropWhile { it.isBlank() }
            if (body.isNotEmpty()) {
                repeat(times) { n ->
                    if (n > 0 || out.isNotEmpty()) out += ""
                    out += body
                }
            }
            block = mutableListOf()
        }
        text.lines().forEach { line ->
            val m = marker.matchEntire(line)
            if (m != null) {
                flush()
                times = m.groupValues[1].toInt().coerceIn(1, 32)
            } else {
                block += line
            }
        }
        flush()
        return out.joinToString("\n")
    }
}
