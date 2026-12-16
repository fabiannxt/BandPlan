@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.fabiannxt.bandplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.UIKit.UIApplication
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

// iPhone-Umsetzungen: folgen in Schritt 3 des iPhone-Umbaus (mit Mac-Build auf GitHub geprüft).

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iPhone: Zurück über den Knopf oben links (Wischgeste folgt in Schritt 3)
}

@Composable
actual fun KeepScreenOn() {
    DisposableEffect(Unit) {
        UIApplication.sharedApplication.idleTimerDisabled = true
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

actual fun runOnMain(block: () -> Unit) {
    if (NSThread.isMainThread) block() else dispatch_async(dispatch_get_main_queue()) { block() }
}

actual fun newId(): String = NSUUID().UUIDString().lowercase()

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

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

/** Meldet das Ende einer Spur. */
private class PlayerDelegate(val onEnd: () -> Unit) : NSObject(), AVAudioPlayerDelegateProtocol {
    override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) = onEnd()
}

actual class NativePlayer actual constructor() {
    private var player: AVAudioPlayer? = null
    private var delegate: PlayerDelegate? = null

    actual fun start(path: String, onReady: (Long) -> Unit, onEnd: () -> Unit) {
        release()
        // Auch bei stummgeschaltetem iPhone hörbar (wie eine Musik-App)
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, null)
        AVAudioSession.sharedInstance().setActive(true, null)
        val p = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null)
        val d = PlayerDelegate { runOnMain(onEnd) }
        p.delegate = d
        player = p
        delegate = d
        if (!p.prepareToPlay()) {
            runOnMain(onEnd)
            return
        }
        runOnMain { onReady((p.duration * 1000).toLong()) }
        p.play()
    }

    actual fun pause() { player?.pause() }
    actual fun resume() { player?.play() }
    actual fun isPlaying(): Boolean = player?.playing == true
    actual fun seekTo(ms: Long) { player?.currentTime = ms / 1000.0 }
    actual fun position(): Long = ((player?.currentTime ?: 0.0) * 1000).toLong()
    actual fun release() {
        player?.stop()
        player = null
        delegate = null
    }
}

@Composable
actual fun rememberSystemSettings(): () -> Unit = TODO("iPhone: folgt in Schritt 3")
