package io.github.fabiannxt.bandplan.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import java.util.UUID

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) =
    androidx.activity.compose.BackHandler(enabled, onBack)

@Composable
actual fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

private val main = Handler(Looper.getMainLooper())

actual fun runOnMain(block: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
}

actual fun newId(): String = UUID.randomUUID().toString()

@Composable
actual fun rememberOpenFile(mimeTypes: List<String>, onResult: (PickedFile?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        onResult(uri?.let { PickedFile(it.toString()) })
    }
    return { launcher.launch(mimeTypes.toTypedArray()) }
}

@Composable
actual fun rememberCreateFile(mimeType: String, onResult: (PickedFile?) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        onResult(uri?.let { PickedFile(it.toString()) })
    }
    return { name -> launcher.launch(name) }
}

@Composable
actual fun rememberFolderPicker(onResult: (PickedFile?) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        onResult(uri?.let { PickedFile(it.toString()) })
    }
    return { launcher.launch(null) }
}

@Composable
actual fun rememberPhotoPicker(onResult: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        onResult(uri?.let { AndroidPhotos.fromUri(context, it) })
    }
    return { launcher.launch("image/*") }
}

@Composable
actual fun rememberCalendarPermission(write: Boolean, onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val perms = if (write) arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
    else arrayOf(Manifest.permission.READ_CALENDAR)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        onResult(r.values.all { it })
    }
    return {
        if (perms.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) onResult(true)
        else launcher.launch(perms)
    }
}

@Composable
actual fun rememberNotificationPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(it) }
    return {
        if (android.os.Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            onResult(true)
        } else {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()

/** Lautstärkeverlauf über Androids eigene Decoder (MediaExtractor/MediaCodec). */
actual fun audioEnvelope(path: String, perSecond: Int): FloatArray? = runCatching {
    val ex = android.media.MediaExtractor()
    ex.setDataSource(path)
    val track = (0 until ex.trackCount).first {
        ex.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true
    }
    ex.selectTrack(track)
    val format = ex.getTrackFormat(track)
    val codec = android.media.MediaCodec.createDecoderByType(format.getString(android.media.MediaFormat.KEY_MIME)!!)
    codec.configure(format, null, null, 0)
    codec.start()
    var rate = format.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE)
    var channels = format.getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT)
    val out = ArrayList<Float>()
    // Grenzen aus der Gesamtzahl berechnen – sonst liefe die Wellenform bei krummen Teilungen langsam weg
    var count = 0L
    var end = rate.toLong() * channels / perSecond
    var peak = 0
    val info = android.media.MediaCodec.BufferInfo()
    var inputDone = false
    try {
        while (true) {
            if (!inputDone) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (n < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                        ex.advance()
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10_000)
            if (o == android.media.MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val f = codec.outputFormat
                rate = f.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE)
                channels = f.getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT)
                end = (out.size + 1L) * rate * channels / perSecond
            } else if (o >= 0) {
                val buf = codec.getOutputBuffer(o)!!
                buf.position(info.offset)
                buf.limit(info.offset + info.size)
                val shorts = buf.order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                while (shorts.hasRemaining()) {
                    val v = kotlin.math.abs(shorts.get().toInt())
                    if (v > peak) peak = v
                    if (++count >= end) {
                        out += peak / 32768f
                        end = (out.size + 1L) * rate * channels / perSecond
                        peak = 0
                    }
                }
                codec.releaseOutputBuffer(o, false)
                if (info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
    } finally {
        codec.stop()
        codec.release()
        ex.release()
    }
    out.toFloatArray()
}.getOrNull()

actual class NativePlayer actual constructor() {
    private var mp: MediaPlayer? = null

    private var volume = 1f

    actual fun start(path: String, onReady: (Long) -> Unit, onEnd: () -> Unit, autoPlay: Boolean) {
        release()
        mp = MediaPlayer().apply {
            setVolume(volume, volume)
            setOnPreparedListener {
                onReady(it.duration.toLong())
                if (autoPlay) it.start()
            }
            setOnCompletionListener { onEnd() }
            setOnErrorListener { _, _, _ -> onEnd(); true }
            runCatching {
                setDataSource(path)
                prepareAsync()
            }.onFailure { onEnd() }
        }
    }

    actual fun setVolume(volume: Float) {
        this.volume = volume
        mp?.setVolume(volume, volume)
    }

    actual fun pause() { mp?.pause() }
    actual fun resume() { mp?.start() }
    actual fun isPlaying() = mp?.isPlaying == true
    actual fun seekTo(ms: Long) { mp?.seekTo(ms.toInt()) }
    actual fun position(): Long = mp?.currentPosition?.toLong() ?: 0
    actual fun release() {
        mp?.let { runCatching { it.stop() }; it.release() }
        mp = null
    }
}

/** Fotos vom Handy: gedreht (EXIF), quadratisch, 160 × 160, JPEG als Base64. */
object AndroidPhotos {
    fun fromUri(context: android.content.Context, uri: Uri): String? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 320) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (decoded == null) {
            null
        } else {
            // Handyfotos sind oft nur per EXIF-Angabe gedreht → hier wirklich drehen
            val degrees = context.contentResolver.openInputStream(uri)?.use {
                when (android.media.ExifInterface(it).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL,
                )) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
            val source = if (degrees == 0f) decoded else android.graphics.Bitmap.createBitmap(
                decoded, 0, 0, decoded.width, decoded.height,
                android.graphics.Matrix().apply { postRotate(degrees) }, true,
            )
            val side = minOf(source.width, source.height)
            val square = android.graphics.Bitmap.createBitmap(
                source, (source.width - side) / 2, (source.height - side) / 2, side, side,
            )
            val small = android.graphics.Bitmap.createScaledBitmap(square, 160, 160, true)
            val out = java.io.ByteArrayOutputStream()
            small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
            java.util.Base64.getEncoder().encodeToString(out.toByteArray())
        }
    } catch (e: Exception) {
        null
    }
}

