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

actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()

actual class NativePlayer actual constructor() {
    private var mp: MediaPlayer? = null

    actual fun start(path: String, onReady: (Long) -> Unit, onEnd: () -> Unit) {
        release()
        mp = MediaPlayer().apply {
            setOnPreparedListener {
                onReady(it.duration.toLong())
                it.start()
            }
            setOnCompletionListener { onEnd() }
            setOnErrorListener { _, _, _ -> onEnd(); true }
            runCatching {
                setDataSource(path)
                prepareAsync()
            }.onFailure { onEnd() }
        }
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
