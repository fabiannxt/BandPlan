package io.github.fabiannxt.bandplan.together

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.DemoFile
import io.github.fabiannxt.bandplan.data.LocalFiles
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Worker
import io.github.fabiannxt.bandplan.data.nowMs
import io.github.fabiannxt.bandplan.data.sleepMs
import io.github.fabiannxt.bandplan.ui.Loudness
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.Volatile
import kotlin.math.max
import kotlin.math.min

/**
 * Hauptschalter für „Zusammen aufnehmen“ (28.12.2026). false = die Funktion ist überall ausgeblendet; behaltene
 * Aufnahmen bleiben ganz normale Songideen und Demos. Zum vollständigen Entfernen siehe docs/OFFEN.md.
 */
const val TOGETHER_UI = true

/** Jemand aus der Band nimmt gerade auf, man kann beitreten. */
data class Offer(
    val sid: String, val bandId: String, val hostId: String, val hostName: String,
    val addrs: List<String>, val port: Int, val at: Long,
)

/** Die laufende Sitzung aus Sicht dieses Geräts. */
data class Session(
    val sid: String,
    val bandId: String,
    val host: Boolean,
    val hostId: String,
    val hostName: String,
    val connected: Boolean,
    /** Direkt im WLAN verbunden (sonst über das Internet) */
    val lan: Boolean = true,
    /** Seit wann vergeblich versucht wird, sich zu verbinden */
    val connectingSince: Long = 0,
    val me: Peer,
    val peers: List<Peer> = emptyList(),
    val soundcheck: Boolean = false,
    val preRoll: Boolean = false,
    val rehearsal: Boolean = false,
    val title: String = "",
    val bpm: Double = 0.0,
    val countIn: Boolean = false,
    /** Laufende Aufnahme, "" = keine */
    val recording: String = "",
    val since: Long = 0,
    /** Vorzählen: Zeitpunkt des ersten Takts; 0 = keins */
    val countTo: Long = 0,
    val marks: Int = 0,
    val addrs: List<String> = emptyList(),
) {
    val all: List<Peer> get() = listOf(me) + peers
}

data class TogetherState(
    val session: Session? = null,
    val offers: List<Offer> = emptyList(),
    val takes: List<Take> = emptyList(),
    /** Aufnahmen, die gerade ausgerichtet werden (0..1) */
    val working: Map<String, Float> = emptyMap(),
    /** Aufnahmen, die gerade in die Band hochgeladen werden: fertige / alle Spuren */
    val saving: Map<String, Pair<Int, Int>> = emptyMap(),
    val message: String? = null,
)

/** Was behalten werden soll. */
class KeepRequest(
    val title: String,
    val bpm: Double,
    /** null = neue Songidee, sonst Spuren zu dieser Demo */
    val demoId: String?,
    val tracks: List<Track>,
    val marks: List<TakeMark>,
    /** Aufnahme, aus der die Spuren stammen (für die gemerkten Mischpult-Einstellungen) */
    val takeId: String = "",
) {
    /** [source] = Mitglieds-ID in der Aufnahme */
    class Track(val name: String, val icon: String, val file: DemoFile, val source: String = "")
}

/** Was die Steuerung von der App braucht (im Test ersetzt). */
interface TogetherEnv {
    val dir: String
    fun me(): Profile?
    fun band(id: String): Band?
    fun bands(): List<Band>
    fun mic(): Mic = TogetherDevice.mic()
    /** Verschlüsselte Nachricht über das Sofort-Signal der Banddatenbank */
    fun signal(band: Band, text: String)
    fun upload(band: Band, path: String, ms: Long): DemoFile?
    fun uploadProblem(): String?
    fun download(band: Band, file: DemoFile): String?
    fun remove(band: Band, file: DemoFile)
    fun keep(band: Band, request: KeepRequest)
    /** App im Hintergrund weiterlaufen lassen (Android: Dienst mit Benachrichtigung) */
    fun keepAlive(on: Boolean, text: String)
    fun beforeRecording() {}
    /** Vier Schläge vorzählen; [started] mit der Gerätezeit des ersten Klicks, null = ging nicht */
    fun countIn(bpm: Double, started: (Long?) -> Unit) = started(null)
}

/**
 * Steuerung von „Zusammen aufnehmen“: Ein Gerät leitet die Sitzung, die anderen treten bei. Jedes nimmt sich selbst
 * auf und speichert zuerst bei sich; danach gehen die Spuren zum leitenden Gerät, das sie ausrichtet.
 * Alle Änderungen laufen nacheinander in [loop].
 */
class Together(private val env: TogetherEnv) {
    private val store = TakeStore(env.dir)
    private val render = Render(env.dir)
    private val state = MutableStateFlow(TogetherState())
    val ui: StateFlow<TogetherState> = state

    private val loop = Worker(1)
    private val heavy = Worker(1)
    private val rig = Rig { env.mic() }

    /** Verbindung dieses Mitspielers zum leitenden Gerät */
    @Volatile private var up: Channel? = null
    @Volatile private var offer: Offer? = null
    private var clock = ClockSync()
    private var clockTries = 0

    /** Nur beim leitenden Gerät: Mitspieler → Verbindung und letztes Lebenszeichen */
    private class Slot(var peer: Peer, var channel: Channel?, var seen: Long)
    private val slots = HashMap<String, Slot>()

    private val session get() = state.value.session
    val active: Boolean get() = session != null
    private var lastSignal = 0L
    private var lastOffer = 0L
    private var lastSave = 0L
    private val nonces = LinkedHashSet<String>()
    /** Zählt Sitzungen, damit Fäden einer alten nicht in der neuen weiterlaufen */
    @Volatile private var sessionNo = 0
    /** Ungefährer Abstand zur Uhr des leitenden Geräts aus der Startnachricht (falls kein Uhrenvergleich klappt) */
    private var roughOffset = 0L

    init {
        LocalFiles.mkdirs(env.dir)
        loop.execute { recover() }
    }

    private fun me(): Peer? = env.me()?.let { Peer(it.id, it.name) }
    private fun act(block: () -> Unit) = loop.execute(block)
    private fun set(change: (Session) -> Session) = state.update { s -> s.copy(session = s.session?.let(change)) }
    private fun say(text: String) = state.update { it.copy(message = text) }
    fun clearMessage() = state.update { it.copy(message = null) }

    private fun take(id: String) = state.value.takes.firstOrNull { it.id == id }
    private fun saveTake(t: Take) {
        store.save(t)
        state.update { s -> s.copy(takes = (s.takes.filter { it.id != t.id } + t).sortedByDescending { it.created }) }
    }
    private fun changeTake(id: String, change: (Take) -> Take) { take(id)?.let { saveTake(change(it)) } }