@Composable
actual fun rememberSystemSettings(): () -> Unit {
    val context = LocalContext.current
    return {
        runCatching {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_SYNC_SETTINGS)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

/** Aufnahme mit MediaRecorder (AAC in M4A, mono) in den Zwischenspeicher der App. */
private class AndroidRecorder(private val context: android.content.Context) {
    private var rec: android.media.MediaRecorder? = null
    private var file: java.io.File? = null

    fun begin(): Boolean = runCatching {
        cancel()
        // Alte, nicht mehr gebrauchte Aufnahmen aufräumen (älter als eine Stunde)
        val hour = System.currentTimeMillis() - 3_600_000
        context.cacheDir.listFiles { f -> f.name.startsWith("aufnahme-") && f.lastModified() < hour }
            ?.forEach { it.delete() }
        val f = java.io.File(context.cacheDir, "aufnahme-${System.currentTimeMillis()}.m4a")
        val r = if (android.os.Build.VERSION.SDK_INT >= 31) android.media.MediaRecorder(context)
        else @Suppress("DEPRECATION") android.media.MediaRecorder()
        rec = r
        r.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(44_100)
        r.setAudioEncodingBitRate(160_000)
        r.setAudioChannels(1)
        r.setOutputFile(f.absolutePath)
        file = f
        r.prepare()
        r.start()
        true
    }.getOrElse {
        cancel()
        false
    }

    fun stop(): java.io.File? {
        val r = rec ?: return null
        rec = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        val f = file
        file = null // gehört jetzt dem Hochladen, nicht mehr löschen
        return f?.takeIf { ok && it.length() > 0 }
    }

    fun cancel() {
        rec?.let { r ->
            runCatching { r.stop() }
            r.release()
        }
        rec = null
        file?.delete()
        file = null
    }

    fun level(): Float = runCatching { (rec?.maxAmplitude ?: 0) / 32767f }.getOrDefault(0f)
}

@Composable
actual fun rememberRecorder(): Recorder {
    val context = LocalContext.current
    val holder = androidx.compose.runtime.remember { AndroidRecorder(context.applicationContext) }
    val pending = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<((Boolean) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val done = pending.value
        pending.value = null
        done?.invoke(granted && holder.begin())
    }
    DisposableEffect(Unit) { onDispose { holder.cancel() } }
    return androidx.compose.runtime.remember {
        object : Recorder {
            override fun start(onStarted: (Boolean) -> Unit) {
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    onStarted(holder.begin())
                } else {
                    pending.value = onStarted
                    launcher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            override fun stop(): PickedFile? = holder.stop()?.let { PickedFile(Uri.fromFile(it).toString()) }
            override fun cancel() = holder.cancel()
            override fun level(): Float = holder.level()
        }
    }
}

@Composable
actual fun rememberMicPermission(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(it) }
    return {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) onResult(true)
        else launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
}

/** Am Handy liest BandPlan den Kalender des Geräts – kein Abo-Link. */
@Composable
actual fun rememberCalendarLinkEditor(): (() -> Unit)? = null

@Composable
actual fun androidx.compose.ui.Modifier.dropFiles(
    mimeTypes: List<String>, onFiles: (List<PickedFile>) -> Unit,
): androidx.compose.ui.Modifier = this

actual fun photoFromFile(file: PickedFile): String? = null
