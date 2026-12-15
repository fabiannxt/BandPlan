package io.github.fabiannxt.bandplan.data

data class Invite(val name: String, val key: String, val founderKey: String)

/** Einladungslinks der Form bandplan://beitreten?n=…&k=…&f=… */
object InviteLink {
    /** Test-App: „bandplantest“, echte App: „bandplan“ – setzt die App beim Start. */
    var scheme = "bandplan"
    private val PREFIX get() = "$scheme://beitreten?"
    private const val PART = "://beitreten?"

    fun create(invite: Invite): String =
        PREFIX + "n=${enc(invite.name)}&k=${invite.key}&f=${invite.founderKey}"

    /** Findet den Link auch mitten in einer weitergeleiteten Nachricht. */
    fun parse(text: String): Invite? {
        val start = text.indexOf(PART)
        if (start < 0) return null
        val query = text.substring(start + PART.length).takeWhile { !it.isWhitespace() }
        val params = query.split("&").mapNotNull { part ->
            val pair = part.split("=", limit = 2)
            if (pair.size == 2) pair[0] to dec(pair[1]) else null
        }.toMap()
        val name = params["n"]?.trim().orEmpty()
        val key = params["k"].orEmpty()
        val founder = params["f"].orEmpty()
        if (name.isEmpty() || !Crypto.isValidKey(key) || !Sign.isValidPublicKey(founder)) return null
        return Invite(name, key, founder)
    }

    /** Wie Javas URLEncoder (UTF-8): Leerzeichen → „+“, sonst %XX außer a–z, A–Z, 0–9, . - * _ */
    internal fun enc(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = (b.toInt() and 0xff)
            val ch = c.toChar()
            when {
                ch.isLetterOrDigit() && c < 128 || ch in ".-*_" -> append(ch)
                ch == ' ' -> append('+')
                else -> append('%').append(c.toString(16).uppercase().padStart(2, '0'))
            }
        }
    }

    internal fun dec(s: String): String = runCatching {
        val out = ArrayList<Byte>()
        var i = 0
        while (i < s.length) {
            when (val ch = s[i]) {
                '+' -> { out += ' '.code.toByte(); i++ }
                '%' -> { out += s.substring(i + 1, i + 3).toInt(16).toByte(); i += 3 }
                else -> { ch.toString().encodeToByteArray().forEach { out += it }; i++ }
            }
        }
        out.toByteArray().decodeToString()
    }.getOrDefault("")
}
