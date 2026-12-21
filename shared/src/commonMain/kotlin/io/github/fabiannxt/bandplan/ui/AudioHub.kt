package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Was gerade läuft (für die kleine Abspiel-Leiste). */
data class NowPlaying(
    val bandId: String,
    val demoId: String,
    val song: String,
    val track: String,
)

/**
 * Ein Abspieler für die ganze App (eigene Demo-Aufnahmen, nicht Spotify/Tidal):
 * Die Aufnahme läuft weiter, wenn man die Song-Seite verlässt – seit 17.12.2026 auch, wenn
 * man die App verlässt (Android: Abspiel-Benachrichtigung, iPhone: Sperrbildschirm und
 * Kontrollzentrum). Wird die App ganz geschlossen (weggewischt), stoppt sie.
 */
object AudioHub {
    internal val player = DemoPlayer()
    /** Mischpult: alle Spuren eines Songs gleichzeitig */
    internal val mixer = MixPlayer()
    var now by mutableStateOf<NowPlaying?>(null)
        internal set

    internal fun play(info: NowPlaying, id: String, path: String, startMs: Long = 0) {
        mixer.stop()
        now = info
        player.play(id, path, startMs)
    }

    internal fun playMix(info: NowPlaying, demoId: String, tracks: List<MixPlayer.Source>) {
        player.stop()
        now = info
        mixer.load(demoId, tracks)
    }

    /**
     * Mischpult laden, aber noch nicht starten – zum Aufnehmen, während die vorhandenen Spuren
     * laufen. [onReady]: true = bereit ([toggle] startet), false = ließ sich nicht öffnen.
     */
    internal fun prepareMix(info: NowPlaying, demoId: String, tracks: List<MixPlayer.Source>, onReady: (Boolean) -> Unit) {
        player.stop()
        now = info
        mixer.load(demoId, tracks, autoPlay = false, onReady = onReady)
    }

    /** Läuft gerade das Mischpult (statt einer einzelnen Aufnahme)? */
    internal val mixing: Boolean get() = mixer.active

    /**
     * App geht in den Hintergrund: nur pausieren. Die Leiste bleibt mit Song und Stelle erhalten,
     * beim Zurückkommen kann man weiterhören. Wird die App ganz beendet, ist alles weg.
     */
    fun pause() {
        if (player.playing != null && !player.paused) player.toggle()
        if (mixer.active && !mixer.paused) mixer.toggle()
    }

    // ── Für die Steuerung von außen (Abspiel-Benachrichtigung, Sperrbildschirm, Kopfhörer) ──

    /** Läuft gerade Ton (nicht pausiert)? */
    val isPlaying: Boolean
        get() = if (mixer.active) mixer.ready && !mixer.paused else player.playing != null && !player.paused

    /** Stelle und Länge in ms */
    fun position(): Long = if (mixer.active) mixer.position else player.position
    fun length(): Long = if (mixer.active) mixer.length else player.length

    /** Abspielen/Pause umschalten */
    fun toggle() {
        if (mixer.active) mixer.toggle() else if (player.playing != null) player.toggle()
    }

    fun seekTo(ms: Long) {
        val t = ms.coerceIn(0, maxOf(0, length()))
        if (mixer.active) mixer.seek(t) else player.seek(t)
    }

    /**
     * Stelle aktualisieren und das Ende erkennen – für Abspieler ohne
     * sichtbare Oberfläche (App geschlossen); sonst übernimmt das [AudioHubTicker].
     */
    fun tick() {
        player.tick()
        mixer.tick()
        // Zu Ende gespielt: Leiste bzw. Abspiel-Benachrichtigung verschwinden
        if (player.playing == null && !mixer.active) now = null
    }

    /** ±[deltaMs] springen (z. B. 10 s) */
    fun skip(deltaMs: Long) = seekTo(position() + deltaMs)

    /** Anhalten und Leiste ausblenden. */
    fun stop() {
        player.stop()
        mixer.stop()
        now = null
    }
}

/** Hält die Abspielposition aktuell – einmal ganz oben in der App. */
@Composable
internal fun AudioHubTicker() {
    val player = AudioHub.player
    val mixer = AudioHub.mixer
    LaunchedEffect(player.playing, mixer.active) {
        while (player.playing != null || mixer.active) {
            player.tick()
            mixer.tick()
            kotlinx.coroutines.delay(250)
        }
        AudioHub.now = null
    }
}