    /** Nach dem Start: Papierkorb leeren, unterbrochene Aufnahmen retten, Liegengebliebenes fertig machen. */
    private fun recover() {
        val all = store.load()
        val (gone, kept) = all.partition { store.expired(it) }
        gone.forEach { store.delete(it.id) }
        state.update { it.copy(takes = kept) }
        kept.filter { it.stopNs == 0L }.forEach { t ->
            val mine = t.parts.firstOrNull { it.memberId == env.me()?.id } ?: return@forEach
            val path = store.file(t.id, OWN)
            val frames = LocalFiles.length(path) / 2
            if (frames < Rig.RATE || mine.meta == null) {
                store.delete(t.id)
                state.update { s -> s.copy(takes = s.takes.filter { it.id != t.id }) }
                return@forEach
            }
            val meta = mine.meta.copy(frames = frames)
            val end = meta.startNs + (frames * NS_PER_FRAME * (1 + meta.drift)).toLong()
            saveTake(
                t.copy(
                    stopNs = end, title = t.title,
                    parts = t.parts.map { if (it.memberId == mine.memberId) it.copy(meta = meta, raw = OWN) else it },
                    problem = "Die App wurde während der Aufnahme beendet. Alles bis dahin ist da.",
                ),
            )
        }
        state.value.takes.filter { it.mine && !it.done && it.trashed == 0L && it.missing.isEmpty() }.forEach { process(it.id) }
    }

    // ───────── Sitzung beginnen und verlassen ─────────

    private fun freshSession(bandId: String, host: Boolean, hostId: String, hostName: String, sid: String, icon: String, label: String): Session? {
        val p = me() ?: return null
        return Session(
            sid, bandId, host, hostId, hostName, connected = host,
            connectingSince = nowMs(), me = p.copy(icon = icon, label = label),
        )
    }

    /** Neue Sitzung leiten. */
    fun host(bandId: String, icon: String, label: String) = act {
        if (active) return@act
        val m = me() ?: return@act
        val s = freshSession(bandId, true, m.id, m.name, Crypto.randomHex(), icon, label) ?: return@act
        slots.clear()
        val port = Lan.serve(hostEvents)
        state.update { it.copy(session = s.copy(addrs = Lan.addresses()), message = null) }
        offer = Offer(s.sid, bandId, m.id, m.name, s.addrs, port, nowMs())
        Lan.answer(::answerSearch)
        begin()
        lastOffer = 0
    }

    /** Bei [o] mitmachen. */
    fun join(o: Offer, icon: String, label: String) = act {
        if (active) return@act
        val s = freshSession(o.bandId, false, o.hostId, o.hostName, o.sid, icon, label) ?: return@act
        clock = ClockSync()
        clockTries = 0
        offer = o
        state.update { it.copy(session = s, message = null) }
        begin()
        val mine = sessionNo
        TogetherDevice.thread("Aufnahme-Beitritt") { connectLoop(mine) }
    }

    /** Mit eingetippter Adresse beitreten (falls die Suche nichts findet). */
    fun joinAddress(bandId: String, address: String, icon: String, label: String) {
        val host = address.trim().substringBefore(':')
        val port = address.substringAfter(':', "").trim().toIntOrNull() ?: LAN_PORT
        join(Offer("", bandId, "", "", listOf(host), port, nowMs()), icon, label)
    }

    private fun begin() {
        updateService()
        lastSave = 0
        val mine = ++sessionNo
        TogetherDevice.thread("Aufnahme-Takt") {
            var n = 0
            while (active && sessionNo == mine) {
                val round = n++
                act { tick(round) }
                sleepMs(250)
            }
        }
    }

    fun leave() = act {
        val s = session ?: return@act
        if (s.host) stopTake() else if (s.recording.isNotEmpty()) stopHere(s.recording, 0)
        if (s.host) {
            toAll(Msg("ende"))
            signal(s, Msg("weg", from = s.me.id, sid = s.sid))
            Lan.stopServing()
            Lan.stopAnswering()
            slots.values.forEach { it.channel?.let(::closeSoon) }
            slots.clear()
        } else {
            toHost(Msg("tschuess"))
            up?.let(::closeSoon)
            up = null
        }
        rig.close()
        offer = null
        state.update { it.copy(session = null) }
        updateService()
        // Fehlt noch etwas von anderen? Mit dem weitermachen, was da ist – sie können es später nachliefern
        if (s.host) state.value.takes.filter { it.mine && !it.done && it.trashed == 0L && it.stopNs > 0 && it.id !in state.value.working }
            .forEach { process(it.id) }
    }

    private fun closeSoon(c: Channel) = TogetherDevice.thread("Aufnahme-Ende") {
        sleepMs(300)
        c.close()
    }

    private fun updateService() {
        val s = session
        val band = s?.let { env.band(it.bandId)?.title }.orEmpty()
        env.keepAlive(s != null, when {
            s == null -> ""
            s.recording.isNotEmpty() -> "Aufnahme läuft · $band"
            else -> "Bereit zum Aufnehmen · $band"
        })
    }

    // ───────── Suchen ─────────

    /** Nachsehen, ob in [bandId] gerade jemand aufnimmt (blockiert kurz; im Hintergrund aufrufen). */
    fun look(bandId: String, online: Boolean) {
        val band = env.band(bandId) ?: return
        val mine = env.me()?.id ?: return
        val ask = Msg("wer", from = mine, n = Crypto.randomHex())
        if (online) env.signal(band, Crypto.encrypt(band.key, ask.pack()))
        Lan.search(Crypto.encryptBytes(band.key, ask.pack().encodeToByteArray()), 1_200) { data ->
            val m = Crypto.decryptBytes(band.key, data)?.decodeToString()?.let(::unpack)
            // Antwort muss zu genau dieser Frage gehören
            if (m != null && m.t == "hier" && m.n == ask.n) act { addOffer(band, m) }
        }
        act { state.update { s -> s.copy(offers = s.offers.filter { nowMs() - it.at < OFFER_MS }) } }
    }

    private fun offerMsg(n: String): Msg? {
        val o = offer ?: return null
        if (session?.host != true) return null
        return Msg("hier", from = o.hostId, sid = o.sid, text = o.hostName, n = n, addrs = Lan.addresses(), port = o.port)
    }

    private fun answerSearch(data: ByteArray): ByteArray? {
        val band = session?.let { env.band(it.bandId) } ?: return null
        val m = Crypto.decryptBytes(band.key, data)?.decodeToString()?.let(::unpack) ?: return null
        if (m.t != "wer") return null
        return offerMsg(m.n)?.let { Crypto.encryptBytes(band.key, it.pack().encodeToByteArray()) }
    }

    private fun addOffer(band: Band, m: Msg) {
        if (m.from == env.me()?.id || m.sid.isEmpty()) return
        // Name aus den Banddaten, nicht aus der Nachricht
        val name = band.members[m.from]?.name ?: m.text.take(60)
        val o = Offer(m.sid, band.id, m.from, name, m.addrs.take(6), m.port, nowMs())
        state.update { s -> s.copy(offers = s.offers.filter { it.hostId != o.hostId && nowMs() - it.at < OFFER_MS } + o) }
        // Adresse hat sich geändert (anderes WLAN)
        if (session?.host == false && session?.sid == o.sid) offer = o
    }

    // ───────── Verbindung ─────────

