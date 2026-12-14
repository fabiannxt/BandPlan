package io.github.fabiannxt.bandplan.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Ende-zu-Ende-Verschlüsselung mit AES-256-GCM.
 * Der Server sieht nur die Raum-Kennung und unlesbare Daten.
 */
object Crypto {
    private val random = SecureRandom()

    fun newKey(): String = b64(ByteArray(32).also(random::nextBytes))

    fun isValidKey(key: String): Boolean =
        runCatching { unb64(key).size == 32 }.getOrDefault(false)

    /** Raum-Kennung für den Server. Aus ihr lässt sich der Schlüssel nicht berechnen. */
    fun roomId(key: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("bandplan-raum:$key".toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun encrypt(key: String, plain: String): String {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(unb64(key), "AES"), GCMParameterSpec(128, iv))
        return b64(iv + cipher.doFinal(plain.toByteArray()))
    }

    /** Gibt null zurück, wenn der Schlüssel nicht passt oder die Daten verändert wurden. */
    fun decrypt(key: String, data: String): String? = try {
        val bytes = unb64(data)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(unb64(key), "AES"),
            GCMParameterSpec(128, bytes, 0, 12),
        )
        String(cipher.doFinal(bytes, 12, bytes.size - 12))
    } catch (e: Exception) {
        null
    }

    private fun b64(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun unb64(s: String): ByteArray = Base64.getUrlDecoder().decode(s)
}
