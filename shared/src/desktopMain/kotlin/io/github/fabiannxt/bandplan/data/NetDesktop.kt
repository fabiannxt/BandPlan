package io.github.fabiannxt.bandplan.data

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Windows-App: OkHttp (wie auf Android). */
actual object Net {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    // Große Dateien: längere Wartezeiten
    private val longClient: OkHttpClient = client.newBuilder()
        .writeTimeout(5, TimeUnit.MINUTES)
        .readTimeout(5, TimeUnit.MINUTES)
        .build()

    actual fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        contentType: String?,
        long: Boolean,
    ): HttpResponse {
        val b = Request.Builder().url(url)
        headers.forEach { (k, v) -> b.header(k, v) }
        val rb = body?.toRequestBody(contentType?.toMediaTypeOrNull())
        when {
            method == "GET" -> b.get()
            rb == null && method in setOf("POST", "PUT", "PATCH") -> b.method(method, ByteArray(0).toRequestBody(null))
            else -> b.method(method, rb)
        }
        return try {
            (if (long) longClient else client).newCall(b.build()).execute().use { r ->
                HttpResponse(
                    r.code,
                    r.body?.bytes() ?: ByteArray(0),
                    r.headers.names().associate { it.lowercase() to (r.header(it) ?: "") },
                )
            }
        } catch (e: java.net.UnknownHostException) {
            throw NetException(noInternet = true, cause = e)
        } catch (e: java.net.SocketTimeoutException) {
            throw NetException(timeout = true, cause = e)
        } catch (e: java.io.IOException) {
            throw NetException(cause = e)
        } catch (e: IllegalArgumentException) {
            throw NetException(cause = e)
        }
    }

    actual fun webSocket(url: String, listener: WebSocketListener): WebSocketConnection {
        val ws = client.newWebSocket(
            Request.Builder().url(url).build(),
            object : okhttp3.WebSocketListener() {
                override fun onOpen(webSocket: okhttp3.WebSocket, response: Response) = listener.onOpen()
                override fun onMessage(webSocket: okhttp3.WebSocket, text: String) = listener.onMessage(text)
                override fun onClosed(webSocket: okhttp3.WebSocket, code: Int, reason: String) = listener.onClosed()
                override fun onFailure(webSocket: okhttp3.WebSocket, t: Throwable, response: Response?) =
                    listener.onClosed()
            },
        )
        return object : WebSocketConnection {
            override fun send(text: String) { ws.send(text) }
            override fun close() { ws.close(1000, null) }
        }
    }
}

/** Windows-App: java.io.File. */
actual object LocalFiles {
    actual fun exists(path: String) = File(path).exists()
    actual fun length(path: String) = File(path).length()
    actual fun readBytes(path: String): ByteArray? = File(path).takeIf { it.exists() }?.readBytes()
    actual fun writeAtomic(path: String, data: ByteArray) {
        val tmp = File("$path.tmp")
        tmp.writeBytes(data)
        // Windows: renameTo scheitert, wenn das Ziel schon existiert → ersetzen
        move(tmp, File(path))
    }
    actual fun append(path: String, text: String) = File(path).appendText(text)
    actual fun rename(from: String, to: String) = move(File(from), File(to))

    private fun move(from: File, to: File): Boolean = try {
        try {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        true
    } catch (e: java.io.IOException) {
        false
    }
    actual fun delete(path: String) { File(path).delete() }
    actual fun mkdirs(dir: String) { File(dir).mkdirs() }
    actual fun list(dir: String): Map<String, Long> =
        File(dir).listFiles()?.associate { it.name to it.lastModified() } ?: emptyMap()
}

actual fun sleepMs(ms: Long) = Thread.sleep(ms)

actual fun countryCode(): String = Locale.getDefault().country