/**
 * Mischpult: spielt alle Spuren eines Songs gleichzeitig, jede mit eigener Lautstärke,
 * Stumm (M) und Solo (S). Alle Spuren laufen in EINEM Tonstrom ([MixEngine]) und bleiben
 * dadurch genau deckungsgleich (vorher: ein Abspieler je Spur, leicht versetzt).
 */
internal class MixPlayer {
    /** Eine Spur fürs Mischpult: Kennung, Name, Datei */
    data class Source(val trackId: String, val name: String, val path: String, val offsetMs: Long = 0)

    class Channel(val trackId: String, val name: String, offsetMs: Long = 0) {
        /** Versatz in ms (positiv = später) */
        var offset by mutableStateOf(offsetMs)
            internal set
        var volume by mutableStateOf(1f)
        var mute by mutableStateOf(false)
        var solo by mutableStateOf(false)
        internal var length = 0L
        /** Lautstärkeverlauf (Wurzel-Skala je 100 ms), sobald berechnet; null = noch unbekannt */
        var envelope by mutableStateOf<FloatArray?>(null)
            internal set
    }

    /** Berechnet die Lautstärkeverläufe nacheinander im Hintergrund (einmal je Datei, danach gemerkt). */
    private val loudnessWorker = io.github.fabiannxt.bandplan.data.Worker(1)

    private var engine: MixEngine? = null

    var channels by mutableStateOf<List<Channel>>(emptyList())
        private set
    /** Mischpult läuft (auch pausiert) */
    var active by mutableStateOf(false)
        private set
    /** Alle Spuren geladen */
    var ready by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
        private set
    var position by mutableStateOf(0L)
    var length by mutableStateOf(0L)
        private set
    var demoId: String? = null
        private set

    /** Loop an? Dann läuft [loopStart]–[loopEnd] (ms) ohne Pause im Kreis. */
    var loop by mutableStateOf(false)
        private set
    var loopStart by mutableStateOf(0L)
        private set
    var loopEnd by mutableStateOf(0L)
        private set

    /** Beim Einschalten erst einmal der ganze Song; eine schon gewählte Stelle bleibt. */
    fun toggleLoop() {
        if (loop) {
            loop = false
            engine?.setLoop(-1, -1)
        } else {
            val chosen = loopEnd > loopStart
            setLoop(if (chosen) loopStart else 0, if (chosen) loopEnd else length)
        }
    }

    /** Stelle setzen (mindestens [MIN_LOOP_MS] lang, auf 10 ms gerundet). */
    fun setLoop(start: Long, end: Long) {
        if (length < MIN_LOOP_MS) return
        loopStart = start.coerceIn(0, length - MIN_LOOP_MS) / 10 * 10
        loopEnd = end.coerceIn(loopStart + MIN_LOOP_MS, length)
        loop = true
        engine?.setLoop(loopStart, loopEnd)
    }

    fun load(demoId: String, sources: List<Source>, autoPlay: Boolean = true, onReady: ((Boolean) -> Unit)? = null) {
        stop()
        this.demoId = demoId
        active = true
        val chans = sources.map { Channel(it.trackId, it.name, it.offsetMs) }
        channels = chans
        sources.forEachIndexed { i, src ->
            val ch = chans[i]
            loudnessWorker.execute {
                val env = Loudness.envelope(src.path)
                runOnMain { ch.envelope = env }
            }
        }
        val e = MixEngine()
        engine = e
        applyVolumes()
        e.load(sources.map { it.path }, sources.map { it.offsetMs }) { lengths ->
            if (channels !== chans || engine !== e) {
                onReady?.invoke(false)
                return@load
            }
            chans.forEachIndexed { i, ch -> ch.length = lengths.getOrElse(i) { 0L } }
            begin(autoPlay)
            onReady?.invoke(ready)
        }
    }

