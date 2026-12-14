package io.github.fabiannxt.bandplan.data

import java.net.URLDecoder
import java.net.URLEncoder

data class Invite(val name: String, val server: String, val key: String)

/** Einladungslinks der Form bandplan://beitreten?n=…&s=…&k=… */
object InviteLink {
    private const val PREFIX = "bandplan://beitreten?"

    fun create(invite: Invite): String =
        PREFIX + "n=${enc(invite.name)}&s=${enc(invite.server)}&k=${invite.key}"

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
        val server = params["s"]?.trim().orEmpty()
        val key = params["k"].orEmpty()
        if (name.isEmpty() || !isServerAddress(server) || !Crypto.isValidKey(key)) return null
        return Invite(name, server, key)
    }

    fun isServerAddress(s: String): Boolean =
        (s.startsWith("wss://") && s.length > 6) || (s.startsWith("ws://") && s.length > 5)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault("")
}
