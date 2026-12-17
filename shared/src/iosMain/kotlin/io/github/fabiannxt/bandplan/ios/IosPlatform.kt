@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.fabiannxt.bandplan.ios

import io.github.fabiannxt.bandplan.data.AppPlatform
import io.github.fabiannxt.bandplan.data.AudioResult
import io.github.fabiannxt.bandplan.data.CalendarAccess
import io.github.fabiannxt.bandplan.data.FileStore
import io.github.fabiannxt.bandplan.data.LocalFiles
import io.github.fabiannxt.bandplan.data.toByteArray
import io.github.fabiannxt.bandplan.data.toNSData
import io.github.fabiannxt.bandplan.ui.PickedFile
import io.github.fabiannxt.bandplan.ui.PickedUrls
import io.github.fabiannxt.bandplan.ui.runOnMain
import io.github.fabiannxt.bandplan.ui.topController
import platform.AVFoundation.AVAssetExportPresetAppleM4A
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVFileTypeAppleM4A
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.duration
import platform.CoreMedia.CMTimeGetSeconds
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait

/** iPhone-Umsetzung der Gerätefunktionen für die Steuerung. */
object IosPlatform : AppPlatform {
    override val dataDir: String by lazy {
        val base = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true)
            .first() as String
        val dir = "$base/BandPlan"
        LocalFiles.mkdirs(dir)
        // Daten bleiben auf dem Gerät: nicht in die iCloud-Sicherung (wie allowBackup="false" auf Android)
        NSURL.fileURLWithPath(dir).setResourceValue(NSNumber(bool = true), forKey = NSURLIsExcludedFromBackupKey, error = null)
        IosCalendar.init(dir)
        dir
    }

    override val calendar: CalendarAccess get() = IosCalendar

    /** Formate, die das iPhone abspielen kann. */
    private val PLAYABLE = setOf("mp3", "m4a", "aac", "mp4", "wav", "flac", "aif", "aiff", "caf")
    private val CONVERT = setOf("wav", "flac", "aif", "aiff", "caf")
    private const val CONVERT_ABOVE = 20L * 1024 * 1024

    override fun prepareAudio(file: PickedFile): AudioResult = PickedUrls.access(file) { url ->
        val ext = url.pathExtension?.lowercase().orEmpty()
        if (ext !in PLAYABLE) return@access AudioResult.Unsupported
        val asset = AVURLAsset(uRL = url, options = null)
        val durationMs = (CMTimeGetSeconds(asset.duration) * 1000).toLong().coerceAtLeast(0)
        val size = url.path?.let { LocalFiles.length(it) } ?: -1L
        if (ext in CONVERT || size < 0 || size > CONVERT_ABOVE) {
            val outPath = NSTemporaryDirectory() + "umwandeln.m4a"
            LocalFiles.delete(outPath)
            val export = AVAssetExportSession(asset = asset, presetName = AVAssetExportPresetAppleM4A)
            export.outputURL = NSURL.fileURLWithPath(outPath)
            export.outputFileType = AVFileTypeAppleM4A
            val done = dispatch_semaphore_create(0)
            export.exportAsynchronouslyWithCompletionHandler { dispatch_semaphore_signal(done) }
            dispatch_semaphore_wait(done, DISPATCH_TIME_FOREVER)
            try {
                if (export.status != AVAssetExportSessionStatusCompleted) return@access AudioResult.Failed
                val bytes = LocalFiles.readBytes(outPath) ?: return@access AudioResult.Failed
                if (bytes.size + 28 > FileStore.MAX_BYTES) AudioResult.TooLarge else AudioResult.Ok(bytes, "m4a", durationMs)
            } finally {
                LocalFiles.delete(outPath)
            }
        } else {
            val bytes = NSData.dataWithContentsOfURL(url)?.toByteArray() ?: return@access AudioResult.Failed
            AudioResult.Ok(bytes, ext, durationMs)
        }
    } ?: AudioResult.Failed

    override fun readText(file: PickedFile): String? =
        PickedUrls.access(file) { NSData.dataWithContentsOfURL(it)?.toByteArray()?.decodeToString() }

    override fun writeText(file: PickedFile, text: String): Boolean =
        PickedUrls.access(file) { text.encodeToByteArray().toNSData().writeToURL(it, atomically = false) } == true

    override fun exportFile(path: String, folder: PickedFile, name: String, mime: String): Boolean =
        PickedUrls.access(folder) { dir ->
            val target = dir.URLByAppendingPathComponent(name) ?: return@access false
            NSFileManager.defaultManager.removeItemAtURL(target, null)
            NSFileManager.defaultManager.copyItemAtURL(NSURL.fileURLWithPath(path), toURL = target, error = null)
        } == true

    override fun shareText(text: String, title: String) = runOnMain {
        val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
        topController()?.presentViewController(sheet, animated = true, completion = null)
    }

    /** Benachrichtigung (abgesprochen 17.12.2026); iOS zeigt sie nur, solange die App nicht offen ist. */
    override fun notify(
        key: String, title: String, text: String, target: String, hideOnLock: Boolean, lockText: String,
        accent: Int, delayMs: Long,
    ) {
        val content = platform.UserNotifications.UNMutableNotificationContent()
        // iOS kennt kein „auf dem Sperrbildschirm verbergen“ je Mitteilung → dann allgemein halten
        content.setTitle(if (hideOnLock) "BandPlan" else title)
        content.setBody(if (hideOnLock) lockText else text)
        content.setUserInfo(mapOf<Any?, Any?>("target" to target))
        // iOS zeigt Mitteilungen nur, wenn die App nicht offen ist → Test kommt verzögert
        val trigger = if (delayMs > 0) {
            platform.UserNotifications.UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(delayMs / 1000.0, false)
        } else {
            null
        }
        val request = platform.UserNotifications.UNNotificationRequest.requestWithIdentifier(
            identifier = key, content = content, trigger = trigger,
        )
        platform.UserNotifications.UNUserNotificationCenter.currentNotificationCenter()
            .addNotificationRequest(request, null)
    }

    override fun openUrl(url: String): Boolean {
        val u = NSURL.URLWithString(url) ?: return false
        runOnMain { UIApplication.sharedApplication.openURL(u, options = emptyMap<Any?, Any>(), completionHandler = null) }
        return true
    }
}
