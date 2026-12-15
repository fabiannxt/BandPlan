package io.github.fabiannxt.bandplan.data

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Bausteine, die jedes System selbst mitbringt (Android: Java-Krypto, iPhone: Apple-Krypto).
 * AES-GCM: Ergebnis = verschlüsselte Daten + 16 Byte Prüfwert.
 */
internal expect object Platform {
    fun randomBytes(n: Int): ByteArray
    fun sha256(data: ByteArray): ByteArray
    fun aesGcmEncrypt(key: ByteArray, iv: ByteArray, plain: ByteArray): ByteArray
    /** null, wenn Schlüssel falsch oder Daten verändert. */
    fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray?
}

/**
 * Ende-zu-Ende-Verschlüsselung mit AES-256-GCM.
 * Der Server sieht nur die Raum-Kennung und unlesbare Daten.
 * Format (auf allen Systemen gleich): Base64url ohne „=“, 12 Byte IV vorne.
 */
@OptIn(ExperimentalEncodingApi::class)
object Crypto {
    private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

    fun newKey(): String = b64(Platform.randomBytes(32))

    fun isValidKey(key: String): Boolean =
        runCatching { unb64(key).size == 32 }.getOrDefault(false)

    /** Raum-Kennung für den Server. Aus ihr lässt sich der Schlüssel nicht berechnen. */
    fun roomId(key: String): String = hex(Platform.sha256("bandplan-raum:$key".encodeToByteArray()))

    fun encrypt(key: String, plain: String): String = b64(encryptBytes(key, plain.encodeToByteArray()))

    /** Gibt null zurück, wenn der Schlüssel nicht passt oder die Daten verändert wurden. */
    fun decrypt(key: String, data: String): String? =
        runCatching { decryptBytes(key, unb64(data))?.decodeToString() }.getOrNull()

    /** Datei verschlüsseln: 12 Byte IV + verschlüsselte Daten + 16 Byte Prüfwert. */
    fun encryptBytes(key: String, plain: ByteArray): ByteArray {
        val iv = Platform.randomBytes(12)
        return iv + Platform.aesGcmEncrypt(unb64(key), iv, plain)
    }

    fun decryptBytes(key: String, data: ByteArray): ByteArray? = runCatching {
        if (data.size < 12 + 16) return null
        Platform.aesGcmDecrypt(unb64(key), data.copyOfRange(0, 12), data.copyOfRange(12, data.size))
    }.getOrNull()

    /** Zufällige Kennung aus 32 Hex-Zeichen. */
    fun randomHex(): String = hex(Platform.randomBytes(16))

    fun b64(b: ByteArray): String = base64.encode(b)
    fun unb64(s: String): ByteArray = base64.decode(s)

    private fun hex(b: ByteArray): String = b.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
