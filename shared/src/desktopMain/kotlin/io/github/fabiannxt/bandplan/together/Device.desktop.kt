package io.github.fabiannxt.bandplan.together

import io.github.fabiannxt.bandplan.desktop.DesktopAudio
import io.github.fabiannxt.bandplan.ui.DesktopPcmSource
import io.github.fabiannxt.bandplan.ui.PcmSource
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

actual object TogetherDevice {
    actual fun monoNs(): Long = System.nanoTime()
    actual fun mic(): Mic = DesktopMic()
    actual fun openPcm(path: String): PcmSource? = DesktopPcmSource.open(path)
    actual fun encode(pcmPath: String, channels: Int, out: String, bitrate: Int): Boolean =
        DesktopAudio.encodePcm(pcmPath, channels, out, bitrate)
    actual fun freeBytes(dir: String): Long = File(dir).apply { mkdirs() }.usableSpace
    actual fun battery(): Int = -1
    actual fun thread(name: String, block: () -> Unit) {
        Thread(block, name).apply { isDaemon = true }.start()
    }
    actual fun deleteTree(dir: String) = deleteFolder(dir)
    actual fun folders(dir: String): List<String> = folderNames(dir)
}

/** Standard-Mikrofon bzw. Audio-Interface des PCs. */
private class DesktopMic : Mic {
    /** Java Sound nennt keine genauen Aufnahmezeiten; der Klangvergleich holt den Rest heraus */
    override val clockError = 0.06
    @Volatile private var line: TargetDataLine? = null

    override fun open(onData: (ShortArray, Int) -> Unit, onTime: (Long, Long) -> Unit): Boolean {
        close()
        val rate = DesktopAudio.RATE
        val format = AudioFormat(rate.toFloat(), 16, 1, true, false)
        val l = runCatching {
            (AudioSystem.getLine(DataLine.Info(TargetDataLine::class.java, format)) as TargetDataLine)
                .apply { open(format, rate * 2); start() }
        }.getOrNull() ?: return false
        line = l
        Thread({
            val bytes = ByteArray(2048)
            val buf = ShortArray(1024)
            var total = 0L
            while (line === l) {
                val n = runCatching { l.read(bytes, 0, bytes.size) }.getOrDefault(-1)
                if (n < 0) break
                if (n == 0) { Thread.sleep(5); continue }
                val now = System.nanoTime()
                for (i in 0 until n / 2) buf[i] = ((bytes[i * 2 + 1].toInt() shl 8) or (bytes[i * 2].toInt() and 0xff)).toShort()
                total += n / 2
                onTime(total + l.available() / 2, now)
                onData(buf, n / 2)
            }
        }, "Mikrofon").apply { isDaemon = true; priority = Thread.MAX_PRIORITY }.start()
        return true
    }

    override fun close() {
        val l = line
        line = null
        runCatching { l?.stop(); l?.close() }
    }
}
