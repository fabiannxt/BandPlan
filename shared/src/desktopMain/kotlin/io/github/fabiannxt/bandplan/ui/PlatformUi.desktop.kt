package io.github.fabiannxt.bandplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.fabiannxt.bandplan.desktop.DesktopAudio
import io.github.fabiannxt.bandplan.desktop.DesktopDialogs
import io.github.fabiannxt.bandplan.desktop.DesktopPlayer
import io.github.fabiannxt.bandplan.desktop.DesktopRecorder
import java.util.UUID
import javax.swing.SwingUtilities

// Gerätefunktionen der Windows-App (nur Demos). Kalender gibt es hier nicht.

/** Zurück: Esc-Taste im Fenster (die zuletzt angemeldete aktive Stelle gewinnt). */
internal object DesktopBack {
    private class Entry(val enabled: () -> Boolean, val onBack: () -> Unit)
    private val entries = mutableStateListOf<Entry>()

    /** true = jemand hat „Zurück“ übernommen. */
    fun back(): Boolean {
        val e = entries.lastOrNull { it.enabled() } ?: return false
        e.onBack()
        return true
    }

    @Composable
    fun Register(enabled: Boolean, onBack: () -> Unit) {
        val currentEnabled by rememberUpdatedState(enabled)
        val currentBack by rememberUpdatedState(onBack)
        DisposableEffect(Unit) {
            val e = Entry({ currentEnabled }, { currentBack() })
            entries.add(e)
            onDispose { entries.remove(e) }
        }
    }
}

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = DesktopBack.Register(enabled, onBack)

/** Ein Computer geht nicht in den Ruhezustand, solange jemand liest – nichts zu tun. */
@Composable
actual fun KeepScreenOn() = Unit

actual fun runOnMain(block: () -> Unit) {
    if (SwingUtilities.isEventDispatchThread()) block() else SwingUtilities.invokeLater(block)
}

actual fun newId(): String = UUID.randomUUID().toString()

@Composable
actual fun rememberOpenFile(mimeTypes: List<String>, onResult: (PickedFile?) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    val types = mimeTypes.toList()
    return remember(types) { { current(DesktopDialogs.openFile(types)?.let { PickedFile(it) }) } }
}

@Composable
actual fun rememberCreateFile(mimeType: String, onResult: (PickedFile?) -> Unit): (name: String) -> Unit {
    val current by rememberUpdatedState(onResult)
    return remember { { name: String -> current(DesktopDialogs.saveFile(name)?.let { PickedFile(it) }) } }
}

@Composable
actual fun rememberFolderPicker(onResult: (PickedFile?) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    return remember { { current(DesktopDialogs.chooseFolder()?.let { PickedFile(it) }) } }
}

@Composable
actual fun rememberPhotoPicker(onResult: (String?) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    return remember {
        {
            val path = DesktopDialogs.openFile(listOf("image/*"))
            if (path != null) current(DesktopDialogs.photo(path))
        }
    }
}

/** Die Windows-App liest keinen Kalender. */
@Composable
actual fun rememberCalendarPermission(write: Boolean, onResult: (Boolean) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    // Am PC: eigener Kalender über einen Outlook-Abo-Link (nur lesen, abgesprochen 18.12.2026)
    var ask by remember { mutableStateOf(false) }
    if (ask) {
        IcsLinkDialog { ok ->
            ask = false
            current(ok)
        }
    }
    return remember {
        {
            when {
                write -> current(false)
                io.github.fabiannxt.bandplan.desktop.DesktopIcs.url != null -> current(true)
                else -> ask = true
            }
        }
    }
}

@Composable
actual fun rememberCalendarLinkEditor(): (() -> Unit)? {
    var open by remember { mutableStateOf(false) }
    if (open) IcsLinkDialog { open = false }
    if (io.github.fabiannxt.bandplan.desktop.DesktopIcs.url == null) return null
    return { open = true }
}