    /** Versatz einer Spur ändern (sofort zu hören, falls das Mischpult gerade läuft). */
    fun setOffset(trackId: String, ms: Long) {
        val i = channels.indexOfFirst { it.trackId == trackId }
        val ch = channels.getOrNull(i) ?: return
        if (ch.offset == ms) return
        if (ch.length > 0) ch.length = maxOf(0, ch.length - ch.offset + ms)
        ch.offset = ms
        engine?.setOffset(i, ms)
        if (ready) length = channels.maxOfOrNull { it.length } ?: 0
        if (loop && loopEnd > length) setLoop(loopStart, length)
    }

    private fun begin(autoPlay: Boolean) {
        length = channels.maxOfOrNull { it.length } ?: 0
        if (length <= 0) {
            // Keine Spur ließ sich öffnen
            stop()
            return
        }
        ready = true
        paused = !autoPlay
        position = 0
        applyVolumes()
        if (autoPlay) engine?.play()
    }

    fun toggle() {
        if (!ready) return
        if (paused) {
            if (position >= length) seek(0)
            engine?.play()
            paused = false
        } else {
            engine?.pause()
            paused = true
        }
    }

    fun seek(ms: Long) {
        position = ms.coerceIn(0, maxOf(0, length))
        engine?.seekTo(position)
    }

    /** Zuletzt nachgeschaut (mehrere Taktgeber – Oberfläche, Hintergrund – sollen nicht doppelt wirken) */
    private var lastTick = 0L

    fun tick() {
        if (!ready || paused) return
        val now = io.github.fabiannxt.bandplan.data.nowMs()
        if (now - lastTick < 100) return
        lastTick = now
        position = engine?.position() ?: position
        // Ende der längsten Spur = Song zu Ende
        if (!loop && length > 0 && position >= length - 20) stop()
    }

    fun applyVolumes() {
        val anySolo = channels.any { it.solo }
        channels.forEachIndexed { i, ch ->
            val v = when {
                anySolo -> if (ch.solo) ch.volume else 0f
                ch.mute -> 0f
                else -> ch.volume
            }
            engine?.setVolume(i, v)
        }
    }

    fun stop() {
        engine?.release()
        engine = null
        channels = emptyList()
        active = false
        ready = false
        paused = false
        position = 0
        length = 0
        demoId = null
        loop = false
        loopStart = 0
        loopEnd = 0
    }

    companion object {
        const val MIN_LOOP_MS = PcmMixLoop.MIN_LOOP_MS
    }
}

/**
 * Kleine Abspiel-Leiste über der unteren Navigation – nur solange eine Aufnahme läuft:
 * Song und Spur, −10 s, Abspielen/Pause, +10 s, Schließen; dünner Fortschritt oben.
 * Antippen öffnet den Song.
 */
@Composable
internal fun MiniPlayer(onOpen: (NowPlaying) -> Unit) {
    val single = AudioHub.player
    val mixer = AudioHub.mixer
    val info = AudioHub.now ?: return
    if (single.playing == null && !mixer.active) return
    // Einheitliche Bedienung für Einzel-Aufnahme und Mischpult
    val mix = mixer.active
    val paused = if (mix) mixer.paused else single.paused
    val position = if (mix) mixer.position else single.position
    val total = if (mix) mixer.length else single.length
    fun toggle() = if (mix) mixer.toggle() else single.toggle()
    fun seek(ms: Long) = if (mix) mixer.seek(ms) else single.seek(ms)
    val c = MaterialTheme.colorScheme
    val len = total.coerceAtLeast(1)
    Surface(
        color = c.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column {
            // Fortschritt
            Box(Modifier.fillMaxWidth().height(3.dp).background(c.outlineVariant)) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((position.toFloat() / len).coerceIn(0f, 1f))
                        .background(c.primary),
                )
            }
            Row(
                Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpen(info) }
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        info.song,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${info.track.uppercase()} · ${duration(position)} / ${duration(total)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { seek((position - 10_000).coerceAtLeast(0)) }) {
                    Text("−10", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = { toggle() },
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(c.primary),
                ) {
                    Icon(
                        if (paused) Icons.Default.PlayArrow else Instruments.Pause,
                        contentDescription = if (paused) "Abspielen" else "Pause",
                        tint = c.onPrimary,
                    )
                }
                IconButton(onClick = { seek((position + 10_000).coerceAtMost(total)) }) {
                    Text("+10", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { AudioHub.stop() }) {
                    Icon(Icons.Default.Close, contentDescription = "Beenden")
                }
            }
        }
    }
}
