package io.github.fabiannxt.bandplan.data

import java.net.URLDecoder
import java.net.URLEncoder

data class Invite(val name: String, val key: String)

/** Einladungslinks der Form bandplan://beitreten?n=…&k=… */
object InviteLink {
    private const val PREFIX = "bandplan://beitreten?"

    fun create(invite: Invite): String =
        PREFIX + "n=${enc(invite.name)}&k=${invite.key}"

    /** Findet den Link auch mitten in einer weitergeleiteten Nachricht. */
    fun parse(text: String): Invite? {
        val start = text.indexOf(PREFIX)
        if (start < 0) return null
        val query = text.substring(start + PREFIX.length).takeWhile { !it.isWhitespace() }
        val params = query.split("&").mapNotNull { part ->
            val pair = part.split("=", limit = 2)
            if (pair.size == 2) pair[0] to dec(pair[1]) else null
        }.toMap()
        val name = params["n"]?.trim().orEmpty()
        val key = params["k"].orEmpty()
        if (name.isEmpty() || !Crypto.isValidKey(key)) return null
        return Invite(name, key)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault("")
}
