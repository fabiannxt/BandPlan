package io.github.fabiannxt.bandplan.together

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.BatteryManager
import android.os.SystemClock
import io.github.fabiannxt.bandplan.ui.PcmSource
import io.github.fabiannxt.bandplan.ui.openAndroidPcm
import java.io.File
import java.nio.ByteOrder

actual object TogetherDevice {
    /** Beim Start der App gesetzt */
    @SuppressLint("StaticFieldLeak")
    var app: Context? = null

    actual fun monoNs(): Long = SystemClock.elapsedRealtimeNanos()
    actual fun mic(): Mic = AndroidMic()
    actual fun openPcm(path: String): PcmSource? = openAndroidPcm(path)
    actual fun encode(pcmPath: String, channels: Int, out: String, bitrate: Int): Boolean =
        runCatching { encodeAac(pcmPath, channels, out, bitrate) }.getOrElse { File(out).delete(); false }
    actual fun freeBytes(dir: String): Long = File(dir).apply { mkdirs() }.usableSpace
    actual fun battery(): Int =
        app?.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 } ?: -1
    actual fun thread(name: String, block: () -> Unit) {
        Thread(block, name).apply { isDaemon = true }.start()
    }
    actual fun deleteTree(dir: String) = deleteFolder(dir)
    actual fun folders(dir: String): List<String> = folderNames(dir)
}

/** Mikrofon möglichst unbearbeitet: ohne automatische Lautstärke, Rausch- und Echo-Unterdrückung. */
private class AndroidMic : Mic {
    override val clockError = 0.003
    @Volatile private var current: AudioRecord? = null

    @SuppressLint("MissingPermission")
    override fun open(onData: (ShortArray, Int) -> Unit, onTime: (Long, Long) -> Unit): Boolean {
        close()
        val pure = TogetherDevice.app?.getSystemService(AudioManager::class.java)
            ?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        // VOICE_RECOGNITION: laut Android-Vorgabe ebenfalls ohne automatische Lautstärke
        val sources = listOfNotNull(
            MediaRecorder.AudioSource.UNPROCESSED.takeIf { pure },
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
        )
        val rec = sources.firstNotNullOfOrNull(::create) ?: return false
        val id = rec.audioSessionId
        val effects = listOfNotNull(
            runCatching { AutomaticGainControl.create(id) }.getOrNull(),
            runCatching { NoiseSuppressor.create(id) }.getOrNull(),
            runCatching { AcousticEchoCanceler.create(id) }.getOrNull(),
        )
        effects.forEach { runCatching { it.enabled = false } }
        current = rec
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
            val buf = ShortArray(1024)
            val stamp = AudioTimestamp()
            var total = 0L
            var blocks = 0
            while (current === rec) {
                val n = rec.read(buf, 0, buf.size)
                if (n < 0) break
                if (n == 0) continue
                total += n
                // Etwa zweimal pro Sekunde: welcher Wert kam wann am Mikrofon an?
                if (blocks++ % 20 == 5) {
                    val ok = rec.getTimestamp(stamp, AudioTimestamp.TIMEBASE_BOOTTIME) == AudioRecord.SUCCESS
                    if (ok && stamp.framePosition > 0) onTime(stamp.framePosition, stamp.nanoTime)
                }
                onData(buf, n)
            }
            effects.forEach { runCatching { it.release() } }
            runCatching { rec.stop() }
            rec.release()
        }, "Mikrofon").start()
        return true
    }

    @SuppressLint("MissingPermission")
    private fun create(source: Int): AudioRecord? = runCatching {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // 4 s Puffer: auch wenn das Handy kurz beschäftigt ist, geht nichts verloren
        val r = AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 2, RATE * 2 * 4))
        if (r.state == AudioRecord.STATE_INITIALIZED) {
            r.startRecording()
            if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) return@runCatching r
        }
        r.release()
        null
    }.getOrNull()

    /** Der Aufnahme-Faden räumt selbst auf */
    override fun close() { current = null }

    private companion object { const val RATE = 44_100 }
}

/** Rohdaten → AAC in M4A mit Androids eingebautem Encoder. */
private fun encodeAac(pcmPath: String, channels: Int, out: String, bitrate: Int): Boolean {
    val rate = 44_100
    val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels)
    format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
    format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
    format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    val muxer = MediaMuxer(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val pcm = PcmFile(pcmPath)
    var started = false
    try {
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val info = MediaCodec.BufferInfo()
        val buf = ShortArray(8 * 1024)
        var at = 0L
        var fed = false
        var track = -1
        while (true) {
            if (!fed) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val b = codec.getInputBuffer(i)!!.order(ByteOrder.LITTLE_ENDIAN)
                    b.clear()
                    val us = at / channels * 1_000_000L / rate
                    val n = pcm.read(at, buf, minOf(buf.size, b.remaining() / 2 / channels * channels))
                    if (n <= 0) {
                        codec.queueInputBuffer(i, 0, 0, us, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        fed = true
                    } else {
                        b.asShortBuffer().put(buf, 0, n)
                        codec.queueInputBuffer(i, 0, n * 2, us, 0)
                        at += n
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, if (fed) 10_000 else 0)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
                started = true
            } else if (o >= 0) {
                val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                if (info.size > 0 && started && !config) muxer.writeSampleData(track, codec.getOutputBuffer(o)!!, info)
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
        return started
    } finally {
        pcm.close()
        runCatching { codec.stop() }
        codec.release()
        if (started) runCatching { muxer.stop() }
        runCatching { muxer.release() }
    }
}