    private val hostEvents = object : LanEvents {
        private val open = HashMap<LanConn, Channel>()
        private val lock = kotlinx.atomicfu.locks.SynchronizedObject()
        override fun opened(conn: LanConn) {
            val key = session?.let { env.band(it.bandId)?.key }
            if (key == null) return conn.close()
            kotlinx.atomicfu.locks.synchronized(lock) { open[conn] = Channel(conn, key, server = true) }
        }
        override fun frame(conn: LanConn, data: ByteArray) {
            val c = kotlinx.atomicfu.locks.synchronized(lock) { open[conn] } ?: return conn.close()
            val ok = c.receive(data, { fromGuest(c, it) }, { incoming(c, it) }, {})
            if (!ok) conn.close()
        }
        override fun closed(conn: LanConn) {
            val c = kotlinx.atomicfu.locks.synchronized(lock) { open.remove(conn) } ?: return
            dropIncoming(c)
            act {
                val slot = slots[c.peer]
                if (slot?.channel === c) {
                    slot.channel = null
                    refreshPeers()
                }
            }
        }
    }

    /** Mitspieler: verbinden, bei Abbruch immer wieder; ohne WLAN über das Internet. */
    private fun connectLoop(no: Int) {
        var fails = 0
        while (session?.host == false && sessionNo == no) {
            if (up == null) {
                val o = offer ?: return
                val key = env.band(o.bandId)?.key ?: return
                val addrs = o.addrs.filter { it.isNotBlank() }
                if (o.port > 0) for (a in addrs) if (up == null) tryConnect(a, o.port, key)
                if (up == null) {
                    fails++
                    // Nach dem ersten Fehlversuch zusätzlich übers Internet anmelden
                    if (fails == 1 || fails % 5 == 0) act { sendHello() }
                    if (fails % 4 == 0) look(o.bandId, online = false)
                } else fails = 0
            }
            sleepMs(if (fails < 3) 1_000 else 3_000)
        }
    }

    private fun tryConnect(address: String, port: Int, key: String) {
        var channel: Channel? = null
        val events = object : LanEvents {
            override fun opened(conn: LanConn) { channel = Channel(conn, key, server = false) }
            override fun frame(conn: LanConn, data: ByteArray) {
                val c = channel ?: return
                val ok = c.receive(data, { fromHost(it, c) }, {}, {
                    up = c
                    act {
                        set { it.copy(lan = true) }
                        sendHello()
                    }
                })
                if (!ok) conn.close()
            }
            override fun closed(conn: LanConn) {
                if (up === channel) up = null
            }
        }
        val conn = Lan.connect(address, port, events) ?: return
        channel?.greet()
        // Auf die Antwort warten; meldet sich niemand mit unserem Bandschlüssel, weiter mit der nächsten Adresse
        for (i in 0 until 30) {
            if (channel?.ready == true) return
            sleepMs(100)
        }
        conn.close()
    }

    /** Beitritt melden, mit allen eigenen Spuren, die noch nicht angekommen sind. */
    private fun sendHello() {
        val s = session ?: return
        toHost(Msg("hallo", peer = s.me, list = state.value.takes.filter { !it.mine && it.delivered == 0L && it.stopNs != 0L }.map { it.id }))
    }

    private fun toHost(m: Msg) {
        val s = session ?: return
        val full = m.copy(from = s.me.id, sid = s.sid, to = s.hostId)
        if (up?.send(full) == true) return
        if (s.sid.isNotEmpty()) signal(s, full)
    }

    private fun toAll(m: Msg) {
        val s = session ?: return
        val full = m.copy(from = s.me.id, sid = s.sid)
        var rest = false
        slots.values.forEach { if (it.channel?.send(full) != true) rest = true }
        if (rest) signal(s, full)
    }

    private fun toGuest(id: String, m: Msg) {
        val s = session ?: return
        val full = m.copy(from = s.me.id, sid = s.sid, to = id)
        if (slots[id]?.channel?.send(full) != true) signal(s, full)
    }

    private val sender = Worker(1)
    private fun signal(s: Session, m: Msg) {
        val band = env.band(s.bandId) ?: return
        lastSignal = nowMs()
        val text = Crypto.encrypt(band.key, m.copy(n = Crypto.randomHex()).pack())
        sender.execute { env.signal(band, text) }
    }

    /** Nachricht über das Sofort-Signal der Banddatenbank. */
    fun onSignal(bandId: String, text: String) {
        val band = env.band(bandId) ?: return
        val m = Crypto.decrypt(band.key, text)?.let(::unpack) ?: return
        val mine = env.me()?.id ?: return
        if (m.from == mine || (m.to.isNotEmpty() && m.to != mine)) return
        act {
            // Jede Nachricht nur einmal
            if (!nonces.add(m.n)) return@act
            if (nonces.size > 500) nonces.remove(nonces.first())
            when (m.t) {
                "wer" -> if (session?.bandId == bandId) offerMsg(Crypto.randomHex())?.let { signal(session!!, it) }
                "hier" -> addOffer(band, m)
                "weg" -> state.update { s -> s.copy(offers = s.offers.filter { it.sid != m.sid }) }
                else -> {
                    val s = session ?: return@act
                    if (m.sid != s.sid) return@act
                    if (s.host) fromGuestNow(null, m) else if (m.from == s.hostId && up == null) fromHostNow(m)
                }
            }
        }
    }

    // ───────── Leitendes Gerät: Nachrichten der Mitspieler ─────────

    private fun fromGuest(c: Channel, m: Msg) {
        if (m.t == "uhr") {
            // Sofort antworten, nicht erst in die Warteschlange
            c.send(Msg("uhr", a = m.a, b = TogetherDevice.monoNs()))
            return
        }
        if (m.t == "datei") return openIncoming(c, m)
        if (m.t == "dateiende") return closeIncoming(c, m)
        act { fromGuestNow(c, m) }
    }

    private fun fromGuestNow(c: Channel?, m: Msg) {
        val s = session?.takeIf { it.host } ?: return
        val band = env.band(s.bandId) ?: return
        if (m.from.isEmpty() || m.from == s.me.id) return
        val slot = slots[m.from]
        slot?.seen = nowMs()
        when (m.t) {
            "hallo" -> {
                val p = m.peer ?: return
                val name = band.members[m.from]?.name ?: p.name.take(60)
                val clean = p.copy(id = m.from, name = name, lan = c != null)
                c?.peer = m.from
                val old = slot?.channel
                // Übers Internet angemeldet, obwohl das WLAN steht: WLAN behalten
                if (c == null && old != null) return
                if (old != null && old !== c) old.close()
                slots[m.from] = Slot(clean, c, nowMs())
                refreshPeers()
                toGuest(m.from, room())
                // Nachzügler: läuft schon eine Aufnahme, gleich mit einsteigen
                if (s.recording.isNotEmpty()) take(s.recording)?.let { t ->
                    addPart(t, clean)
                    toGuest(m.from, startMsg(t))
                }
                m.list.forEach { id ->
                    val part = take(id)?.parts?.firstOrNull { it.memberId == m.from }
                    when {
                        take(id) == null -> {}
                        part != null && (part.raw.isNotEmpty() || part.ready.isNotEmpty()) -> toGuest(m.from, Msg("da", id = id))
                        else -> toGuest(m.from, Msg("gib", id = id))
                    }
                }
            }
            "stand" -> m.peer?.let { p ->
                slot ?: return
                slot.peer = p.copy(id = m.from, name = slot.peer.name, lan = slot.channel != null)
                refreshPeers()
            }
            "uhr" -> toGuest(m.from, Msg("uhr", a = m.a, b = TogetherDevice.monoNs()))
            "bitte" -> when (m.text) {
                "start" -> if (s.recording.isEmpty()) startTake()
                "stopp" -> if (s.recording.isNotEmpty()) stopTake()
                "soundcheck" -> setSoundcheckNow(m.on)
            }
            "marke" -> addMark(m.a, m.from, slot?.peer?.name.orEmpty())
            "netzdatei" -> {
                val f = m.file ?: return
                val t = take(m.id) ?: return
                heavy.execute {
                    val path = env.download(band, f)
                    val name = "in-${safe(m.from)}.${if (f.ext.all { it.isLetterOrDigit() }) f.ext.take(5) else "m4a"}"
                    val data = path?.let(LocalFiles::readBytes)
                    if (data != null) {
                        LocalFiles.writeAtomic(store.file(t.id, name), data)
                        env.remove(band, f)
                        act { arrived(t.id, m.from, name, m) }
                    }
                }
            }
            "tschuess" -> {
                slots.remove(m.from)?.channel?.close()
                refreshPeers()
            }
        }
    }

    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' }.take(40)

