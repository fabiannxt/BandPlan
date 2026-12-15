package io.github.fabiannxt.bandplan.data

/**
 * Digitale Unterschriften auf dem iPhone.
 * Kommt in Schritt 2 des iPhone-Umbaus (gleiches Format wie Android, mit Prüftest).
 */
actual object Sign {
    actual fun newKeyPair(): Pair<String, String> = TODO("iPhone: folgt in Schritt 2")
    actual fun sign(priv: String, text: String): String = TODO("iPhone: folgt in Schritt 2")
    actual fun verify(pub: String, text: String, sig: String): Boolean = TODO("iPhone: folgt in Schritt 2")
    actual fun isValidPublicKey(pub: String): Boolean = TODO("iPhone: folgt in Schritt 2")
}
