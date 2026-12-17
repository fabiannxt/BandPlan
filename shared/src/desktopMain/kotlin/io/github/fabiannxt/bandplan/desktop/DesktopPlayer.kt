package io.github.fabiannxt.bandplan.desktop

import io.github.fabiannxt.bandplan.ui.runOnMain
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * Abspieler der Windows-App: FFmpeg liefert die Rohdaten, Java Sound spielt sie ab.
 * Springen = FFmpeg ab der neuen Stelle neu starten. Rückmeldungen im Haupt-Thread.
 */
class DesktopPlayer {
    private val lock = Any()
    /** Jeder Start/Sprung bekommt eine neue Nummer; alte Hintergrund-Fäden hören dann auf. */
    @Volatile private var generation = 0
    @Volatile private var line: SourceDataLine? = null
    private var process: Process? = null
    @Volatile private var path: String? = null
    @Volatile private var durationMs = 0L
    @Volatile private var playing = false
    @Volatile private var volume = 1f
    /** Stelle (ms) = basePos + bisher abgespielte Zeit der Leitung. */
    @Volatile private var basePos = 0L
    @Volatile private var ended = false
    private var onEnd: () -> Unit = {}

    private val format = AudioFormat(DesktopAudio.RATE.toFloat(), 16, DesktopAudio.CHANNELS, true, false)

    fun start(path: String, onReady: (Long) -> Unit, onEnd: () -> Unit, autoPlay: Boolean) {
        release()
        val gen = synchronized(lock) { ++generation }
        this.path = path
        this.onEnd = onEnd
        ended = false
        Thread {
            val duration = DesktopAudio.durationMs(path)
            val opened = if (duration < 0) null else runCatching {
                AudioSystem.getSourceDataLine(format).apply {
                    // Kleiner Puffer (~0,2 s): Pause und Springen reagieren sofort
                    open(format, DesktopAudio.RATE * 4 / 5)
                }
            }.getOrNull()
            synchronized(lock) {
                if (gen != generation) {
                    opened?.close()
                    return@Thread
                }
                if (opened == null) {
                    runOnMain { if (gen == generation) onEnd() }
                    return@Thread
                }
                line = opened
                durationMs = duration
            }
            runOnMain { if (gen == generation) onReady(duration) }
            decodeFrom(0, gen)
            if (autoPlay) resume()
        }.apply { isDaemon = true }.start()
    }

    /** FFmpeg ab [fromMs] starten und in die Leitung schreiben. */
    private fun decodeFrom(fromMs: Long, gen: Int) {
        val started: Pair<SourceDataLine, Process>? = synchronized(lock) {
            val l = line
            val file = path
            if (gen != generation || l == null || file == null) {
                null
            } else {
                process?.destroy()
                l.stop()
                l.flush()
                basePos = fromMs - l.microsecondPosition / 1000
                val p = DesktopAudio.decoder(file, fromMs)
                process = p
                ended = false
                p?.let { l to it }
            }
        }
        if (started == null) {
            if (gen == generation) runOnMain { if (gen == generation) onEnd() }
            return
        }
        val (l, p) = started
        Thread {
            val buf = ByteArray(8192)
            val input = p.inputStream
            try {
                while (gen == generation) {
                    val n = input.readNBytes(buf, 0, buf.size)
                    if (n <= 0) break
                    val even = n - n % 2
                    applyVolume(buf, even)
                    var off = 0
                    while (off < even && gen == generation) off += l.write(buf, off, even - off)
                }
                if (gen == generation) {
                    l.drain()
                    if (gen == generation) {
                        playing = false
                        ended = true
                        runOnMain { if (gen == generation) onEnd() }
                    }
                }
            } catch (e: Exception) {
                // Leitung geschlossen (Stopp) – nichts zu tun
            } finally {
                runCatching { input.close() }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun applyVolume(buf: ByteArray, n: Int) {
        val v = volume
        if (v >= 0.999f) return
        var i = 0
        while (i + 1 < n) {
            val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)).toShort()
            val scaled = (s * v).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buf[i] = (scaled and 0xff).toByte()
            buf[i + 1] = ((scaled shr 8) and 0xff).toByte()
            i += 2
        }
    }

    fun setVolume(volume: Float) {
        this.volume = volume.coerceIn(0f, 1f)
    }

    fun pause() {
        playing = false
        line?.stop()
    }

    fun resume() {
        val l = line ?: return
        if (ended) {
            // Nach dem Ende wieder von vorn
            seekTo(0)
        }
        playing = true
        l.start()
    }

    fun isPlaying() = playing

    fun seekTo(ms: Long) {
        if (line == null) return
        val gen = synchronized(lock) { ++generation }
        val wasPlaying = playing
        decodeFrom(ms.coerceIn(0, maxOf(0, durationMs)), gen)
        if (wasPlaying) line?.start()
    }

    fun position(): Long {
        val l = line ?: return 0
        if (ended) return durationMs
        val pos = basePos + l.microsecondPosition / 1000
        return if (durationMs > 0) pos.coerceIn(0, durationMs) else maxOf(0, pos)
    }

    fun release() {
        synchronized(lock) {
            generation++
            process?.destroy()
            process = null
            line?.let { runCatching { it.stop(); it.close() } }
            line = null
            playing = false
        }
    }
}