    /** Gerade ankommende Datei je Verbindung */
    private class Incoming(val id: String, val name: String, val file: PcmFile, val size: Long, val msg: Msg)
    private val receiving = io.github.fabiannxt.bandplan.data.SyncMap<Channel, Incoming?>()

    private fun openIncoming(c: Channel, m: Msg) {
        dropIncoming(c)
        if (c.peer.isEmpty() || take(m.id)?.mine != true || m.a !in 1..MAX_FILE) return
        val name = "in-${safe(c.peer)}.m4a"
        val part = store.file(m.id, "$name.teil")
        LocalFiles.delete(part)
        runCatching { receiving[c] = Incoming(m.id, name, PcmFile(part), m.a, m) }
    }

    private fun incoming(c: Channel, data: ByteArray) {
        val f = receiving[c] ?: return
        if (f.file.bytes + data.size > f.size) return dropIncoming(c)
        runCatching { f.file.appendBytes(data, data.size) }.onFailure {
            dropIncoming(c)
            say("Auf diesem Gerät ist kein Platz mehr für die Spuren der anderen.")
        }
    }

    private fun closeIncoming(c: Channel, m: Msg) {
        val f = receiving[c] ?: return
        receiving[c] = null
        val whole = f.id == m.id && f.file.bytes == f.size
        f.file.close()
        val part = store.file(f.id, "${f.name}.teil")
        if (!whole) return LocalFiles.delete(part)
        LocalFiles.delete(store.file(f.id, f.name))
        LocalFiles.rename(part, store.file(f.id, f.name))
        val from = c.peer
        act { arrived(f.id, from, f.name, f.msg) }
    }

    private fun dropIncoming(c: Channel) {
        val f = receiving[c] ?: return
        receiving[c] = null
        runCatching { f.file.close() }
        LocalFiles.delete(store.file(f.id, "${f.name}.teil"))
    }

    private fun arrived(id: String, from: String, file: String, m: Msg) {
        val peer = m.peer
        toGuest(from, Msg("da", id = id))
        val t = take(id) ?: return
        val known = t.parts.firstOrNull { it.memberId == from }
        val part = (known ?: TakePart(from, peer?.name.orEmpty(), peer?.icon ?: "note", peer?.label ?: "Spur")).copy(raw = file, meta = m.meta, probe = m.probe)
        saveTake(t.copy(parts = t.parts.filter { it.memberId != from } + part))
        val next = take(id) ?: return
        // Alles da – oder ein Nachzügler zu einer schon fertigen Aufnahme
        if (next.stopNs > 0 && (next.missing.isEmpty() || next.done)) process(id)
    }

    private fun addPart(t: Take, p: Peer) {
        if (t.parts.any { it.memberId == p.id }) return
        saveTake(t.copy(parts = t.parts + TakePart(p.id, p.name, p.icon, p.label.ifBlank { "Spur" })))
    }

    private fun refreshPeers() {
        val now = nowMs()
        set { s ->
            s.copy(peers = slots.values.map { it.peer.copy(lan = it.channel != null, online = it.channel != null || now - it.seen < 45_000) }.sortedBy { it.name })
        }
    }

    private fun room(): Msg {
        val s = session!!
        return Msg(
            "raum", text = s.title, on = s.soundcheck, pre = s.preRoll, long = s.rehearsal, bpm = s.bpm, id = s.recording,
            a = s.marks.toLong(), peers = s.all,
        )
    }

    // ───────── Mitspieler: Nachrichten des leitenden Geräts ─────────

    private fun fromHost(m: Msg, c: Channel) {
        if (m.t == "uhr") return clock.add(m.a, m.b, TogetherDevice.monoNs())
        act { if (up === c) fromHostNow(m) }
    }

    private fun fromHostNow(m: Msg) {
        val s = session?.takeIf { !it.host } ?: return
        when (m.t) {
            "uhr" -> clock.add(m.a, m.b, TogetherDevice.monoNs())
            "raum" -> {
                set {
                    it.copy(
                        sid = m.sid, hostId = m.from, hostName = m.peers.firstOrNull { p -> p.id == m.from }?.name ?: it.hostName,
                        connected = true, lan = up != null, title = m.text, soundcheck = m.on, preRoll = m.pre, rehearsal = m.long,
                        bpm = m.bpm, marks = m.a.toInt(), peers = m.peers.filter { p -> p.id != it.me.id },
                    )
                }
                micForState()
                // Stopp verpasst (Verbindung war weg): jetzt nachholen
                if (s.recording.isNotEmpty() && m.id != s.recording) stopHere(s.recording, 0)
            }
            "start" -> startHere(m)
            "stopp" -> if (s.recording == m.id) stopHere(m.id, m.b)
            "gib" -> deliver(m.id)
            "da" -> {
                changeTake(m.id) { it.copy(delivered = nowMs()) }
                LocalFiles.delete(store.file(m.id, SEND))
            }
            "ende" -> {
                if (s.recording.isNotEmpty()) stopHere(s.recording, 0)
                up?.close()
                up = null
                rig.close()
                offer = null
                state.update { it.copy(session = null, offers = it.offers.filter { o -> o.sid != s.sid }, message = "${s.hostName} hat die Sitzung beendet.") }
                updateService()
            }
        }
    }

    // ───────── Laufend ─────────

