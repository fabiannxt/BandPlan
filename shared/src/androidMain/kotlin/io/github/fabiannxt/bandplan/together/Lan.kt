package io.github.fabiannxt.bandplan.together

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

/** Eine Verbindung: jedes Paket mit vorangestellter Länge. */
internal class SocketConn(private val socket: Socket, private val events: LanEvents) : LanConn {
    private val out = DataOutputStream(socket.getOutputStream().buffered(1 shl 16))
    @Volatile private var open = true

    fun start() {
        TogetherDevice.thread("Aufnahme-Verbindung") {
            runCatching {
                val input = DataInputStream(socket.getInputStream().buffered(1 shl 16))
                while (open) {
                    val n = input.readInt()
                    if (n !in 1..MAX_FRAME) break
                    val data = ByteArray(n)
                    input.readFully(data)
                    events.frame(this, data)
                }
            }
            close()
            events.closed(this)
        }
    }

    override fun send(data: ByteArray): Boolean = open && runCatching {
        synchronized(out) {
            out.writeInt(data.size)
            out.write(data)
            out.flush()
        }
    }.onFailure { close() }.isSuccess

    override fun close() {
        open = false
        runCatching { socket.close() }
    }

    companion object {
        const val MAX_FRAME = 1 shl 20
        /** So lange darf nichts kommen (alle 2 s geht ein Lebenszeichen hin und her) */
        const val SILENCE_MS = 12_000

        fun prepare(s: Socket) {
            s.tcpNoDelay = true
            s.soTimeout = SILENCE_MS
        }
    }
}

/** Eigene IPv4-Adressen im Heimnetz oder Hotspot, ohne Mobilfunk und VPN. */
internal fun localAddresses(): List<Inet4Address> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isPointToPoint && SKIP.none { s -> it.name.startsWith(s) } }
        .flatMap { it.inetAddresses.toList() }
        .filterIsInstance<Inet4Address>()
        .filter { it.isSiteLocalAddress }
        .take(4)
}.getOrDefault(emptyList())

private val SKIP = listOf("rmnet", "ccmni", "pdp", "tun", "ppp", "v4-", "clat", "dummy", "docker", "veth")

/** Verbindungen annehmen und Suchanfragen beantworten (für beide Geräte gleich). */
internal class LanHost {
    private var server: ServerSocket? = null
    private var responder: DatagramSocket? = null

    @Synchronized
    fun serve(events: LanEvents): Int {
        stopServing()
        fun open(port: Int) = runCatching {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(port))
            }
        }.getOrNull()
        val s = open(LAN_PORT) ?: open(0) ?: return 0
        server = s
        TogetherDevice.thread("Aufnahme-Anmeldung") {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                runCatching {
                    SocketConn.prepare(c)
                    val conn = SocketConn(c, events)
                    events.opened(conn)
                    conn.start()
                }.onFailure { runCatching { c.close() } }
            }
        }
        return s.localPort
    }

    @Synchronized
    fun stopServing() {
        runCatching { server?.close() }
        server = null
    }

    @Synchronized
    fun answer(reply: (ByteArray) -> ByteArray?) {
        stopAnswering()
        val s = runCatching {
            DatagramSocket(null as java.net.SocketAddress?).apply {
                reuseAddress = true
                bind(InetSocketAddress(LAN_PORT))
            }
        }.getOrNull() ?: return
        responder = s
        TogetherDevice.thread("Aufnahme-Suche") {
            val buf = ByteArray(2048)
            while (!s.isClosed) {
                val p = DatagramPacket(buf, buf.size)
                if (runCatching { s.receive(p) }.isFailure) {
                    if (s.isClosed) break
                    continue
                }
                val answer = runCatching { reply(p.data.copyOf(p.length)) }.getOrNull() ?: continue
                runCatching { s.send(DatagramPacket(answer, answer.size, p.address, p.port)) }
            }
        }
    }

    @Synchronized
    fun stopAnswering() {
        runCatching { responder?.close() }
        responder = null
    }
}

/**
 * Suchanfrage an alle Adressen des eigenen WLANs. Auch einzeln an jede (nicht nur als Rundruf): Viele Router
 * und Handys verschlucken Rundrufe.
 */
internal fun searchWith(socket: DatagramSocket, query: ByteArray, waitMs: Long, onReply: (ByteArray) -> Unit) {
    socket.use { s ->
        runCatching { s.broadcast = true }
        fun send(a: InetAddress) { runCatching { s.send(DatagramPacket(query, query.size, a, LAN_PORT)) } }
        localAddresses().forEach { own ->
            val b = own.address
            for (last in 255 downTo 1) if (last != (b[3].toInt() and 0xff)) {
                send(InetAddress.getByAddress(byteArrayOf(b[0], b[1], b[2], last.toByte())))
            }
        }
        val end = System.nanoTime() + waitMs * 1_000_000
        val buf = ByteArray(4096)
        while (true) {
            val left = (end - System.nanoTime()) / 1_000_000
            if (left <= 0) break
            s.soTimeout = left.toInt().coerceAtLeast(1)
            val p = DatagramPacket(buf, buf.size)
            if (runCatching { s.receive(p) }.isFailure) {
                if (System.nanoTime() >= end) break
                continue
            }
            onReply(p.data.copyOf(p.length))
        }
    }
}

actual object Lan {
    private val host = LanHost()

    actual fun addresses(): List<String> = localAddresses().mapNotNull { it.hostAddress }
    actual fun serve(events: LanEvents): Int = host.serve(events)
    actual fun stopServing() = host.stopServing()
    actual fun answer(reply: (ByteArray) -> ByteArray?) = host.answer(reply)
    actual fun stopAnswering() = host.stopAnswering()

    /**
     * WLAN-Netze des Handys. Hat das WLAN kein Internet (z. B. ein Hotspot im Keller), schickt Android sonst
     * alles über Mobilfunk – darum die Verbindung fest ans WLAN binden.
     */
    private fun wifi(): List<android.net.Network> = runCatching {
        val cm = TogetherDevice.app?.getSystemService(android.net.ConnectivityManager::class.java) ?: return emptyList()
        @Suppress("DEPRECATION")
        cm.allNetworks.filter {
            val c = cm.getNetworkCapabilities(it)
            c != null && !c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) &&
                (c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))
        }
    }.getOrDefault(emptyList())

    actual fun connect(host: String, port: Int, events: LanEvents): LanConn? {
        // Zuletzt ohne feste Bindung: nötig, wenn dieses Handy selbst der Hotspot ist
        for (net in wifi() + null) {
            val conn = runCatching {
                val s = Socket()
                net?.bindSocket(s)
                s.connect(InetSocketAddress(host, port), 2_500)
                SocketConn.prepare(s)
                SocketConn(s, events)
            }.getOrNull() ?: continue
            events.opened(conn)
            conn.start()
            return conn
        }
        return null
    }

    actual fun search(query: ByteArray, waitMs: Long, onReply: (ByteArray) -> Unit) {
        val nets = wifi() + null
        for (net in nets) runCatching {
            val s = DatagramSocket()
            net?.bindSocket(s)
            searchWith(s, query, waitMs / nets.size, onReply)
        }
    }
}
