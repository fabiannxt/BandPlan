package io.github.fabiannxt.bandplan

import androidx.compose.ui.graphics.toArgb
import io.github.fabiannxt.bandplan.data.AppPlatform
import io.github.fabiannxt.bandplan.data.AudioResult
import io.github.fabiannxt.bandplan.data.CalendarAccess
import io.github.fabiannxt.bandplan.data.CoreConfig
import io.github.fabiannxt.bandplan.data.LocalFiles
import io.github.fabiannxt.bandplan.data.SyncMap
import io.github.fabiannxt.bandplan.data.UrlCodec
import io.github.fabiannxt.bandplan.data.Worker
import io.github.fabiannxt.bandplan.data.nowMs
import io.github.fabiannxt.bandplan.data.readText
import io.github.fabiannxt.bandplan.data.sleepMs
import io.github.fabiannxt.bandplan.data.writeText
import io.github.fabiannxt.bandplan.ui.FallbackColors
import io.github.fabiannxt.bandplan.ui.PickedFile
import io.github.fabiannxt.bandplan.ui.UiActions
import io.github.fabiannxt.bandplan.ui.newId
import kotlin.concurrent.Volatile

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.BandInfo
import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.FreeTime
import io.github.fabiannxt.bandplan.data.OwnEvent
import io.github.fabiannxt.bandplan.data.Draft
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.DemoPart
import io.github.fabiannxt.bandplan.data.DemoView
import io.github.fabiannxt.bandplan.data.Ideas
import io.github.fabiannxt.bandplan.data.Pairs
import io.github.fabiannxt.bandplan.data.Persons
import io.github.fabiannxt.bandplan.data.Mixes
import io.github.fabiannxt.bandplan.data.MusicAuth
import io.github.fabiannxt.bandplan.data.MusicService
import io.github.fabiannxt.bandplan.data.PendingAuth
import io.github.fabiannxt.bandplan.data.PlaylistLink
import io.github.fabiannxt.bandplan.data.Setlists
import io.github.fabiannxt.bandplan.data.linkKey
import io.github.fabiannxt.bandplan.data.linksFor
import io.github.fabiannxt.bandplan.data.withoutLink
import io.github.fabiannxt.bandplan.data.SongInfo
import io.github.fabiannxt.bandplan.data.SpotifyService
import io.github.fabiannxt.bandplan.data.TidalService
import io.github.fabiannxt.bandplan.data.EventColor
import io.github.fabiannxt.bandplan.ui.FallbackColors
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.Scope
import io.github.fabiannxt.bandplan.data.ProposalStatus
import io.github.fabiannxt.bandplan.data.Proposals
import io.github.fabiannxt.bandplan.data.WrittenEvent
import io.github.fabiannxt.bandplan.data.Roles
import io.github.fabiannxt.bandplan.data.Sign
import io.github.fabiannxt.bandplan.data.Store
import io.github.fabiannxt.bandplan.data.Sync

/**
 * Steuerung der App (für Android und iPhone gleich): Abgleich, Proben, Setlists,
 * Spotify/Tidal, Demos, Kalender-Abläufe. Gerätespezifisches kommt über [AppPlatform].
 */
class AppCore(private val platform: AppPlatform, private val config: CoreConfig) : UiActions {
    override lateinit var store: Store
    override lateinit var sync: Sync
    private lateinit var files: io.github.fabiannxt.bandplan.data.FileStore
    /** Hoch-/Herunterladen großer Dateien, getrennt vom übrigen Abgleich. */
    private val fileWorker = Worker(2)
    private val calendar: CalendarAccess = platform.calendar
    override val isComputer: Boolean get() = config.isComputer
    private lateinit var realtime: io.github.fabiannxt.bandplan.data.RealtimeHub

    /** Hintergrund-Arbeit nacheinander (Kalender lesen, Abgleich). */
    private val worker = Worker(1)

    /** Start: läuft am Ende des Aufbaus (siehe unten), wenn alle Felder bereit sind. */
    private fun setup() {
        io.github.fabiannxt.bandplan.data.AppConfig.scheme = config.scheme
        io.github.fabiannxt.bandplan.data.AppConfig.version = config.version
        io.github.fabiannxt.bandplan.data.AppConfig.isTestApp = config.isTestApp
        store = Store("${platform.dataDir}/daten.json")
        sync = Sync(store, config.supabaseUrl, config.supabaseKey)
        files = io.github.fabiannxt.bandplan.data.FileStore(config.supabaseUrl, config.supabaseKey, platform.dataDir)
        loadIdCache()
        io.github.fabiannxt.bandplan.ui.AudioHub.mixer.memory = mixMemory
        // „NEU“ erst ab jetzt zählen (sonst wäre beim ersten Mal alles neu)
        if (store.data.value.newSince == 0L) store.update { it.copy(newSince = nowMs()) }
        // Sperren von Spotify/Tidal über Neustarts hinweg merken (nur Zeitpunkte, keine persönlichen Daten)
        val limits = "${platform.dataDir}/music_limits.txt"
        runCatching {
            LocalFiles.readText(limits).orEmpty().lines().filter { '=' in it }.forEach { line ->
                val (host, until) = line.split('=', limit = 2)
                until.toLongOrNull()?.let { io.github.fabiannxt.bandplan.data.MusicLimits.set(host, it) }
            }
        }
        io.github.fabiannxt.bandplan.data.MusicLimits.onChange = {
            runCatching {
                LocalFiles.writeText(limits, io.github.fabiannxt.bandplan.data.MusicLimits.snapshot().entries.joinToString("\n") { "${it.key}=${it.value}" })
            }
        }
        realtime = io.github.fabiannxt.bandplan.data.RealtimeHub(
            io.github.fabiannxt.bandplan.data.DbServer(config.supabaseUrl, config.supabaseKey),
            onText = { id, text -> if (io.github.fabiannxt.bandplan.together.TOGETHER_UI) together.onSignal(id, text) },
        ) { id ->
            store.data.value.bands.firstOrNull { it.id == id }?.let(::refresh)
        }
        sync.onWritten = { band ->
            realtime.notifyChanged(band)
            // Was ich selbst gerade ausgelöst habe (z. B. meine Zusage macht die Probe fest),
            // gleich als bekannt merken – gemeldet wird es nur den anderen
            worker.execute { checkNews(notify = false) }
        }
        // Verknüpfungen aus älteren Versionen auf „Liste|Dienst“ umstellen
        store.update { d ->
            d.copy(bands = d.bands.map { b ->
                b.copy(myLinks = b.myLinks.mapKeys { (k, v) -> if ('|' in k) k else linkKey(k, v.service) })
            })
        }
        // Benachrichtigungen an: Abfrage im Hintergrund sicherstellen (z. B. nach einem Update)
        store.data.value.notify.let { if (it.on) platform.scheduleBackground(true, it.intervalMin) }
        if (store.data.value.bands.any { it.pair }) schedulePairs()
        // Ältere Profile bekommen nachträglich ihre Unterschrift-Schlüssel
        val profile = store.data.value.profile
        if (profile != null && profile.priv.isEmpty()) {
            val (priv, pub) = Sign.newKeyPair()
            store.update { it.copy(profile = profile.copy(priv = priv, pub = pub)) }
        }
    }

    /** Mischpult-Einstellungen je Aufnahme merken (gewünscht 28.12.2026), nur auf diesem Gerät */
    private val mixMemory = object : io.github.fabiannxt.bandplan.ui.MixPlayer.Memory {
        override fun load(id: String) = store.data.value.mixes[id]?.tracks.orEmpty()
        override fun save(id: String, info: io.github.fabiannxt.bandplan.ui.NowPlaying, tracks: Map<String, io.github.fabiannxt.bandplan.data.MixSetting>) =
            store.update { it.copy(mixes = Mixes.put(it.mixes, id, info.bandId, info.song, tracks, nowMs())) }
    }

    override fun savedMixes(band: Band, except: String): List<Pair<String, io.github.fabiannxt.bandplan.data.SavedMix>> {
        val me = store.data.value.profile ?: return emptyList()
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: return emptyList()
        // Heutiger Name; Gelöschtes fällt weg
        val titles = (Demos.merge(fresh, me) + Ideas.merge(fresh, me)).associate { it.id to it.title } +
            together.ui.value.takes.filter { it.trashed == 0L }
                .associate { (io.github.fabiannxt.bandplan.together.Together.PLAY_PREFIX + it.id) to it.title }
        return store.data.value.mixes.entries.filter { it.value.bandId == band.id && it.key != except }
            .mapNotNull { (id, m) -> titles[id]?.let { id to m.copy(title = it) } }.sortedByDescending { it.second.at }
    }

    override fun setRespectFree(on: Boolean) = store.update { it.copy(respectFree = on) }

    /** Eigenen Termin (nicht) als belegt zählen und die geteilten Zeiten gleich aktualisieren. */
    override fun setEventIgnored(key: String, ignored: Boolean) {
        store.update { d ->
            d.copy(
                ignoredEvents = if (ignored) d.ignoredEvents + key else d.ignoredEvents - key,
                ownEvents = d.ownEvents.map { if (it.key == key) it.copy(ignored = ignored) else it },
            )
        }
        autoShare()
    }

    private fun currentInfo(band: Band): BandInfo {
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: band
        val old = fresh.info ?: BandInfo(name = fresh.name)
        return old.copy(v = maxOf(nowMs(), old.v + 1))
    }

    override fun updateBand(band: Band, name: String, photo: String?, dayStart: Int, dayEnd: Int, roomUrl: String) =
        worker.execute {
            val info = currentInfo(band).copy(
                name = name, photo = photo, dayStart = dayStart, dayEnd = dayEnd, roomUrl = roomUrl,
            )
            sync.publishInfo(band, info)
        }

    override fun setCoFounder(band: Band, memberPub: String, on: Boolean): Boolean {
        val me = store.data.value.profile ?: return false
        val info = currentInfo(band)
        val keys = band.admins - band.founderKey
        val wanted = if (on) keys + memberPub else keys - memberPub
        val grants = Roles.rebuildGrants(band.id, band.founderKey, info.grants, wanted, me.pub, me.priv)
        // Wer sich selbst die Grundlage entzieht, verliert die Rechte → nicht erlaubt
        if (me.pub !in Roles.admins(band.id, band.founderKey, grants)) return false
        worker.execute { sync.publishInfo(band, info.copy(grants = grants)) }
        return true
    }

    override fun setPassive(band: Band, memberId: String, on: Boolean) = worker.execute {
        val info = currentInfo(band)
        val list = if (on) (info.passive + memberId).distinct() else info.passive - memberId
        sync.publishInfo(band, info.copy(passive = list))
    }

    override fun linkAccount(band: Band, memberId: String?) {
        updateBandData(band) { it.copy(myLinkedTo = memberId) }
    }

    override fun removeMember(band: Band, memberPub: String) {
        val me = store.data.value.profile ?: return
        val info = currentInfo(band)
        val keys = band.admins - band.founderKey - memberPub
        val grants = Roles.rebuildGrants(band.id, band.founderKey, info.grants, keys, me.pub, me.priv)
        // Seine Demo-Beiträge übernehmen, damit Songs und Aufnahmen für alle bleiben
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: band
        val gone = fresh.members.values.firstOrNull { it.pub == memberPub }
        if (gone != null && (gone.demos.isNotEmpty() || gone.ideas.isNotEmpty())) {
            store.update { d ->
                d.copy(bands = d.bands.map {
                    if (it.id != band.id) it else it.copy(
                        myDemos = Demos.adopt(it.myDemos, gone.demos, gone.id),
                        myIdeas = Demos.adopt(it.myIdeas, gone.ideas, gone.id),
                    )
                })
            }
        }
        worker.execute {
            // Erst die übernommenen Beiträge hochladen, dann entfernen – so fehlt nie etwas
            if (gone != null && (gone.demos.isNotEmpty() || gone.ideas.isNotEmpty())) sync.publish(band)
            val names = if (gone == null) info.formerNames else info.formerNames + (gone.id to gone.name)
            sync.publishInfo(band, info.copy(grants = grants, removed = (info.removed + memberPub).distinct(), formerNames = names))
            sync.refresh(band)
        }
    }

    override fun deleteBand(band: Band) {
        forgetPartner(band)
        // Aufgelöste Band: alle Aufnahmen aller Songs geben ihren Platz frei
        val me = store.data.value.profile
        val fileIds = if (me == null) emptyList() else
            (Demos.merge(band, me) + Ideas.merge(band, me)).flatMap(::fileIdsOf)
        queueFileRemovals(band.id, fileIds.toSet())
        worker.execute {
            sync.publishInfo(band, currentInfo(band).copy(deleted = true))
            sync.leave(band)
            cleanupDemoFiles()
        }
        store.update { d -> d.copy(bands = d.bands.filterNot { it.id == band.id }, currentBand = null) }
    }

    /**
     * Beim Öffnen und Zurückkehren (Android): neue App-Version? Der PC hat seinen eigenen Updater; die
     * Test-App aus Android Studio fragt nie von selbst.
     */
    fun checkUpdateOnOpen() {
        if (config.isComputer || config.isTestApp) return
        worker.execute { io.github.fabiannxt.bandplan.data.AppUpdate.checkOnOpen(store, io.github.fabiannxt.bandplan.data.AppConfig.version) }
    }

    /** „Nach Updates suchen“ (Einstellungen) */
    override fun checkUpdate() = worker.execute {
        io.github.fabiannxt.bandplan.data.AppUpdate.checkNow(io.github.fabiannxt.bandplan.data.AppConfig.version)
    }

    /** Stand der anderen holen (nach dem Einspielen einer Sicherung). Liest NICHT den Kalender. */
    fun refreshAll() = worker.execute {
        sync.refreshAll()
        syncRehearsals()
        loadBlendFiles()
        maintainBlends()
    }

    /** Regelmäßig (Sicherheitsnetz), solange die App offen ist: Änderungen der anderen holen. */
    fun poll() = worker.execute {
        sync.poll()
        // Was man in der offenen App sieht, wird später nicht mehr gemeldet
        checkNews(notify = false)
        syncRehearsals()
        loadBlendFiles()
        maintainBlends()
        cleanupDemoFiles()
        if (store.data.value.pendingFileRemovals.isNotEmpty()) removePendingFiles()
        linkPairs()
        if (nowMs() - lastFullMusic > MUSIC_ALL_MS) syncMusic()
    }

    /** Ist die App gerade sichtbar? (dann keine Benachrichtigungen) */
    @kotlin.concurrent.Volatile
    private var visible = false

    /**
     * Hintergrund (Android: WorkManager, iPhone: Hintergrundaktualisierung): abgleichen und
     * Neues melden. Blockiert bis fertig; nicht im Haupt-Thread aufrufen.
     */
    fun backgroundCheck() {
        val s = store.data.value.notify
        if (!s.on || Notifier.inQuietHours(s, nowMs())) return
        runCatching { sync.refreshAll() }
        checkNews(notify = !visible)
    }

