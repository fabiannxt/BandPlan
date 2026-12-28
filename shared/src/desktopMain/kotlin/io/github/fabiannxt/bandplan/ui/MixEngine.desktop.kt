package io.github.fabiannxt.bandplan.ui

import io.github.fabiannxt.bandplan.desktop.DesktopAudio
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/** Windows: FFmpeg liefert jede Spur als Rohdaten, gemischt wird gemeinsam, Java Sound spielt ab. */
actual class MixEngine actual constructor() {
    private val core = PcmMixEngineCore(
        openSource = { DesktopPcmSource.open(it) },
        openSink = { DesktopPcmSink.open() },
        startThread = { name, block ->
            Thread(block, name).apply {
                isDaemon = true
                priority = Thread.MAX_PRIORITY
            }.start()
        },
        sleep = { Thread.sleep(it) },
    )

    actual fun load(paths: List<String>, offsets: List<Long>, onReady: (List<Long>) -> Unit) =
        core.load(paths, offsets, onReady)
    actual fun setOffset(index: Int, ms: Long) = core.setOffset(index, ms)
    actual fun setLoop(startMs: Long, endMs: Long) = core.setLoop(startMs, endMs)
    actual fun setVolume(index: Int, volume: Float) = core.setVolume(index, volume)
    actual fun setPan(index: Int, pan: Float) = core.setPan(index, pan)
    actual fun setFx(index: Int, fx: io.github.fabiannxt.bandplan.data.TrackFx, bleed: io.github.fabiannxt.bandplan.together.BleedCurve?) =
        core.setFx(index, fx, bleed)
    actual fun level(index: Int, input: Boolean): Float = core.level(index, input)
    actual fun play() = core.play()
    actual fun pause() = core.pause()
    actual fun seekTo(ms: Long) = core.seekTo(ms)
    actual fun position(): Long = core.position()
    actual fun release() = core.release()
}

/** Tonausgabe über Java Sound, schreibt nur so viel, wie gerade Platz ist. */
internal class DesktopPcmSink private constructor(private val line: SourceDataLine) : PcmSink {
    private var bytes = ByteArray(0)

    override fun write(buf: ShortArray, offsetFrames: Int, frames: Int): Int {
        val n = minOf(frames, line.available() / 4)
        if (n <= 0) return 0
        if (bytes.size < n * 4) bytes = ByteArray(n * 4)
        for (k in 0 until n * 2) {
            val s = buf[offsetFrames * 2 + k].toInt()
            bytes[k * 2] = (s and 0xff).toByte()
            bytes[k * 2 + 1] = ((s shr 8) and 0xff).toByte()
        }
        return line.write(bytes, 0, n * 4) / 4
    }

    override fun play() = line.start()
    override fun pause() = line.stop()
    override fun flush() = line.flush()
    override fun playedFrames(): Long = line.longFramePosition
    override fun close() {
        runCatching { line.stop() }
        line.close()
    }

    companion object {
        fun open(): DesktopPcmSink? = runCatching {
            val format = AudioFormat(MIX_RATE.toFloat(), 16, 2, true, false)
            val line = AudioSystem.getSourceDataLine(format)
            // ~0,25 s Puffer
            line.open(format, MIX_RATE)
            DesktopPcmSink(line)
        }.getOrNull()
    }
}

/** Eine Spur über FFmpeg (16 Bit, Stereo, 44,1 kHz). Springen = FFmpeg ab der Stelle neu starten. */
internal class DesktopPcmSource private constructor(
    private val path: String,
    override val lengthMs: Long,
) : PcmSource {
    private var process: Process? = null
    private var bytes = ByteArray(0)

    override fun read(buf: ShortArray, frames: Int): Int {
        val input = process?.inputStream ?: return 0
        if (bytes.size < frames * 4) bytes = ByteArray(frames * 4)
        val n = runCatching { input.readNBytes(bytes, 0, frames * 4) }.getOrDefault(0)
        val got = n / 4
        for (k in 0 until got * 2) {
            buf[k] = ((bytes[k * 2 + 1].toInt() shl 8) or (bytes[k * 2].toInt() and 0xff)).toShort()
        }
        return got
    }

    override fun seek(ms: Long) {
        process?.destroy()
        process = DesktopAudio.decoder(path, ms)
    }

    override fun close() {
        process?.destroy()
        process = null
    }

    companion object {
        fun open(path: String): DesktopPcmSource? {
            val length = DesktopAudio.durationMs(path)
            if (length < 0) return null
            return DesktopPcmSource(path, length)
        }
    }
}
