package io.github.fabiannxt.bandplan.data

data class Invite(
    val name: String,
    val key: String,
    val founderKey: String,
    /** Eigene Datenbank der Band; null = BandPlan-Datenbank */
    val server: DbServer? = null,
)

/**
 * Einladungslinks der Form bandplan://beitreten?n=…&k=…&f=…
 * Bands mit eigener Datenbank: bandplan://eigene-db?…&s=Projekt&a=Schlüssel. Bewusst eine andere
 * Form: Versionen vor 0.18.0 würden die Datenbank sonst übersehen und auf der falschen landen.
 */
object InviteLink {
    /** Test-App: bandplantest://…, echte App: bandplan://… (siehe [AppConfig]) */
    private val PREFIX get() = "${AppConfig.scheme}://beitreten?"
    private const val PART = "://beitreten?"
    private const val OWN_PART = "://eigene-db?"

    fun create(invite: Invite): String =
        if (invite.server == null) PREFIX + "n=${enc(invite.name)}&k=${invite.key}&f=${invite.founderKey}"
        else AppConfig.scheme + OWN_PART + "n=${enc(invite.name)}&k=${invite.key}&f=${invite.founderKey}" +
            "&s=${invite.server.ref}&a=${enc(invite.server.key)}"

    /** Findet den Link auch mitten in einer weitergeleiteten Nachricht. */
    fun parse(text: String): Invite? {
        val part = listOf(PART, OWN_PART).firstOrNull { it in text } ?: return null
        val query = text.substring(text.indexOf(part) + part.length).takeWhile { !it.isWhitespace() }
        val params = query.split("&").mapNotNull { part ->
            val pair = part.split("=", limit = 2)
            if (pair.size == 2) pair[0] to dec(pair[1]) else null
        }.toMap()
        val name = params["n"]?.trim().orEmpty()
        val key = params["k"].orEmpty()
        val founder = params["f"].orEmpty()
        if (name.isEmpty() || !Crypto.isValidKey(key) || !Sign.isValidPublicKey(founder)) return null
        // Eigene Datenbank: ohne gültige Angaben lieber ablehnen als auf der falschen landen
        val server = if (part == OWN_PART) {
            OwnServer.of(params["s"].orEmpty(), params["a"].orEmpty()) ?: return null
        } else null
        return Invite(name, key, founder, server)
    }

    internal fun enc(s: String) = UrlCodec.encode(s)
    internal fun dec(s: String) = UrlCodec.decode(s)
}
