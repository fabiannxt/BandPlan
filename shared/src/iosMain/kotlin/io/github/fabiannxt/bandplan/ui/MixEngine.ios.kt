@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.fabiannxt.bandplan.ui

import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioTime
import platform.AVFAudio.setActive
import platform.Foundation.NSURL
import platform.QuartzCore.CACurrentMediaTime

/**
 * iPhone: AVAudioEngine mit einem Abspiel-Knoten je Spur. Alle Knoten hängen am selben Mischer
 * und werden zum selben Zeitpunkt gestartet – sie laufen im selben Takt und bleiben deckungsgleich.
 * Pause hält die ganze Maschine an (alle Spuren zugleich).
 */
actual class MixEngine actual constructor() {
    private var engine: AVAudioEngine? = null
    private val nodes = ArrayList<AVAudioPlayerNode?>()
    private val files = ArrayList<AVAudioFile?>()
    private var lengths: List<Long> = emptyList()
    /** Stelle, ab der die Spuren zuletzt eingeplant wurden */
    private var startMs = 0L
    /** Knoten laufen (seit dem letzten Einplanen gestartet) */
    private var started = false
    private var playing = false
    private var lastPos = 0L

    actual fun load(paths: List<String>, onReady: (List<Long>) -> Unit) {
        release()
        // Auch bei stummgeschaltetem iPhone hörbar (wie eine Musik-App)
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, null)
        AVAudioSession.sharedInstance().setActive(true, null)
        val e = AVAudioEngine()
        paths.forEach { p ->
            val f = runCatching { AVAudioFile(forReading = NSURL.fileURLWithPath(p), error = null) }.getOrNull()
            if (f == null || f.length <= 0L) {
                files += null
                nodes += null
            } else {
                val n = AVAudioPlayerNode()
                e.attachNode(n)
                e.connect(n, to = e.mainMixerNode, format = f.processingFormat)
                files += f
                nodes += n
            }
        }
        lengths = files.map { f ->
            if (f == null) 0L else (f.length * 1000.0 / f.processingFormat.sampleRate).toLong()
        }
        e.prepare()
        engine = e
        schedule(0)
        val result = lengths
        runOnMain { if (engine === e) onReady(result) }
    }

    /** Alle Spuren ab [ms] einplanen (noch nicht starten). */
    private fun schedule(ms: Long) {
        nodes.forEachIndexed { i, n ->
            val f = files[i] ?: return@forEachIndexed
            n ?: return@forEachIndexed
            n.stop()
            val rate = f.processingFormat.sampleRate
            val from = (ms * rate / 1000.0).toLong()
            val rest = f.length - from
            if (rest > 0) {
                n.scheduleSegment(f, startingFrame = from, frameCount = rest.toUInt(), atTime = null, completionHandler = null)
            }
        }
        startMs = ms
        lastPos = ms
        started = false
    }

    /** Alle Knoten zum selben Zeitpunkt (kurz in der Zukunft) starten. */
    private fun startNodes() {
        val at = AVAudioTime(hostTime = AVAudioTime.hostTimeForSeconds(CACurrentMediaTime() + 0.05))
        nodes.forEach { it?.playAtTime(at) }
        started = true
    }

    actual fun setVolume(index: Int, volume: Float) {
        nodes.getOrNull(index)?.volume = volume.coerceIn(0f, 1f)
    }

    actual fun play() {
        val e = engine ?: return
        if (!e.running) {
            AVAudioSession.sharedInstance().setActive(true, null)
            if (!e.startAndReturnError(null)) return
        }
        if (!started) startNodes()
        playing = true
    }

    actual fun pause() {
        lastPos = position()
        engine?.pause()
        playing = false
    }

    actual fun seekTo(ms: Long) {
        val max = lengths.maxOrNull() ?: 0L
        schedule(ms.coerceIn(0, maxOf(0, max)))
        if (playing) startNodes()
    }

    actual fun position(): Long {
        if (!started || !playing) return lastPos
        val lead = nodes.firstOrNull { it != null } ?: return lastPos
        val nodeTime = lead.lastRenderTime ?: return lastPos
        val playerTime = lead.playerTimeForNodeTime(nodeTime) ?: return lastPos
        val ms = startMs + (playerTime.sampleTime.coerceAtLeast(0) * 1000.0 / playerTime.sampleRate).toLong()
        lastPos = ms.coerceIn(0, maxOf(0, lengths.maxOrNull() ?: 0L))
        return lastPos
    }

    actual fun release() {
        nodes.forEach { it?.stop() }
        engine?.stop()
        engine = null
        nodes.clear()
        files.clear()
        lengths = emptyList()
        started = false
        playing = false
        startMs = 0
        lastPos = 0
    }
}