    private fun tick(n: Int) {
        val s = session ?: return
        val second = n % 4 == 0
        val level = rig.level()
        val busy = s.recording.isNotEmpty()
        set {
            it.copy(
                me = it.me.copy(
                    level = level, peak = rig.peak, clipped = rig.clipped, blocked = rig.blocked, recording = it.recording,
                    battery = if (second) TogetherDevice.battery() else it.me.battery,
                    minutes = if (n % 20 == 0) (TogetherDevice.freeBytes(env.dir) / BYTES_PER_MIN).toInt().coerceAtLeast(0) else it.me.minutes,
                ),
            )
        }
        if (busy && rig.writeFailed) say("Der Speicher ist voll. Alles bis hierhin ist gesichert.")
        if (busy && nowMs() - lastSave > 10_000) saveProgress(s.recording)
        if (s.host) {
            if (second) refreshPeers()
            val onlyLan = slots.values.all { it.channel != null }
            // Im WLAN oft, übers Internet sparsam
            if (onlyLan) {
                if (n % 2 == 0 || s.soundcheck) toAll(room())
            } else {
                slots.values.forEach { slot -> slot.channel?.let { c -> if (n % 2 == 0) c.send(room().copy(from = s.me.id, sid = s.sid)) } }
                if (nowMs() - lastSignal > 12_000) signal(session!!, room().copy(from = s.me.id, sid = s.sid))
            }
            if (nowMs() - lastOffer > 60_000) {
                lastOffer = nowMs()
                offerMsg(Crypto.randomHex())?.let { signal(session!!, it) }
            }
        } else {
            val c = up
            if (c != null) {
                // Anfangs schnell viele Uhrenvergleiche, danach alle 2 s
                if (clockTries < 40 || n % 8 == 0) {
                    clockTries++
                    c.send(Msg("uhr", a = TogetherDevice.monoNs()))
                }
                if (n % 2 == 0 || s.soundcheck) c.send(Msg("stand", peer = session?.me, from = s.me.id, sid = s.sid))
            } else if (s.connected && nowMs() - lastSignal > 12_000) {
                signal(s, Msg("stand", from = s.me.id, sid = s.sid, to = s.hostId, peer = session?.me))
                signal(s, Msg("uhr", from = s.me.id, sid = s.sid, to = s.hostId, a = TogetherDevice.monoNs()))
            }
        }
    }

    // ───────── Einstellen ─────────

    fun setInstrument(icon: String, label: String) = act { set { it.copy(me = it.me.copy(icon = icon, label = label)) } }

    /** Nur das leitende Gerät */
    fun setup(title: String? = null, bpm: Double? = null, countIn: Boolean? = null, preRoll: Boolean? = null, rehearsal: Boolean? = null) = act {
        if (session?.host != true || session?.recording != "") return@act
        set {
            it.copy(
                title = title ?: it.title, bpm = bpm ?: it.bpm, countIn = (countIn ?: it.countIn) && (bpm ?: it.bpm) > 0,
                preRoll = preRoll ?: it.preRoll, rehearsal = rehearsal ?: it.rehearsal,
            )
        }
        micForState()
        toAll(room())
    }

    fun setSoundcheck(on: Boolean) = act {
        if (session?.host == true) setSoundcheckNow(on) else toHost(Msg("bitte", text = "soundcheck", on = on))
    }

    private fun setSoundcheckNow(on: Boolean) {
        if (session?.recording != "") return
        set { it.copy(soundcheck = on) }
        micForState()
        toAll(room())
    }

    private var wasChecking = false

    /** Mikrofon nur offen, wenn es gebraucht wird: Soundcheck, Vorlauf, Aufnahme */
    private fun micForState() {
        val s = session ?: return
        if (s.soundcheck && !wasChecking) rig.resetPeak()
        wasChecking = s.soundcheck
        if (s.soundcheck || s.preRoll || s.recording.isNotEmpty()) {
            val ok = rig.recording || rig.open(s.preRoll)
            set { it.copy(me = it.me.copy(micProblem = !ok)) }
        } else rig.close()
    }

    /** Song im Kopf merken, damit der Name des nächsten Takes stimmt */
    private fun nextTitle(s: Session): String {
        if (s.rehearsal) return s.title.ifBlank { "Probe" }
        val base = s.title.trim().ifBlank { "Aufnahme" }
        val used = state.value.takes.filter { it.mine && it.bandId == s.bandId && it.title.startsWith("$base – Take ") }
            .mapNotNull { it.title.removePrefix("$base – Take ").toIntOrNull() }
        return "$base – Take ${(used.maxOrNull() ?: 0) + 1}"
    }

    // ───────── Start und Stopp ─────────

    /** Startknopf – auf jedem Gerät der Sitzung */
    fun start() = act {
        val s = session ?: return@act
        if (s.host) startTake() else toHost(Msg("bitte", text = "start"))
    }

    fun stop() = act {
        val s = session ?: return@act
        when {
            s.host -> stopTake()
            s.connected && (up != null || !s.lan) -> toHost(Msg("bitte", text = "stopp"))
            // Verbindung weg: wenigstens hier beenden
            else -> stopHere(s.recording, 0)
        }
    }

    /** Nur bei sich selbst beenden (Verbindung zum leitenden Gerät ist weg) */
    fun stopOnlyMe() = act { session?.let { if (it.recording.isNotEmpty()) stopHere(it.recording, 0) } }

    @Volatile private var counting = false

    private fun startTake() {
        val s = session ?: return
        if (s.recording.isNotEmpty() || counting) return
        env.beforeRecording()
        if (s.countIn && s.bpm > 0) {
            counting = true
            env.countIn(s.bpm) { first ->
                act {
                    counting = false
                    val beats = (4 * 60e9 / s.bpm).toLong()
                    if (first == null) beginTake(TogetherDevice.monoNs(), 0) else beginTake(first + beats - 300_000_000, first + beats)
                }
            }
        } else beginTake(TogetherDevice.monoNs(), 0)
    }

    private fun startMsg(t: Take, countTo: Long = 0) =
        Msg("start", id = t.id, text = t.title, a = t.pressNs, b = countTo, bpm = t.bpm, long = t.rehearsal)

    private fun beginTake(press: Long, countTo: Long) {
        val s = session ?: return
        if (s.recording.isNotEmpty()) return
        val t = Take(
            id = Crypto.randomHex(), bandId = s.bandId, title = nextTitle(s), created = nowMs(), hostName = s.me.name,
            parts = s.all.filter { it.online }.map { TakePart(it.id, it.name, it.icon, it.label.ifBlank { "Spur" }) },
            pressNs = press, bpm = s.bpm, rehearsal = s.rehearsal, lead = if (s.preRoll) Rig.PRE_ROLL_SEC.toDouble() else 0.0,
        )
        // Zuerst die anderen: Bei ihnen dauert es etwas länger
        toAll(startMsg(t, countTo))
        begin(t, countTo)
    }

    private fun begin(t: Take, countToHost: Long) {
        saveTake(t)
        rig.resetPeak()
        val ok = rig.begin(store.file(t.id, OWN))
        val countMs = if (countToHost == 0L || session?.host != true) 0 else (countToHost - TogetherDevice.monoNs()) / 1_000_000
        set {
            it.copy(
                recording = t.id, since = nowMs() + max(0, countMs), countTo = if (countMs > 0) nowMs() + countMs else 0,
                soundcheck = false, marks = 0, me = it.me.copy(micProblem = !ok, recording = t.id),
            )
        }
        wasChecking = false
        // Das erste Mal schon nach 3 s sichern
        lastSave = nowMs() - 7_000
        if (!ok) say("Das Mikrofon ist nicht verfügbar. Dieses Gerät nimmt nichts auf – hast du es erlaubt, benutzt es gerade eine andere App?")
        updateService()
    }