    /** Neuigkeiten je Band bestimmen, bei [notify] melden, und als bekannt merken. */
    private fun checkNews(notify: Boolean) {
        val data = store.data.value
        val me = data.profile ?: return
        val s = data.notify
        val seenNow = HashMap<String, Set<String>>()
        for (band in data.bands) {
            val items = Notifier.items(band, me)
            val seen = data.notifySeen[band.id]
            // Erstes Mal (neue Band oder gerade eingeschaltet): nur merken, nichts melden
            if (seen != null && notify && s.on && band.id !in s.mutedBands) {
                // Nur melden, was ich noch nicht gesehen habe (weder in den Neuigkeiten noch im Song)
                val known = seen + data.newsSeen[band.id].orEmpty() +
                    items.filter { News.opened(data, it) }.map { it.key }
                val fresh = Notifier.fresh(items, known, s)
                if (fresh.isNotEmpty()) {
                    platform.notify(
                        key = band.id,
                        title = band.title,
                        text = Notifier.summary(fresh),
                        target = Notifier.target(band, fresh),
                        hideOnLock = s.hideContent,
                        lockText = "Neues in deiner Band",
                        accent = accentColor(),
                    )
                }
            }
            seenNow[band.id] = items.map { it.key }.toSet()
        }
        if (seenNow != data.notifySeen) store.update { it.copy(notifySeen = seenNow) }
        News.maintain(data, nowMs())?.let { change -> store.update(change) }
    }

    /** Signalfarbe der App (Einstellungen → Design) für die Benachrichtigung. */
    private fun accentColor(): Int {
        val id = store.data.value.teSignal
        val c = io.github.fabiannxt.bandplan.ui.Signals.firstOrNull { it.id == id }?.color ?: return 0xFFFF5F00.toInt()
        return c.toArgb()
    }

    /** Test-Benachrichtigung (Einstellungen): kommt nach 5 Sekunden, wie eine echte. */
    override fun testNotify() {
        val s = store.data.value.notify
        val band = store.data.value.bands.firstOrNull()?.title ?: "Deine Band"
        platform.notify(
            key = "test",
            title = band,
            text = "Test: @Dich erwähnt · 1 neuer Song · 2 neue Aufnahmen",
            target = "news",
            hideOnLock = s.hideContent,
            lockText = "Neues in deiner Band",
            accent = accentColor(),
            delayMs = 5_000,
        )
    }

    override fun setNotify(settings: io.github.fabiannxt.bandplan.data.NotifySettings) {
        val old = store.data.value.notify
        store.update { it.copy(notify = settings, notifyAsked = true) }
        // Aus = gar nicht mehr im Hintergrund nachschauen; neuer Abstand = neu einplanen
        if (settings.on != old.on || settings.intervalMin != old.intervalMin) {
            platform.scheduleBackground(settings.on, settings.intervalMin)
        }
        // Beim Einschalten: aktuellen Stand als bekannt merken (nichts Altes melden)
        if (settings.on && !old.on) worker.execute { checkNews(notify = false) }
    }

    /** App sichtbar: Sofort-Signale empfangen. */
    fun liveStart() = worker.execute {
        visible = true
        // Beim Öffnen der App: alle Playlists einmal abgleichen (der erste Durchlauf von poll())
        lastFullMusic = 0
        realtime.start(store.data.value.bands)
    }

    /** App nicht mehr sichtbar: Verbindung schließen. */
    fun liveStop() = worker.execute {
        visible = false
        // Während einer gemeinsamen Aufnahme bleibt das Signal an (Bildschirm gesperrt)
        if (!recordingTogether) realtime.stop()
    }

    override fun setTheme(mode: String) = store.update { it.copy(theme = mode) }


    override fun setSlotColors(id: String) = store.update {
        it.copy(teSlotColors = id)
    }


    override fun setSignal(id: String) = store.update {
        it.copy(teSignal = id)
    }

    // ───────── Zusammen aufnehmen (28.12.2026) ─────────

    @Volatile private var recordingTogether = false

    override val together: io.github.fabiannxt.bandplan.together.Together by lazy {
        io.github.fabiannxt.bandplan.together.Together(object : io.github.fabiannxt.bandplan.together.TogetherEnv {
            override val dir = "${platform.dataDir}/zusammen"
            override fun me() = store.data.value.profile
            override fun bands() = store.data.value.bands
            override fun band(id: String) = bands().firstOrNull { it.id == id }
            override fun signal(band: Band, text: String) = realtime.sendText(band, text)
            override fun upload(band: Band, path: String, ms: Long) =
                LocalFiles.readBytes(path)?.let { files.upload(band, it, "m4a", ms) }?.also { freshFiles[it.id] = nowMs() }
            override fun uploadProblem() = files.lastProblem
            override fun download(band: Band, file: io.github.fabiannxt.bandplan.data.DemoFile) = files.get(band, file)
            override fun remove(band: Band, file: io.github.fabiannxt.bandplan.data.DemoFile) = queueFileRemovals(band.id, listOf(file.id))
            override fun keepAlive(on: Boolean, text: String) {
                recordingTogether = on
                platform.recordingSession(on, text)
                if (!on && !visible) worker.execute { if (!visible && !recordingTogether) realtime.stop() }
            }
            override fun beforeRecording() = io.github.fabiannxt.bandplan.ui.runOnMain { io.github.fabiannxt.bandplan.ui.AudioHub.stop() }

            override fun countIn(bpm: Double, started: (Long?) -> Unit) = io.github.fabiannxt.bandplan.ui.runOnMain {
                val e = io.github.fabiannxt.bandplan.ui.MixEngine()
                e.load(listOf(io.github.fabiannxt.bandplan.ui.ClickSource.path(bpm, 4)), listOf(0L)) { lengths ->
                    if ((lengths.firstOrNull() ?: 0L) <= 0L) {
                        e.release()
                        started(null)
                    } else {
                        e.play()
                        // Bis der erste Klick wirklich zu hören ist, vergeht etwa eine Zehntelsekunde
                        started(io.github.fabiannxt.bandplan.together.TogetherDevice.monoNs() + 100_000_000)
                        clicker.execute {
                            sleepMs((4 * 60_000 / bpm).toLong() + 1_500)
                            io.github.fabiannxt.bandplan.ui.runOnMain { e.release() }
                        }
                    }
                }
            }

            override fun keep(band: Band, request: io.github.fabiannxt.bandplan.together.KeepRequest) = keepTake(band, request)
        })
    }

    private val clicker = Worker(1)

    /** Gerade hochgeladen, aber noch keinem Song zugeordnet: beim Aufräumen nicht löschen */
    private val freshFiles = SyncMap<String, Long>()

    /** Behaltene Aufnahme: neue Songidee oder zusätzliche Spuren einer Demo – alles in einem Schritt. */
    private fun keepTake(band: Band, r: io.github.fabiannxt.bandplan.together.KeepRequest) {
        val now = nowMs()
        val id = r.demoId ?: (Ideas.PREFIX + newId())
        val first = if (r.demoId == null) now / 1000.0 else (demoView(band, id)?.tracks?.maxOfOrNull { it.order } ?: 0.0) + 1
        val tracks = r.tracks.mapIndexed { i, t ->
            val name = if (r.demoId == null) t.name else "${t.name} · ${r.title}"
            io.github.fabiannxt.bandplan.data.TrackDef(newId(), name.take(60), t.icon, first + i, now)
        }
        val uploads = tracks.mapIndexed { i, t -> io.github.fabiannxt.bandplan.data.TrackUpload(newId(), t.id, r.tracks[i].file, now, myId()) }
        // Was man beim Anhören eingestellt hat, gilt auch für die behaltenen Spuren
        val from = io.github.fabiannxt.bandplan.together.Together.PLAY_PREFIX + r.takeId
        val ids = r.tracks.mapIndexed { i, t -> t.source to tracks[i].id }.toMap()
        store.update { it.copy(mixes = Mixes.copy(it.mixes, from, id, r.title, now, ids)) }
        updateDemos(band, id) { mine ->
            var next = mine
            if (r.demoId == null) {
                next = Ideas.create(next, id, r.title.take(80), tracks[0].id, uploads[0], now)
                next = Demos.setTrack(next, id, tracks[0])
                if (r.bpm > 0) next = Demos.setBpm(next, id, r.bpm, now)
            }
            tracks.indices.forEach { i ->
                if (r.demoId == null && i == 0) return@forEach
                next = Demos.addUpload(Demos.setTrack(next, id, tracks[i]), id, uploads[i])
            }
            r.marks.forEach { m ->
                next = Demos.saveComment(
                    next, id,
                    io.github.fabiannxt.bandplan.data.TrackComment(
                        newId(), uploads[0].id, (m.sec * 1000).toLong(), "Gute Stelle! (${m.name})", myId(), created = now, at = now,
                    ),
                )
            }
            next
        }
    }

    override fun alignTracks(
        band: Band, demo: DemoView, tracks: List<io.github.fabiannxt.bandplan.data.TrackDef>, done: (Map<String, Long>?) -> Unit,
    ) = fileWorker.execute {
        val list = tracks.mapNotNull { t -> demo.current[t.id]?.let { t to it } }
        val paths = list.mapNotNull { (_, u) -> files.get(band, u.file) }
        fun finish(r: Map<String, Long>?) = io.github.fabiannxt.bandplan.ui.runOnMain { done(r) }
        if (paths.size != list.size || list.size < 2) return@execute finish(null)
        together.alignByEar(paths) { offsets ->
            // Die erste Spur bleibt, wo sie ist; die anderen richten sich danach
            val base = demo.offsets[list[0].second.id] ?: 0
            finish(offsets?.mapIndexedNotNull { i, ms -> if (ms == null) null else list[i].first.id to ms + base }?.toMap())
        }
    }

    override fun saveMix(
        voices: List<io.github.fabiannxt.bandplan.together.Render.Voice>, name: String, folder: PickedFile?, done: (Boolean) -> Unit,
    ) = together.mixdown(voices) { path ->
        val file = name.map { if (it.isLetterOrDigit() || it in " -_") it else '_' }.joinToString("").trim().take(60).ifEmpty { "Mix" } + ".m4a"
        val ok = path != null &&
            if (folder != null) platform.exportFile(path, folder, file, "audio/mp4") else platform.shareFile(path, file, "audio/mp4")
        io.github.fabiannxt.bandplan.ui.runOnMain { done(ok) }
    }

    private fun updateBandData(band: Band, change: (Band) -> Band) {
        store.update { d -> d.copy(bands = d.bands.map { if (it.id == band.id) change(it) else it }) }
        worker.execute {
            sync.publish(band)
            syncRehearsals()
        }
    }

    override fun propose(band: Band, draft: Draft) {
        val me = store.data.value.profile ?: return
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: return
        val now = nowMs()
        val p = Proposal(
            id = newId(),
            title = draft.title, place = draft.place, notes = draft.notes,
            s = draft.s, e = draft.e, repeat = draft.repeat, created = now,
            invitees = listOf(me.id) + fresh.calendarMembers.map { it.id },
        )
        // Alte Vorschläge (seit über 30 Tagen ohne Termin) aufräumen
        val cutoff = now - 30L * 24 * 60 * 60 * 1000
        updateBandData(band) {
            it.copy(myProposals = it.myProposals.filter { x -> Proposals.isCurrent(x, cutoff) } + p)
        }
    }

    override fun editProposal(band: Band, proposalId: String, index: Int, draft: Draft, scope: Scope) {
        val newId = newId()
        val now = nowMs()
        updateBandData(band) { b ->
            b.copy(myProposals = b.myProposals.flatMap {
                if (it.id == proposalId) Proposals.edit(it, index, draft, scope, newId, now) else listOf(it)
            })
        }
    }

    override fun deleteProposal(band: Band, proposalId: String, index: Int, scope: Scope) =
        updateBandData(band) { b ->
            b.copy(myProposals = b.myProposals.mapNotNull {
                if (it.id == proposalId) Proposals.applyDelete(it, index, scope) else it
            })
        }

    override fun answer(band: Band, proposal: Proposal, yes: Boolean) =
        updateBandData(band) { it.copy(myAnswers = it.myAnswers + (proposal.answerKey to yes)) }

    override fun setRoomBooked(band: Band, key: String, booked: Boolean) =
        updateBandData(band) {
            it.copy(myRooms = it.myRooms + (key to io.github.fabiannxt.bandplan.data.RoomMark(booked, nowMs())))
        }

    override fun cancelProposal(band: Band, proposalId: String) = worker.execute {
        val info = currentInfo(band)
        sync.publishInfo(band, info.copy(cancelled = (info.cancelled + proposalId).distinct()))
        syncRehearsals()
    }

    // ───────── Setlists ─────────

    private fun updateSetlists(band: Band, change: (List<io.github.fabiannxt.bandplan.data.SetlistPart>) -> List<io.github.fabiannxt.bandplan.data.SetlistPart>) {
        val before = listSigs()
        store.update { d -> d.copy(bands = d.bands.map { if (it.id == band.id) it.copy(mySetlists = change(it.mySetlists)) else it }) }
        // Eigene Änderung: offene Liste wieder im schnellen Takt prüfen
        openInterval = MUSIC_OPEN_MS
        worker.execute {
            sync.publish(band)
            syncChanged(before)
        }
    }

    /** Fingerabdruck jeder Liste (Titel, Songs, Reihenfolge) – um nur geänderte abzugleichen. */
    private fun listSigs(): Map<String, Int> {
        val d = store.data.value
        val me = d.profile ?: return emptyMap()
        return d.bands.flatMap { b -> Setlists.merge(b, me).map { it.id to (it.title + it.songs.joinToString { s -> s.key }).hashCode() } }
            .toMap()
    }

    /** Nur Listen mit Playlist abgleichen, die sich seit [before] geändert haben (oder gelöscht wurden). */
    private fun syncChanged(before: Map<String, Int>) {
        val after = listSigs()
        val linked = store.data.value.bands.flatMap { b -> b.myLinks.keys.map { it.substringBefore('|') } }.toSet()
        (before.keys + after.keys).filter { it in linked && before[it] != after[it] }.forEach { syncMusic(only = it) }
    }

    override fun createSetlist(band: Band, title: String): String {
        val id = newId()
        updateSetlists(band) { Setlists.create(it, id, title, nowMs()) }
        if (band.pair) worker.execute { linkPairs() }
        return id
    }

    override fun renameSetlist(band: Band, listId: String, title: String) =
        updateSetlists(band) { Setlists.rename(it, listId, title, nowMs()) }

    override fun deleteSetlist(band: Band, listId: String) =
        updateSetlists(band) { Setlists.delete(it, listId, nowMs()) }

    override fun addSong(band: Band, listId: String, song: SongInfo) {
        val now = nowMs()
        updateSetlists(band) { Setlists.addSong(it, listId, song, now.toDouble(), now) }
    }

