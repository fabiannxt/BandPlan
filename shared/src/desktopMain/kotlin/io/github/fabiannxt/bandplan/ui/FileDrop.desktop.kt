package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.unit.dp
import io.github.fabiannxt.bandplan.desktop.DesktopDialogs
import java.awt.datatransfer.DataFlavor
import java.io.File

/** Dateien aus dem Explorer ablegen; solange etwas darüber schwebt, leuchtet der Rand. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
actual fun Modifier.dropFiles(mimeTypes: List<String>, onFiles: (List<PickedFile>) -> Unit): Modifier {
    val current by rememberUpdatedState(onFiles)
    var over by remember { mutableStateOf(false) }
    val exts = DesktopDialogs.extensionsFor(mimeTypes)
    val target = remember(mimeTypes) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { over = true }
            override fun onExited(event: DragAndDropEvent) { over = false }
            override fun onEnded(event: DragAndDropEvent) { over = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                over = false
                val t = event.awtTransferable
                if (!t.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return false
                val files = (t.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>)
                    ?.filterIsInstance<File>()
                    ?.filter { it.isFile && (exts == null || it.extension.lowercase() in exts) }
                    .orEmpty()
                if (files.isEmpty()) return false
                current(files.map { PickedFile(it.path) })
                return true
            }
        }
    }
    val hint = if (over) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier
    return dragAndDropTarget(shouldStartDragAndDrop = { true }, target = target).then(hint)
}

actual fun photoFromFile(file: PickedFile): String? = DesktopDialogs.photo(file.uri)
