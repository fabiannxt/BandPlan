package io.github.fabiannxt.bandplan.data

/**
 * iPhone: Apple-Krypto. Kommt in Schritt 2 des iPhone-Umbaus
 * (gleiches Format wie Android, mit Prüftest gegen die Android-Seite).
 */
internal actual object Platform {
    actual fun randomBytes(n: Int): ByteArray = TODO("iPhone: folgt in Schritt 2")
    actual fun sha256(data: ByteArray): ByteArray = TODO("iPhone: folgt in Schritt 2")
    actual fun aesGcmEncrypt(key: ByteArray, iv: ByteArray, plain: ByteArray): ByteArray = TODO("iPhone: folgt in Schritt 2")
    actual fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray? = TODO("iPhone: folgt in Schritt 2")
}
