@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package io.github.fabiannxt.bandplan.data

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSNumber
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionWebSocketMessage
import platform.Foundation.NSURLSessionWebSocketTask
import platform.Foundation.create
import platform.Foundation.currentLocale
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.posix.memcpy

// iPhone: Internet (NSURLSession), Dateien (NSFileManager), Warten und Land.

fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

fun NSData.toByteArray(): ByteArray {
    val n = length.toInt()
    if (n == 0) return ByteArray(0)
    val out = ByteArray(n)
    out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private class Holder {
    var response: HttpResponse? = null
    var error: NetException? = null
}

private fun netError(e: NSError): NetException = when (e.code) {
    -1009L, -1003L, -1004L, -1005L -> NetException(noInternet = true) // kein Internet / Server unbekannt
    -1001L -> NetException(timeout = true)
    else -> NetException()
}

actual object Net {
    actual fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        contentType: String?,
        long: Boolean,
    ): HttpResponse {
        val nsUrl = NSURL.URLWithString(url) ?: throw NetException()
        val req = NSMutableURLRequest(
            uRL = nsUrl,
            cachePolicy = NSURLRequestReloadIgnoringLocalCacheData,
            timeoutInterval = if (long) 300.0 else 20.0,
        )
        req.setHTTPMethod(method)
        headers.forEach { (k, v) -> req.setValue(v, forHTTPHeaderField = k) }
        if (contentType != null) req.setValue(contentType, forHTTPHeaderField = "Content-Type")
        if (body != null) req.setHTTPBody(body.toNSData())
        val done = dispatch_semaphore_create(0)
        val holder = Holder()
        NSURLSession.sharedSession.dataTaskWithRequest(req) { data, response, error ->
            if (error != null) {
                holder.error = netError(error)
            } else {
                val http = response as? NSHTTPURLResponse
                val hdrs = http?.allHeaderFields?.entries
                    ?.associate { (k, v) -> k.toString().lowercase() to v.toString() } ?: emptyMap()
                holder.response = HttpResponse(http?.statusCode?.toInt() ?: 0, data?.toByteArray() ?: ByteArray(0), hdrs)
            }
            dispatch_semaphore_signal(done)
        }.resume()
        dispatch_semaphore_wait(done, DISPATCH_TIME_FOREVER)
        holder.error?.let { throw it }
        return holder.response ?: throw NetException()
    }

    actual fun webSocket(url: String, listener: WebSocketListener): WebSocketConnection {
        val task: NSURLSessionWebSocketTask = NSURLSession.sharedSession.webSocketTaskWithURL(NSURL.URLWithString(url)!!)
        var closed = false
        fun close() {
            if (closed) return
            closed = true
            listener.onClosed()
        }
        fun receive() {
            task.receiveMessageWithCompletionHandler { message, error ->
                if (error != null) {
                    close()
                } else {
                    message?.string?.let(listener::onMessage)
                    receive()
                }
            }
        }
        task.resume()
        receive()
        // Nachrichten vor dem Verbindungsaufbau stellt URLSession selbst hinten an
        listener.onOpen()
        return object : WebSocketConnection {
            override fun send(text: String) {
                task.sendMessage(NSURLSessionWebSocketMessage(text)) { error -> if (error != null) close() }
            }
            override fun close() {
                closed = true
                task.cancel()
            }
        }
    }
}

actual object LocalFiles {
    private val fm get() = NSFileManager.defaultManager

    actual fun exists(path: String): Boolean = fm.fileExistsAtPath(path)

    actual fun length(path: String): Long =
        (fm.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L

    actual fun readBytes(path: String): ByteArray? = NSData.dataWithContentsOfFile(path)?.toByteArray()

    actual fun writeAtomic(path: String, data: ByteArray) {
        data.toNSData().writeToFile(path, atomically = true)
    }

    actual fun append(path: String, text: String) {
        writeAtomic(path, (readBytes(path) ?: ByteArray(0)) + text.encodeToByteArray())
    }

    actual fun rename(from: String, to: String): Boolean {
        if (fm.fileExistsAtPath(to)) fm.removeItemAtPath(to, null)
        return fm.moveItemAtPath(from, toPath = to, error = null)
    }

    actual fun delete(path: String) {
        fm.removeItemAtPath(path, null)
    }

    actual fun mkdirs(dir: String) {
        fm.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
    }

    actual fun list(dir: String): Map<String, Long> =
        (fm.contentsOfDirectoryAtPath(dir, null) ?: emptyList<Any?>()).mapNotNull { it as? String }.associateWith { name ->
            val date = fm.attributesOfItemAtPath("$dir/$name", null)?.get(NSFileModificationDate) as? NSDate
            ((date?.timeIntervalSince1970 ?: 0.0) * 1000).toLong()
        }
}

actual fun sleepMs(ms: Long) = NSThread.sleepForTimeInterval(ms / 1000.0)

actual fun countryCode(): String = NSLocale.currentLocale.objectForKey(NSLocaleCountryCode) as? String ?: ""