    /** Mitspieler: das leitende Gerät hat gestartet */
    private fun startHere(m: Msg) {
        val s = session ?: return
        if (s.recording == m.id || take(m.id) != null) return
        val beatsNs = if (m.b > 0) (4 * 60e9 / max(1.0, m.bpm)).toLong() else 0L
        roughOffset = (if (m.b > 0) m.b - beatsNs else m.a) - TogetherDevice.monoNs()
        if (s.recording.isNotEmpty()) stopHere(s.recording, 0)
        env.beforeRecording()
        val me = s.me
        begin(
            Take(
                id = m.id, bandId = s.bandId, title = m.text.take(120), created = nowMs(), hostName = s.hostName, mine = false,
                parts = listOf(TakePart(me.id, me.name, me.icon, me.label.ifBlank { "Spur" })),
                pressNs = m.a, bpm = m.bpm, rehearsal = m.long,
            ),
            0,
        )
        if (m.b > 0) {
            val first = nowMs() + beatsNs / 1_000_000
            set { it.copy(countTo = first, since = first) }
        }
    }

    private fun stopTake() {
        val s = session ?: return
        if (s.recording.isEmpty()) return
        val id = s.recording
        val at = TogetherDevice.monoNs()
        toAll(Msg("stopp", id = id, b = at))
        stopHere(id, at)
        toAll(room())
    }

    /** Eigene Spur beschreiben: wann begann sie in der Zeit des leitenden Geräts? */
    private fun describe(raw: Raw): TrackMeta {
        val host = session?.host != false
        val fit = fitFrames(raw.points)
        val nominal = NS_PER_FRAME
        val start = fit?.first ?: (TogetherDevice.monoNs() - raw.frames * nominal)
        val per = fit?.second ?: nominal
        var tol = if (fit == null) 0.3 else raw.clockError
        if (host) return TrackMeta(raw.frames, start.toLong(), per / nominal - 1, tol)
        val line = clock.line(start.toLong(), (start + raw.frames * per).toLong())
            ?: Triple(roughOffset, 0.0, 1.5)
        val (offset, slope, error) = line
        tol += error
        return TrackMeta(raw.frames, start.toLong() + offset, per / nominal * (1 + slope) - 1, tol)
    }

    /** Laufend sichern, wo die Spur liegt – falls die App abbricht */
    private fun saveProgress(id: String) {
        lastSave = nowMs()
        val raw = rig.snapshot() ?: return
        val meta = describe(raw)
        val mine = session?.me?.id ?: return
        changeTake(id) { t -> t.copy(parts = t.parts.map { if (it.memberId == mine) it.copy(meta = meta) else it }) }
    }

    private fun stopHere(id: String, atHost: Long) {
        if (id.isEmpty()) return
        val raw = rig.end()
        val mine = session?.me?.id ?: env.me()?.id.orEmpty()
        val host = session?.host == true
        val meta = raw?.takeIf { it.frames > 0 }?.let(::describe)
        val end = when {
            atHost > 0 -> atHost
            meta != null -> meta.startNs + (meta.frames * NS_PER_FRAME * (1 + meta.drift)).toLong()
            else -> max(1, take(id)?.pressNs ?: 1)
        }
        changeTake(id) { t ->
            t.copy(
                stopNs = end,
                parts = if (meta == null) t.parts.filter { it.memberId != mine }
                else t.parts.map { if (it.memberId == mine) it.copy(meta = meta, raw = OWN) else it },
            )
        }
        set { it.copy(recording = "", since = 0, countTo = 0, me = it.me.copy(recording = "")) }
        micForState()
        updateService()
        if (host) {
            val t = take(id)
            if (t != null && t.parts.none { it.raw.isNotEmpty() } && t.missing.isEmpty()) remove(id)
            else if (t != null && t.missing.isEmpty()) process(id)
        } else if (meta == null) remove(id) else deliver(id)
    }

    // ───────── Übertragen ─────────

    private val delivering = io.github.fabiannxt.bandplan.data.SyncMap<String, Boolean>()

    /** Eigene Spur ans leitende Gerät geben */
    private fun deliver(id: String) {
        val t = take(id) ?: return
        val s = session ?: return
        val part = t.parts.firstOrNull { it.memberId == s.me.id }
        if (t.mine || part?.meta == null || delivering.put(id, true) == true) return
        TogetherDevice.thread("Aufnahme-Übertragung") {
            try {
                progress(0)
                val path = store.file(id, SEND)
                if (!LocalFiles.exists(path) || LocalFiles.length(path) == 0L) {
                    val minutes = part.meta.frames / Rig.RATE / 60
                    val rate = if (minutes > 20 && up == null) 128_000 else Render.SEND_BITRATE
                    // Erst unter anderem Namen, damit nie eine halbe Datei verschickt wird
                    val fresh = store.file(id, "neu-$SEND")
                    if (!TogetherDevice.encode(store.file(id, OWN), 1, fresh, rate)) {
                        say("Deine Spur konnte nicht umgewandelt werden. Sie bleibt auf diesem Gerät gespeichert.")
                        return@thread
                    }
                    LocalFiles.rename(fresh, path)
                }
                progress(5)
                val c = up
                val probe = runCatching {
                    val f = PcmFile(store.file(id, OWN))
                    try { Probe.of(FileMono(f)) } finally { f.close() }
                }.getOrNull()
                val m = Msg("datei", probe = probe, from = s.me.id, sid = s.sid, id = id, meta = part.meta, a = LocalFiles.length(path), peer = s.me)
                if (c != null) sendFile(c, path, m) else {
                    val band = env.band(s.bandId) ?: return@thread
                    val f = env.upload(band, path, part.meta.frames * 1000 / Rig.RATE)
                    if (f == null) say("Deine Spur konnte nicht übertragen werden: ${env.uploadProblem() ?: "keine Verbindung"} Sie geht beim nächsten Verbinden von selbst raus.")
                    else act { toHost(m.copy(t = "netzdatei", file = f)) }
                }
            } finally {
                delivering[id] = false
                progress(-1)
            }
        }
    }

    private fun progress(p: Int) = act { set { it.copy(me = it.me.copy(sending = p)) } }

    private fun sendFile(c: Channel, path: String, m: Msg) {
        if (!c.send(m)) return
        val f = PcmFile(path)
        try {
            val buf = ByteArray(64 * 1024)
            var at = 0L
            var shown = 0
            while (true) {
                val n = f.readBytes(at, buf)
                if (n <= 0) break
                if (!c.chunk(buf, n)) return
                at += n
                val p = 5 + (at * 95 / max(1, m.a)).toInt()
                if (p >= shown + 5) { shown = p; progress(p) }
            }
            c.send(Msg("dateiende", from = m.from, sid = m.sid, id = m.id))
        } finally {
            f.close()
        }
    }

    /** Alle noch nicht angekommenen Spuren erneut schicken */
    fun deliverAgain() = act { sendHello() }

    // ───────── Ausrichten ─────────

    /** Nicht länger auf fehlende Spuren warten */
    fun finishNow(id: String) = act { process(id) }

    private val again = HashSet<String>()

    private fun working(id: String, p: Float?) = state.update { it.copy(working = if (p == null) it.working - id else it.working + (id to p)) }

