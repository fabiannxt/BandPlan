package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * Spalte, deren Einträge sich an einem Griff (≡) nach oben/unten ziehen lassen.
 * [content] bekommt den Griff-Modifier (null = dieser Eintrag ist fest, z. B. „Gesamt“).
 * Nach dem Loslassen meldet [onMove] die neue Reihenfolge.
 */
@Composable
fun <T> ReorderColumn(
    items: List<T>,
    key: (T) -> String,
    spacing: Dp,
    canDrag: (T) -> Boolean = { true },
    onMove: (List<T>) -> Unit,
    content: @Composable (index: Int, item: T, handle: Modifier?) -> Unit,
) {
    val order = remember(items.map(key)) { items.toMutableStateList() }
    val heights = remember { mutableStateMapOf<String, Int>() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val gap = with(LocalDensity.current) { spacing.toPx() }

    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        order.forEachIndexed { index, item ->
            val k = key(item)
            // Eigene Identität je Eintrag: beim Tauschen läuft die Ziehbewegung weiter
            androidx.compose.runtime.key(k) {
            val handle = if (!canDrag(item)) null else Modifier.pointerInput(k) {
                detectDragGestures(
                    onDragStart = {
                        dragging = k
                        offset = 0f
                    },
                    onDragEnd = {
                        dragging = null
                        offset = 0f
                        onMove(order.toList())
                    },
                    onDragCancel = {
                        dragging = null
                        offset = 0f
                    },
                ) { change, amount ->
                    change.consume()
                    offset += amount.y
                    val i = order.indexOfFirst { key(it) == k }
                    // Über die Mitte des Nachbarn gezogen → Plätze tauschen
                    if (offset > 0 && i < order.lastIndex && canDrag(order[i + 1])) {
                        val h = (heights[key(order[i + 1])] ?: 0) + gap
                        if (offset > h / 2) {
                            order.add(i + 1, order.removeAt(i))
                            offset -= h
                        }
                    } else if (offset < 0 && i > 0 && canDrag(order[i - 1])) {
                        val h = (heights[key(order[i - 1])] ?: 0) + gap
                        if (-offset > h / 2) {
                            order.add(i - 1, order.removeAt(i))
                            offset += h
                        }
                    }
                }
            }
            val lifted = dragging == k
            Box(
                Modifier
                    .onGloballyPositioned { heights[k] = it.size.height }
                    .zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer {
                        if (lifted) {
                            translationY = offset
                            scaleX = 1.02f
                            scaleY = 1.02f
                            shadowElevation = 12f
                        }
                    },
            ) {
                content(index, item, handle)
            }
            }
        }
    }
}

/** Griff zum Ziehen (drei Striche). */
@Composable
fun DragGrip(handle: Modifier) {
    Box(handle.size(width = 28.dp, height = 44.dp), contentAlignment = Alignment.Center) {
        Icon(
            Instruments.Grip,
            contentDescription = "Ziehen zum Verschieben",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
