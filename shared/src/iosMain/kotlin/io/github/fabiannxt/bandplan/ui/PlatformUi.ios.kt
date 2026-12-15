package io.github.fabiannxt.bandplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

// iPhone-Umsetzungen: folgen in Schritt 3 des iPhone-Umbaus (mit Mac-Build auf GitHub geprüft).

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iPhone: Zurück über den Knopf oben links (Wischgeste folgt in Schritt 3)
}

@Composable
actual fun KeepScreenOn(): Unit = TODO("iPhone: folgt in Schritt 3")

actual fun runOnMain(block: () -> Unit): Unit = TODO("iPhone: folgt in Schritt 3")

actual fun newId(): String = TODO("iPhone: folgt in Schritt 3")

@Composable
actual fun rememberOpenFile(mimeTypes: List<String>, onResult: (PickedFile?) -> Unit): () -> Unit =
    TODO("iPhone: folgt in Schritt 3")

@Composable
actual fun rememberCreateFile(mimeType: String, onResult: (PickedFile?) -> Unit): (String) -> Unit =
    TODO("iPhone: folgt in Schritt 3")

@Composable
actual fun rememberFolderPicker(onResult: (PickedFile?) -> Unit): () -> Unit = TODO("iPhone: folgt in Schritt 3")

@Composable
actual fun rememberPhotoPicker(onResult: (String?) -> Unit): () -> Unit = TODO("iPhone: folgt in Schritt 3")

@Composable
actual fun rememberCalendarPermission(write: Boolean, onResult: (Boolean) -> Unit): () -> Unit =
    TODO("iPhone: folgt in Schritt 3")

actual fun decodeImage(bytes: ByteArray): ImageBitmap? = TODO("iPhone: folgt in Schritt 3")

actual class NativePlayer actual constructor() {
    actual fun start(path: String, onReady: (Long) -> Unit, onEnd: () -> Unit): Unit = TODO("iPhone: folgt in Schritt 3")
    actual fun pause(): Unit = TODO("iPhone: folgt in Schritt 3")
    actual fun resume(): Unit = TODO("iPhone: folgt in Schritt 3")
    actual fun isPlaying(): Boolean = TODO("iPhone: folgt in Schritt 3")
    actual fun seekTo(ms: Long): Unit = TODO("iPhone: folgt in Schritt 3")
    actual fun position(): Long = TODO("iPhone: folgt in Schritt 3")
    actual fun release(): Unit = TODO("iPhone: folgt in Schritt 3")
}

@Composable
actual fun rememberSystemSettings(): () -> Unit = TODO("iPhone: folgt in Schritt 3")
