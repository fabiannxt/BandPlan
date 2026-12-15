package io.github.fabiannxt.bandplan.data

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.random.CryptographyRandom

/** iPhone: Apple-Krypto (CryptoKit) über cryptography-kotlin – gleiches Format wie Android. */
@OptIn(DelicateCryptographyApi::class)
internal actual object Platform {
    private val provider get() = CryptographyProvider.Default

    actual fun randomBytes(n: Int): ByteArray = CryptographyRandom.nextBytes(n)

    actual fun sha256(data: ByteArray): ByteArray = provider.get(SHA256).hasher().hashBlocking(data)

    private fun key(key: ByteArray) =
        provider.get(AES.GCM).keyDecoder().decodeFromByteArrayBlocking(AES.Key.Format.RAW, key)

    actual fun aesGcmEncrypt(key: ByteArray, iv: ByteArray, plain: ByteArray): ByteArray =
        key(key).cipher().encryptWithIvBlocking(iv, plain)

    actual fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray? =
        runCatching { key(key).cipher().decryptWithIvBlocking(iv, data) }.getOrNull()
}
