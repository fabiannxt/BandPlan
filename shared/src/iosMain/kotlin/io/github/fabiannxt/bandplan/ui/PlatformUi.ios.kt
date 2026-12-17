@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.fabiannxt.bandplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.github.fabiannxt.bandplan.ios.IosCalendar
import kotlinx.cinterop.get
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.base64EncodedStringWithOptions
import platform.Foundation.writeToURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.UniformTypeIdentifiers.UTTypeFolder
import platform.UniformTypeIdentifiers.UTTypeItem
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

// iPhone-Umsetzungen der Gerätefunktionen für die Oberfläche.

/** Zurück-Ziele (das zuletzt angemeldete gewinnt) – ausgelöst durch Wischen vom linken Rand. */
internal object BackStack {
    private val handlers = mutableStateListOf<Pair<Any, () -> Unit>>()
    fun add(key: Any, block: () -> Unit) { handlers += key to block }
    fun remove(key: Any) { handlers.removeAll { it.first === key } }
    fun back(): Boolean {
        val top = handlers.lastOrNull() ?: return false
        top.second()
        return true
    }
}

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    val current by rememberUpdatedState(onBack)
    val key = remember { Any() }
    DisposableEffect(enabled) {
        if (enabled) BackStack.add(key) { current() }
        onDispose { BackStack.remove(key) }
    }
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

/** Oberste sichtbare Ansicht (zum Einblenden von Auswahl-Dialogen). */
internal fun topController(): UIViewController? {
    var c = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (c?.presentedViewController != null) c = c.presentedViewController
    return c
}

/**
 * Gewählte Dateien/Ordner mit ihrer Zugriffs-Erlaubnis. iOS gibt die Erlaubnis nur am
 * Original-Objekt mit, deshalb hier merken (Schlüssel = [PickedFile.uri]).
 */
object PickedUrls {
    private val urls = HashMap<String, NSURL>()
    fun put(url: NSURL): PickedFile {
        val key = url.absoluteString ?: url.path ?: ""
        urls[key] = url
        return PickedFile(key)
    }
    fun get(file: PickedFile): NSURL? = urls[file.uri] ?: NSURL.URLWithString(file.uri)

    /** [block] mit Zugriff auf die gewählte Datei ausführen. */
    fun <T> access(file: PickedFile, block: (NSURL) -> T): T? {
        val url = get(file) ?: return null
        val scoped = url.startAccessingSecurityScopedResource()
        return try {
            block(url)
        } finally {
            if (scoped) url.stopAccessingSecurityScopedResource()
        }
    }
}

private class DocDelegate(val onPick: (NSURL?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        onPick(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
    }
    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = onPick(null)
}

/** Der Dialog hält seinen Empfänger nicht fest → hier festhalten, bis gewählt wurde. */
private var activeDelegate: NSObject? = null

private fun present(picker: UIDocumentPickerViewController, onPick: (NSURL?) -> Unit) {
    val d = DocDelegate { url ->
        activeDelegate = null
        onPick(url)
    }
    activeDelegate = d
    picker.delegate = d
    topController()?.presentViewController(picker, animated = true, completion = null)
}

@Composable
actual fun rememberOpenFile(mimeTypes: List<String>, onResult: (PickedFile?) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    return {
        val types = if (mimeTypes.any { it.startsWith("audio") }) listOf(UTTypeAudio) else listOf(UTTypeItem)
        // Als Kopie öffnen: Die App bekommt eine eigene Kopie und braucht keine Dauer-Erlaubnis
        present(UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true)) { url ->
            current(url?.let { PickedUrls.put(it) })
        }
    }
}

@Composable
actual fun rememberCreateFile(mimeType: String, onResult: (PickedFile?) -> Unit): (String) -> Unit {
    val current by rememberUpdatedState(onResult)
    return { name ->
        // Leere Datei vorbereiten, Nutzerin wählt den Ort; danach wird hineingeschrieben
        val tmp = NSURL.fileURLWithPath(NSTemporaryDirectory() + name)
        NSData().writeToURL(tmp, atomically = true)
        present(UIDocumentPickerViewController(forExportingURLs = listOf(tmp), asCopy = false)) { url ->
            current(url?.let { PickedUrls.put(it) })
        }
    }
}

@Composable
actual fun rememberFolderPicker(onResult: (PickedFile?) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    return {
        present(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeFolder), asCopy = false)) { url ->
            current(url?.let { PickedUrls.put(it) })
        }
    }
}

private class PhotoDelegate(val onPick: (String?) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val provider = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider
        if (provider == null) {
            onPick(null)
            return
        }
        provider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
            val result = data?.let { smallPhoto(it) }
            runOnMain { onPick(result) }
        }
    }
}

/** Foto → 160×160, mittig quadratisch zugeschnitten, richtig gedreht, JPEG, Base64 (wie auf Android). */
private fun smallPhoto(data: NSData): String? {
    val image = UIImage.imageWithData(data) ?: return null
    val (w, h) = image.size.useContents { width to height }
    if (w <= 0.0 || h <= 0.0) return null
    val side = 160.0
    val scale = side / minOf(w, h)
    val dw = w * scale
    val dh = h * scale
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(side, side), true, 1.0)
    // drawInRect beachtet die Drehung aus der Kamera
    image.drawInRect(CGRectMake((side - dw) / 2, (side - dh) / 2, dw, dh))
    val small = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    val jpeg = small?.let { UIImageJPEGRepresentation(it, 0.8) } ?: return null
    return jpeg.base64EncodedStringWithOptions(0u)
}