    override fun removeSong(band: Band, listId: String, song: SongInfo) =
        updateSetlists(band) { Setlists.removeSong(it, listId, song, nowMs()) }

    override fun moveSong(band: Band, listId: String, song: SongInfo, order: Double) =
        updateSetlists(band) { Setlists.moveSong(it, listId, song, order, nowMs()) }

    // ───────── Demos ─────────

    /** Meinen Teil der Demos ändern – oder der Songideen, wenn [id] zu einer Idee gehört. */
    private fun updateDemos(band: Band, id: String = "", change: (List<DemoPart>) -> List<DemoPart>) {
        val me = store.data.value.profile ?: return
        store.update { d ->
            d.copy(bands = d.bands.map {
                when {
                    it.id != band.id -> it
                    Ideas.isIdea(id) -> it.copy(myIdeas = Demos.backup(Ideas.asDemos(it), me, change(it.myIdeas)))
                    else -> it.copy(myDemos = Demos.backup(it, me, change(it.myDemos)))
                }
            })
        }
        worker.execute { sync.publish(band) }
    }

    /** Alle Dateien eines Songs oder einer Idee (Aufnahmen und Audio-Notizen). */
    private fun fileIdsOf(v: DemoView) = v.uploads.map { it.file.id } + v.notes.mapNotNull { it.audio?.id }

    private fun myId() = store.data.value.profile?.id.orEmpty()

    private fun demoView(band: Band, demoId: String): io.github.fabiannxt.bandplan.data.DemoView? {
        val me = store.data.value.profile ?: return null
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: return null
        val all = if (Ideas.isIdea(demoId)) Ideas.merge(fresh, me) else Demos.merge(fresh, me)
        return all.firstOrNull { it.id == demoId }
    }

    override fun createDemo(band: Band, title: String): String {
        val id = newId()
        updateDemos(band) { io.github.fabiannxt.bandplan.data.Demos.create(it, id, title, nowMs()) }
        return id
    }

