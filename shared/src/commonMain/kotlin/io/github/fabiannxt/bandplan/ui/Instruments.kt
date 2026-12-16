package io.github.fabiannxt.bandplan.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/*
 * Eigene, schlichte Symbole für Instrumente und den Demo-Bereich (24×24, wie Material-Symbole).
 * Selbst gezeichnet, da Android keine Symbole für Bass, Gitarre oder Schlagzeug mitbringt.
 */

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0 Z "

private fun rect(x1: Float, y1: Float, x2: Float, y2: Float) = "M$x1,$y1 H$x2 V$y2 H$x1 Z "

private class Shape(val d: String, val stroke: Float = 0f, val evenOdd: Boolean = false)

private fun icon(name: String, rotate: Float = 0f, vararg shapes: Shape): ImageVector {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    b.addGroup(rotate = rotate, pivotX = 12f, pivotY = 12f)
    for (s in shapes) {
        val nodes = PathParser().parsePathString(s.d).toNodes()
        if (s.stroke > 0) {
            b.addPath(nodes, stroke = SolidColor(Color.Black), strokeLineWidth = s.stroke, strokeLineCap = StrokeCap.Round)
        } else {
            b.addPath(
                nodes,
                fill = SolidColor(Color.Black),
                pathFillType = if (s.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            )
        }
    }
    b.clearGroup()
    return b.build()
}

object Instruments {
    /** Gitarre: Korpus mit Schallloch, Hals, Kopf – schräg gestellt. */
    val Guitar = icon(
        "Gitarre", 40f,
        Shape(circle(12f, 17.2f, 4.8f) + circle(12f, 11.8f, 3.4f) + circle(12f, 15.4f, 1.4f), evenOdd = true),
        Shape(rect(11.1f, 2.5f, 12.9f, 9f)),
        Shape(rect(10.4f, 0.8f, 13.6f, 3.2f)),
    )

    /** Bass: schmalerer Korpus, langer Hals. */
    val Bass = icon(
        "Bass", 40f,
        Shape(circle(12f, 19f, 3.8f) + circle(12f, 15f, 2.7f)),
        Shape(rect(11.25f, 1.8f, 12.75f, 13f)),
        Shape(rect(10.6f, 0.4f, 13.4f, 2.4f)),
        Shape(rect(10f, 18f, 14f, 18.8f)),
    )

    /** Schlagzeug: Trommel mit zwei gekreuzten Sticks. */
    val Drums = icon(
        "Schlagzeug", 0f,
        Shape("M4,12 a8,2.6 0 1,0 16,0 a8,2.6 0 1,0 -16,0 Z", stroke = 1.5f),
        Shape("M4,12 V18 a8,2.6 0 0,0 16,0 V12 a8,2.6 0 0,1 -16,0 Z"),
        Shape("M5,3 L13,10.5", stroke = 1.8f),
        Shape("M19,3 L11,10.5", stroke = 1.8f),
    )

    /** Gesang: Mikrofon mit Bügel und Fuß. */
    val Vocals = icon(
        "Gesang", 0f,
        Shape("M9,5 a3,3 0 0,1 6,0 V11 a3,3 0 0,1 -6,0 Z"),
        Shape("M6,11 a6,6 0 0,0 12,0", stroke = 1.8f),
        Shape("M12,17 V21 M8.5,21 H15.5", stroke = 1.8f),
    )

    /** Tasten: Keyboard. */
    val Keys = icon(
        "Keys", 0f,
        Shape(
            rect(2.5f, 6f, 21.5f, 18f) + rect(4f, 7.5f, 20f, 16.5f) +
                rect(6.5f, 7.5f, 8f, 13f) + rect(10f, 7.5f, 11.5f, 13f) +
                rect(12.5f, 7.5f, 14f, 13f) + rect(16f, 7.5f, 17.5f, 13f),
            evenOdd = true,
        ),
        Shape("M9,13 V16.5 M12,13 V16.5 M15,13 V16.5", stroke = 1f),
    )

    /** Bläser: Trompete. */
    val Horns = icon(
        "Bläser", 0f,
        Shape("M2.5,10.5 H14 L20,6 V18 L14,13.5 H2.5 Z"),
        Shape(rect(6f, 13.5f, 7.5f, 17f) + rect(9f, 13.5f, 10.5f, 17f)),
    )

    /** Gesamt: Pegel-Balken. */
    val Mix = icon(
        "Gesamt", 0f,
        Shape(
            rect(3f, 10f, 5f, 14f) + rect(7f, 6f, 9f, 18f) + rect(11f, 3f, 13f, 21f) +
                rect(15f, 7f, 17f, 17f) + rect(19f, 10f, 21f, 14f),
        ),
    )

    /** Sonstiges: Note. */
    val Note = icon(
        "Note", 0f,
        Shape(circle(8.5f, 17.5f, 3.2f)),
        Shape(rect(10.2f, 3f, 11.7f, 17.5f)),
        Shape("M11.7,3 C14,4 17,4.5 18,7.5 C16.5,6.5 14,6.5 11.7,7 Z"),
    )

    val Pause = icon("Pause", 0f, Shape(rect(6f, 5f, 10f, 19f) + rect(14f, 5f, 18f, 19f)))

    /** Griff zum Ziehen: drei Striche. */
    val Grip = icon("Verschieben", 0f, Shape("M5,8 H19 M5,12 H19 M5,16 H19", stroke = 2f))

    /** Aufnehmen: Mikrofon. */
    val Record = icon(
        "Aufnehmen", 0f,
        Shape("M9,5.5 A3,3 0 0 1 15,5.5 V11 A3,3 0 0 1 9,11 Z", stroke = 1.9f),
        Shape("M5.5,10.5 A6.5,6.5 0 0 0 18.5,10.5 M12,17 V21 M8.5,21 H15.5", stroke = 1.9f),
    )

    /** Kommentar: Sprechblase. */
    val Comment = icon(
        "Kommentar", 0f,
        Shape("M4,5 H20 V16 H10 L6,20 V16 H4 Z", stroke = 1.8f),
    )

    /** Notizen: Block mit Zeilen und Haken. */
    val Notes = icon(
        "Notizen", 0f,
        Shape("M6,3 H18 A1.5,1.5 0 0 1 19.5,4.5 V19.5 A1.5,1.5 0 0 1 18,21 H6 A1.5,1.5 0 0 1 4.5,19.5 V4.5 A1.5,1.5 0 0 1 6,3 Z", stroke = 1.8f),
        Shape("M8,8 L9.3,9.3 L11.5,7 M13.5,8.2 H16.5 M8,12.5 H16.5 M8,16.5 H14", stroke = 1.8f),
    )

    /** Verlauf: Uhr. */
    val History = icon(
        "Verlauf", 0f,
        Shape(circle(12f, 12f, 8.5f), stroke = 1.8f),
        Shape("M12,7 V12 L15.5,14", stroke = 1.8f),
    )

    /** Hochladen: Pfeil nach oben über einer Schale. */
    val Upload = icon(
        "Hochladen", 0f,
        Shape("M12,15 V4 M7.5,8.5 L12,4 L16.5,8.5", stroke = 2f),
        Shape("M4,15 V19 H20 V15", stroke = 2f),
    )

    /** Herunterladen: Pfeil nach unten in eine Schale. */
    val Download = icon(
        "Herunterladen", 0f,
        Shape("M12,4 V15 M7.5,10.5 L12,15 L16.5,10.5", stroke = 2f),
        Shape("M4,15 V19 H20 V15", stroke = 2f),
    )

    /** Proberaum: Tür. */
    val Door = icon(
        "Proberaum", 0f,
        Shape(rect(5f, 2.5f, 19f, 21.5f) + rect(7f, 4.5f, 17f, 21.5f) + circle(14.5f, 12.5f, 1.1f), evenOdd = true),
        Shape("M3,21.5 H21", stroke = 1.6f),
    )

    /** Songtext: Zeilen. */
    val Lyrics = icon(
        "Songtext", 0f,
        Shape("M4,6 H20 M4,10 H17 M4,14 H20 M4,18 H13", stroke = 2f),
    )

    /** Akkorde: Griffbild (Raster mit Punkten). */
    val Chords = icon(
        "Akkorde", 0f,
        Shape("M5,3 H19 M5,3 V21 M9.7,3 V21 M14.3,3 V21 M19,3 V21 M5,8 H19 M5,13 H19 M5,18 H19", stroke = 1.3f),
        Shape(circle(9.7f, 10.5f, 1.8f) + circle(14.3f, 15.5f, 1.8f) + circle(19f, 15.5f, 1.8f)),
    )

    /** Tabs: sechs Saiten mit Zahlen. */
    val Tabs = icon(
        "Tabs", 0f,
        Shape("M3,4 H21 M3,7.2 H21 M3,10.4 H21 M3,13.6 H21 M3,16.8 H21 M3,20 H21", stroke = 1f),
        Shape(rect(6f, 8.4f, 9f, 12.4f) + rect(13f, 11.6f, 16f, 15.6f) + rect(17f, 2f, 20f, 6f)),
    )

    /** Stand speichern: Lesezeichen. */
    val Bookmark = icon("Stand", 0f, Shape("M6,3 H18 V21 L12,17 L6,21 Z"))

    /** Auswählbare Symbole für Spuren: Kennung → (Name, Symbol). */
    val all: List<Pair<String, Pair<String, ImageVector>>> = listOf(
        "mix" to ("Gesamt" to Mix),
        "bass" to ("Bass" to Bass),
        "guitar" to ("Gitarre" to Guitar),
        "drums" to ("Schlagzeug" to Drums),
        "vocals" to ("Gesang" to Vocals),
        "keys" to ("Keys" to Keys),
        "horns" to ("Bläser" to Horns),
        "note" to ("Sonstiges" to Note),
    )

    fun of(id: String): ImageVector = all.firstOrNull { it.first == id }?.second?.second ?: Note
}
