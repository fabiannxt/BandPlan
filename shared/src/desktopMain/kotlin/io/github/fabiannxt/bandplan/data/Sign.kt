package io.github.fabiannxt.bandplan.data

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Digitale Unterschriften in der Windows-App (in Java eingebaut, wie Android). */
actual object Sign {
    actual fun newKeyPair(): Pair<String, String> {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        return b64(pair.private.encoded) to b64(pair.public.encoded)
    }

    actual fun sign(priv: String, text: String): String {
        val s = Signature.getInstance("SHA256withECDSA")
        s.initSign(KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(unb64(priv))))
        s.update(text.toByteArray())
        return b64(s.sign())
    }

    actual fun verify(pub: String, text: String, sig: String): Boolean = runCatching {
        val s = Signature.getInstance("SHA256withECDSA")
        s.initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(pub))))
        s.update(text.toByteArray())
        s.verify(unb64(sig))
    }.getOrDefault(false)

    actual fun isValidPublicKey(pub: String): Boolean = runCatching {
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(pub)))
    }.isSuccess

    private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun unb64(s: String) = Base64.getUrlDecoder().decode(s)
}