@Composable
actual fun rememberPhotoPicker(onResult: (String?) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    return {
        // Fotoauswahl des Systems: braucht keine Erlaubnis für die ganze Mediathek
        val config = PHPickerConfiguration()
        config.selectionLimit = 1
        config.filter = PHPickerFilter.imagesFilter
        val picker = PHPickerViewController(configuration = config)
        val d = PhotoDelegate { result ->
            activeDelegate = null
            current(result)
        }
        activeDelegate = d
        picker.delegate = d
        topController()?.presentViewController(picker, animated = true, completion = null)
    }
}

@Composable
actual fun rememberCalendarPermission(write: Boolean, onResult: (Boolean) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    return { IosCalendar.requestAccess { granted -> runOnMain { current(granted) } } }
}

@Composable
actual fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onResult)
    return {
        platform.UserNotifications.UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
            platform.UserNotifications.UNAuthorizationOptionAlert or platform.UserNotifications.UNAuthorizationOptionSound,
        ) { granted, _ -> runOnMain { current(granted) } }
    }
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

/** Lautstärkeverlauf über AVAudioFile (liefert Gleitkomma-Werte je Kanal). */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
actual fun audioEnvelope(path: String): FloatArray? = runCatching {
    val file = platform.AVFAudio.AVAudioFile(forReading = NSURL.fileURLWithPath(path), error = null)
    val format = file.processingFormat
    val channels = format.channelCount.toInt()
    val window = (format.sampleRate / 10).toInt().coerceAtLeast(1)
    val buffer = platform.AVFAudio.AVAudioPCMBuffer(pCMFormat = format, frameCapacity = window.toUInt())
        ?: return@runCatching null
    val out = ArrayList<Float>()
    while (true) {
        val ok = file.readIntoBuffer(buffer, frameCount = window.toUInt(), error = null)
        val n = buffer.frameLength.toInt()
        if (!ok || n == 0) break
        val data = buffer.floatChannelData ?: break
        var peak = 0f
        for (c in 0 until channels) {
            val ptr = data[c] ?: continue
            for (i in 0 until n) {
                val v = kotlin.math.abs(ptr[i])
                if (v > peak) peak = v
            }
        }
        out += peak.coerceAtMost(1f)
    }
    out.toFloatArray()
}.getOrNull()

/** Meldet das Ende einer Spur. */
private class PlayerDelegate(val onEnd: () -> Unit) : NSObject(), AVAudioPlayerDelegateProtocol {
    override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) = onEnd()
}

actual class NativePlayer actual constructor() {
    private var player: AVAudioPlayer? = null
    private var delegate: PlayerDelegate? = null

    private var volume = 1f

    actual fun setVolume(volume: Float) {
        this.volume = volume
        player?.volume = volume
    }

    actual fun start(path: String, onReady: (Long) -> Unit, onEnd: () -> Unit, autoPlay: Boolean) {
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
        p.volume = volume
        runOnMain { onReady((p.duration * 1000).toLong()) }
        if (autoPlay) p.play()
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
actual fun rememberSystemSettings(): () -> Unit = {
    // iPhone: Kalender-Konten stehen in den Einstellungen; direkt öffnen lässt sich nur die Seite der App
    NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let {
        UIApplication.sharedApplication.openURL(it, options = emptyMap<Any?, Any>(), completionHandler = null)
    }
}

/** Aufnahme mit AVAudioRecorder (AAC in M4A, mono) in den Zwischenspeicher. */
private class IosRecorder : Recorder {
    private var rec: platform.AVFAudio.AVAudioRecorder? = null
    private var path: String? = null

    override fun start(onStarted: (Boolean) -> Unit) {
        AVAudioSession.sharedInstance().requestRecordPermission { granted ->
            runOnMain { onStarted(granted && begin()) }
        }
    }

    private fun begin(): Boolean {
        cancel()
        val session = AVAudioSession.sharedInstance()
        session.setCategory(platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord, null)
        session.setActive(true, null)
        val p = NSTemporaryDirectory() + "aufnahme-" + NSUUID().UUIDString() + ".m4a"
        val settings = mapOf<Any?, Any?>(
            platform.AVFAudio.AVFormatIDKey to platform.Foundation.NSNumber(unsignedInt = platform.CoreAudioTypes.kAudioFormatMPEG4AAC),
            platform.AVFAudio.AVSampleRateKey to platform.Foundation.NSNumber(double = 44_100.0),
            platform.AVFAudio.AVNumberOfChannelsKey to platform.Foundation.NSNumber(int = 1),
            platform.AVFAudio.AVEncoderBitRateKey to platform.Foundation.NSNumber(int = 160_000),
        )
        val r = platform.AVFAudio.AVAudioRecorder(uRL = NSURL.fileURLWithPath(p), settings = settings, error = null)
        r.meteringEnabled = true
        if (!r.record()) return false
        rec = r
        path = p
        return true
    }

    override fun stop(): PickedFile? {
        val r = rec ?: return null
        r.stop()
        rec = null
        val p = path ?: return null
        path = null // gehört jetzt dem Hochladen
        return PickedUrls.put(NSURL.fileURLWithPath(p))
    }

    override fun cancel() {
        rec?.let {
            it.stop()
            it.deleteRecording()
        }
        rec = null
        path = null
    }

    override fun level(): Float {
        val r = rec ?: return 0f
        r.updateMeters()
        // -50 dB (leise) … 0 dB (laut) → 0 … 1
        return ((r.averagePowerForChannel(0u) + 50f) / 50f).coerceIn(0f, 1f)
    }
}

@Composable
actual fun rememberRecorder(): Recorder {
    val r = remember { IosRecorder() }
    DisposableEffect(Unit) { onDispose { r.cancel() } }
    return r
}