/** Outlook-Abo-Link eintragen (oder ändern/entfernen). */
@Composable
fun IcsLinkDialog(onDone: (Boolean) -> Unit) {
    val ics = io.github.fabiannxt.bandplan.desktop.DesktopIcs
    var text by remember { mutableStateOf(ics.url.orEmpty()) }
    var error by remember { mutableStateOf(false) }
    val connected = remember { ics.url != null }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onDone(ics.url != null) },
        title = { androidx.compose.material3.Text(if (connected) "Outlook-Link ändern" else "Outlook-Kalender verbinden") },
        text = {
            androidx.compose.foundation.layout.Column {
                androidx.compose.material3.Text(
                    "So bekommst du den Abo-Link: Outlook im Browser öffnen (outlook.com) → " +
                        "Einstellungen ⚙ → Kalender → Freigegebene Kalender → „Kalender veröffentlichen“ → " +
                        "deinen Kalender und „Kann alle Details anzeigen“ wählen → Veröffentlichen → den " +
                        "ICS-Link kopieren und hier einfügen.\n\nBandPlan liest den Kalender nur und teilt mit " +
                        "der Band wie immer nur „belegt von–bis“.",
                )
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = false },
                    label = { androidx.compose.material3.Text("ICS-Link") },
                    isError = error,
                    singleLine = true,
                    modifier = androidx.compose.ui.Modifier.padding(top = 12.dp),
                )
                if (error) {
                    androidx.compose.material3.Text(
                        "Das ist kein Outlook-Abo-Link (er beginnt mit https://outlook.…).",
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                val u = ics.normalize(text)
                if (u == null) error = true else {
                    ics.url = u
                    onDone(true)
                }
            }) { androidx.compose.material3.Text(if (connected) "Speichern" else "Verbinden") }
        },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                if (connected) {
                    androidx.compose.material3.TextButton(onClick = {
                        ics.url = null
                        onDone(false)
                    }) {
                        androidx.compose.material3.Text("Trennen", color = androidx.compose.material3.MaterialTheme.colorScheme.error)
                    }
                }
                androidx.compose.material3.TextButton(onClick = { onDone(ics.url != null) }) {
                    androidx.compose.material3.Text("Abbrechen")
                }
            }
        },
    )
}

/** Die Windows-App benachrichtigt nicht (abgesprochen 17.12.2026). */
@Composable
actual fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    return remember { { current(false) } }
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

/** Lautstärkeverlauf über FFmpeg (Mono, 8 kHz reicht dafür). */
actual fun audioEnvelope(path: String, perSecond: Int): FloatArray? = DesktopAudio.envelope(path, perSecond)

/** Abspieler über FFmpeg und Java Sound (siehe [DesktopPlayer]). */
actual class NativePlayer actual constructor() {
    private val player = DesktopPlayer()

    actual fun start(path: String, onReady: (Long) -> Unit, onEnd: () -> Unit, autoPlay: Boolean) =
        player.start(path, onReady, onEnd, autoPlay)

    actual fun setVolume(volume: Float) = player.setVolume(volume)
    actual fun pause() = player.pause()
    actual fun resume() = player.resume()
    actual fun isPlaying() = player.isPlaying()
    actual fun seekTo(ms: Long) = player.seekTo(ms)
    actual fun position(): Long = player.position()
    actual fun release() = player.release()
}

@Composable
actual fun rememberSystemSettings(): () -> Unit = remember { {} }

@Composable
actual fun rememberRecorder(): Recorder {
    val recorder = remember { DesktopRecorder() }
    DisposableEffect(recorder) { onDispose { recorder.cancel() } }
    return recorder
}

/** Für den Selbsttest: ist FFmpeg da? */
internal fun desktopAudioReady(): Boolean = DesktopAudio.available()

@Composable
actual fun rememberMicPermission(onResult: (Boolean) -> Unit): () -> Unit = { onResult(true) }
