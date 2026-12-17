package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.data.ChordShapes

/**
 * Leiste mit Griffbildern für alle Akkorde eines Songs. Jedes Bild antippen (oder ‹ ›)
 * wechselt zur nächsten Griff-Variante; die gewählte merkt sich die App je Akkord.
 */
@Composable
fun ChordDiagramStrip(chords: List<String>, app: UiActions) {
    if (chords.isEmpty()) return
    // Gewählte Variante je Akkord (auf diesem Handy gemerkt)
    val chosen = remember { mutableStateMapOf<String, Int>() }
    Row(
        // Eigener Bildlauf: soll nicht zum nächsten Blatt wischen
        with(SwipeGuard) { Modifier.blocksPageSwipe() }.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chords.forEach { chord ->
            val shapes = remember(chord) { ChordShapes.shapes(chord) }
            val index = chosen[chord] ?: app.chordVariant(chord)
            fun pick(i: Int) {
                if (shapes.isEmpty()) return
                val n = (i + shapes.size) % shapes.size
                chosen[chord] = n
                app.setChordVariant(chord, n)
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { pick(index + 1) },
            ) {
                Column(
                    Modifier.padding(horizontal = 8.dp, vertical = 6.dp).width(84.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        chord,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    val shape = shapes.getOrNull(index.coerceIn(0, (shapes.size - 1).coerceAtLeast(0)))
                    if (shape == null) {
                        Text(
                            "kein Griff\nbekannt",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    } else {
                        ChordDiagram(shape)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "‹",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { pick(index - 1) }
                                    .padding(horizontal = 8.dp),
                            )
                            Text(
                                "${index.coerceAtMost(shapes.size - 1) + 1}/${shapes.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "›",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { pick(index + 1) }
                                    .padding(horizontal = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Ein Griffbild: 6 Saiten, 5 Bünde, Punkte, x/o über dem Sattel, Barré als Balken. */
@Composable
fun ChordDiagram(shape: ChordShapes.Shape) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val dot = MaterialTheme.colorScheme.primary
    val label = MaterialTheme.colorScheme.onSurface
    val start = shape.startFret
    Row(verticalAlignment = Alignment.Top) {
        // Bundangabe links, wenn nicht ab dem Sattel
        Text(
            if (start > 1) "$start" else "",
            style = MaterialTheme.typography.labelSmall,
            color = label,
            modifier = Modifier.width(12.dp).padding(top = 14.dp),
        )
        Canvas(Modifier.size(width = 64.dp, height = 82.dp)) {
            val top = 14.dp.toPx()
            val gapX = size.width / 5f
            val gapY = (size.height - top - 4.dp.toPx()) / 5f
            val thin = 1.dp.toPx()
            // Saiten
            for (s in 0..5) drawLine(line, Offset(s * gapX, top), Offset(s * gapX, top + 5 * gapY), thin)
            // Bünde (Sattel dick)
            for (f in 0..5) {
                drawLine(
                    line, Offset(0f, top + f * gapY), Offset(size.width, top + f * gapY),
                    if (f == 0 && start == 1) 4.dp.toPx() else thin,
                )
            }
            val r = minOf(gapX, gapY) * 0.36f
            // Barré
            shape.barre?.let { b ->
                val first = shape.frets.indexOfFirst { it == b }
                val y = top + (b - start + 0.5f) * gapY
                drawRoundRect(
                    dot, Offset(first * gapX - r, y - r), Size((5 - first) * gapX + 2 * r, 2 * r),
                    CornerRadius(r, r),
                )
            }
            shape.frets.forEachIndexed { s, f ->
                val x = s * gapX
                when {
                    f < 0 -> {
                        // x: nicht anschlagen
                        val d = r * 0.8f
                        drawLine(line, Offset(x - d, top / 2 - d), Offset(x + d, top / 2 + d), 1.5.dp.toPx())
                        drawLine(line, Offset(x - d, top / 2 + d), Offset(x + d, top / 2 - d), 1.5.dp.toPx())
                    }
                    f == 0 -> drawCircle(line, r * 0.8f, Offset(x, top / 2), style = Stroke(1.5.dp.toPx()))
                    else -> drawCircle(dot, r, Offset(x, top + (f - start + 0.5f) * gapY))
                }
            }
        }
    }
}

/** Alle Akkorde eines Blatts in der Reihenfolge ihres ersten Auftretens (ohne doppelte). */
fun distinctChords(bars: List<List<String>>): List<String> =
    bars.flatten().map { it.trim() }.filter { it.isNotEmpty() && it != "%" && it != "-" }.distinct()
