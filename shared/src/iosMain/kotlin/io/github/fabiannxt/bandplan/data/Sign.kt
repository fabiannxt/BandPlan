package io.github.fabiannxt.bandplan.data

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.EC
import dev.whyoleg.cryptography.algorithms.ECDSA
import dev.whyoleg.cryptography.algorithms.SHA256

/**
 * Digitale Unterschriften auf dem iPhone (ECDSA P-256 über Apple-Krypto).
 * Gleiches Format wie Android: privat PKCS#8, öffentlich X.509, Unterschrift DER, alles Base64url.
 */
actual object Sign {
    private val ecdsa get() = CryptographyProvider.Default.get(ECDSA)

    actual fun newKeyPair(): Pair<String, String> {
        val pair = ecdsa.keyPairGenerator(EC.Curve.P256).generateKeyBlocking()
        return Crypto.b64(pair.privateKey.encodeToByteArrayBlocking(EC.PrivateKey.Format.DER)) to
            Crypto.b64(pair.publicKey.encodeToByteArrayBlocking(EC.PublicKey.Format.DER))
    }

    actual fun sign(priv: String, text: String): String {
        val key = ecdsa.privateKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PrivateKey.Format.DER, Crypto.unb64(priv))
        return Crypto.b64(
            key.signatureGenerator(SHA256, ECDSA.SignatureFormat.DER).generateSignatureBlocking(text.encodeToByteArray()),
        )
    }

    actual fun verify(pub: String, text: String, sig: String): Boolean {
        val r = runCatching {
            val key = ecdsa.publicKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PublicKey.Format.DER, Crypto.unb64(pub))
            key.signatureVerifier(SHA256, ECDSA.SignatureFormat.DER)
                .verifySignatureBlocking(text.encodeToByteArray(), Crypto.unb64(sig))
        }
        // Je nach Version liefert die Prüfung true/false oder wirft bei falscher Unterschrift
        return r.isSuccess && r.getOrNull() != false
    }

    actual fun isValidPublicKey(pub: String): Boolean = runCatching {
        ecdsa.publicKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PublicKey.Format.DER, Crypto.unb64(pub))
    }.isSuccess
}
