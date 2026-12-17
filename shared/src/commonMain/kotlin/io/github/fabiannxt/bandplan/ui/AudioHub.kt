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
     * Stelle aktualisieren und Mischpult-Spuren aneinander ausrichten – für Abspieler ohne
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
 * Stumm (M) und Solo (S). Die Spuren werden laufend aneinander ausgerichtet.
 */
internal class MixPlayer {
    /** Eine Spur fürs Mischpult: Kennung, Name, Datei */
    data class Source(val trackId: String, val name: String, val path: String)

    class Channel(val trackId: String, val name: String) {
        var volume by mutableStateOf(1f)
        var mute by mutableStateOf(false)
        var solo by mutableStateOf(false)
        internal var native: NativePlayer? = null
        internal var length = 0L
        /** Wann diese Spur zuletzt nachgestellt wurde, und wie oft hintereinander sie daneben lag */
        internal var lastFix = 0L
        internal var offCount = 0
        /** Lautstärkeverlauf (Wurzel-Skala je 100 ms), sobald berechnet; null = noch unbekannt */
        var envelope by mutableStateOf<FloatArray?>(null)
            internal set
    }

    /** Berechnet die Lautstärkeverläufe nacheinander im Hintergrund (einmal je Datei, danach gemerkt). */
    private val loudnessWorker = io.github.fabiannxt.bandplan.data.Worker(1)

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

    fun load(demoId: String, sources: List<Source>) {
        stop()
        this.demoId = demoId
        active = true
        val chans = sources.map { Channel(it.trackId, it.name) }
        channels = chans
        var loaded = 0
        sources.forEachIndexed { i, src ->
            val ch = chans[i]
            loudnessWorker.execute {
                val env = Loudness.envelope(src.path)
                runOnMain { ch.envelope = env }
            }
            val p = NativePlayer()
            ch.native = p
            p.start(src.path, onReady = { len ->
                runOnMain {
                    if (channels !== chans) return@runOnMain
                    ch.length = len
                    loaded++
                    if (loaded == chans.size) begin()
                }
            }, onEnd = {
                runOnMain {
                    // Ende der längsten Spur = Song zu Ende
                    if (channels === chans && ready && ch.length >= length) stop()
                }
            }, autoPlay = false)
        }
        applyVolumes()
    }

    private fun begin() {
        length = channels.maxOfOrNull { it.length } ?: 0
        ready = true
        paused = false
        channels.forEach { it.native?.seekTo(0) }
        channels.forEach { it.native?.resume() }
    }

    fun toggle() {
        if (!ready) return
        if (paused) {
            seek(position)
            channels.filter { position < it.length }.forEach { it.native?.resume() }
            paused = false
        } else {
            channels.forEach { it.native?.pause() }
            paused = true
        }
    }

    fun seek(ms: Long) {
        position = ms
        channels.forEach { ch ->
            if (ms < ch.length) {
                ch.native?.seekTo(ms)
                if (!paused && ch.native?.isPlaying() == false) ch.native?.resume()
            } else {
                ch.native?.pause()
            }
        }
    }

    /** Zuletzt ausgerichtet (mehrere Taktgeber – Oberfläche, Hintergrund – sollen nicht doppelt wirken) */
    private var lastTick = 0L

    fun tick() {
        if (!ready || paused) return
        val now = io.github.fabiannxt.bandplan.data.nowMs()
        if (now - lastTick < 200) return
        lastTick = now
        val lead = channels.maxByOrNull { it.length } ?: return
        position = lead.native?.position() ?: position
        // Auseinanderlaufen ausgleichen – aber behutsam: Bei vielen Spuren (z. B. 8) melden einzelne
        // Abspieler ihre Stelle ungenau; ständiges Nachstellen machte eine Spur abgehackt.
        // Darum erst bei deutlichem Abstand (> 200 ms), der zweimal hintereinander besteht,
        // und je Spur höchstens alle 3 Sekunden.
        channels.forEach { ch ->
            if (ch === lead || position >= ch.length - 500) return@forEach
            val p = ch.native?.position() ?: return@forEach
            if (kotlin.math.abs(p - position) > 200) ch.offCount++ else ch.offCount = 0
            if (ch.offCount >= 2 && now - ch.lastFix > 3_000) {
                ch.native?.seekTo(position)
                ch.lastFix = now
                ch.offCount = 0
            }
        }
    }

    fun applyVolumes() {
        val anySolo = channels.any { it.solo }
        channels.forEach { ch ->
            val v = when {
                anySolo -> if (ch.solo) ch.volume else 0f
                ch.mute -> 0f
                else -> ch.volume
            }
            ch.native?.setVolume(v)
        }
    }

    fun stop() {
        channels.forEach { it.native?.release() }
        channels = emptyList()
        active = false
        ready = false
        paused = false
        position = 0
        length = 0
        demoId = null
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