    override fun renameDemo(band: Band, demoId: String, title: String) =
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.rename(it, demoId, title, nowMs()) }

    override fun deleteDemo(band: Band, demoId: String) {
        // Alle Aufnahmen des Songs geben ihren Platz auf dem Server frei
        val fileIds = demoView(band, demoId)?.let(::fileIdsOf)?.toSet().orEmpty()
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.delete(it, demoId, nowMs()) }
        if (fileIds.isNotEmpty()) {
            store.update { it.copy(pendingFileRemovals = it.pendingFileRemovals + fileIds.map { f -> "${band.id}/$f" to 0 }) }
        }
        worker.execute {
            cleanupDemoFiles()
            removePendingFiles()
        }
    }

    override fun saveTrack(band: Band, demoId: String, track: io.github.fabiannxt.bandplan.data.TrackDef) =
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.setTrack(it, demoId, track.copy(at = maxOf(nowMs(), track.at + 1))) }

    override fun deleteTrack(band: Band, demoId: String, track: io.github.fabiannxt.bandplan.data.TrackDef) {
        // Aufnahmen der Spur, die kein gespeicherter Stand mehr braucht, geben ihren Platz frei
        val view = demoView(band, demoId)
        val inSnapshots = view?.snapshots?.flatMap { it.picks.values }?.toSet().orEmpty()
        val fileIds = view?.historyOf(track.id)?.filter { it.id !in inSnapshots }?.map { it.file.id }?.toSet().orEmpty()
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.deleteTrack(it, demoId, track, nowMs()) }
        queueFileRemovals(band.id, fileIds)
    }

    /** Dateien zum Löschen vom Server vormerken und gleich versuchen. */
    private fun queueFileRemovals(roomId: String, fileIds: Collection<String>) {
        if (fileIds.isEmpty()) return
        store.update { it.copy(pendingFileRemovals = it.pendingFileRemovals + fileIds.map { f -> "$roomId/$f" to 0 }) }
        worker.execute {
            cleanupDemoFiles()
            removePendingFiles()
        }
    }

    override fun uploadTrack(
        band: Band, demoId: String, trackId: String, file: io.github.fabiannxt.bandplan.ui.PickedFile, note: String, done: (String?) -> Unit,
    ) {
        // Läuft in der App weiter, auch wenn man die Seite verlässt; Fehler erscheinen als Meldung
        val key = "$demoId/$trackId"
        uploadsRunning.value = uploadsRunning.value + key
        fileWorker.execute {
            uploadTrackNow(band, demoId, trackId, file, note) { msg ->
                uploadsRunning.value = uploadsRunning.value - key
                if (msg != null) store.update { it.copy(notice = msg) }
                done(msg)
            }
        }
    }

    override fun addAudioNote(band: Band, demoId: String, file: PickedFile, text: String, done: (String?) -> Unit) {
        fileWorker.execute {
            val msg = when (val r = platform.prepareAudio(file)) {
                is AudioResult.Ok -> {
                    val uploaded = files.upload(band, r.bytes, r.ext, r.durationMs)
                    if (uploaded == null) {
                        "Hochladen hat nicht geklappt: ${files.lastProblem ?: "unbekannter Fehler"}"
                    } else {
                        val now = nowMs()
                        val note = io.github.fabiannxt.bandplan.data.DemoNote(
                            newId(), text.trim().ifEmpty { "Audio-Notiz" }.take(500),
                            by = myId(), created = now, audio = uploaded,
                        )
                        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.saveNote(it, demoId, note.copy(at = now)) }
                        null
                    }
                }
                else -> "Die Aufnahme konnte nicht gelesen werden."
            }
            if (msg != null) store.update { it.copy(notice = msg) }
            done(msg)
        }
    }

    private fun uploadTrackNow(
        band: Band, demoId: String, trackId: String, file: PickedFile, note: String, done: (String?) -> Unit,
    ): Unit = run {
        when (val r = platform.prepareAudio(file)) {
            AudioResult.Unsupported -> done(
                "Dieses Format kann Android nicht abspielen. Bitte vorher z. B. in MP3, M4A oder WAV umwandeln.",
            )
            AudioResult.TooLarge -> done(
                "Die Datei ist auch umgewandelt noch größer als 50 MB. Bitte kürzen oder teilen.",
            )
            AudioResult.Failed -> done("Die Datei konnte nicht gelesen werden.")
            is AudioResult.Ok -> {
                val uploaded = files.upload(band, r.bytes, r.ext, r.durationMs)
                if (uploaded == null) {
                    done("Hochladen hat nicht geklappt: ${files.lastProblem ?: "unbekannter Fehler"}")
                    return@run
                }
                val upload = io.github.fabiannxt.bandplan.data.TrackUpload(
                    newId(), trackId, uploaded, nowMs(), myId(), note.trim().take(200),
                )
                updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.addUpload(it, demoId, upload) }
                done(null)
            }
        }
    }

    // ───────── Songideen (gewünscht 21.12.2026) ─────────

    /** Datei vorbereiten und verschlüsselt hochladen; [done] bekommt die Datei oder eine Fehlermeldung. */
    private fun uploadAudio(band: Band, key: String, file: PickedFile, done: (io.github.fabiannxt.bandplan.data.DemoFile?, String?) -> Unit) {
        uploadsRunning.value = uploadsRunning.value + key
        fileWorker.execute {
            var result: io.github.fabiannxt.bandplan.data.DemoFile? = null
            var problem: String? = "Die Aufnahme konnte nicht hochgeladen werden."
            try {
                when (val r = platform.prepareAudio(file)) {
                    AudioResult.Unsupported -> problem =
                        "Dieses Format lässt sich nicht abspielen. Bitte vorher z. B. in MP3, M4A oder WAV umwandeln."
                    AudioResult.TooLarge -> problem =
                        "Die Datei ist auch umgewandelt noch größer als 50 MB. Bitte kürzen oder teilen."
                    AudioResult.Failed -> problem = "Die Datei konnte nicht gelesen werden."
                    is AudioResult.Ok -> {
                        result = files.upload(band, r.bytes, r.ext, r.durationMs)
                        problem = if (result != null) null
                        else "Hochladen hat nicht geklappt: ${files.lastProblem ?: "unbekannter Fehler"}"
                    }
                }
                done(result, problem)
            } finally {
                uploadsRunning.value = uploadsRunning.value - key
                problem?.let(::notice)
            }
        }
    }

    override fun addIdea(
        band: Band, title: String, file: PickedFile, note: String, key: String, bpm: Double, done: (String?) -> Unit,
    ) =
        uploadAudio(band, UiActions.NEW_IDEA, file) { uploaded, problem ->
            if (uploaded != null) {
                val now = nowMs()
                val trackId = newId()
                val upload = io.github.fabiannxt.bandplan.data.TrackUpload(newId(), trackId, uploaded, now, myId())
                // Als Notiz, damit sie jeder später ändern oder ergänzen kann
                val notes = note.trim().take(500).ifEmpty { null }?.let {
                    listOf(io.github.fabiannxt.bandplan.data.DemoNote(newId(), it, by = myId(), created = now, at = now))
                }.orEmpty()
                val id = Ideas.PREFIX + newId()
                updateDemos(band, id) { mine ->
                    var next = Ideas.create(mine, id, title.trim().take(80), trackId, upload, now, notes)
                    if (key.isNotEmpty()) next = Demos.setKey(next, id, key, now)
                    if (bpm > 0) next = Demos.setBpm(next, id, bpm, now)
                    next
                }
            }
            done(problem)
        }

    override fun addIdeaTrack(
        band: Band, ideaId: String, name: String, icon: String, file: PickedFile, note: String,
        offsetMs: Long, done: (String?) -> Unit,
    ) = uploadAudio(band, "$ideaId/${UiActions.NEW_TRACK}", file) { uploaded, problem ->
        if (uploaded != null) {
            val now = nowMs()
            val trackId = newId()
            val order = (demoView(band, ideaId)?.tracks?.maxOfOrNull { it.order } ?: 0.0) + 1
            val track = io.github.fabiannxt.bandplan.data.TrackDef(trackId, name.trim().take(40), icon, order, now)
            val upload = io.github.fabiannxt.bandplan.data.TrackUpload(newId(), trackId, uploaded, now, myId(), note.trim().take(200))
            updateDemos(band, ideaId) { mine ->
                val next = Demos.addUpload(Demos.setTrack(mine, ideaId, track), ideaId, upload)
                if (offsetMs == 0L) next else Demos.setOffset(next, ideaId, upload.id, offsetMs, now)
            }
        }
        done(problem)
    }

    override fun mergeIdeas(band: Band, targetId: String, sourceIds: List<String>) {
        store.update { d ->
            val title = demoView(band, targetId)?.title.orEmpty()
            d.copy(mixes = sourceIds.fold(d.mixes) { all, id -> Mixes.copy(all, id, targetId, title, nowMs()) })
        }
        updateDemos(band, targetId) { Ideas.mergeInto(it, targetId, sourceIds, nowMs()) }
    }

    override fun ideaToDemo(band: Band, ideaId: String) {
        val me = store.data.value.profile ?: return
        val idea = demoView(band, ideaId) ?: return
        val demoId = newId()
        val now = nowMs()
        // Beides in einem Schritt: Die Aufnahmen gehören immer zu genau einem von beiden
        store.update { d ->
            d.copy(bands = d.bands.map {
                if (it.id != band.id) it else it.copy(
                    myDemos = Demos.backup(it, me, it.myDemos + Ideas.toDemo(idea, demoId, now)),
                    myIdeas = Ideas.markConverted(it.myIdeas, ideaId, demoId, now),
                )
            }, mixes = Mixes.copy(d.mixes, ideaId, demoId, idea.title, now))
        }
        worker.execute { sync.publish(band) }
    }

    override fun setTrackOffset(band: Band, demoId: String, uploadId: String, ms: Long) =
        updateDemos(band, demoId) { Demos.setOffset(it, demoId, uploadId, ms, nowMs()) }

    override fun setDemoFinished(band: Band, demoIds: Collection<String>, on: Boolean) =
        updateDemos(band) { mine -> demoIds.fold(mine) { acc, id -> Demos.setFinished(acc, id, on, nowMs()) } }

    /** Laufende Uploads („Song/Spur“) – bleiben sichtbar, auch wenn man die Seite verlässt. */
    private val uploadsRunning = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    override fun uploads(): kotlinx.coroutines.flow.StateFlow<Set<String>> = uploadsRunning

    override fun restoreUpload(band: Band, demoId: String, upload: io.github.fabiannxt.bandplan.data.TrackUpload) {
        // Nach oben schieben statt kopieren (gewünscht 21.12.2026)
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.promote(it, demoId, upload.id, nowMs()) }
    }

    override fun saveSnapshot(band: Band, demoId: String, name: String) {
        val view = demoView(band, demoId) ?: return
        val picks = view.tracks.mapNotNull { t -> view.current[t.id]?.let { t.id to it.id } }.toMap()
        val snap = io.github.fabiannxt.bandplan.data.DemoSnapshot(newId(), name, nowMs(), myId(), picks)
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.addSnapshot(it, demoId, snap) }
    }

    override fun saveSheet(
        band: Band, demoId: String,
        before: List<io.github.fabiannxt.bandplan.data.SheetSection>,
        after: List<io.github.fabiannxt.bandplan.data.SheetSection>,
    ) = updateDemos(band, demoId) {
        io.github.fabiannxt.bandplan.data.Demos.saveSheet(it, demoId, before, after, nowMs())
    }

    override fun setDemoKey(band: Band, demoId: String, key: String) =
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.setKey(it, demoId, key, nowMs()) }

    override fun setDemoBpm(band: Band, demoId: String, bpm: Double) =
        updateDemos(band, demoId) { Demos.setBpm(it, demoId, bpm, nowMs()) }

    override fun markDemoSeen(demoId: String): Long {
        val before = store.data.value.seenDemos[demoId] ?: store.data.value.newSince
        store.update { it.copy(seenDemos = it.seenDemos + (demoId to nowMs())) }
        return before
    }

    override fun reorderDemos(band: Band, ids: List<String>) =
        updateDemos(band) { io.github.fabiannxt.bandplan.data.Demos.setPositions(it, ids, nowMs()) }

    override fun reorderTracks(band: Band, demoId: String, tracks: List<io.github.fabiannxt.bandplan.data.TrackDef>) =
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.setTrackOrder(it, demoId, tracks, nowMs()) }

    override fun removeUpload(band: Band, demoId: String, upload: io.github.fabiannxt.bandplan.data.TrackUpload) {
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.removeUpload(it, demoId, upload.id, nowMs()) }
        // Datei auch vom Server löschen – aber nur, wenn keine andere Version sie noch nutzt
        // (z. B. „Wiederherstellen“ legt eine neue Version mit derselben Datei an)
        val stillUsed = demoView(band, demoId)?.uploads?.any { it.file.id == upload.file.id } == true
        if (!stillUsed) {
            store.update { it.copy(pendingFileRemovals = it.pendingFileRemovals + ("${band.id}/${upload.file.id}" to 0)) }
        }
        worker.execute {
            cleanupDemoFiles()
            removePendingFiles()
        }
    }

    /** Ausstehende Server-Löschungen erledigen (klappt es nicht, beim nächsten Start erneut). */
    private fun removePendingFiles() {
        store.data.value.pendingFileRemovals.forEach { (entry, tries) ->
            val (room, id) = entry.split('/').takeIf { it.size == 2 } ?: return@forEach
            val done = files.remove(room, id, store.data.value.roomServers[room])
            store.update {
                // Nach vielen Versuchen aufgeben (Datei schon weg oder Löschen nicht freigeschaltet)
                if (done || tries >= 20) it.copy(pendingFileRemovals = it.pendingFileRemovals - entry)
                else it.copy(pendingFileRemovals = it.pendingFileRemovals + (entry to tries + 1))
            }
        }
    }

    override fun saveComment(band: Band, demoId: String, comment: io.github.fabiannxt.bandplan.data.TrackComment) =
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.saveComment(it, demoId, comment.copy(at = nowMs())) }

    override fun saveReply(band: Band, demoId: String, reply: io.github.fabiannxt.bandplan.data.CommentReply) =
        updateDemos(band, demoId) { Demos.saveReply(it, demoId, reply.copy(at = nowMs())) }

    override fun setDownbeats(band: Band, demoId: String, marks: Map<String, Long>) =
        updateDemos(band, demoId) { Demos.setDownbeats(it, demoId, marks, nowMs()) }

    override fun saveNote(band: Band, demoId: String, note: io.github.fabiannxt.bandplan.data.DemoNote) =
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.saveNote(it, demoId, note.copy(at = nowMs())) }

    override fun deleteSnapshot(band: Band, demoId: String, snapshotId: String) =
        updateDemos(band, demoId) { io.github.fabiannxt.bandplan.data.Demos.removeSnapshot(it, demoId, snapshotId, nowMs()) }

    override fun restoreSnapshot(band: Band, demoId: String, snapshotId: String) {
        val view = demoView(band, demoId) ?: return
        val snap = view.snapshots.firstOrNull { it.id == snapshotId } ?: return
        val now = nowMs()
        // Gewählte Versionen nach oben schieben (keine Kopien)
        val ids = snap.picks.values.filter { id -> view.upload(id) != null && view.current.values.none { it.id == id } }
        if (ids.isEmpty()) return
        updateDemos(band, demoId) { mine -> ids.fold(mine) { acc, id -> io.github.fabiannxt.bandplan.data.Demos.promote(acc, demoId, id, now) } }
    }

    override fun demoAudio(band: Band, file: io.github.fabiannxt.bandplan.data.DemoFile, done: (String?) -> Unit) =
        fileWorker.execute { done(files.get(band, file)) }

    override fun demoProblem(): String? = files.lastProblem

    override fun demoAudioLocal(file: io.github.fabiannxt.bandplan.data.DemoFile) = files.isLocal(file)

    override fun exportAudio(
        band: Band, file: io.github.fabiannxt.bandplan.data.DemoFile, folder: io.github.fabiannxt.bandplan.ui.PickedFile, name: String, done: (Boolean) -> Unit,
    ) = fileWorker.execute {
        val path = files.get(band, file)
        done(path != null && platform.exportFile(path, folder, name, files.mime(file.ext)))
    }

    override fun shareText(text: String, title: String) = platform.shareText(text, title)

    override fun readTextFile(file: PickedFile): String? = platform.readText(file)

    override fun writeTextFile(file: PickedFile, text: String): Boolean = platform.writeText(file, text)

    /** Heruntergeladene Aufnahmen löschen, die zu keinem Song (mehr) gehören. */
    private fun cleanupDemoFiles() {
        val d = store.data.value
        val me = d.profile ?: return
        val keep = d.bands.flatMap { b ->
            (Demos.merge(b, me) + Ideas.merge(b, me)).flatMap(::fileIdsOf) + (b.myBlends + b.members.values.flatMap { it.blends }).mapNotNull { it.file?.id }
        }.toSet() + freshFiles.entries.filter { nowMs() - it.second < 3_600_000 }.map { it.first }
        runCatching { files.cleanup(keep) }
    }

    // ───────── Spotify/Tidal ─────────

    private fun clientId(service: String) =
        if (Pairs.service(service) == MusicAuth.SPOTIFY) config.spotifyClientId else config.tidalClientId

    /** „Spotify“ bzw. in Paaren beim Partner „Spotify von Ben“ */
    private fun accountName(account: String): String {
        val name = if (Pairs.service(account) == MusicAuth.SPOTIFY) "Spotify" else "Tidal"
        val who = Pairs.bandId(account)?.let { id -> store.data.value.bands.firstOrNull { it.id == id } }?.let(Pairs::partner)?.name
        return if (who == null) name else "$name von $who"
    }

    override fun musicConfigured(service: String) = clientId(service).isNotBlank()

    override fun musicConnected(service: String) = store.data.value.music.containsKey(service)

    override fun musicLikesMissing(service: String) =
        store.data.value.music[service]?.let { MusicAuth.likesMissing(Pairs.service(service), it) } == true

    /** Eigener Faden fürs Abspielen (wartet ggf. auf Spotify), damit der Abgleich nicht hängt. */
    private val player = Worker(1)

    private fun notice(text: String) = store.update { it.copy(notice = text) }

    /** Link in der passenden App öffnen (Spotify/Tidal), sonst im Browser. */
    private fun open(vararg uris: String) {
        for (u in uris) if (platform.openUrl(u)) return
    }

    /** Verknüpfte Playlist einer Liste – meine oder die meines verknüpften Kontos (z. B. PC). */
    private fun playlistOf(band: Band, listId: String, service: String): String? =
        band.linksFor(listId)[service]?.playlistId
            ?: store.data.value.profile?.let { me -> Persons.partner(band, me, me.id) }
                ?.let { band.members[it]?.playlists?.get(linkKey(listId, service)) }

    /**
     * Song nur vom anderen Dienst bekannt (z. B. aus einer Schnittmenge): beim Antippen einmal nach
     * Titel und Künstler suchen; das Ergebnis wird gemerkt.
     */
    private fun searchId(svc: MusicService, song: SongInfo): String? {
        val match = io.github.fabiannxt.bandplan.data.Blends.matchKey(song.title, song.artist)
        val key = "${svc.id}|titel|$match"
        idCache[key]?.let { if (it.isNotEmpty()) return it }
        val hit = svc.search("${song.title} ${song.artist}")?.firstOrNull {
            io.github.fabiannxt.bandplan.data.Blends.matchKey(it.title, it.artist) == match
        } ?: return null
        val id = (if (svc.id == MusicAuth.SPOTIFY) hit.spotifyId else hit.tidalId) ?: return null
        idCache[key] = id
        runCatching { LocalFiles.append(idFile, "$key=$id\n") }
        return id
    }

    override fun playSong(band: Band, listId: String, song: SongInfo, service: String) = player.execute {
        val svc = service(service) ?: return@execute
        val name = accountName(service)
        val trackId = (if (svc.id == MusicAuth.SPOTIFY) song.spotifyId else song.tidalId) ?: idFor(svc, song) ?: searchId(svc, song)
        if (trackId == null) {
            notice("„${song.title}“ gibt es bei $name leider nicht.")
            return@execute
        }
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: band
        if (svc !is SpotifyService) {
            // Tidal erlaubt anderen Apps kein direktes Abspielen: verknüpfte Playlist in der Tidal-App öffnen
            val tidalList = playlistOf(fresh, listId, service)
            open(tidalList?.let { "https://tidal.com/browse/playlist/$it" } ?: "https://tidal.com/browse/track/$trackId")
            return@execute
        }
        val pid = playlistOf(fresh, listId, service)
        val link = "https://open.spotify.com/track/$trackId"
        // Konto des Partners: nur öffnen – Abspielen würde die Musik auf dessen Handy starten
        if (Pairs.isPartner(service)) {
            open("spotify:track:$trackId", link)
            return@execute
        }
        // Mit verknüpfter Playlist: Song innerhalb dieser Playlist öffnen
        val targets = if (pid == null) arrayOf("spotify:track:$trackId", link)
        else arrayOf("$link?context=" + UrlCodec.encode("spotify:playlist:$pid"), "spotify:track:$trackId")
        when (svc.play(pid, trackId, null)) {
            SpotifyService.Play.OK -> Unit
            SpotifyService.Play.PREMIUM -> open(*targets)
            SpotifyService.Play.PERMISSION -> notice(
                "Zum Abspielen braucht BandPlan eine neue Erlaubnis von Spotify. Bitte in den Einstellungen " +
                    "Spotify trennen und neu verbinden.",
            )
            SpotifyService.Play.NO_DEVICE -> {
                // Spotify läuft gerade nicht: App öffnen und kurz warten, bis sie bereit ist
                open(*targets)
                repeat(8) {
                    sleepMs(1_500)
                    val device = svc.device() ?: return@repeat
                    if (svc.play(pid, trackId, device) == SpotifyService.Play.OK) return@execute
                }
            }
            SpotifyService.Play.FAILED -> open(*targets)
        }
    }

    override fun musicLoginUrl(service: String, thenLink: String?): String? {
        val id = clientId(service).ifBlank { return null }
        val verifier = MusicAuth.newVerifier()
        val state = MusicAuth.newState()
        store.update { it.copy(pendingAuth = PendingAuth(service, verifier, state, thenLink)) }
        // Paar: Im Browser ist vielleicht noch die andere Person angemeldet
        val second = Pairs.isPartner(service) || store.data.value.music.keys.any { it != service && Pairs.service(it) == service }
        return MusicAuth.authorizeUrl(Pairs.service(service), id, verifier, state, askAccount = second)
    }

    /** Rücksprung aus dem Browser (bandplan://auth/…?code=…&state=…). */
    fun finishMusicAuth(url: String) = worker.execute {
        fun param(name: String) = url.substringAfter('?', "").split('&')
            .firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.let(UrlCodec::decode)
        val pending = store.data.value.pendingAuth ?: return@execute
        store.update { it.copy(pendingAuth = null) }
        val code = param("code")
        if (code == null || param("state") != pending.state) {
            notice(
                if (param("error") == "access_denied") "Die Anmeldung bei ${accountName(pending.service)} wurde abgebrochen."
                else "Die Anmeldung hat nicht geklappt. Bitte versuch es noch einmal.",
            )
            return@execute
        }
        val result = MusicAuth.exchange(Pairs.service(pending.service), clientId(pending.service), code, pending.verifier)
        val token = result.token
        if (token == null) {
            store.update { it.copy(notice = "Die Anmeldung hat nicht geklappt. Bitte versuch es noch einmal.") }
            return@execute
        }
        // Paar inzwischen gelöscht? Dann keinen Zugang aufheben
        Pairs.bandId(pending.service)?.let { id -> if (store.data.value.bands.none { it.id == id }) return@execute }
        loginProblem(pending.service, token)?.let { return@execute notice(it) }
        store.update { it.copy(music = it.music + (pending.service to token), musicExpired = it.musicExpired - pending.service) }
        pending.thenLink?.split("/")?.takeIf { it.size == 2 }?.let { (bandId, listId) ->
            store.data.value.bands.firstOrNull { it.id == bandId }?.let { doLink(it, listId, pending.service) }
        }
        linkPairs()
    }

    private fun open(account: String, token: io.github.fabiannxt.bandplan.data.MusicToken): MusicService =
        if (Pairs.service(account) == MusicAuth.SPOTIFY) SpotifyService(token.access) else TidalService(token.access)

    /** Spotify lässt je App nur wenige, einzeln eingetragene Konten zu; „voll“ und „nicht eingetragen“ sehen gleich aus. */
    private fun notAllowed(svc: MusicService) =
        svc.id == MusicAuth.SPOTIFY && svc.lastError == 403 && svc.lastDetail.orEmpty().contains("regist", ignoreCase = true)

    private val notAllowedText = "Spotify lässt dieses Konto noch nicht zu: Es ist nicht freigeschaltet, oder alle Plätze sind " +
        "belegt (Spotify erlaubt BandPlan nur wenige Konten).\n\nBitte die Person, von der du BandPlan hast, das Konto im " +
        "Spotify-Entwicklerbereich unter „User Management“ einzutragen, mit Name und Spotify-E-Mail. Danach hier noch einmal verbinden."

    /** Frisch angemeldet: Darf BandPlan das Konto benutzen, und gehört es nicht schon der anderen Person? null = alles gut. */
    private fun loginProblem(account: String, token: io.github.fabiannxt.bandplan.data.MusicToken): String? {
        val svc = open(account, token)
        val id = svc.userId()
        if (id == null) {
            val refused = notAllowed(svc) || (Pairs.isPartner(account) && svc.id == MusicAuth.SPOTIFY && svc.lastError == 403)
            return if (refused) notAllowedText else null
        }
        // Ich und der Partner eines Paars brauchen verschiedene Konten (zwei Partner verschiedener Paare nicht)
        val others = store.data.value.music.keys.filter {
            it != account && Pairs.service(it) == svc.id && Pairs.isPartner(it) != Pairs.isPartner(account)
        }
        if (others.none { service(it)?.userId() == id }) return null
        val name = if (svc.id == MusicAuth.SPOTIFY) "Spotify" else "Tidal"
        return "Dieses $name-Konto ist schon bei der anderen Person verbunden. Jede Person braucht ihr eigenes Konto.\n\n" +
            if (svc.id == MusicAuth.SPOTIFY) "Tippe noch einmal auf „Verbinden“ und im Browser auf „Nicht du?“, dann mit dem richtigen Konto anmelden."
            else "Melde dich im Browser auf tidal.com ab, tippe dann noch einmal auf „Verbinden“ und nimm das richtige Konto."
    }

    // ───────── Paare (28.12.2026) ─────────

    /** Paar verlassen oder gelöscht: Zugänge des Partners sofort vergessen. */
    private fun forgetPartner(band: Band) {
        if (!band.pair) return
        store.update { d ->
            d.copy(
                music = d.music.filterKeys { Pairs.bandId(it) != band.id },
                musicExpired = d.musicExpired.filter { Pairs.bandId(it) != band.id }.toSet(),
            )
        }
        schedulePairs(without = band.id)
    }

    /** Abgleich im Hintergrund nur, solange es ein Paar gibt und er nicht ausgeschaltet ist. */
    private fun schedulePairs(without: String? = null) {
        val d = store.data.value
        platform.schedulePairs(d.pairSync > 0 && d.bands.any { it.pair && it.id != without }, d.pairSync)
    }

    override fun setPairSync(minutes: Int) {
        store.update { it.copy(pairSync = minutes) }
        schedulePairs()
    }

    override fun renamePartner(band: Band, name: String) =
        updateBandData(band) { b -> Pairs.change(b) { it.copy(name = name) } }

    /** Wann eine Playlist zuletzt nicht angelegt werden konnte (Liste|Konto): erst nach einer Stunde wieder versuchen. */
    private val linkFailed = SyncMap<String, Long>()

    /** Jedes verbundene Konto eines Paars bekommt jede gemeinsame Playlist. */
    private fun linkPairs() {
        val me = store.data.value.profile ?: return
        if (!musicAutoSync() || nowMs() < musicPauseUntil) return
        for (band in store.data.value.bands) {
            for ((listId, account) in Pairs.missingLinks(band, me, ::musicConnected)) {
                val key = linkKey(listId, account)
                if (nowMs() - (linkFailed[key] ?: 0) < 3_600_000) continue
                linkFailed[key] = nowMs()
                doLink(band, listId, account, adopt = false)
            }
        }
    }

    /**
     * Hintergrund-Abgleich der Paare (Android: WorkManager, abgesprochen 28.12.2026). Fragt je Playlist nur, ob
     * sich etwas geändert hat, und lädt die Songs erst dann. Blockiert bis fertig; nicht im Haupt-Thread aufrufen.
     */
    fun backgroundPairs() {
        val done = kotlinx.coroutines.flow.MutableStateFlow(false)
        worker.execute {
            try {
                // Bei offener App läuft der normale Abgleich
                if (!visible && nowMs() >= musicPauseUntil) {
                    linkPairs()
                    syncMusic(background = true)
                    val s = store.data.value.notify
                    if (s.on && !Notifier.inQuietHours(s, nowMs())) checkNews(notify = !visible)
                }
            } finally {
                done.value = true
            }
        }
        var waited = 0L
        while (!done.value && waited < 9 * 60_000L) {
            sleepMs(250)
            waited += 250
        }
    }

    override fun disconnectMusic(service: String) {
        store.update { d ->
            // Verknüpfungen bleiben: nach erneutem Anmelden geht es mit derselben Playlist weiter
            // (sonst entstünde jedes Mal eine neue, doppelte Playlist)
            d.copy(music = d.music - service, musicExpired = d.musicExpired - service)
        }
    }

    /** Dienst mit gültigem Zugang (erneuert ihn bei Bedarf); null = nicht verbunden. */
    private fun service(id: String): MusicService? {
        var token = store.data.value.music[id] ?: return null
        if (nowMs() >= token.expiresAt) {
            val r = MusicAuth.refresh(Pairs.service(id), clientId(id), token)
            when {
                r.token != null -> {
                    token = r.token!!
                    store.update { it.copy(music = it.music + (id to token)) }
                }
                r.invalid -> {
                    val name = if (Pairs.service(id) == MusicAuth.SPOTIFY) "Spotify" else "Tidal"
                    val text = if (Pairs.isPartner(id)) "Bitte verbinde ${accountName(id)} auf der Startseite neu"
                    else "Bitte melde dich in den Einstellungen neu bei $name an"
                    store.update {
                        it.copy(
                            music = it.music - id,
                            musicExpired = it.musicExpired + id,
                            notice = "$text (das verlangt $name regelmäßig).",
                        )
                    }
                    return null
                }
                else -> return null
            }
        }
        return open(id, token)
    }

    override fun searchSongs(service: String, query: String, done: (List<SongInfo>?, Int, String?) -> Unit) =
        worker.execute {
            val svc = service(service)
            val found = svc?.search(query)
            done(found, svc?.lastError ?: 0, svc?.lastDetail)
        }

    override fun linkSetlist(band: Band, listId: String, service: String) = worker.execute { doLink(band, listId, service) }

    /** [adopt]: eine gleichnamige Playlist in diesem Konto übernehmen, statt eine neue anzulegen */
    private fun doLink(band: Band, listId: String, serviceId: String, adopt: Boolean = true) {
        val me = store.data.value.profile ?: return
        val svc = service(serviceId) ?: return
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id } ?: return
        // Schon verknüpft (z. B. doppelt getippt)? Dann keine zweite Playlist anlegen
        if (linkKey(listId, serviceId) in fresh.myLinks) return
        val view = Setlists.merge(fresh, me).firstOrNull { it.id == listId } ?: return
        val serviceName = accountName(serviceId)
        // Gibt es dort schon eine Playlist mit genau diesem Namen? Dann diese verbinden statt eine zweite anlegen
        val taken = fresh.myLinks.filterKeys { !it.startsWith("$listId|") }.values
            .filter { it.service == serviceId }.map { it.playlistId }.toSet()
        val mine = if (adopt) svc.myPlaylists() else null
        // Mein verknüpftes Konto (z. B. PC) hat diese Setlist schon mit einer Playlist in
        // meinem Konto verbunden? Dann genau diese nutzen (keine doppelte Playlist)
        val partnerPid = io.github.fabiannxt.bandplan.data.Persons.partner(fresh, me, me.id)
            ?.let { fresh.members[it]?.playlists?.get(linkKey(listId, serviceId)) }
        val existing = mine?.firstOrNull { (id, _) -> id == partnerPid && id !in taken }
            ?: mine?.firstOrNull { (id, name) -> name.trim().equals(view.title.trim(), ignoreCase = true) && id !in taken }
        if (existing != null) {
            store.update { d ->
                d.copy(
                    bands = d.bands.map {
                        if (it.id == band.id) {
                            it.copy(
                                myLinks = it.myLinks + (linkKey(listId, serviceId) to PlaylistLink(serviceId, existing.first, emptySet(), "")),
                                linkAsked = it.linkAsked + listId,
                                linkOff = it.linkOff - linkKey(listId, serviceId),
                            )
                        } else it
                    },
                    notice = "In $serviceName gibt es schon eine Playlist „${existing.second}“. BandPlan verbindet " +
                        "sich mit ihr, statt eine zweite anzulegen. Songs, die nur dort sind, kommen in die Liste.",
                )
            }
            syncMusic(only = listId)
            return
        }
        val pid = svc.createPlaylist(view.title)
        if (pid == null) {
            val name = accountName(serviceId)
            val why = if (notAllowed(svc)) notAllowedText else when (svc.lastError) {
                0 -> "Keine Internetverbindung."
                401 -> "Die Anmeldung ist abgelaufen – bitte in den Einstellungen neu verbinden."
                403 -> "$name erlaubt das nicht (Fehler 403). Bitte in den Einstellungen neu verbinden."
                429 -> svc.lastDetail ?: "Zu viele Anfragen – bitte später nochmal versuchen."
                else -> "Fehler ${svc.lastError}" + (svc.lastDetail?.let { " – $name meldet: $it" } ?: "")
            }
            store.update { it.copy(notice = "Die Playlist konnte bei $name nicht angelegt werden. $why") }
            return
        }
        store.update { d ->
            d.copy(bands = d.bands.map {
                if (it.id == band.id) {
                    it.copy(
                        myLinks = it.myLinks + (linkKey(listId, serviceId) to PlaylistLink(serviceId, pid, emptySet(), "")),
                        linkAsked = it.linkAsked + listId,
                        linkOff = it.linkOff - linkKey(listId, serviceId),
                    )
                } else it
            })
        }
        syncMusic(only = listId)
    }

    override fun musicPlaylists(service: String, done: (List<Pair<String, String>>?, String?) -> Unit) =
        worker.execute {
            val svc = service(service) ?: return@execute done(null, "Nicht verbunden – bitte in den Einstellungen neu verbinden.")
            val list = svc.myPlaylists()
            val name = accountName(service)
            done(
                list,
                if (list != null) null
                else if (notAllowed(svc)) notAllowedText
                else when (svc.lastError) {
                    0 -> "Keine Verbindung. Bitte später nochmal versuchen."
                    401 -> "Die Anmeldung bei $name ist abgelaufen. Bitte in den Einstellungen trennen und neu verbinden."
                    403 -> "$name erlaubt das Lesen deiner Playlists nicht (Fehler 403). Bitte in den Einstellungen " +
                        "trennen und neu verbinden." + (svc.lastDetail?.let { "\n$name meldet: $it" } ?: "")
                    else -> "Fehler ${svc.lastError}" + (svc.lastDetail?.let { "\n$name meldet: $it" } ?: "")
                },
            )
        }

    override fun importPlaylist(band: Band, service: String, playlistId: String, name: String, done: (String?) -> Unit) =
        worker.execute {
            val svc = service(service) ?: return@execute done(null)
            val items = svc.items(playlistId)?.distinctBy { it.song.key } ?: return@execute done(null)
            // Songs ohne lesbare Angaben würden beim Abgleich wieder aus der Playlist fliegen
            if (items.any { it.song.title == "?" }) return@execute done(null)
            val listId = newId()
            val now = nowMs()
            val keys = items.map { it.song.key }
            val link = PlaylistLink(
                service, playlistId, keys.toSet(), name,
                order = keys, ids = items.associate { it.serviceId to it.song.key },
            )
            store.update { d ->
                d.copy(bands = d.bands.map { b ->
                    if (b.id != band.id) return@map b
                    var mine = Setlists.create(b.mySetlists, listId, name, now)
                    items.forEachIndexed { i, t -> mine = Setlists.addSong(mine, listId, t.song, i + 1.0, now) }
                    b.copy(
                        mySetlists = mine,
                        myLinks = b.myLinks + (linkKey(listId, service) to link),
                        linkAsked = b.linkAsked + listId,
                    )
                })
            }
            store.data.value.bands.firstOrNull { it.id == band.id }?.let(sync::publish)
            done(listId)
            linkPairs()
        }

    // ───────── Musik-Schnittmenge ─────────

    /** [partner]: Beitrag des Partners in einem Paar statt meines eigenen */
    private fun updateBlends(
        band: Band, partner: Boolean = false,
        change: (List<io.github.fabiannxt.bandplan.data.BlendPart>) -> List<io.github.fabiannxt.bandplan.data.BlendPart>,
    ) {
        store.update { d ->
            d.copy(bands = d.bands.map { b ->
                when {
                    b.id != band.id -> b
                    partner -> Pairs.change(b) { it.copy(blends = change(it.blends)) }
                    else -> b.copy(myBlends = change(b.myBlends))
                }
            })
        }
        if (partner) return
        worker.execute { store.data.value.bands.firstOrNull { it.id == band.id }?.let(sync::publish) }
    }

    override fun startBlend(band: Band, title: String, k: Int): String {
        val id = newId()
        updateBlends(band) { io.github.fabiannxt.bandplan.data.Blends.start(it, id, title, k, nowMs()) }
        return id
    }

    override fun contributeBlend(band: Band, blendId: String, picks: List<Triple<String, String, String>>, done: (String?) -> Unit) =
        worker.execute {
            val songs = mutableListOf<SongInfo>()
            for ((serviceId, playlistId, name) in picks) {
                val svc = service(serviceId)
                    ?: return@execute done("Nicht mit ${blendServiceName(serviceId)} verbunden – bitte in den Einstellungen verbinden.")
                val items = svc.items(playlistId)
                    ?: return@execute done(
                        "„$name“ konnte nicht gelesen werden (Fehler ${svc.lastError})." +
                            if (playlistId == "liked") " Für Lieblingssongs bitte in den Einstellungen trennen und neu verbinden." else "",
                    )
                songs += items.map { it.song }
            }
            // Songliste als verschlüsselte Datei (keine Grenze durch den Bandstand)
            val lines = io.github.fabiannxt.bandplan.data.Blends.packAll(songs)
            val file = files.upload(band, lines.joinToString("\n").encodeToByteArray(), "txt", 0)
                ?: return@execute done("Hochladen hat nicht geklappt: ${files.lastProblem ?: "unbekannter Fehler"}")
            // Alle gewählten Playlists gehören einer Person
            val partner = picks.any { Pairs.isPartner(it.first) }
            putBlendFile(band, blendId, file, lines, picks.map { p -> p.third }, picks.map { p -> "${p.first}|${p.second}" }, partner)
            // Frisch eingelesen: erst morgen wieder prüfen
            noteBlendCheck(checkKey(blendId, partner), nowMs(), "")
            maintainBlends()
            done(null)
        }

    /** Neue Songliste eintragen; die alte Datei wird vom Server gelöscht. */
    private fun putBlendFile(
        band: Band, blendId: String, file: io.github.fabiannxt.bandplan.data.DemoFile, lines: List<String>,
        sources: List<String>, picks: List<String>, partner: Boolean = false,
    ) {
        val blends = io.github.fabiannxt.bandplan.data.Blends
        blends.cache.value = blends.cache.value + (file.id to lines)
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id }
        val parts = if (partner) fresh?.let(Pairs::partner)?.blends else fresh?.myBlends
        val old = parts?.firstOrNull { it.id == blendId }?.file
        if (old != null) store.update { it.copy(pendingFileRemovals = it.pendingFileRemovals + ("${band.id}/${old.id}" to 0)) }
        updateBlends(band, partner) { blends.contributeFile(it, blendId, file, lines.size, sources, nowMs(), picks = picks) }
    }

    /** Schlüssel in [io.github.fabiannxt.bandplan.data.AppData.blendChecks], je Person eines Paars eigener */
    private fun checkKey(blendId: String, partner: Boolean) = if (partner) "$blendId~partner" else blendId

    private fun noteBlendCheck(blendId: String, at: Long, stamp: String) = store.update {
        it.copy(blendChecks = it.blendChecks + (blendId to io.github.fabiannxt.bandplan.data.BlendCheck(at, stamp)))
    }

    /**
     * Meine gewählten Playlists neu einlesen, falls sich dort etwas geändert hat (gewünscht 24.12.2026):
     * höchstens einmal am Tag, beim Öffnen der Setlists. Erst die kleine Abfrage der Versionskennung,
     * ganz gelesen wird nur bei Änderungen (Lieblingssongs haben keine Kennung). Klappt etwas nicht,
     * bleibt die alte Songliste. [force] = Knopf „Jetzt aktualisieren“. Rückgabe: Meldung.
     */
    private fun updateMyBlendNow(band: Band, part: io.github.fabiannxt.bandplan.data.BlendPart, force: Boolean, partner: Boolean = false): String {
        val blends = io.github.fabiannxt.bandplan.data.Blends
        val check = checkKey(part.id, partner)
        val last = store.data.value.blendChecks[check]
        val now = nowMs()
        val old = part.file
        if (part.deleted || !part.joined || part.picks.isEmpty() || old == null) return "Wähl zuerst deine Playlists."
        if (!force && !blends.checkDue(last, now)) return ""
        fun later(text: String): String {
            noteBlendCheck(check, now - blends.CHECK_MS + blends.RETRY_MS, last?.stamp.orEmpty())
            return text
        }
        val before = blends.cache.value[old.id] ?: return later("Die bisherige Songliste ist noch nicht geladen. Versuch es gleich noch mal.")
        val picks = part.picks.map { p ->
            val id = p.substringBefore('|')
            val svc = service(id) ?: return later("Nicht mit ${blendServiceName(id)} verbunden – bitte in den Einstellungen verbinden.")
            svc to p.substringAfter('|')
        }
        val stamps = picks.map { (svc, id) -> if (id == "liked") null else svc.snapshot(id) }
        val stamp = if (stamps.any { it == null }) "" else stamps.joinToString("|")
        if (stamp.isNotEmpty() && stamp == last?.stamp) {
            noteBlendCheck(check, now, stamp)
            return "Alles aktuell."
        }
        val songs = picks.flatMap { (svc, id) ->
            svc.items(id)?.map { it.song } ?: return later("Eine Playlist konnte nicht gelesen werden (Fehler ${svc.lastError}). Die bisherige Songliste bleibt.")
        }
        // Plötzlich gar nichts mehr: eher ein Fehler als Absicht
        if (songs.isEmpty()) return later("In deinen Playlists wurden keine Songs gefunden. Die bisherige Songliste bleibt.")
        val lines = blends.packAll(songs)
        if (!blends.songsChanged(before, lines)) {
            noteBlendCheck(check, now, stamp)
            return "Alles aktuell."
        }
        val file = files.upload(band, lines.joinToString("\n").encodeToByteArray(), "txt", 0)
            ?: return later("Hochladen hat nicht geklappt: ${files.lastProblem ?: "unbekannter Fehler"}")
        putBlendFile(band, part.id, file, lines, part.sources, part.picks, partner)
        noteBlendCheck(check, now, stamp)
        return "Aktualisiert: jetzt ${lines.size} Songs von ${if (partner) Pairs.partner(band)?.name ?: "?" else "dir"}."
    }

    private fun updateMyBlends() {
        for (band in store.data.value.bands) {
            val gone = (band.myBlends + band.members.values.flatMap { it.blends }).filter { it.deleted }.map { it.id }.toSet()
            band.myBlends.filter { it.id !in gone }.forEach { updateMyBlendNow(band, it, force = false) }
            Pairs.partner(band)?.blends.orEmpty().filter { it.id !in gone }.forEach { updateMyBlendNow(band, it, force = false, partner = true) }
        }
    }

    override fun updateMyBlend(band: Band, blendId: String, done: (String) -> Unit) = worker.execute {
        loadBlendFiles()
        val fresh = store.data.value.bands.firstOrNull { it.id == band.id }
        val part = fresh?.myBlends?.firstOrNull { it.id == blendId }
        var text = if (part == null) "Wähl zuerst deine Playlists." else updateMyBlendNow(band, part, force = true)
        // Paar: gleich beide Personen
        fresh?.let(Pairs::partner)?.let { p ->
            p.blends.firstOrNull { it.id == blendId && it.joined }
                ?.let { text = "Du: $text\n${p.name}: ${updateMyBlendNow(band, it, force = true, partner = true)}" }
        }
        maintainBlends()
        done(text)
    }

    /** Songlisten-Dateien der Schnittmengen laden (einmal je Datei, danach aus dem Zwischenspeicher). */
    private fun loadBlendFiles() {
        val cache = io.github.fabiannxt.bandplan.data.Blends.cache
        for (band in store.data.value.bands) {
            val parts = band.myBlends + band.members.values.flatMap { it.blends }
            parts.filter { !it.deleted }.mapNotNull { it.file }.filter { it.id !in cache.value }.forEach { f ->
                val path = files.get(band, f) ?: return@forEach
                val text = io.github.fabiannxt.bandplan.data.LocalFiles.readBytes(path)?.decodeToString() ?: return@forEach
                cache.value = cache.value + (f.id to text.split('\n').filter { l -> l.isNotBlank() })
            }
        }
    }

    /** Schnittmengen, deren Cover in dieser Sitzung schon versucht wurden (höchstens ein Versuch). */
    private val coversTried = HashSet<String>()

    /**
     * Songlisten von vor 0.17.4 kennen keine Cover: meine gewählten Playlists einmal neu lesen und
     * die Angaben ergänzen. Die Songs selbst bleiben, wie sie beigetragen wurden.
     */
    private fun addBlendCovers() {
        val blends = io.github.fabiannxt.bandplan.data.Blends
        for (band in store.data.value.bands) {
            for (part in band.myBlends) {
                val old = part.file ?: continue
                if (part.deleted || !part.joined || part.picks.isEmpty()) continue
                val lines = blends.cache.value[old.id] ?: continue
                if (!blends.withoutDetails(lines) || !coversTried.add(part.id)) continue
                val songs = part.picks.flatMap<String, SongInfo> { pick ->
                    service(pick.substringBefore('|'))?.items(pick.substringAfter('|')).orEmpty().map { it.song }
                }
                if (songs.isEmpty()) continue
                val new = blends.addDetails(lines, songs)
                val file = files.upload(band, new.joinToString("\n").encodeToByteArray(), "txt", 0) ?: continue
                blends.cache.value = blends.cache.value + (file.id to new)
                store.update { it.copy(pendingFileRemovals = it.pendingFileRemovals + ("${band.id}/${old.id}" to 0)) }
                updateBlends(band) { mine -> mine.map { if (it.id == part.id) it.copy(file = file, at = nowMs()) else it } }
            }
        }
    }

    override fun refreshBlends() = worker.execute {
        loadBlendFiles()
        addBlendCovers()
        updateMyBlends()
        maintainBlends()
    }

    /**
     * Wer eine Schnittmenge gestartet hat, pflegt je Genauigkeit eine Setlist (gewünscht 21.12.2026):
     * „genau 3“ entsteht, sobald 3 Personen gewählt haben; reicht eine 4. ein, werden die Listen
     * darunter aktualisiert und „genau 4“ kommt dazu. Die Setlists verhalten sich wie alle anderen
     * (zu Spotify/TIDAL übertragen). Eine gelöschte Liste wird nicht neu angelegt.
     */
    private fun maintainBlends() {
        val data = store.data.value
        val me = data.profile ?: return
        for (band in data.bands) {
            // Von jemand anderem gelöscht: meine Songliste vom Server entfernen (kein toter Speicher)
            val allParts = band.myBlends + band.members.values.flatMap { it.blends }
            val goneIds = allParts.filter { it.deleted }.map { it.id }.toSet()
            val orphans = band.myBlends.filter { it.id in goneIds && !it.deleted }
            if (orphans.isNotEmpty()) {
                val removals = orphans.mapNotNull { it.file }.map { "${band.id}/${it.id}" to 0 }
                store.update { d ->
                    d.copy(
                        pendingFileRemovals = d.pendingFileRemovals + removals,
                        bands = d.bands.map { b ->
                            if (b.id != band.id) b else b.copy(myBlends = b.myBlends.map {
                                if (it.id in goneIds) it.copy(deleted = true, songs = emptyList(), file = null) else it
                            })
                        },
                    )
                }
                store.data.value.bands.firstOrNull { it.id == band.id }?.let(sync::publish)
            }
        }
        for (band in store.data.value.bands) {
            val started = band.myBlends.filter { it.k > 0 && !it.deleted }
            if (started.isEmpty()) continue
            val views = io.github.fabiannxt.bandplan.data.Blends.merge(band, me).associateBy { it.id }
            val lists = Setlists.merge(band, me).associateBy { it.id }
            val gone = Setlists.deletedIds(band, me)
            var setl = band.mySetlists
            var blends = band.myBlends
            var changed = false
            val now = nowMs()
            // Freier Platz für Songs über die sicheren 150 je Liste hinaus (für alle Listen zusammen)
            val blendsApi = io.github.fabiannxt.bandplan.data.Blends
            var room = 0
            var full = false
            if (started.any { p -> views[p.id]?.levels.orEmpty().any { it.second.size > blendsApi.AUTO_LIST_SURE } }) {
                val size = sync.stateChars(band, me)
                full = size > blendsApi.STATE_FULL
                // Was für die sicheren Songs noch fehlt, zuerst abziehen
                val reserved = started.sumOf { p ->
                    views[p.id]?.levels.orEmpty().sumOf { (count, songs) ->
                        val have = p.lists[count]?.let { lists[it] }?.songs.orEmpty().map { it.key }.toSet()
                        val infos = songs.map(blendsApi::songInfo)
                        val missing = blendsApi.AUTO_LIST_SURE - infos.count { it.key in have }
                        if (missing <= 0) 0 else infos.filter { it.key !in have }.take(missing).sumOf(blendsApi::chars)
                    }
                }
                room = blendsApi.STATE_FILL - size - reserved
            }
            for (part in started) {
                val v = views[part.id] ?: continue
                val levels = v.levels.toMap()
                val wantedLevels = levels.keys + part.lists.keys
                val baseTitle = v.title.ifBlank { "Schnittmenge" }
                for (count in wantedLevels) {
                    var listId = part.lists[count]
                    // Genauigkeit erhöht: Listen darunter fallen weg
                    if (count < part.k && listId != null) {
                        if (listId !in gone) setl = Setlists.delete(setl, listId, now)
                        blends = blends.map { if (it.id == part.id) it.copy(lists = it.lists - count, at = now) else it }
                        changed = true
                        continue
                    }
                    val songs = levels[count].orEmpty()
                    if (listId != null && listId in gone) continue
                    // Name geändert: Setlist umbenennen
                    val wantTitle = if (band.pair) baseTitle else "$baseTitle · genau $count"
                    if (listId != null && lists[listId] != null && lists[listId]?.title != wantTitle) {
                        setl = Setlists.rename(setl, listId, wantTitle, now)
                        changed = true
                    }
                    // Fehlt noch eine Songliste, wären die Zahlen falsch: Songs erst anfassen, wenn alle da sind
                    if (v.loading.isNotEmpty()) continue
                    if (listId == null) {
                        if (songs.isEmpty()) continue
                        listId = newId()
                        setl = Setlists.create(setl, listId, wantTitle, now)
                        val id = listId
                        blends = blends.map { if (it.id == part.id) it.copy(lists = it.lists + (count to id), at = now) else it }
                        changed = true
                    }
                    val current = lists[listId]
                    val have = current?.songs.orEmpty().map { it.key }.toSet()
                    val (wanted, left) = blendsApi.autoSongs(songs.map(blendsApi::songInfo), have, room, full)
                    room = left
                    var order = (current?.orders?.maxOrNull() ?: 0.0) + 1
                    wanted.filter { it.key !in have }.forEach { info ->
                        setl = Setlists.addSong(setl, listId, info, order++, now)
                        changed = true
                    }
                    // Songs von früher ohne Cover: Angaben ergänzen (einmal, nur im eigenen Beitrag)
                    wanted.filter { it.coverUrl != null }.forEach { info ->
                        val next = Setlists.addCover(setl, listId, info)
                        if (next != setl) {
                            setl = next
                            changed = true
                        }
                    }
                    val wantedKeys = wanted.map { it.key }.toSet()
                    current?.songs.orEmpty().filter { it.key !in wantedKeys }.forEach { old ->
                        setl = Setlists.removeSong(setl, listId, old, now)
                        changed = true
                    }
                    val slim = Setlists.slimRemoved(setl, listId, except = wantedKeys)
                    if (slim != setl) {
                        setl = slim
                        changed = true
                    }
                }
            }
            if (changed) {
                store.update { d ->
                    d.copy(bands = d.bands.map { if (it.id == band.id) it.copy(mySetlists = setl, myBlends = blends) else it })
                }
                store.data.value.bands.firstOrNull { it.id == band.id }?.let(sync::publish)
            }
        }
    }

    private fun blendServiceName(id: String) = accountName(id).replace("Tidal", "TIDAL")

    override fun editBlend(band: Band, blendId: String, title: String, k: Int) {
        updateBlends(band) { mine ->
            mine.map { if (it.id == blendId && it.k > 0) it.copy(title = title.trim().ifEmpty { it.title }, k = k.coerceAtLeast(2), at = nowMs()) else it }
        }
        worker.execute { maintainBlends() }
    }

    override fun deleteBlend(band: Band, blendId: String) {
        // Meine Songliste vom Server löschen
        band.myBlends.firstOrNull { it.id == blendId }?.file?.let { f ->
            store.update { it.copy(pendingFileRemovals = it.pendingFileRemovals + ("${band.id}/${f.id}" to 0)) }
        }
        updateBlends(band) { io.github.fabiannxt.bandplan.data.Blends.delete(it, blendId, nowMs()) }
        Pairs.partner(band)?.let { p ->
            p.blends.firstOrNull { it.id == blendId }?.file?.let { f ->
                store.update { it.copy(pendingFileRemovals = it.pendingFileRemovals + ("${band.id}/${f.id}" to 0)) }
            }
            updateBlends(band, partner = true) { mine -> mine.filter { it.id != blendId } }
        }
    }

    override fun blendToSetlist(band: Band, title: String, songs: List<io.github.fabiannxt.bandplan.data.BlendSong>): String {
        val id = newId()
        val now = nowMs()
        updateSetlists(band) { mine ->
            var l = Setlists.create(mine, id, title, now)
            songs.forEachIndexed { i, s ->
                val info = SongInfo(
                    key = s.spotifyId?.let { "spotify:$it" } ?: s.tidalId?.let { "tidal:$it" }
                        ?: ("blend:" + io.github.fabiannxt.bandplan.data.Blends.matchKey(s.title, s.artist)),
                    title = s.title,
                    artist = s.artist,
                    spotifyId = s.spotifyId,
                    tidalId = s.tidalId,
                )
                l = Setlists.addSong(l, id, info, i + 1.0, now)
            }
            l
        }
        return id
    }

    override fun checkPlaylists(band: Band, listId: String, done: (String) -> Unit) = worker.execute {
        val me = store.data.value.profile ?: return@execute done("")
        val lines = mutableListOf<String>()
        val links = store.data.value.bands.firstOrNull { it.id == band.id }?.linksFor(listId).orEmpty()
        for ((serviceId, link) in links) {
            val name = accountName(serviceId)
            val key = linkKey(listId, serviceId)
            val svc = service(serviceId)
            if (svc == null) { lines += "$name: nicht verbunden."; continue }
            when (svc.exists(link.playlistId)) {
                false -> {
                    store.update { d ->
                        d.copy(bands = d.bands.map { if (it.id == band.id) it.withoutLink(key) else it })
                    }
                    lines += "$name: Die Playlist wurde dort gelöscht. Tippe auf „$name“, um sie neu anzulegen."
                    continue
                }
                null -> { lines += "$name: gerade nicht erreichbar."; continue }
                true -> Unit
            }
            lastExistsCheck[key] = nowMs()
            val before = svc.items(link.playlistId)?.map { it.serviceId }
            // Gründlich: gemerkten Stand verwerfen, damit wirklich alles verglichen wird
            val forced = link.copy(snapshot = null, bandHash = 0)
            val bandChanged = runCatching { syncOne(band.id, listId, key, forced, svc, me) }.getOrDefault(false)
            val after = svc.items(link.playlistId)?.map { it.serviceId }
            if (before == null || after == null) { lines += "$name: gerade nicht erreichbar."; continue }
            val added = after.count { it !in before }
            val removed = before.count { it !in after }
            val common = after.filter { it in before }
            val moved = common != before.filter { it in after }
            val parts = listOfNotNull(
                added.takeIf { it > 0 }?.let { "$it Songs ergänzt" },
                removed.takeIf { it > 0 }?.let { "$it entfernt" },
                if (moved) "Reihenfolge korrigiert" else null,
                if (bandChanged) "Band-Liste aus $name ergänzt" else null,
            )
            lines += if (parts.isEmpty()) "$name: Alles stimmt." else "$name: ${parts.joinToString(", ")}."
        }
        done(lines.joinToString("\n").ifEmpty { "Keine Playlist verbunden." })
    }

    override fun unlinkSetlist(band: Band, listId: String, service: String) = store.update { d ->
        d.copy(bands = d.bands.map { if (it.id == band.id) it.withoutLink(linkKey(listId, service)) else it })
    }

    @Volatile private var musicQueued = false
    private val musicLock = kotlinx.atomicfu.locks.SynchronizedObject()
    /** Nach „zu viele Anfragen“ (429) kurz Pause machen. */
    @Volatile private var musicPauseUntil = 0L

    /** Gerade geöffnete Liste: nur sie wird alle 15 s abgeglichen (spart Anfragen bei Spotify/Tidal). */
    @Volatile private var openListId: String? = null

    override fun setOpenList(listId: String?) {
        openListId = listId
        openInterval = MUSIC_OPEN_MS
        nextOpenAt = 0
        if (listId != null) syncMusicNow()
    }

    /**
     * Abstand für die offene Liste: 15 s, solange sich etwas tut; ändert sich in Spotify/Tidal
     * nichts, verdoppelt er sich bis auf 1 Minute. Jede Änderung setzt ihn zurück.
     */
    @Volatile private var openInterval = MUSIC_OPEN_MS
    @Volatile private var nextOpenAt = 0L
    /** Wurde beim letzten Abgleich in Spotify/Tidal oder BandPlan etwas geändert? */
    @Volatile private var remoteActivity = false
    /** Letzter Stand jeder Playlist (Song-IDs), um Änderungen dort zu erkennen. */
    private val remoteSigs = SyncMap<String, String>()

    /** Wann zuletzt alle Playlists abgeglichen wurden. */
    @Volatile private var lastFullMusic = 0L

    /**
     * Alle 15 s, solange die App offen ist: die geöffnete Liste abgleichen.
     * Alle übrigen Listen alle 5 Minuten (und einmal beim Öffnen der App). Nie mehrfach in der Warteschlange.
     */
    fun syncMusicNow() {
        if (nowMs() < musicPauseUntil) return
        if (store.data.value.bands.all { it.myLinks.isEmpty() }) return
        val queue = kotlinx.atomicfu.locks.synchronized(musicLock) {
            if (musicQueued) false else { musicQueued = true; true }
        }
        if (!queue) return
        worker.execute {
            musicQueued = false
            val now = nowMs()
            val open = openListId
            if (now - lastFullMusic > MUSIC_ALL_MS) {
                syncMusic()
            } else if (open != null && now >= nextOpenAt) {
                remoteActivity = false
                syncMusic(only = open)
                openInterval = if (remoteActivity) MUSIC_OPEN_MS else minOf(openInterval * 2, 60_000L)
                nextOpenAt = now + openInterval - 1_000
            }
        }
    }

    override fun dismissSetlistQuestion(band: Band, listId: String) = store.update { d ->
        d.copy(bands = d.bands.map { if (it.id == band.id) it.copy(linkAsked = it.linkAsked + listId) else it })
    }

    /** Gefundene Song-IDs je Dienst und ISRC (auch „nicht gefunden“), damit nicht ständig gesucht wird. */
    private val idCache = SyncMap<String, String>()

    /** Dauerhafte Song-Zuordnung (Dienst|ISRC=ID): spart bei jedem Start die erneute Suche. */
    private val idFile by lazy { "${platform.dataDir}/music_ids.txt" }

    private fun loadIdCache() = runCatching {
        val lines = LocalFiles.readText(idFile)?.lines()?.filter { it.isNotBlank() } ?: return@runCatching
        lines.forEach { line ->
            val i = line.lastIndexOf('=')
            if (i > 0) idCache[line.substring(0, i)] = line.substring(i + 1)
        }
        // Datei klein halten: doppelte Zeilen zusammenfassen
        if (lines.size > idCache.size + 200) LocalFiles.writeText(idFile, idCache.entries.joinToString("") { "${it.first}=${it.second}\n" })
    }

    private fun idFor(svc: MusicService, s: SongInfo): String? {
        (if (svc.id == MusicAuth.SPOTIFY) s.spotifyId else s.tidalId)?.let { return it }
        val isrc = s.isrc ?: return null
        val key = "${svc.id}|$isrc"
        idCache[key]?.let { return it.ifEmpty { null } }
        val found = svc.findByIsrc(isrc)
        // „Nicht gefunden“ nur merken, wenn die Suche wirklich geklappt hat (nicht bei Sperre/kein Netz)
        if (found != null || svc.lastError in 200..299) {
            idCache[key] = found.orEmpty()
            runCatching { LocalFiles.append(idFile, "$key=${found.orEmpty()}\n") }
        }
        return found
    }

    /**
     * Abgleich aller verknüpften Playlists in beide Richtungen:
     * Änderungen in Spotify/Tidal → in die Band-Liste, Band-Liste → in die Playlist.
     */
    override fun transpose(demoId: String) = store.data.value.transpose[demoId] ?: 0

    override fun setTranspose(demoId: String, steps: Int) =
        store.update { it.copy(transpose = if (steps == 0) it.transpose - demoId else it.transpose + (demoId to steps)) }

    override fun fold(key: String) = store.data.value.folds[key]
    override fun setFold(key: String, value: Boolean) = store.update { it.copy(folds = it.folds + (key to value)) }
    override fun tabInstrument() = store.data.value.tabInstrument
    override fun setTabInstrument(instrument: String) = store.update { it.copy(tabInstrument = instrument) }
    override fun expandRepeats() = store.data.value.expandRepeats
    override fun setExpandRepeats(on: Boolean) = store.update { it.copy(expandRepeats = on) }

    override fun chordVariant(chord: String) = store.data.value.chordVariants[chord] ?: 0
    override fun setChordVariant(chord: String, index: Int) =
        store.update { it.copy(chordVariants = it.chordVariants + (chord to index)) }

    override fun playService() = store.data.value.playService
    override fun setPlayService(service: String) = store.update { it.copy(playService = service) }

    override fun musicAutoSync() = !(config.isTestApp && store.data.value.musicAutoSyncOff)

    override fun setMusicAutoSync(on: Boolean) {
        if (!config.isTestApp) return
        store.update { it.copy(musicAutoSyncOff = !on) }
        if (on) syncMusicNow()
    }

    /** [background]: nur Paare, und Songs nur laden, wenn sich wirklich etwas geändert hat */
    private fun syncMusic(only: String? = null, background: Boolean = false) {
        // Test-App: automatischer Abgleich ausgeschaltet (in der echten App gibt es den Schalter nicht)
        if (!musicAutoSync()) return
        if (only == null && !background) lastFullMusic = nowMs()
        // Zwei Durchgänge: Was in Spotify geändert wurde, kommt so im selben Abgleich auch nach Tidal
        repeat(2) { pass ->
            var changed = false
            val d = store.data.value
            val me = d.profile ?: return
            for (b in d.bands) {
                if (b.myLinks.isEmpty() || (background && !b.pair)) continue
                val deleted = Setlists.deletedIds(b, me)
                for ((key, link) in b.myLinks) {
                    val listId = key.substringBefore('|')
                    if (only != null && listId != only) continue
                    val svc = service(link.service) ?: continue
                    if (listId in deleted) {
                        svc.delete(link.playlistId)
                        store.update { s -> s.copy(bands = s.bands.map { if (it.id == b.id) it.copy(myLinks = it.myLinks - key) else it }) }
                        continue
                    }
                    val fresh = store.data.value.bands.firstOrNull { it.id == b.id }?.myLinks?.get(key) ?: continue
                    // Vor dem Abgleich gelesen: Eigene Änderungen sind darin nie enthalten, nichts geht verloren
                    val stamp = if (background) svc.stamp(link.playlistId) else null
                    if (background) {
                        if (svc.lastError == 429) musicPauseUntil = nowMs() + 60_000
                        // Nicht erreichbar oder gelöscht: Das klärt der Abgleich bei offener App
                        if (stamp == null) continue
                        val list = Setlists.merge(store.data.value.bands.first { it.id == b.id }, me).firstOrNull { it.id == listId } ?: continue
                        if (Pairs.unchanged(fresh, list, stamp)) continue
                    }
                    if (runCatching { syncOne(b.id, listId, key, fresh, svc, me) }.getOrDefault(false)) {
                        changed = true
                        remoteActivity = true
                    }
                    if (svc.lastError == 429) musicPauseUntil = nowMs() + 60_000
                    else if (stamp != null && svc.lastError in 200..299) store.update { s ->
                        s.copy(bands = s.bands.map { x ->
                            val l = x.myLinks[key]
                            if (x.id == b.id && l != null) x.copy(myLinks = x.myLinks + (key to l.copy(stamp = stamp))) else x
                        })
                    }
                }
            }
            if (!changed || pass == 1) return
        }
    }

    /** Wann zuletzt geprüft wurde, ob eine Playlist noch existiert (nur im Arbeitsspeicher). */
    private val lastExistsCheck = SyncMap<String, Long>()

    /** Gleicht eine Playlist ab. true = die Band-Liste wurde dabei geändert. */
    private fun syncOne(
        bandId: String, listId: String, key: String, link: PlaylistLink, svc: MusicService,
        me: io.github.fabiannxt.bandplan.data.Profile,
    ): Boolean {
        fun band() = store.data.value.bands.first { it.id == bandId }
        val before = Setlists.merge(band(), me).firstOrNull { it.id == listId } ?: return false
        val beforeHash = Pairs.listHash(before)
        // Playlist in Spotify/Tidal gelöscht? (höchstens einmal pro Minute prüfen, spart Abfragen)
        // → Verknüpfung lösen, Liste bleibt, neu verbinden möglich
        val checkNow = nowMs() - (lastExistsCheck[key] ?: 0) > MUSIC_ALL_MS
        if (checkNow) lastExistsCheck[key] = nowMs()
        if (checkNow && svc.exists(link.playlistId) == false) {
            val name = accountName(link.service)
            store.update { s ->
                s.copy(
                    bands = s.bands.map {
                        if (it.id == bandId) it.withoutLink(key).copy(linkAsked = it.linkAsked + listId) else it
                    },
                    notice = "Die Playlist „${before.title}“ wurde in $name gelöscht. Die Liste in BandPlan bleibt; " +
                        "du kannst sie dort jederzeit neu mit $name verbinden.",
                )
            }
            return false
        }
        // Spotify: Hat sich weder dort noch in BandPlan etwas geändert, nichts tun
        val snap = svc.snapshot(link.playlistId)
        if (snap != null && snap == link.snapshot && beforeHash == link.bandHash) return false
        val raw = svc.items(link.playlistId) ?: return false
        val sig = raw.joinToString(",") { it.serviceId }
        remoteSigs.put(key, sig)?.let { old -> if (old != sig) remoteActivity = true }
        // Songs über ihre Dienst-ID wiedererkennen (sicherer als nur über ISRC)
        val byId = HashMap<String, String>()
        before.songs.forEach { s -> (if (svc.id == MusicAuth.SPOTIFY) s.spotifyId else s.tidalId)?.let { byId[it] = s.key } }
        byId.putAll(link.ids)
        val remote = raw.map { t -> byId[t.serviceId]?.let { k -> t.copy(song = t.song.copy(key = k)) } ?: t }
            .distinctBy { it.song.key }
        val remoteByKey = remote.associateBy { it.song.key }
        val now = nowMs()

        // Sicherung: Fehlen auf einmal viele (oder alle) bekannten Songs, erst prüfen, ob es die
        // Playlist überhaupt noch gibt. Eine in Spotify/Tidal gelöschte Playlist darf die Liste
        // in BandPlan nie leeren – dann wird nur die Verknüpfung gelöst.
        val vanished = before.songs.count { it.key in link.known && it.key !in remoteByKey }
        if (vanished > 0 && (remote.isEmpty() || vanished >= maxOf(3, link.known.size / 2))) {
            when (svc.exists(link.playlistId)) {
                false -> {
                    lastExistsCheck[key] = now
                    val name = accountName(link.service)
                    store.update { s ->
                        s.copy(
                            bands = s.bands.map {
                                if (it.id == bandId) it.withoutLink(key).copy(linkAsked = it.linkAsked + listId) else it
                            },
                            notice = "Die Playlist „${before.title}“ wurde in $name gelöscht. Die Liste in BandPlan " +
                                "bleibt unverändert; du kannst sie dort jederzeit neu mit $name verbinden.",
                        )
                    }
                    return false
                }
                null -> return false // gerade nicht prüfbar → lieber nichts ändern
                true -> Unit
            }
        }

        // 1. Was wurde in Spotify/Tidal geändert (Songs, Reihenfolge)? → in die Band-Liste
        // Paar: Änderungen aus dem Konto des Partners stehen unter seinem Namen (auch in den Neuigkeiten)
        val partner = Pairs.isPartner(link.service)
        val mineBefore = if (partner) Pairs.partner(band())?.setlists.orEmpty() else band().mySetlists
        val mine = Setlists.fromRemote(mineBefore, before, remote.map { it.song }, link.known, link.order, now)
        if (mine != mineBefore) {
            store.update { s ->
                s.copy(bands = s.bands.map { b ->
                    when {
                        b.id != bandId -> b
                        partner -> Pairs.change(b) { it.copy(setlists = mine) }
                        else -> b.copy(mySetlists = mine)
                    }
                })
            }
            if (!partner) sync.publish(band())
        }

        // 2. Band-Liste → Playlist
        val desired = Setlists.merge(band(), me).firstOrNull { it.id == listId } ?: return false
        val desiredKeys = desired.songs.map { it.key }.toSet()
        fun keyOf(t: io.github.fabiannxt.bandplan.data.RemoteTrack) = byId[t.serviceId] ?: t.song.key
        val toRemove = raw.filter { keyOf(it) !in desiredKeys }
        if (toRemove.isNotEmpty()) svc.remove(link.playlistId, toRemove)
        val resolved = desired.songs.mapNotNull { s -> (remoteByKey[s.key]?.serviceId ?: idFor(svc, s))?.let { s.key to it } }
        val toAdd = resolved.filter { it.first !in remoteByKey }.map { it.second }
        if (toAdd.isNotEmpty()) svc.add(link.playlistId, toAdd)
        val currentOrder = raw.filter { keyOf(it) in desiredKeys }.map { it.serviceId } + toAdd
        val wantedOrder = resolved.map { it.second }
        if (currentOrder != wantedOrder) svc.reorder(link.playlistId, wantedOrder)
        if (link.title != desired.title) svc.rename(link.playlistId, desired.title)

        val updated = link.copy(
            known = resolved.map { it.first }.toSet(),
            title = desired.title,
            snapshot = svc.snapshot(link.playlistId),
            bandHash = Pairs.listHash(desired),
            order = resolved.map { it.first },
            ids = resolved.associate { it.second to it.first },
        )
        store.update { s ->
            s.copy(bands = s.bands.map { if (it.id == bandId) it.copy(myLinks = it.myLinks + (key to updated)) else it })
        }
        return mine != mineBefore
    }

    override fun canWriteCalendar() = calendar.canWrite()

    override fun eventColors(): List<EventColor> {
        val id = store.data.value.writeCalendarId ?: return FallbackColors
        return calendar.eventColors(id).ifEmpty { FallbackColors }
    }

    override fun setBandColor(band: Band, color: EventColor?) {
        store.update { d ->
            d.copy(bands = d.bands.map {
                if (it.id == band.id) it.copy(myColorKey = color?.key, myColor = color?.color) else it
            })
        }
        worker.execute { syncRehearsals() }
    }

    override fun setWriteCalendar(on: Boolean, calendarId: Long?) {
        store.update { it.copy(writeCalendar = on, writeCalendarId = calendarId ?: it.writeCalendarId) }
        worker.execute { syncRehearsals() }
    }

    /**
     * Feste Proben im eigenen Kalender aktuell halten: neue eintragen, geänderte anpassen,
     * abgesagte (künftige) löschen. Fasst nur Termine an, die BandPlan selbst angelegt hat.
     */
    /** Kennzeichnung der eingetragenen Proben (Test-App eigene, damit sich beide nicht stören). */
    private val marker = "eingetragen von " + if (config.scheme == "bandplan") "BandPlan" else "BandPlan Test"

    /** Ergebnis eines vollständigen Abgleichs. */
    override fun checkRehearsalCalendar(done: (io.github.fabiannxt.bandplan.data.CalendarCheck?) -> Unit) = worker.execute {
        done(syncRehearsals(full = true))
    }

    /**
     * Proben in den eigenen Kalender eintragen. [full]: zusätzlich im Kalender nachsehen –
     * fehlende wieder eintragen, doppelte/überzählige BandPlan-Termine löschen.
     */
    private fun syncRehearsals(full: Boolean = false): io.github.fabiannxt.bandplan.data.CalendarCheck? {
        val d = store.data.value
        val me = d.profile ?: return null
        val calendarId = d.writeCalendarId
        if (d.writeCalendar != true || calendarId == null || !calendar.canWrite()) return null
        var added = 0
        var removed = 0
        var updated = 0
        val now = nowMs()
        val day = 24 * 60 * 60 * 1000L
        // Jeder Termin (auch jeder einzelne einer Serie) wird ein eigener Kalendereintrag
        data class Want(val band: Band, val occ: io.github.fabiannxt.bandplan.data.Occurrence, val confirmed: Boolean)
        val wanted = mutableMapOf<String, Want>()
        for (b in d.bands) {
            for (v in Proposals.views(b, me)) {
                if (v.status == ProposalStatus.DECLINED) continue
                // Alle Termine bis zum Ende der Serie, bei offenen Serien ein Jahr im Voraus
                // (beim nächsten Öffnen kommen weitere dazu)
                for (occ in Proposals.occurrences(v.proposal, now - day, now + WRITE_DAYS * day)) {
                    val key = "${b.id}/${v.proposal.id}/${occ.index}"
                    val confirmed = v.status == ProposalStatus.ACCEPTED
                    // Unbestätigte nur behalten, wenn sie schon eingetragen waren (neue Abstimmung läuft)
                    if (confirmed || key in d.written) wanted[key] = Want(b, occ, confirmed)
                }
            }
        }
        val written = d.written.toMutableMap()
        val found = if (full) calendar.markedEvents(marker, now) else emptyList()
        if (full) {
            // Gemerkte Einträge, die im Kalender fehlen (gelöscht) oder im falschen Kalender stehen,
            // vergessen – sie werden unten neu eingetragen
            val here = found.filter { it.calendarId == calendarId }.map { it.id }.toSet()
            written.entries.removeAll { (_, w) -> w.e > now && w.eventId !in here }
            // Nicht gemerkte, aber passende Termine übernehmen statt doppelt einzutragen
            val tracked = written.values.map { it.eventId }.toMutableSet()
            for ((key, want) in wanted) {
                if (key in written) continue
                val match = found.firstOrNull {
                    it.calendarId == calendarId && it.id !in tracked &&
                        it.s == want.occ.s && it.e == want.occ.e && it.title.startsWith(want.occ.title)
                } ?: continue
                tracked += match.id
                written[key] = WrittenEvent(match.id, "", want.occ.e) // leere Signatur → wird aufgefrischt
            }
        }
        for ((key, w) in d.written) {
            if (key !in written) continue
            if (key in wanted) continue
            if (w.e > now) { calendar.delete(w.eventId); removed++ } // abgesagt → aus dem Kalender nehmen
            written.remove(key) // vergangene einfach vergessen, der Termin bleibt
        }
        for ((key, want) in wanted) {
            val o = want.occ
            val title = o.title + if (want.confirmed) "" else " (wird neu abgestimmt)"
            val note = "Bandprobe von „${want.band.title}“ – $marker" +
                if (o.notes.isNotBlank()) "\n\n${o.notes}" else ""
            val b = want.band
            val color = if (b.myColorKey != null || b.myColor != null) EventColor(b.myColorKey, b.myColor ?: 0) else null
            val sig = "${o.s}|${o.e}|$title|${o.place}|$note|${color?.key}|${color?.color}"
            val existing = written[key]
            when {
                existing == null -> if (o.e > now) {
                    calendar.insert(calendarId, o.s, o.e, title, o.place, note, color)
                        ?.let { written[key] = WrittenEvent(it, sig, o.e); added++ }
                }
                existing.sig != sig -> {
                    if (existing.sig.isNotEmpty()) updated++
                    val ok = calendar.update(existing.eventId, o.s, o.e, title, o.place, note, color)
                    val id = if (ok) existing.eventId else calendar.insert(calendarId, o.s, o.e, title, o.place, note, color)
                    if (id != null) written[key] = WrittenEvent(id, sig, o.e) else written.remove(key)
                }
            }
        }
        if (full) {
            // Übrige BandPlan-Termine (doppelt, aus alter Installation, abgesagt) entfernen
            val keep = written.values.map { it.eventId }.toSet()
            found.filter { it.id !in keep }.forEach { calendar.delete(it.id); removed++ }
        }
        if (written != d.written) store.update { it.copy(written = written) }
        return io.github.fabiannxt.bandplan.data.CalendarCheck(added, removed, updated)
    }



    override fun refresh(band: Band) = worker.execute {
        val before = listSigs()
        sync.refresh(band)
        syncRehearsals()
        // Änderung eines Bandmitglieds: nur die betroffenen Listen abgleichen
        syncChanged(before)
    }

    override val configured: Boolean get() = sync.configured

    override fun hasCalendarPermission() = calendar.hasPermission()

    override fun calendars() = calendar.calendars()

    override fun setCalendars(ids: Set<Long>) = store.update { it.copy(calendars = ids) }

    override fun exportBackup() = store.export()

    override fun importBackup(text: String): Boolean =
        store.import(text).also {
            if (it) refreshAll()
            if (it && store.data.value.bands.any { b -> b.pair }) schedulePairs()
        }

    /** Nach Gründen/Beitreten: eigenen Stand schicken, Stand der anderen holen. */
    override fun joined(band: Band) = worker.execute {
        band.server?.let { s -> store.update { it.copy(roomServers = it.roomServers + (band.id to s)) } }
        // Als Gründer gleich die gemeinsamen Einstellungen anlegen
        if (band.founderKey == store.data.value.profile?.pub) {
            sync.publishInfo(band, BandInfo(v = nowMs(), name = band.name))
        }
        sync.publish(band)
        sync.refresh(band)
        realtime.start(store.data.value.bands)
        if (band.pair) schedulePairs()
    }

    override fun openRoom(roomId: String, code: String?, done: (io.github.fabiannxt.bandplan.data.OpenResult) -> Unit) =
        fileWorker.execute { done(sync.openRoom(roomId, code)) }

    override fun checkServer(server: io.github.fabiannxt.bandplan.data.DbServer, done: (String?) -> Unit) =
        fileWorker.execute { done(sync.checkServer(server)) }

    override fun foundingCode(band: Band, done: (String?) -> Unit) =
        fileWorker.execute { done(sync.foundingCode(band)) }

    override fun leave(band: Band) {
        forgetPartner(band)
        worker.execute {
            sync.leave(band)
            cleanupDemoFiles()
            removePendingFiles()
        }
    }

    /** Nach Profil-Änderungen: neuen Namen/Bild schicken. */
    override fun publish() = worker.execute { sync.publishAll() }

    /** Nur auf Knopfdruck: Kalender lesen und nur auf dem Handy speichern. */
    override fun calendarDiagnosis() = calendar.diagnosis()

    /**
     * Beim Öffnen der App bzw. Zurückkehren: eigenen Kalender einmal lesen. Hochgeladen wird
     * nur an Bands, mit denen man schon einmal geteilt hat, und nur wenn sich die belegten
     * Zeiten geändert haben (keine unnötigen Anfragen). Ohne Berechtigung passiert nichts.
     */
    fun autoShare() = worker.execute {
        if (!calendar.hasPermission()) return@execute
        val targets = store.data.value.bands.filter { it.mySynced > 0 }.map { it.id }
        val busy = readCalendar() ?: return@execute
        val now = nowMs()
        targets.forEach { id ->
            val band = store.data.value.bands.firstOrNull { it.id == id } ?: return@forEach
            val changed = band.myBusy != busy
            store.update { d -> d.copy(bands = d.bands.map { if (it.id == id) it.copy(myBusy = busy, mySynced = now) else it }) }
            // Nur bei Änderungen hochladen; die anderen erfahren es sofort über das Echtzeit-Signal
            if (changed) sync.publish(band)
        }
    }
    override fun serverProblem(): String? = sync.lastProblem

    /** Erklärung, wenn Android BandPlan keinen Kalender zeigt (mit Diagnose). */
    private fun noCalendarsText() =
        if (config.isComputer) "Es ist kein Outlook-Abo-Link eingetragen. Tippe auf „Zeiten hochladen“ und füge ihn ein."
        else "BandPlan findet auf diesem Handy keinen Kalender. Meist ist die Kalender-Synchronisierung " +
            "des Google-Kontos aus: Einstellungen → Konten → dein Konto → Kontosynchronisierung → " +
            "„Kalender“ einschalten. Liegt dein Konto in einem Arbeitsprofil oder im privaten Bereich, " +
            "sieht BandPlan es nicht.\n" + calendar.diagnosis()

    override fun loadCalendar(done: (String?) -> Unit) = worker.execute {
        readCalendar()
        done(if (calendar.hasPermission() && calendar.calendars().isEmpty()) noCalendarsText() else null)
    }

    /**
     * Nur auf Knopfdruck: Kalender lesen und die belegten Zeiten
     * (ohne Titel) mit genau dieser einen Band teilen.
     */
    override fun shareCalendar(band: Band, done: (String?) -> Unit) = worker.execute {
        if (!calendar.hasPermission()) return@execute done("BandPlan darf deinen Kalender nicht lesen.")
        val all = calendar.calendars()
        if (all.isEmpty()) return@execute done(noCalendarsText())
        val chosen = store.data.value.calendars
        val used = all.count { chosen == null || it.id in chosen }
        if (used == 0) return@execute done("Unter „Mein Kalender“ ist kein Kalender ausgewählt.")
        val busy = readCalendar() ?: return@execute done("Der Kalender konnte nicht gelesen werden.\n" + calendar.diagnosis())
        val now = nowMs()
        store.update { d ->
            d.copy(bands = d.bands.map {
                if (it.id == band.id) it.copy(myBusy = busy, mySynced = now) else it
            })
        }
        sync.publish(band)
        if (!sync.lastPublishOk) {
            return@execute done("Gelesen, aber Hochladen hat nicht geklappt: ${sync.lastProblem ?: "unbekannter Fehler"}")
        }
        sync.refresh(band)
        val upcoming = busy.count { it.e > now }
        done(
            if (upcoming == 0) {
                "Hochgeladen – aber in deinen $used ausgewählten Kalendern steht in den nächsten " +
                    "${SHARE_DAYS / 7} Wochen kein Termin. Prüfe unter „Mein Kalender“, welche Kalender gewählt sind."
            } else {
                "Hochgeladen: $upcoming belegte Zeiten aus $used ${if (used == 1) "Kalender" else "Kalendern"}."
            },
        )
    }

    /** Liest den Kalender, speichert die Termine lokal, gibt die belegten Zeiten zurück. */
    private fun readCalendar(): List<Busy>? {
        if (!calendar.hasPermission()) return null
        val now = nowMs()
        val day = 24 * 60 * 60 * 1000L
        val data = store.data.value
        val events = calendar.events(now - 7 * day, now + SHARE_DAYS * day, data.calendars)
            .map { if (data.respectFree) it else it.copy(busy = true) }
        fun key(e: io.github.fabiannxt.bandplan.data.CalendarEvent) = "${e.eventId}@${e.start}"
        store.update {
            it.copy(
                ownEvents = events.map { e ->
                    OwnEvent(e.start, e.end, e.title, e.allDay, e.busy, e.eventId, key(e) in it.ignoredEvents)
                },
                ownSynced = now,
                // Markierungen vergangener Termine aufräumen
                ignoredEvents = it.ignoredEvents.filter { k ->
                    (k.substringAfter('@').toLongOrNull() ?: 0) > now - 8 * day
                }.toSet(),
            )
        }
        // Von BandPlan eingetragene Proben nicht als „belegt“ teilen – sie stehen ja schon im Bandkalender
        val own = data.written.values.map { it.eventId }.toSet()
        // Von mir als „zählt nicht“ markierte Termine auch nicht
        val ignored = store.data.value.ignoredEvents
        return FreeTime.merge(
            events.filter { it.busy && it.eventId !in own && key(it) !in ignored }.map { Busy(it.start, it.end) },
        )
    }

    // Erst hier starten: Kotlin legt Felder in der Reihenfolge an, in der sie oben stehen
    init {
        setup()
    }

    companion object {
        /** So viele Tage im Voraus werden belegte Zeiten geteilt. */
        const val SHARE_DAYS = io.github.fabiannxt.bandplan.data.SHARE_DAYS

        /** So weit im Voraus werden feste Proben in den eigenen Kalender geschrieben. */
        const val WRITE_DAYS = 400

        /** Geöffnete Liste: so oft mit Spotify/Tidal abgleichen. */
        const val MUSIC_OPEN_MS = 15_000L

        /** Alle übrigen Listen (und Prüfung „Playlist gelöscht?“): so oft. */
        const val MUSIC_ALL_MS = 5 * 60_000L
    }
}
