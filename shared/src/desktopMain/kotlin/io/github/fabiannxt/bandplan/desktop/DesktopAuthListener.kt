package io.github.fabiannxt.bandplan.desktop

import io.github.fabiannxt.bandplan.AppCore
import io.github.fabiannxt.bandplan.data.MusicAuth
import java.net.InetAddress
import java.net.ServerSocket

/**
 * Rücksprung nach der Spotify-/TIDAL-Anmeldung am PC: Der Browser ruft
 * http://127.0.0.1:43117/auth/<dienst>?code=… auf. Nur auf diesem PC erreichbar (127.0.0.1),
 * nimmt nichts anderes an. Diese Adresse muss bei Spotify/TIDAL als Weiterleitung eingetragen sein.
 */
object DesktopAuthListener {
    const val PORT = 43117

    fun start(core: AppCore) {
        val server = runCatching { ServerSocket(PORT, 4, InetAddress.getByName("127.0.0.1")) }.getOrNull() ?: return
        MusicAuth.loopbackPort = PORT
        Thread({
            while (true) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                runCatching {
                    s.soTimeout = 5000
                    val line = s.getInputStream().bufferedReader().readLine().orEmpty()
                    val path = line.split(' ').getOrNull(1).orEmpty()
                    val ok = path.startsWith("/auth/")
                    if (ok) core.finishMusicAuth("bandplan:/" + path)
                    val html = if (ok) {
                        "<html><meta charset='utf-8'><body style='font-family:sans-serif;padding:40px'>" +
                            "<h2>Fertig ✓</h2><p>Du kannst dieses Fenster schließen und zu BandPlan zurückkehren.</p></body></html>"
                    } else {
                        "<html><body>BandPlan</body></html>"
                    }
                    val bytes = html.toByteArray()
                    val out = s.getOutputStream()
                    out.write(
                        ("HTTP/1.1 ${if (ok) 200 else 404} OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray(),
                    )
                    out.write(bytes)
                    out.flush()
                }
                runCatching { s.close() }
            }
        }, "Anmeldung-Rücksprung").apply { isDaemon = true }.start()
    }
}