    private fun process(id: String) {
        if (take(id)?.mine != true) return
        if (id in state.value.working) {
            // Läuft schon: danach mit der neuen Spur noch einmal
            again += id
            return
        }
        working(id, 0f)
        heavy.execute {
            try {
                val t = take(id) ?: return@execute
                val result = runCatching { straighten(t) { working(id, it) } }
                act {
                    val done = result.getOrNull()
                    // Während des Rechnens Geändertes (Name, Sterne, neue Spuren) behalten
                    changeTake(id) { now ->
                        if (done == null) now.copy(problem = "Das Ausrichten hat nicht geklappt. Tippe auf „Nochmal ausrichten“.")
                        else now.copy(
                            done = true, problem = t.problem, lead = done.lead, lengthSec = done.lengthSec, marks = done.marks,
                            cuts = if (now.done && now.cuts.isNotEmpty()) now.cuts else done.cuts,
                            parts = now.parts.map { p -> done.parts.firstOrNull { it.memberId == p.memberId && it.ready.isNotEmpty() }?.let { r -> p.copy(ready = r.ready, trust = r.trust, detail = r.detail) } ?: p },
                        )
                    }
                    cleanRaw(id)
                }
            } finally {
                act {
                    working(id, null)
                    if (again.remove(id)) process(id)
                }
            }
        }
    }

    /** Rohdaten löschen, sobald keine Spur mehr fehlt (sonst bleiben sie für Nachzügler) */
    private fun cleanRaw(id: String) {
        val t = take(id) ?: return
        if (!t.done || t.missing.isNotEmpty() || t.parts.any { it.ready.isEmpty() }) return
        t.parts.forEach { if (it.raw.isNotEmpty()) LocalFiles.delete(store.file(id, it.raw)) }
        saveTake(t.copy(parts = t.parts.map { it.copy(raw = "", probe = null) }))
    }

    private fun straighten(t: Take, onStep: (Float) -> Unit): Take {
        val mineId = env.me()?.id
        val parts = t.parts.filter { it.raw.isNotEmpty() }.sortedByDescending { it.memberId == mineId }
        check(parts.isNotEmpty())
        val steps = parts.size * 2 + 2f
        val temp = ArrayList<String>()
        val files = ArrayList<PcmFile>()
        try {
            val usable = parts.mapIndexedNotNull { i, p ->
                onStep(i / steps)
                val src = store.file(t.id, p.raw)
                if (p.raw.endsWith(".pcm")) p to src else {
                    val pcm = "$src.pcm"
                    temp += pcm
                    if (render.decode(src, pcm)) p to pcm else null
                }
            }
            check(usable.isNotEmpty())
            usable.forEach { files += PcmFile(it.second) }
            val ref = usable[0].first.meta ?: TrackMeta(files[0].size, t.pressNs, 0.0, 30.0)
            val monos = files.map(::FileMono)
            // Verschiebung durchs Umwandeln in Sekunden; die eigene Spur ist unverändert
            val shift = usable.mapIndexed { i, (p, _) ->
                if (p.raw.endsWith(".pcm")) 0.0
                else p.probe?.let { Align.locate(monos[i], it.samples(), it.at, Align.RATE / 4) }?.let { it / Align.RATE }
            }
            val priors = usable.mapIndexed { i, (p, _) ->
                // Ohne Messung kann die Verschiebung bis zu einer Zehntelsekunde ausmachen
                val more = if (shift[i] == null) 0.1 else 0.0
                p.meta?.let {
                    Prior((it.startNs - ref.startNs) / 1e9 - (shift[i] ?: 0.0), it.drift, (if (i == 0) min(it.tolerance, 0.01) else it.tolerance) + more)
                } ?: Prior(0.0, 0.0, 30.0)
            }
            val placed = Align.all(monos, priors) { onStep((usable.size + it) / steps) }
            // Gegenprobe an drei Stellen; passt sie nicht, ehrlich „bitte prüfen“ anzeigen
            val checks = placed.mapIndexed { i, p -> if (i == 0) emptyList() else runCatching { Align.verify(monos[0], monos[i], p) }.getOrDefault(emptyList()) }
            val places = placed.mapIndexed { i, p -> if (checks[i].any { it != null && kotlin.math.abs(it) > 30 }) p.copy(trust = Trust.UNSURE) else p }
            fun ms(v: Double) = "${kotlin.math.round(v * 10) / 10.0}"
            // Spur 0 beginnt bei 0 und läuft mit ihrer eigenen Uhr
            fun sec(ns: Long) = (ns - ref.startNs) / 1e9 / (1 + ref.drift)
            val length0 = files[0].size / Rig.RATE.toDouble()
            val press = sec(t.pressNs).coerceIn(-5.0, length0)
            val lead = if (t.lead > 0) min(t.lead, max(0.0, press)) else 0.0
            val from = press - lead
            val to = (if (t.stopNs > 0) sec(t.stopNs) else length0).coerceIn(from + 0.5, max(from + 0.5, length0 + 1))
            val ready = usable.mapIndexed { i, (p, pcm) ->
                onStep((usable.size + 1 + i) / steps)
                val name = "spur-${safe(p.memberId)}.m4a"
                val ok = render.straighten(pcm, places[i], from, to, store.file(t.id, name))
                LocalFiles.delete(store.file(t.id, "$name.pegel"))
                p.copy(
                    ready = if (ok) name else "",
                    detail = if (i == 0) "Bezugsspur" else "Abweichung Anfang/Mitte/Ende: " +
                        checks[i].joinToString(" / ") { v -> v?.let { ms(it) + " ms" } ?: "unklar" }.ifEmpty { "zu kurz" } +
                        " · Eindeutigkeit ${places[i].score.toInt()} · Umwandlung ${shift[i]?.let { ms(it * 1000) + " ms" } ?: "unbekannt"}" +
                        " · Gang ${kotlin.math.round(places[i].drift * 1e6).toInt()} ppm",
                    trust = if (usable.size == 1) Trust.SOUND else places[i].trust,
                )
            }
            check(ready.any { it.ready.isNotEmpty() })
            val cuts = if (!t.rehearsal) emptyList() else SongFinder.find(loudest(t.id, ready.map { it.ready }))
            return t.copy(
                parts = ready, lead = lead, lengthSec = to - from, cuts = cuts,
                marks = if (t.done) t.marks else t.marks.map { it.copy(sec = max(0.0, it.sec + lead)) },
            )
        } finally {
            files.forEach { runCatching { it.close() } }
            temp.forEach(LocalFiles::delete)
        }
    }

    private fun loudest(id: String, names: List<String>): FloatArray {
        val all = names.filter { it.isNotEmpty() }.mapNotNull { Loudness.envelope(store.file(id, it)) }
        return FloatArray(all.maxOfOrNull { it.size } ?: 0) { i -> all.maxOf { it.getOrElse(i) { 0f } } }
    }

    // ───────── Marken ─────────

    /** „Gute Stelle!“ – alle in der Sitzung dürfen */
    fun mark() = act {
        val s = session ?: return@act
        if (s.recording.isEmpty()) return@act
        val at = TogetherDevice.monoNs()
        if (s.host) addMark(at, s.me.id, s.me.name)
        else clock.line(at, at)?.let { toHost(Msg("marke", a = at + it.first)) }
    }

