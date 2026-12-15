package io.github.fabiannxt.bandplan.data

/**
 * iPhone: Internet (NSURLSession), Dateien (NSFileManager), Warten und Land.
 * Kommt in Schritt 3 des iPhone-Umbaus – dann mit Mac-Build auf GitHub geprüft.
 */
actual object Net {
    actual fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        contentType: String?,
        long: Boolean,
    ): HttpResponse = TODO("iPhone: folgt in Schritt 3")

    actual fun webSocket(url: String, listener: WebSocketListener): WebSocketConnection =
        TODO("iPhone: folgt in Schritt 3")
}

actual object LocalFiles {
    actual fun exists(path: String): Boolean = TODO("iPhone: folgt in Schritt 3")
    actual fun length(path: String): Long = TODO("iPhone: folgt in Schritt 3")
    actual fun readBytes(path: String): ByteArray? = TODO("iPhone: folgt in Schritt 3")
    actual fun writeAtomic(path: String, data: ByteArray): Unit = TODO("iPhone: folgt in Schritt 3")
    actual fun append(path: String, text: String): Unit = TODO("iPhone: folgt in Schritt 3")
    actual fun rename(from: String, to: String): Boolean = TODO("iPhone: folgt in Schritt 3")
    actual fun delete(path: String): Unit = TODO("iPhone: folgt in Schritt 3")
    actual fun mkdirs(dir: String): Unit = TODO("iPhone: folgt in Schritt 3")
    actual fun list(dir: String): Map<String, Long> = TODO("iPhone: folgt in Schritt 3")
}

actual fun sleepMs(ms: Long): Unit = TODO("iPhone: folgt in Schritt 3")

actual fun countryCode(): String = TODO("iPhone: folgt in Schritt 3")
