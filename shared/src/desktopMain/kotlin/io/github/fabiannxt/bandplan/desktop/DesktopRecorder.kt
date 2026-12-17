package io.github.fabiannxt.bandplan.desktop

import io.github.fabiannxt.bandplan.ui.PickedFile
import io.github.fabiannxt.bandplan.ui.Recorder
import io.github.fabiannxt.bandplan.ui.runOnMain
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.TargetDataLine
import kotlin.math.abs

/**
 * Aufnahme in der Windows-App über das Standard-Mikrofon (bzw. Audio-Interface).
 * Nimmt als WAV auf (beim Hochladen wird daraus M4A). Nur solange das Fenster offen ist.
 */
class DesktopRecorder : Recorder {
    private val format = AudioFormat(DesktopAudio.RATE.toFloat(), 16, 1, true, false)
    @Volatile private var line: TargetDataLine? = null
    @Volatile private var running = false
    @Volatile private var level = 0f
    private var thread: Thread? = null
    private val raw = File(DesktopPaths.temp, "aufnahme.raw")

    override fun start(onStarted: (Boolean) -> Unit) {
        cancel()
        val l = runCatching {
            (AudioSystem.getLine(javax.sound.sampled.DataLine.Info(TargetDataLine::class.java, format)) as TargetDataLine)
                .apply { open(format) }
        }.getOrNull()
        if (l == null) {
            runOnMain { onStarted(false) }
            return
        }
        line = l
        running = true
        raw.delete()
        thread = Thread {
            val buf = ByteArray(4096)
            FileOutputStream(raw).use { out ->
                l.start()
                while (running) {
                    val n = l.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    out.write(buf, 0, n)
                    var peak = 0
                    var i = 0
                    while (i + 1 < n) {
                        val s = (buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xff)
                        peak = maxOf(peak, abs(s.toShort().toInt()))
                        i += 2
                    }
                    level = peak / 32768f
                }
            }
        }.apply { isDaemon = true; start() }
        runOnMain { onStarted(true) }
    }

    private fun halt() {
        running = false
        line?.let { runCatching { it.stop(); it.close() } }
        line = null
        thread?.join(3_000)
        thread = null
        level = 0f
    }

    override fun stop(): PickedFile? {
        if (line == null) return null
        halt()
        // Als WAV zurückgeben; beim Hochladen wandelt die App sie im Hintergrund in M4A um
        val wav = File(DesktopPaths.temp, "aufnahme-${System.currentTimeMillis()}.wav")
        return try {
            val bytes = raw.readBytes()
            if (bytes.isEmpty()) return null
            AudioInputStream(ByteArrayInputStream(bytes), format, (bytes.size / format.frameSize).toLong()).use {
                AudioSystem.write(it, AudioFileFormat.Type.WAVE, wav)
            }
            PickedFile(wav.path)
        } catch (e: Exception) {
            null
        } finally {
            raw.delete()
        }
    }

    override fun cancel() {
        halt()
        raw.delete()
    }

    override fun level(): Float = level
}