    private fun addMark(atHost: Long, by: String, name: String) {
        val s = session ?: return
        if (s.recording.isEmpty()) return
        changeTake(s.recording) { t ->
            // Man tippt immer etwas zu spät
            t.copy(marks = t.marks + TakeMark(max(0.0, (atHost - t.pressNs) / 1e9 - 3), by, name))
        }
        set { it.copy(marks = it.marks + 1) }
        toAll(room())
    }

    // ───────── Fertige Aufnahmen ─────────

    fun path(t: Take, p: TakePart) = store.file(t.id, p.ready)
    fun size(t: Take) = store.bytes(t.id)

    fun rename(id: String, title: String) = act { changeTake(id) { it.copy(title = title.trim().take(80).ifBlank { it.title }) } }
    fun star(id: String, on: Boolean) = act { changeTake(id) { it.copy(star = on) } }
    fun trash(id: String, on: Boolean) = act {
        val t = take(id) ?: return@act
        saveTake(t.copy(trashed = if (on) nowMs() else 0))
        say(if (on) "„${t.title}“ liegt jetzt im Papierkorb (ganz unten auf dieser Seite)." else "„${t.title}“ ist wieder da.")
    }
    /** Mehrere auf einmal in den Papierkorb */
    fun trashAll(ids: Set<String>) = act {
        val list = state.value.takes.filter { it.id in ids && it.stopNs != 0L }
        list.forEach { saveTake(it.copy(trashed = nowMs())) }
        if (list.isNotEmpty()) say(if (list.size == 1) "1 Aufnahme liegt jetzt im Papierkorb (ganz unten auf dieser Seite)." else "${list.size} Aufnahmen liegen jetzt im Papierkorb (ganz unten auf dieser Seite).")
    }

    /** Papierkorb einer Band leeren. Behaltenes (Songideen, Demos) ist eine eigene Kopie und bleibt. */
    fun emptyTrash(bandId: String) = act { state.value.takes.filter { it.bandId == bandId && it.trashed > 0 }.forEach { remove(it.id) } }

    fun setCuts(id: String, cuts: List<Cut>) = act { changeTake(id) { it.copy(cuts = cuts) } }
    fun again(id: String) = act { process(id) }
    fun deleteForever(id: String) = act { remove(id) }

    private fun remove(id: String) {
        if (session?.recording == id) return
        store.delete(id)
        state.update { s -> s.copy(takes = s.takes.filter { it.id != id }) }
    }

    /** Mitgespielt, aber das leitende Gerät ist nicht mehr erreichbar: nur die eigene Spur weiterverwenden */
    fun useMine(id: String) = act {
        changeTake(id) { it.copy(mine = true, delivered = 0) }
        process(id)
    }

    /**
     * Aufnahme (oder den Ausschnitt [from]–[to]) in die Band übernehmen: Spuren verschlüsselt hochladen, dann als
     * neue Songidee oder als Spuren der Demo [demoId] anlegen.
     */
    fun keep(id: String, title: String, demoId: String?, from: Double, to: Double, skip: Set<String> = emptySet()) {
        val t = take(id) ?: return
        val band = env.band(t.bandId) ?: return
        if (id in state.value.saving) return
        val parts = t.parts.filter { it.ready.isNotEmpty() && it.memberId !in skip }
        if (parts.isEmpty()) return
        state.update { it.copy(saving = it.saving + (id to (0 to parts.size))) }
        heavy.execute {
            val done = ArrayList<DemoFile>()
            var problem: String? = null
            try {
                val whole = from <= 0.0005 && to >= t.lengthSec - 0.01
                for ((i, p) in parts.withIndex()) {
                    var path = store.file(id, p.ready)
                    if (!whole) {
                        val piece = store.file(id, "stueck.m4a")
                        if (!render.cut(path, from, to, piece)) { problem = "Der Ausschnitt konnte nicht erstellt werden."; break }
                        path = piece
                    }
                    val f = env.upload(band, path, ((to - from) * 1000).toLong())
                    LocalFiles.delete(store.file(id, "stueck.m4a"))
                    if (f == null) { problem = "Hochladen hat nicht geklappt: ${env.uploadProblem() ?: "keine Verbindung"}"; break }
                    done += f
                    state.update { it.copy(saving = it.saving + (id to (i + 1 to parts.size))) }
                }
                if (problem == null) {
                    env.keep(
                        band,
                        KeepRequest(
                            title, t.bpm, demoId, parts.mapIndexed { i, p -> KeepRequest.Track(p.title, p.icon, done[i], p.memberId) },
                            t.marks.filter { it.sec in from..to }.map { it.copy(sec = it.sec - from) }, id,
                        ),
                    )
                    act { changeTake(id) { it.copy(keptAs = it.keptAs + title) } }
                    say("„$title“ ist jetzt für die ganze Band da" + if (demoId == null) " (Songideen)." else ".")
                }
            } catch (e: Exception) {
                problem = "Das Übernehmen hat nicht geklappt."
            } finally {
                // Halb Hochgeladenes nicht auf dem Server liegen lassen
                if (problem != null) {
                    done.forEach { env.remove(band, it) }
                    say(problem)
                }
                state.update { it.copy(saving = it.saving - id) }
            }
        }
    }

    /** Mix als eine Datei; [done] bekommt den Pfad oder null (im Hintergrund). */
    fun mixdown(voices: List<Render.Voice>, done: (String?) -> Unit) = heavy.execute {
        val out = "${env.dir}/mix.m4a"
        LocalFiles.delete(out)
        done(if (runCatching { render.mixdown(voices, out) }.getOrDefault(false)) out else null)
    }

    /**
     * Vorhandene Spuren ([paths], beliebige Tondateien) nach Klang ausrichten: für Aufnahmen, bei denen jeder selbst
     * gestartet hat. Ergebnis je Spur: Versatz in ms gegenüber der ersten, null = nicht eindeutig.
     */
    fun alignByEar(paths: List<String>, done: (List<Long?>?) -> Unit) = heavy.execute {
        val temp = paths.indices.map { "${env.dir}/ohr-$it.pcm" }
        val files = ArrayList<PcmFile>()
        val result = runCatching {
            paths.forEachIndexed { i, p -> check(render.decode(p, temp[i])) }
            temp.forEach { files += PcmFile(it) }
            Align.all(files.map(::FileMono), paths.map { Prior(0.0, 0.0, 14.5) })
                .map { if (it.trust == Trust.SOUND) kotlin.math.round((it.startSec + files[0].size / 2.0 / Rig.RATE * it.drift) * 1000).toLong() else null }
        }.getOrNull()
        files.forEach { runCatching { it.close() } }
        temp.forEach(LocalFiles::delete)
        done(result)
    }

    companion object {
        private const val OWN = "eigene.pcm"
        private const val SEND = "senden.m4a"
        private const val NS_PER_FRAME = 1e9 / 44_100
        private const val OFFER_MS = 150_000L
        /** Rohdaten je Minute plus Platz zum Umwandeln */
        private const val BYTES_PER_MIN = 8L * 1024 * 1024
        private const val MAX_FILE = 1_000_000_000L
        /** Kennung in der Abspiel-Leiste */
        const val PLAY_PREFIX = "take-"
    }
}
