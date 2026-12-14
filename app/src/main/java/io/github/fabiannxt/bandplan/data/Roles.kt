package io.github.fabiannxt.bandplan.data

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

enum class Role(val label: String) {
    FOUNDER("Gründer"),
    CO_FOUNDER("Co-Gründer"),
    MEMBER("Mitglied"),
}

/** Digitale Unterschriften (ECDSA P-256, in Android eingebaut). */
object Sign {
    fun newKeyPair(): Pair<String, String> {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        return b64(pair.private.encoded) to b64(pair.public.encoded)
    }

    fun sign(priv: String, text: String): String {
        val s = Signature.getInstance("SHA256withECDSA")
        s.initSign(KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(unb64(priv))))
        s.update(text.toByteArray())
        return b64(s.sign())
    }

    fun verify(pub: String, text: String, sig: String): Boolean = runCatching {
        val s = Signature.getInstance("SHA256withECDSA")
        s.initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(pub))))
        s.update(text.toByteArray())
        s.verify(unb64(sig))
    }.getOrDefault(false)

    fun isValidPublicKey(pub: String): Boolean = runCatching {
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(unb64(pub)))
    }.isSuccess

    private fun b64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun unb64(s: String) = Base64.getUrlDecoder().decode(s)
}

/**
 * Rollen in einer Band. Der Gründer steht fest (sein Schlüssel kommt mit der Einladung).
 * Co-Gründer werden durch unterschriebene Ernennungen bestimmt, die eine Kette
 * bis zum Gründer bilden müssen. Band-Einstellungen gelten nur mit Unterschrift
 * von Gründer oder Co-Gründer; auflösen darf nur der Gründer.
 */
object Roles {
    fun grantText(bandId: String, key: String) = "bandplan-ernennung:$bandId:$key"
    fun infoText(bandId: String, info: String) = "bandplan-info:$bandId:$info"

    /** Gründer und alle gültig ernannten Co-Gründer. */
    fun admins(bandId: String, founderKey: String, grants: List<Grant>): Set<String> {
        if (founderKey.isEmpty()) return emptySet()
        val accepted = mutableSetOf(founderKey)
        var changed = true
        while (changed) {
            changed = false
            for (g in grants) {
                if (g.key !in accepted && g.by in accepted &&
                    Sign.verify(g.by, grantText(bandId, g.key), g.sig)
                ) {
                    accepted += g.key
                    changed = true
                }
            }
        }
        return accepted
    }

    fun role(key: String, founderKey: String, admins: Set<String>): Role = when {
        key.isNotEmpty() && key == founderKey -> Role.FOUNDER
        key.isNotEmpty() && key in admins -> Role.CO_FOUNDER
        else -> Role.MEMBER
    }

    /** Prüft einen neuen Stand. Gibt ihn zurück, wenn er gültig und neuer ist. */
    fun accept(
        bandId: String,
        founderKey: String,
        current: BandInfo?,
        signed: SignedInfo,
        decode: (String) -> BandInfo?,
    ): BandInfo? {
        val info = decode(signed.info) ?: return null
        if (info.v <= (current?.v ?: 0)) return null
        if (signed.by !in admins(bandId, founderKey, info.grants)) return null
        if (!Sign.verify(signed.by, infoText(bandId, signed.info), signed.sig)) return null
        if (info.deleted && signed.by != founderKey) return null
        return info
    }

    /**
     * Neue Liste der Ernennungen für die Co-Gründer [keys].
     * Bestehende Ernennungen bleiben, solange ihre Kette hält; sonst ernennt [myKey] neu.
     */
    fun rebuildGrants(
        bandId: String,
        founderKey: String,
        old: List<Grant>,
        keys: Set<String>,
        myKey: String,
        myPriv: String,
    ): List<Grant> {
        var grants = old.filter { it.key in keys }
        val valid = admins(bandId, founderKey, grants)
        grants = grants.filter { it.key in valid }
        val missing = keys - valid
        return grants + missing.map { Grant(it, myKey, Sign.sign(myPriv, grantText(bandId, it))) }
    }
}
